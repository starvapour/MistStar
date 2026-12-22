package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "miststar", value = Dist.CLIENT)
public final class FlamefishRenderer extends MobRenderer<Flamefish, FlamefishRenderer.Body> {
    private static final ResourceLocation SKIN = ResourceLocation.fromNamespaceAndPath("miststar", "textures/entity/flamefish.png");

    @SubscribeEvent
    public static void vines(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state,level,pos,tint)->level!=null && pos!=null
                ?net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level,pos)
                :0x89b651,Shore.block(Geocarp.ID));
        event.register((state,level,pos,tint)->tint==0?0x70fc83:0xb4ff71,Shore.block(Grove.MOON+"_log"));
    }

    @SubscribeEvent
    public static void captions(net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(FeatherCaption.class, caption -> caption);
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        WildRenderer.register(event);
        event.registerBlockEntityRenderer(Miststar.PROJECTOR.get(), context -> new StarLampRenderer());
        event.registerBlockEntityRenderer(Figurines.TYPE.get(), context -> new FigurineRenderer());
        event.registerBlockEntityRenderer(Miststar.DISH_ROOT.get(), context -> new DishBloomRenderer());
        event.registerBlockEntityRenderer(Miststar.SILK.get(), context -> new SilkRenderer());
        event.registerEntityRenderer(Miststar.FURBALL.get(), FurballRenderer::new);
        event.registerEntityRenderer(Miststar.FISH.get(), FlamefishRenderer::new);
    }

    private FlamefishRenderer(EntityRendererProvider.Context context) { super(context, new Body(), 0.15F); }

    @Override
    public ResourceLocation getTextureLocation(Flamefish fish) { return SKIN; }

    @Override
    protected int getBlockLightLevel(Flamefish fish, BlockPos pos) {
        return Math.max(10, super.getBlockLightLevel(fish, pos));
    }

    static final class Body extends EntityModel<Flamefish> {
        private final ModelPart body;
        private final ModelPart tail;

        Body() {
            var mesh = new MeshDefinition();
            var trunk = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                    .texOffs(0, 0).addBox(-1,-1.5F,-3,2,3,6)
                    .texOffs(0, 9).addBox(0,-3,-1,0,2,4)
                    .texOffs(8, 9).addBox(-2,0,-1,1,1,2)
                    .texOffs(8, 9).addBox(1,0,-1,1,1,2), PartPose.offset(0,21.7F,0));
            trunk.addOrReplaceChild("tail", CubeListBuilder.create()
                    .texOffs(8, 12).addBox(-0.5F,-0.75F,0,1,1.5F,1)
                    .texOffs(0, 9).addBox(0,-2,0.7F,0,2,3)
                    .texOffs(0, 9).addBox(0,0,0.7F,0,2,3), PartPose.offset(0,0,3));
            body = LayerDefinition.create(mesh,16,16).bakeRoot().getChild("body");
            tail = body.getChild("tail");
        }

        @Override
        public void setupAnim(Flamefish fish, float stride, float amount, float age, float yaw, float pitch) {
            float beat = age*0.55F + fish.getId();
            body.yRot = 0.13F*Mth.sin(beat);
            body.xRot = pitch*Mth.DEG_TO_RAD;
            body.zRot = fish.isInWater() ? 0.08F*Mth.cos(beat*0.43F) : Mth.HALF_PI;
            tail.yRot = 0.63F*Mth.sin(beat-0.9F);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
            body.render(pose, buffer, light, overlay, color);
        }
    }
}
