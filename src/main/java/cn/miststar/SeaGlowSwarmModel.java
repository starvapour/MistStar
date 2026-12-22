package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;

/**
 * Optional client display adapter. Caller supplies a translated, unscaled stack
 * at the surface and the camera orientation, and owns buffer lifetime.
 * No entity, event registration, AI, world queries or light mutation.
 */
public final class SeaGlowSwarmModel {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "miststar", "textures/misc/sea_glow_swarm.png");
    private final SeaGlowSwarmGeometry geometry;
    public SeaGlowSwarmModel(long seed) { geometry = new SeaGlowSwarmGeometry(seed); }

    public void render(PoseStack stack, MultiBufferSource buffers, Quaternionf facing,
                       int packedLight, double seconds, SeaGlowSwarmGeometry.Density density,
                       float lift,float glow) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        geometry.sample(seconds,density,lift,(i,x,y,z,size,tile,row,rgb,body,tip) -> {
            if (body == 0 && tip == 0) return;
            stack.pushPose();
            try {
                stack.translate(x*.53f,.08f+y*.55f,z*.81f);
                stack.mulPose(facing);
                float h = size * .5f;
                // The wing tile has a transparent 4x4 socket at [6..9,8..11].
                quad(stack.last(),out,-h,h,-h,h,tile*16,row*16,16,0xffffff,body,packedLight);
                // The only bright part: one small inset inside the body. Same position
                // and tint with glow disabled, for direct A/B tests.
                quad(stack.last(),out,-h*.25f,h*.25f,-h*.5f,0,54,8,4,rgb,(int)(tip*(.19f+.81f*glow)),
                        LightTexture.pack(Math.max(LightTexture.block(packedLight),Math.round(14*glow)),LightTexture.sky(packedLight)));
            } finally {
                stack.popPose();
            }
        });
    }
    private static void quad(PoseStack.Pose pose, VertexConsumer out,
                             float l,float r,float b,float t,int u,int v,int n,
                             int rgb,int a,int light) {
        float u0=u/64f,v0=v/32f,u1=(u+n)/64f,v1=(v+n)/32f;
        int color=(a<<24)|rgb;
        vertex(pose,out,l,b,u0,v1,color,light);
        vertex(pose,out,r,b,u1,v1,color,light);
        vertex(pose,out,r,t,u1,v0,color,light);
        vertex(pose,out,l,t,u0,v0,color,light);
    }
    private static void vertex(PoseStack.Pose pose, VertexConsumer out, float x,float y,
                               float u,float v,int argb,int light) {
        out.addVertex(pose.pose(),x,y,0).setColor(argb).setUv(u,v)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,0,1);
    }
}
