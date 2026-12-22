package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class StasisPreview {
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final Map<UUID,Frame> frames=new LinkedHashMap<>(32,.75f,true);
    private static int words;
    private static boolean recording;

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear();
    }

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class Layers {
        @SubscribeEvent public static void reload(EntityRenderersEvent.AddLayers event) {clear();}
    }

    private static void clear() {
        frames.clear();
        words=0;
    }

    static void draw(CompoundTag data,PoseStack pose,MultiBufferSource buffers,int light) {
        var level=Minecraft.getInstance().level;
        if (recording || level==null || !data.hasUUID("StasisToken")) return;
        var token=data.getUUID("StasisToken");
        var frame=frames.get(token);
        if (frame==null || frame.player!=null && frame.due(level)) {
            // 背包、手持和展台共用同一帧，玩家皮肤或模型发生变化后重录一次
            recording=true;
            try {
                var fresh=new Frame();
                try {
                    if (frame!=null && !frame.changed()) {
                        frame.draw(pose,buffers,light);
                        return;
                    }
                    fresh.capture(level,data,frame==null?null:frame.player);
                } catch (RuntimeException error) {
                    LOG.warn("Cannot preview stasis occupant {} ({})",data.getString("id"),error.getClass().getSimpleName());
                    fresh=new Frame();
                }
                if (frame!=null) words-=frame.cost;
                frames.put(token,fresh);
                words+=fresh.cost;
                frame=fresh;
                // 按实际顶点数组容量淘汰，避免大量大型展品挤占内存
                var it=frames.values().iterator();
                while (frames.size()>1 && (words>12*1024*1024 || frames.size()>128)) {
                    words-=it.next().cost;
                    it.remove();
                }
            } finally {
                recording=false;
            }
        }
        frame.draw(pose,buffers,light);
    }

    private static LivingEntity actor(ClientLevel level,CompoundTag data,AbstractClientPlayer existing) {
        LivingEntity mob;
        if ("minecraft:player".equals(data.getString("id"))) {
            mob=existing!=null?existing:StasisEchoRenderer.preview(level,data);
        } else {
            var type=EntityType.by(data).orElse(null);
            if (type==null || !(type.create(level) instanceof LivingEntity creature)) return null;
            mob=creature;
            mob.load(data.copy());
            StasisJar.applyVisualFlags(mob,data);
            if (data.hasUUID("StasisVariant")) mob.setUUID(data.getUUID("StasisVariant"));
            if (mob instanceof Mob m && data.getBoolean("StasisBaby")!=m.isBaby()) m.setBaby(data.getBoolean("StasisBaby"));
            if (mob instanceof Xinglan x) x.preview(x.skin(),data.getInt("StasisAction"));
            if (mob instanceof Changming c) c.preview(data.getInt("StasisAction"));
            mob.setCustomNameVisible(false);
        }
        // 仅构造渲染副本，不加入世界。身体朝罐口，保留头部相对角度和步态相位
        mob.setId(data.getInt("StasisPhase"));
        mob.tickCount=data.getInt("StasisAge");
        mob.setPose(Pose.valueOf(data.getString("StasisPose")));
        mob.setYRot(0);
        mob.yRotO=mob.yBodyRotO=mob.yBodyRot=0;
        mob.yHeadRotO=mob.yHeadRot=Mth.wrapDegrees(data.getFloat("StasisHead")-data.getFloat("StasisBody"));
        mob.setXRot(data.getFloat("StasisPitch"));
        mob.xRotO=mob.getXRot();
        mob.attackAnim=mob.oAttackAnim=data.getFloat("StasisSwing");
        float speed=data.getFloat("StasisSpeed");
        mob.walkAnimation.update(data.getFloat("StasisWalk")-speed-mob.walkAnimation.position(),1);
        mob.walkAnimation.update(speed,1);
        return mob;
    }

    private static final class Frame implements MultiBufferSource {
        private final Map<RenderType,Mesh> layers=new LinkedHashMap<>();
        private AbstractClientPlayer player;
        private PlayerSkin skin;
        private int cost;
        private long nextCheck;
        private float cx,cy,cz,scale;

        @Override public VertexConsumer getBuffer(RenderType type) {
            return layers.computeIfAbsent(type,key->new Mesh());
        }

        boolean due(ClientLevel level) {
            return !skin.equals(player.getSkin()) || StasisAppearance.available() && level.getGameTime()>=nextCheck;
        }

        boolean changed() {
            if (!skin.equals(player.getSkin())) return true;
            nextCheck=player.level().getGameTime()+10;
            // 换装会切换材质层，待机与行走共用材质时保留第一次录下的姿态
            var current=new HashSet<RenderType>();
            boolean visible=StasisAppearance.draw(player,0,new PoseStack(),type->{
                if (surface(type)) current.add(type);
                return StasisAppearance.DISCARD;
            },0);
            return visible && !current.equals(layers.keySet());
        }

        private static boolean surface(RenderType type) {
            return type.mode()==VertexFormat.Mode.QUADS &&
                    (type.format()==DefaultVertexFormat.NEW_ENTITY || type.format()==DefaultVertexFormat.BLOCK);
        }

        void capture(ClientLevel level,CompoundTag data,AbstractClientPlayer existing) {
            var mob=actor(level,data,existing);
            if (mob==null) return;
            // YSM 需走玩家渲染分发，普通生物直接取模型各层
            if (mob instanceof AbstractClientPlayer p) {
                player=p;
                skin=p.getSkin();
                nextCheck=level.getGameTime()+10;
                StasisEchoRenderer.drawPlayer(p,0,new PoseStack(),this,0);
            } else {
                var renderer=Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mob);
                renderer.render(mob,0,1,new PoseStack(),this,0);
            }
            // 只保留模型与装备表面，滤掉文字、牵绳和随时间滚动的附魔层
            layers.keySet().removeIf(type->!surface(type));
            float x0=Float.POSITIVE_INFINITY,y0=x0,z0=x0,x1=-x0,y1=-x0,z1=-x0;
            for (var mesh:layers.values()) {
                var v=mesh.vertices;
                v.trim();
                cost+=v.elements().length;
                for (int i=0;i<v.size();i+=Mesh.STRIDE) {
                    float x=mesh.value(i),y=mesh.value(i+1),z=mesh.value(i+2);
                    x0=Math.min(x0,x);y0=Math.min(y0,y);z0=Math.min(z0,z);
                    x1=Math.max(x1,x);y1=Math.max(y1,y);z1=Math.max(z1,z);
                }
            }
            // 以最终顶点包围盒适配展翼、幼体、长尾和飘浮物种，三轴始终等比
            cx=(x0+x1)/2;cy=(y0+y1)/2;cz=(z0+z1)/2;
            float dx=x1-x0,dy=y1-y0,dz=z1-z0;
            scale=Math.min(.494f/Math.max(dx,dz),.58f/dy);
        }

        void draw(PoseStack pose,MultiBufferSource buffers,int light) {
            if (!(scale>0) || !Float.isFinite(scale)) return;
            pose.pushPose();
            try {
                pose.scale(scale,scale,scale);
                pose.translate(-cx,-cy,-cz);
                for (var layer:layers.entrySet()) {
                    layer.getValue().draw(pose.last(),buffers.getBuffer(layer.getKey()),light);
                }
            } finally {
                pose.popPose();
            }
        }
    }

    // 按原版顶点格式紧凑存储坐标、色值、UV、叠色、额外光照和法线
    private static final class Mesh implements VertexConsumer {
        static final int STRIDE=9;
        final IntArrayList vertices=new IntArrayList();
        private int start;
        float value(int i) {return Float.intBitsToFloat(vertices.getInt(i));}
        @Override public VertexConsumer addVertex(float x,float y,float z) {
            start=vertices.size();
            vertices.add(Float.floatToRawIntBits(x));
            vertices.add(Float.floatToRawIntBits(y));
            vertices.add(Float.floatToRawIntBits(z));
            vertices.add(-1);
            vertices.add(0);vertices.add(0);
            vertices.add(OverlayTexture.NO_OVERLAY);
            vertices.add(0);vertices.add(0);
            return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) {
            vertices.set(start+3,a<<24|r<<16|g<<8|b);
            return this;
        }
        @Override public VertexConsumer setUv(float u,float v) {
            vertices.set(start+4,Float.floatToRawIntBits(u));
            vertices.set(start+5,Float.floatToRawIntBits(v));
            return this;
        }
        @Override public VertexConsumer setUv1(int u,int v) {
            vertices.set(start+6,u|v<<16);
            return this;
        }
        @Override public VertexConsumer setUv2(int u,int v) {
            vertices.set(start+7,u|v<<16);
            return this;
        }
        private static int normal(float n) {return Math.round(Mth.clamp(n,-1,1)*127)&255;}
        @Override public VertexConsumer setNormal(float x,float y,float z) {
            vertices.set(start+8,normal(x)|normal(y)<<8|normal(z)<<16);
            return this;
        }
        void draw(PoseStack.Pose pose,VertexConsumer out,int light) {
            int[] v=vertices.elements();
            var xyz=new Vector3f();
            var normal=new Vector3f();
            for (int i=0;i<vertices.size();i+=STRIDE) {
                int n=v[i+8],glow=v[i+7];
                int lit=Math.max(light&65535,glow&65535)|Math.max(light>>>16,glow>>>16)<<16;
                pose.pose().transformPosition(value(i),value(i+1),value(i+2),xyz);
                pose.transformNormal((byte)n/127f,(byte)(n>>8)/127f,(byte)(n>>16)/127f,normal);
                out.addVertex(xyz.x,xyz.y,xyz.z,v[i+3],value(i+4),value(i+5),v[i+6],lit,
                        normal.x,normal.y,normal.z);
            }
        }
    }
}
