package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.ArrayDeque;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.joml.Matrix4f;

public final class CocoonFracture {
    enum Scene {
        DISSOLUTION(1900,.74f), TRAVEL(2600,.82f);
        final int duration;
        final float fade;
        Scene(int duration,float fade) { this.duration=duration; this.fade=fade; }
    }
    static final int TRANSFER_TICKS=(int)Math.ceil(Scene.TRAVEL.duration*Scene.TRAVEL.fade/50f);

    private record Cut(int id,Vec3 center,float size,Scene scene) implements CustomPacketPayload {
        static final Type<Cut> TYPE = MiststarPayloads.type("cocoon_fracture");
        @Override public Type<Cut> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Cut.TYPE,StreamCodec.ofMember(
                (s,b)->{ b.writeVarInt(s.id); b.writeVec3(s.center); b.writeFloat(s.size); b.writeEnum(s.scene); },
                b->new Cut(b.readVarInt(),b.readVec3(),b.readFloat(),b.readEnum(Scene.class))),
                (s,ctx)->View.receive(s));
    }

    public static void shatter(ServerLevel w,Entity e) {
        send(e,Scene.DISSOLUTION);
    }

    static void travel(Entity e) {
        send(e,Scene.TRAVEL);
    }

    private static void send(Entity e,Scene scene) {
        float radius=Math.clamp(Math.max(e.getBbHeight(),e.getBbWidth())*.65f,.35f,4f);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, new Cut(e.getId(),e.getBoundingBox().getCenter(),radius,scene));
    }

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class Effects {
        private static ShaderInstance rift,transit;

        @SubscribeEvent public static void register(net.neoforged.neoforge.client.event.RegisterShadersEvent event) throws java.io.IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),Cocoon.id("cocoon_sky/rupture"),
                    DefaultVertexFormat.POSITION),s->rift=s);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),Cocoon.id("cocoon_sky/ring_transit"),
                    DefaultVertexFormat.POSITION),s->transit=s);
        }
    }

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class View {
        private record Break(Cut cut,long at,Entity witness) {}
        private static final ArrayDeque<Break> cuts=new ArrayDeque<>();

        static void receive(Cut cut) {
            var mc=Minecraft.getInstance();
            var level=mc.level;
            if (level==null) return;
            boolean self=mc.player!=null && cut.id==mc.player.getId();
            if (cuts.size()>=8) {
                if (!self) return;
                cuts.removeFirst();
            }
            cuts.addLast(new Break(cut,Util.getMillis(),self?mc.player:null));
            var p=self?mc.player.getEyePosition():cut.center;
            level.playLocalSound(p.x,p.y,p.z,Miststar.RUPTURE.get(),SoundSource.PLAYERS,self?.84f:.52f,1,false);
        }

        @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
            if (event.getLevel().isClientSide()) cuts.clear();
        }

        @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
            // 云、天气和高品质透明合成结束之后、第一人称手部清深度之前
            if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || cuts.isEmpty()) return;
            var mc=Minecraft.getInstance();
            if (mc.level==null) return;
            // 死亡菜单可能暂停世界时钟，重生更换玩家实例后立即清除自身残像
            long now=Util.getMillis();
            cuts.removeIf(f->now-f.at>=f.cut.scene.duration || f.witness!=null && f.witness!=mc.player);
            if (cuts.isEmpty()) return;
            TransitView.Lens.capture();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            var camera=event.getCamera();
            var frame=mc.getMainRenderTarget();
            float aspect=(float)frame.width/frame.height;
            for (var f:cuts) {
                var scene=f.cut.scene;
                var shader=scene==Scene.TRAVEL?Effects.transit:Effects.rift;
                if (shader==null) continue;
                RenderSystem.setShader(()->shader);
                shader.safeGetUniform("FadeStart").set(scene.fade);
                boolean self=f.witness!=null && mc.options.getCameraType().isFirstPerson();
                float cx=0,cy=0,z=-.9999f,radius=1;
                // 旁观者只在事发位置看见有深度遮挡的局部裂口
                if (!self) {
                    var d=f.cut.center.subtract(camera.getPosition());
                    // 此时世界视图矩阵已出栈，从相机恢复旁观者的视角
                    var projection=event.getProjectionMatrix();
                    var clip=new Matrix4f(projection).rotate(camera.rotation().conjugate(new org.joml.Quaternionf()))
                            .translate((float)d.x,(float)d.y,(float)d.z);
                    if (clip.m33()<=.05f) continue;
                    cx=clip.m30()/clip.m33();
                    cy=clip.m31()/clip.m33();
                    z=clip.m32()/clip.m33();
                    radius=Math.min(2f,2.15f*f.cut.size*projection.m11()/clip.m33());
                }
                float halfX=self?1:radius/aspect,halfY=self?1:radius;
                if (Math.abs(cx)>1+halfX || Math.abs(cy)>1+halfY) continue;
                shader.safeGetUniform("Rift").set((now-f.at)/(float)scene.duration,halfX*aspect/halfY,self?1f:0f,(float)(f.cut.id%113));
                shader.safeGetUniform("Area").set(cx,cy,halfX,halfY);
                var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
                b.addVertex(-1,-1,z);
                b.addVertex(1,-1,z);
                b.addVertex(1,1,z);
                b.addVertex(-1,1,z);
                BufferUploader.drawWithShader(b.buildOrThrow());
            }
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }
}
