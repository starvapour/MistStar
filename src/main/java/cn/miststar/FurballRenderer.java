package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class FurballRenderer extends MobRenderer<Furball, FurballRenderer.Body> {
    private static final ResourceLocation[] SKINS = {
            skin("furball"), skin("furball_cream"), skin("furball_silver"), skin("furball_wheat")
    };

    private static final ResourceLocation[] RAINBOW = java.util.stream.IntStream.range(0, 12)
            .mapToObj(i -> skin("furball_prism_"+i)).toArray(ResourceLocation[]::new);

    private static ResourceLocation skin(String name) {
        return ResourceLocation.fromNamespaceAndPath("miststar", "textures/entity/"+name+".png");
    }

    FurballRenderer(EntityRendererProvider.Context context) {
        super(context, new Body(), 0.16F);
        addLayer(new RenderLayer<Furball, Body>(this) {
            @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, Furball mob,
                    float stride, float amount, float partial, float age, float yaw, float pitch) {
                if (mob.prismatic() && !mob.isInvisible()) {
                    getParentModel().renderToBuffer(pose,buffers.getBuffer(RenderType.entityGlint()),
                            LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                }
            }
        });
    }

    @Override public void render(Furball mob,float yaw,float partial,PoseStack pose,
                                 MultiBufferSource buffers,int light) {
        super.render(mob,yaw,partial,pose,buffers,mob.prismatic() ? LightTexture.FULL_BRIGHT : light);
    }

    @Override
    public ResourceLocation getTextureLocation(Furball animal) {
        if (animal.prismatic()) {
            int frame = animal.prismFrame();
            return RAINBOW[frame];
        }
        return SKINS[animal.coat()];
    }

    static final class Body extends EntityModel<Furball> {
        private final ModelPart body;

        Body() {
            var mesh = new MeshDefinition();
            var fluff = CubeListBuilder.create()
                    .texOffs(0,0).addBox(-2,-2,-2,4,4,4)
                    .texOffs(0,8).addBox(-1.5F,-2.5F,-1.5F,3,5,3)
                    .texOffs(0,8).addBox(-2.5F,-1.5F,-1.5F,5,3,3)
                    .texOffs(0,8).addBox(-1.5F,-1.5F,-2.5F,3,3,5)
                    .texOffs(0,8).addBox(-1,-3,-0.5F,1,1,1)
                    .texOffs(12,0).addBox(-1.45F,-0.85F,-2.65F,1,1,1)
                    .texOffs(12,0).addBox(0.45F,-0.85F,-2.65F,1,1,1)
                    .texOffs(0,0).addBox(-1.45F,1.9F,-1,1,1,1)
                    .texOffs(0,0).addBox(0.45F,1.9F,-1,1,1,1);
            mesh.getRoot().addOrReplaceChild("body", fluff, PartPose.ZERO);
            body = LayerDefinition.create(mesh,16,16).bakeRoot().getChild("body");
        }

        @Override
        public void setupAnim(Furball mob, float stride, float amount, float age, float yaw, float pitch) {
            float step = Mth.sin(stride*1.7F)*amount;
            body.y = 21.1F - 1.4F*Math.abs(step) - 0.08F*Mth.sin(age*0.14F);
            body.zRot = step*0.28F;
            body.yRot = yaw*Mth.DEG_TO_RAD;
            body.xRot = pitch*Mth.DEG_TO_RAD*0.45F;
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
            pose.pushPose();
            if (young) {
                pose.translate(0, 0.6, 0);
                pose.scale(0.6F,0.6F,0.6F);
            }
            body.render(pose, buffer, light, overlay, color);
            pose.popPose();
        }
    }
}
