package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class AlgaRaftRenderer extends EntityRenderer<AlgaRaft> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/block/alga_raft_patch_thread.png");
    private static ModelResourceLocation mesh(String id) {
        return new ModelResourceLocation(ResourceLocation.parse("miststar:block/"+id),"standalone");
    }
    private static final ModelResourceLocation[] PATCH={
        mesh(AlgaRaft.ID+"_northwest"),mesh(AlgaRaft.ID+"_northeast"),
        mesh(AlgaRaft.ID+"_southwest"),mesh(AlgaRaft.ID+"_southeast")
    };
    private static final ModelResourceLocation BODY=mesh(AlgaRaft.STUDY+"_body"),TAIL=mesh(AlgaRaft.STUDY+"_tail");
    static void register(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
        for (var part:PATCH) event.register(part);
        event.register(BODY);
        event.register(TAIL);
    }
    AlgaRaftRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(AlgaRaft e) { return SKIN; }
    @Override public void render(AlgaRaft e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        float scale=e.getScale();
        float wave=(e.isInWater() || !e.isAddedToLevel()) ? .4f*Mth.sin((e.tickCount+partial+e.getId())*.08f):0;
        pose.pushPose();
        pose.scale(scale,scale,scale);
        // The current translates the patch, never rotating corners into the shore.
        for (int i=0;i<4;i++) {
            pose.pushPose();
            pose.translate(i%2-1,(-1.5+wave)/16,i/2-1);
            SpecimenModels.render(pose,buffers,PATCH[i],light);
            pose.popPose();
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
    static void fry(Ridgeback f,float age,PoseStack pose,MultiBufferSource buffers,int light) {
        float scale=.9f*f.getScale();
        pose.scale(scale,scale,scale);
        pose.translate(-.5,-3.5/16,-8.5/16);
        SpecimenModels.render(pose,buffers,BODY,light);
        pose.translate(.5,0,12.5/16);
        pose.mulPose(Axis.YP.rotation(.23f*Mth.sin(age*.54f)));
        pose.translate(-.5,0,-12.5/16);
        SpecimenModels.render(pose,buffers,TAIL,light);
    }
}
