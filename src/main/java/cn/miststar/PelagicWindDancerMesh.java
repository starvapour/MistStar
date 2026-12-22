package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;

final class PelagicWindDancerMesh {
    static final String COLOR="miststar:textures/entity/pelagic_wind_dancer.png";

    static void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,
                     PelagicWindDancerGeometry.Snapshot frame,boolean gland) {
        PelagicDraw.faces(pose,out,frame.quads(),PelagicWindDancerGeometry.SCALE,
                gland?LightTexture.FULL_BRIGHT:light,overlay,gland);
    }
}
