package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

final class BipolarEelMesh {
    private final BipolarEelGeometry.Rig rig=new BipolarEelGeometry.Rig();

    void render(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,float age,float motion,float flip) {
        var mesh=rig.pose(age,motion,flip);
        PelagicDraw.faces(pose,out,mesh.faces(),BipolarEelGeometry.SCALE,light,overlay,false);
    }
}
