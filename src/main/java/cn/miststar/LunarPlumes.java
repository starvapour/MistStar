package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class LunarPlumes {
    private static final ResourceLocation CLOUDS=Cocoon.id("textures/entity/boss_vfx.png");
    private static final Set<BlockPos> ARCHIVE=new HashSet<>();
    private static final Map<ChunkPos,BlockPos> WELLS=new HashMap<>();
    private static final List<Jet> JETS=new ArrayList<>();
    private static long lastTick=Long.MIN_VALUE;

    private record Jet(BlockPos pos,int height,boolean tower,boolean small) {}

    static void receive(BlockPos pos,boolean tower) {
        var level=Minecraft.getInstance().level;
        if (level==null || level.dimension()!=Transit.MOONS.get("to_storm")) return;
        if (tower) ARCHIVE.add(pos);
        else WELLS.put(new ChunkPos(pos),pos);
    }

    @SubscribeEvent public static void unload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel level && level.dimension()==Transit.MOONS.get("to_storm")) {
            var chunk=event.getChunk().getPos();
            WELLS.remove(chunk);
            ARCHIVE.removeIf(p->chunk.equals(new ChunkPos(p)));
            lastTick=Long.MIN_VALUE;
        }
    }

    @SubscribeEvent public static void clear(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ClientLevel)) return;
        WELLS.clear();
        ARCHIVE.clear();
        JETS.clear();
        lastTick=Long.MIN_VALUE;
    }

    // 净空从格栅顶沿算起，井筒缺失或堵塞就不再显示该孔的紫气
    private static int clearance(ClientLevel level,BlockPos pos,boolean tower) {
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk==null) return 0;
        var grate=tower?Blocks.WAXED_WEATHERED_COPPER_GRATE:Blocks.WAXED_EXPOSED_COPPER_GRATE;
        int depth=tower?14:LunarDetails.WELL_DEPTH;
        if (!chunk.getBlockState(pos.below(depth)).is(Blocks.PURPLE_STAINED_GLASS)) return 0;
        var cursor=pos.mutable();
        for (int i=0;i<depth;i++) {
            var state=chunk.getBlockState(cursor.setY(pos.getY()-i));
            if (i==0 || !tower && i==3) {
                if (!state.is(grate) || !state.getFluidState().isEmpty()) return 0;
            } else if (!state.isAir()) return 0;
        }
        // 高度图只用来排除头顶无物的整列，桥下留出消散距离
        int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,pos.getX()&15,pos.getZ()&15);
        for (int i=1;i<=Math.min(96,top-pos.getY());i++) {
            if (!chunk.getBlockState(cursor.setY(pos.getY()+i)).isAir()) return i<=8?0:i-1;
        }
        return 96;
    }

    private static double distance(BlockPos p,Vec3 eye) {
        return Math.sqrt(eye.distanceToSqr(p.getX()+.5,Math.clamp(eye.y,p.getY()+1,p.getY()+97),p.getZ()+.5));
    }

    private static void refresh(ClientLevel level,Vec3 eye) {
        if (level.getGameTime()==lastTick) return;
        lastTick=level.getGameTime();
        JETS.clear();
        for (var center:ARCHIVE) {
            if (distance(center,eye)>=128) continue;
            int limit=96;
            for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++)
                limit=Math.min(limit,clearance(level,center.offset(i,0,j),true));
            if (limit>0) JETS.add(new Jet(center,limit,true,false));
        }
        for (var center:WELLS.values()) {
            double distance=distance(center,eye);
            if (distance>=128) continue;
            // 井心优先，封住时远处仍能看见其余通畅的支孔
            int height=clearance(level,center,false);
            boolean active=height>0;
            if (active) JETS.add(new Jet(center,height,false,false));
            for (var side:Direction.Plane.HORIZONTAL) {
                if (distance>=42 && active) break;
                if (!LunarDetails.mouth(center,side.getStepX()*2,side.getStepZ()*2)) continue;
                var pos=center.relative(side,2);
                height=clearance(level,pos,false);
                if (height>0) {
                    JETS.add(new Jet(pos,height,false,active));
                    active=true;
                }
            }
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var level=Minecraft.getInstance().level;
        if (level==null || level.dimension()!=Transit.MOONS.get("to_storm")) return;
        var eye=event.getCamera().getPosition();
        refresh(level,eye);
        if (JETS.isEmpty()) return;
        var right=new Vector3f(1,0,0).rotate(event.getCamera().rotation());
        var up=new Vector3f(0,1,0).rotate(event.getCamera().rotation());
        double time=(level.getGameTime()+event.getPartialTick().getGameTimeDeltaPartialTick(false))*.05;
        var buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        for (var jet:JETS) {
            if (!event.getFrustum().isVisible(new AABB(jet.pos).expandTowards(0,jet.height,0).inflate(32,0,20))) continue;
            stream(buffer,eye,right,up,jet,time);
        }
        var mesh=buffer.build();
        if (mesh==null) return;
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0,CLOUDS);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
    }

    private static void stream(BufferBuilder buffer,Vec3 eye,Vector3f right,Vector3f up,Jet jet,double time) {
        var p=jet.pos;
        float distance=(float)distance(p,eye);
        float fade=jet.small?Mth.clamp((42-distance)/16,0,1):Mth.clamp((128-distance)/26,0,1);
        float detail=Mth.clamp((84-distance)/26,0,1);
        float ceiling=Math.min(jet.height,jet.small?21:96);
        float phase=(p.hashCode()&255)*.087f;
        // 世界时钟推进两股错相气团，越高扩散越快，远处交替淡去一半细丝
        for (int i=0;i<60;i++) {
            if ((i&1)!=0 && detail==0) continue;
            float age=(float)((time+phase+i*.65)%39);
            float rise=age*(1.2f+.033f*age);
            if (rise>=ceiling) continue;
            float t=rise/96,angle=i*2.39996f+.19f*age+phase;
            float width=(jet.tower?1.38f:.58f)+rise*(.082f+.00067f*rise);
            float drift=t*(.9f+18*t);
            float x=(float)(p.getX()+.5-eye.x)+drift+width*(.27f*Mth.cos(angle)+t*.4f*Mth.sin(.32f*age));
            float y=(float)(p.getY()+1-eye.y)+rise;
            float z=(float)(p.getZ()+.5-eye.z)-.22f*drift+width*(.26f*Mth.sin(angle)+t*.4f*Mth.sin(.62f*age));
            float radius=width*(.97f+.17f*Mth.cos(angle*4))*(1+.32f*(1-detail));
            float half=Math.min(ceiling-rise,1.1f+radius*1.22f);
            float alpha=fade*(1-.48f*t)*Math.min(1,age*1.5f)*Math.min(1,(ceiling-rise)/(ceiling*.28f));
            alpha*=((i&1)==0?1.35f-.35f*detail:detail)*Math.min(1,(x*x+y*y+z*z)/(radius*radius));
            if (alpha<.02f) continue;
            int tone=(int)(19+19*Mth.cos(angle*2-.3f));
            puff(buffer,right,up,x,y,z,radius,half,110+tone,65+tone,153+tone,(int)(91*alpha));
            if (detail>0 && !jet.small) {
                float theta=angle*3+.4f*age;
                puff(buffer,right,up,x+width*.51f*Mth.cos(theta),y,z+width*.51f*Mth.sin(theta),
                        radius*.66f,half*.82f,121,72,162,(int)(64*alpha*detail));
            }
        }
    }

    // 共用特效图集左下角的软边云团，按相机基向量放置并保留场景深度遮挡
    private static void puff(BufferBuilder buffer,Vector3f right,Vector3f up,float x,float y,float z,
                             float width,float height,int r,int g,int b,int a) {
        for (int i=0;i<4;i++) {
            boolean left=i==0 || i==3,bottom=i<2;
            float u=left?-width:width,v=bottom?-height:height;
            buffer.addVertex(x+u*right.x+v*up.x,y+u*right.y+v*up.y,z+u*right.z+v*up.z)
                    .setUv(left?.002f:.248f,bottom?.998f:.752f).setColor(r,g,b,a);
        }
    }
}
