package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

final class RaptorModel {
    private final RaptorRig rig;
    private final ModelPart[] parts;

    RaptorModel(RaptorRig rig) {
        this.rig=rig;
        var mesh=new MeshDefinition();
        parts=new ModelPart[rig.parts.length];
        for (int i=0;i<parts.length;i++) {
            var cubes=CubeListBuilder.create();
            for (var b:rig.parts[i].boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            mesh.getRoot().addOrReplaceChild("joint"+i,cubes,PartPose.ZERO);
        }
        var root=LayerDefinition.create(mesh,128,128).bakeRoot();
        for (int i=0;i<parts.length;i++) parts[i]=root.getChild("joint"+i);
    }

    void render(PoseStack pose,VertexConsumer buffer,int light,int overlay) {
        pose.pushPose();
        pose.scale(-rig.scale,-rig.scale,rig.scale);
        for (int i=0;i<parts.length;i++) {
            pose.pushPose();
            pose.mulPose(rig.transforms[i]);
            // 抵消 ModelPart 对方体顶点的 1/16 缩放
            pose.scale(16,16,16);
            parts[i].render(pose,buffer,light,overlay);
            pose.popPose();
        }
        pose.popPose();
    }
}
