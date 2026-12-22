package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import org.joml.Matrix4f;

final class LacquerBorerParts {
    private static final LacquerBorerGeometry[] SEGMENTS=LacquerBorerGeometry.values();
    private static final ModelPart[] PARTS=new ModelPart[SEGMENTS.length];

    static {
        var mesh=new MeshDefinition();
        for (var s:SEGMENTS) {
            var cube=CubeListBuilder.create().texOffs(s.u,s.v).addBox(s.x,s.y,s.z,s.w,s.h,s.d);
            mesh.getRoot().addOrReplaceChild(s.name(),cube,PartPose.ZERO);
        }
        var root=LayerDefinition.create(mesh,64,64).bakeRoot();
        for (var s:SEGMENTS) PARTS[s.ordinal()]=root.getChild(s.name());
    }

    static void draw(PoseStack pose,VertexConsumer out,float age,float lift,int light,int overlay) {
        draw(pose,out,age,lift,light,overlay,false);
    }

    static void draw(PoseStack pose,VertexConsumer out,float age,float lift,int light,int overlay,boolean far) {
        var matrix=new Matrix4f();
        float k=LacquerBorerGeometry.SCALE/16;
        pose.pushPose();
        pose.scale(k,k,k);
        for (var s:SEGMENTS) {
            if (far && s.side!=0 && lift<.4f) continue;
            s.position(matrix,age,lift);
            pose.pushPose();
            pose.mulPose(matrix);
            pose.scale(16,16,16);
            PARTS[s.ordinal()].render(pose,out,light,overlay);
            pose.popPose();
        }
        pose.popPose();
    }
}
