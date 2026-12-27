package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import static net.minecraft.world.level.block.DoorBlock.*;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class WingSpannerView {
    private record Plan(WingSpanner.Guide guide,BlockState door,long until,int slot) {}
    private static Plan plan;

    static void register() {
        ItemPropertyFunction predicate=(stack,world,holder,seed)->plan!=null && holder!=null
                && holder==Minecraft.getInstance().player && stack==holder.getMainHandItem()?plan.guide.stage():0;
        ItemProperties.register(Wildlife.get(WingSpanner.ID),Cocoon.id("wing_spanner_stage"),predicate);
    }

    static void receive(WingSpanner.Guide guide) {
        plan=null;
        var mc=Minecraft.getInstance();
        if(guide.stage()==0 || mc.player==null || mc.level==null || !mc.level.hasChunkAt(guide.foot())) return;
        var state=mc.level.getBlockState(guide.foot());
        if(state.getBlock() instanceof DoorBlock && state.getValue(HALF)==DoubleBlockHalf.LOWER && !state.getValue(OPEN))
            plan=new Plan(guide,state,mc.level.getGameTime()+WingSpanner.PREVIEW,mc.player.getInventory().selected);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload e) {
        if(e.getLevel().isClientSide()) plan=null;
    }

    @SubscribeEvent public static void expire(ClientTickEvent.Post e) {
        if(plan==null) return;
        var mc=Minecraft.getInstance();
        var foot=plan.guide.foot();
        if(mc.level==null || mc.player==null || !mc.player.isAlive() || mc.level.getGameTime()>=plan.until
                || mc.player.getInventory().selected!=plan.slot || !mc.player.getMainHandItem().is(Wildlife.get(WingSpanner.ID))
                || !mc.level.hasChunkAt(foot) || mc.level.getBlockState(foot)!=plan.door
                || mc.level.getBlockState(foot.above())!=plan.door.setValue(HALF,DoubleBlockHalf.UPPER)) plan=null;
    }

    // 门板正反两面都按门框的同一个方向标记新轴。暗色翼边衬亮线，浅色和深色门上都能看清。
    private record Pen(BufferBuilder buffer,Vec3 center,Direction along) {
        private void vertex(float u,float v,int color) {
            buffer.addVertex((float)center.x+u*along.getStepX(),(float)center.y+v,
                    (float)center.z+u*along.getStepZ()).setColor(color);
        }

        private void bar(float u,float v,float halfWidth,float halfHeight,int color) {
            vertex(u-halfWidth,v-halfHeight,color);
            vertex(u+halfWidth,v-halfHeight,color);
            vertex(u+halfWidth,v+halfHeight,color);
            vertex(u-halfWidth,v+halfHeight,color);
        }

        private void stroke(float u,float v,float width,float height,boolean dashed) {
            bar(u,v,width+.009f,height+.009f,0xE6101623);
            bar(u,v,width,height,dashed?0xFFF6C86A:0xDCA3C2D0);
        }

        private void outline(float half,boolean dashed) {
            int rows=dashed?16:1,cols=dashed?Math.max(1,Math.round(half*16)):1;
            float length=dashed?.65f:1;
            for(int edge=-1;edge<=1;edge+=2) {
                for(int i=0;i<rows;i++)
                    stroke((half-.014f)*edge,(2*i+1f)/rows-1,.008f,length/rows,dashed);
                for(int i=0;i<cols;i++)
                    stroke(((2*i+1f)/cols-1)*half,edge*.986f,length*half/cols,.008f,dashed);
            }
        }

        private void wing(int side) {
            for(int i=0;i<4;i++) {
                float u=(.09f+.047f*i)*side,v=.05f*i;
                stroke(u,.57f-v,.026f,.026f,true);
                if(i<3) stroke(u,.27f+v,.026f,.026f,true);
            }
            for(int i=0;i<3;i++) stroke(side*.41f,-.71f+i*.71f,.025f,.085f,true);
        }
    }

    // 由原版方块实际形状取宽度和位置，投影既有正面也有 3/16 厚的窄边。
    private static void plate(BufferBuilder buffer,AABB box,Direction normal,boolean dashed,int hinge) {
        var center=box.getCenter();
        for(int face=0;face<2;face++) {
            var axis=face==0?normal:normal.getClockWise();
            var across=axis.getClockWise();
            float depth=(float)(axis.getAxis()==Direction.Axis.X?box.getXsize():box.getZsize())*.5f;
            float half=(float)(across.getAxis()==Direction.Axis.X?box.getXsize():box.getZsize())*.5f;
            double dot=center.x*axis.getStepX()+center.z*axis.getStepZ();
            var pen=new Pen(buffer,center.relative(axis,Math.copySign(depth+(dashed?.009:.004),-dot)),across);
            pen.outline(half,dashed);
            if(face==0 && !dashed) pen.wing(hinge);
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if(plan==null || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        var foot=plan.guide.foot();
        if(mc.player==null || mc.level==null || mc.player!=mc.getCameraEntity() || !mc.level.hasChunkAt(foot)
                || mc.level.getBlockState(foot)!=plan.door || !e.getFrustum().isVisible(new AABB(foot).expandTowards(0,1,0))) return;
        var facing=plan.door.getValue(FACING);
        var eye=e.getCamera().getPosition();
        var origin=Vec3.atLowerCornerOf(foot).subtract(eye);
        var open=plan.door.cycle(HINGE).setValue(OPEN,true);
        var buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        plate(buffer,plan.door.getShape(mc.level,foot).bounds().expandTowards(0,1,0).move(origin),
                facing,false,plan.guide.stage()==1?-1:1);
        plate(buffer,open.getShape(mc.level,foot).bounds().expandTowards(0,1,0).move(origin),
                facing.getClockWise(),true,0);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
    }
}
