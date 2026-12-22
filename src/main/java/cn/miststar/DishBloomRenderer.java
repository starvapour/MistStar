package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.ModelEvent;

/** 花冠围绕同一根绿色主茎摆动，茎底与池底根系固定。 */
final class DishBloomRenderer implements BlockEntityRenderer<DishBloom.Anchor> {
    private static final ModelResourceLocation DAY=model(""),NIGHT=model("_dim"),ROOT=model("_foot"),STEM=model("_stem");
    private static ModelResourceLocation model(String suffix){
        return new ModelResourceLocation(ResourceLocation.parse("miststar:block/dish_bloom"+suffix),"standalone");
    }
    static void register(ModelEvent.RegisterAdditional event){
        event.register(DAY);
        event.register(NIGHT);
        event.register(STEM);
        event.register(ROOT);
    }
    @Override public int getViewDistance(){return 40;}
    @Override public AABB getRenderBoundingBox(DishBloom.Anchor anchor) {
        return new AABB(anchor.getBlockPos()).expandTowards(0,-DishBloom.LIMIT,0);
    }

    @Override public void render(DishBloom.Anchor anchor,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var w=anchor.getLevel();
        var p=anchor.getBlockPos();
        var s=anchor.getBlockState();
        if(w==null || !s.is(Shore.block(DishBloom.ID)))return;
        int depth=s.getValue(DishBloom.DEPTH);
        if(!s.canSurvive(w,p))return;
        float water=-1/9f;
        float time=(w.getGameTime()%24000+partial)*.105f+(Mth.getSeed(p)&255)*.0245f;
        float wave=Mth.sin(time)*.045f+.014f*Mth.sin(time*1.9f);
        int below=LevelRenderer.getLightColor(w,p.below(depth));
        pose.pushPose();
        pose.translate(0,-depth,0);
        SpecimenModels.render(pose,buffers,ROOT,below);
        pose.popPose();
        for(int step=1;step<=depth;step++){
            pose.pushPose();
            pose.translate(0,-step,0);
            if(step==1)pose.scale(1,1+water+.003125f,1);
            SpecimenModels.render(pose,buffers,STEM,LevelRenderer.getLightColor(w,p.below(step)));
            pose.popPose();
        }
        pose.pushPose();
        pose.translate(.5,water,.5);
        pose.mulPose(Axis.XP.rotation(wave));
        pose.mulPose(Axis.ZP.rotation(.034f*Mth.cos(time*.86f)));
        pose.translate(-.5,0,-.5);
        SpecimenModels.render(pose,buffers,s.getValue(DishBloom.DIM)?NIGHT:DAY,light);
        pose.popPose();
    }
    static void preview(GuiGraphics g,int form){
        var pose=g.pose();
        pose.pushPose();
        pose.translate(0,form==2?.405:.291,0);
        SpecimenModels.render(g,form==2?ROOT:form==1?NIGHT:DAY);
        pose.popPose();
    }
}
