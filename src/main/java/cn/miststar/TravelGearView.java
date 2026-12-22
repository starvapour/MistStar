package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.HashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class TravelGearView {
    private record Anchor(BlockPos bed,long expires) {}
    private static final HashMap<Integer,Anchor> anchors=new HashMap<>();

    static void receive(TravelGear.Rope rope) {
        var w=Minecraft.getInstance().level;
        if (w!=null && rope.visible()) anchors.put(rope.boat(),new Anchor(rope.bed(),w.getGameTime()+45));
        else anchors.remove(rope.boat());
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) anchors.clear();
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if (anchors.isEmpty() || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var w=Minecraft.getInstance().level;
        if (w==null) return;
        var iter=anchors.entrySet().iterator();
        while (iter.hasNext()) {
            var entry=iter.next();
            if (w.getGameTime()>entry.getValue().expires || !(w.getEntity(entry.getKey()) instanceof Boat boat)) {
                iter.remove();
                continue;
            }
            // 船端跟随水面，石包停在海床，账本只保存服务器同步的两个端点
            var eye=e.getCamera().getPosition();
            var top=boat.getPosition(e.getPartialTick().getGameTimeDeltaPartialTick(false)).subtract(eye);
            var bottom=entry.getValue().bed.above().getBottomCenter().subtract(eye);
            var d=bottom.subtract(top);
            float length=(float)d.length();
            var m=new Matrix4f().translate((float)top.x,(float)top.y,(float)top.z)
                    .rotateY((float)Math.atan2(d.x,d.z)).rotateX((float)-Math.atan2(d.horizontalDistance(),-d.y));
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.disableCull();
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            section(b,m,0,length,.028f,0xffa8914c,0xff6e6032);
            for (int y=1;y<length-.4;y+=4) {
                section(b,m,y-.11f,y+.11f,.099f,0xffffdc79,0xffd89838);
                section(b,m,y-.03f,y+.03f,.11f,0xff81662c,0xff594124);
                if (y%8==5) section(b,m,y+.14f,y+.22f,.084f,0xffe7a340,0xffa56826);
            }
            section(b,m,length-.37f,length-.27f,.15f,0xffa4aba3,0xff778482);
            section(b,m,length-.27f,length,.21f,0xff778482,0xff48535c);
            section(b,m,length-.22f,length-.14f,.22f,0xffc4ad56,0xff847532);
            BufferUploader.drawWithShader(b.buildOrThrow());
            RenderSystem.enableCull();
        }
    }

    private static void section(BufferBuilder b,Matrix4f m,float top,float bottom,float r,int light,int dark) {
        for (int i=0;i<4;i++) {
            int color=i%2==0?light:dark;
            b.addVertex(m,-r,-top,r).setColor(color);
            b.addVertex(m,r,-top,r).setColor(color);
            b.addVertex(m,r,-bottom,r).setColor(color);
            b.addVertex(m,-r,-bottom,r).setColor(color);
            m.rotateY((float)Math.PI/2);
        }
        for (float y:new float[]{-top,-bottom}) {
            b.addVertex(m,-r,y,-r).setColor(light);
            b.addVertex(m,r,y,-r).setColor(light);
            b.addVertex(m,r,y,r).setColor(light);
            b.addVertex(m,-r,y,r).setColor(light);
        }
    }
}
