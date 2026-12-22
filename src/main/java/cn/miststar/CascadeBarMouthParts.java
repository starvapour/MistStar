package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import static cn.miststar.CascadeBarMouthGeometry.*;

final class CascadeBarMouthParts {
    static void drawSkin(PoseStack stack,VertexConsumer into,State state,int sceneLight,int overlay) {
        PelagicDraw.faces(stack.last(),into,state.faces(),SCALE/16,sceneLight,overlay,false);
    }

    static void drawMouthStars(PoseStack stack,VertexConsumer into,State state,int overlay) {
        PelagicDraw.faces(stack.last(),into,state.stars(),SCALE/16,LightTexture.FULL_BRIGHT,overlay,true);
    }
}
