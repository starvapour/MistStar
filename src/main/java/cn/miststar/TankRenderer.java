package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.fluids.FluidStack;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class TankRenderer {
    private TankRenderer() {}

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Miststar.VAPOR_LIFT.get(),context->new VaporCloudRenderer());
        event.registerBlockEntityRenderer(PhaseTank.TYPE.get(),context->(tank,partial,pose,buffers,light,overlay)->{
            fill(tank.contents(),tank.tier(),tank.gas(),pose,buffers,light,overlay);
            TankLight.suspend(tank.gas(),tank.tier(),partial,pose,buffers);
        });
        event.registerBlockEntityRenderer(HyperParticles.TYPE.get(),context->(tank,partial,pose,buffers,light,overlay)->
                AggregationField.render(tank.id(),tank.amount(),HyperParticles.tier(tank.getBlockState()),
                        partial,pose,buffers,overlay,false));
    }

    @SubscribeEvent public static void items(RegisterClientExtensionsEvent event) {
        var extension=new IClientItemExtensions() {
            private InHand renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer==null) renderer=new InHand();
                return renderer;
            }
        };
        for (int tier=0;tier<PhaseTank.TIERS;tier++)
            event.registerItem(extension,Wildlife.get(PhaseTank.tank(false,tier)),Wildlife.get(PhaseTank.tank(true,tier)));
        for (int tier=0;tier<HyperParticles.TIERS;tier++)
            event.registerItem(extension,Wildlife.get(HyperParticles.tank(tier)));
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        var stack=event.getItemStack();
        var fluid=stack.getItem() instanceof BucketItem bucket?bucket.content:
                stack.getItem() instanceof PhaseTankItem?PhaseTank.contents(stack).getFluid():null;
        if (fluid==null) return;
        String key=MaterialPhases.key(fluid);
        if (key.isEmpty()) return;
        boolean gas=fluid instanceof MaterialVapor;
        int temp=MaterialPhases.celsius(key,gas);
        event.getToolTip().add(Component.translatable("hint.miststar.phase_heat",temp,MaterialPhases.light(key,gas))
                .withStyle(temp>=700?ChatFormatting.GOLD:ChatFormatting.GRAY));
    }

    private static final class InHand extends BlockEntityWithoutLevelRenderer {
        InHand() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());
        }

        @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,
                                           MultiBufferSource buffers,int light,int overlay) {
            var mc=Minecraft.getInstance();
            var state=Block.byItem(stack.getItem()).defaultBlockState();
            mc.getBlockRenderer().renderSingleBlock(state,pose,buffers,light,overlay);
            float partial=mc.getTimer().getGameTimeDeltaPartialTick(false);
            if (state.getBlock() instanceof PhaseTank tank) {
                fill(PhaseTank.contents(stack),tank.tier,tank.gas,pose,buffers,light,overlay);
                TankLight.suspend(tank.gas,tank.tier,partial,pose,buffers);
            } else AggregationField.render(HyperParticles.id(stack),HyperParticles.amount(stack),HyperParticles.tier(state),
                    partial,pose,buffers,overlay,context==ItemDisplayContext.GUI);
        }
    }

    // 各级玻璃内壁共用同一净空。气体从上向下计量，极小余量保留一线可见色带
    private static void fill(FluidStack fluid,int tier,boolean gas,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (fluid.isEmpty()) return;
        var style=IClientFluidTypeExtensions.of(fluid.getFluid());
        var texture=style.getStillTexture(fluid);
        if (texture==null) return;
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        int rgb=style.getTintColor(fluid);
        int emission=fluid.getFluidType().getLightLevel(fluid);
        int lit=LightTexture.pack(Math.max(LightTexture.block(light),emission),LightTexture.sky(light));
        var out=buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
        float half=5.46f/16;
        float height=2*half*Math.clamp(fluid.getAmount()/(float)PhaseTank.capacity(tier),.068f,1f);
        float bottom=.5f+(gas?half-height:-half);
        if (gas) {
            var core=atlas.apply(net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/white_concrete"));
            new Volume(pose.last(),out,lit,overlay,core,rgb&0xffffff|0x95000000)
                    .draw(half-.007f,bottom+.007f,height-.014f);
        }
        new Volume(pose.last(),out,lit,overlay,atlas.apply(texture),rgb).draw(half,bottom,height);
    }

    private record Volume(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,TextureAtlasSprite sprite,int color) {
        private void draw(float half,float bottom,float height) {
            for (Direction dir:Direction.Plane.HORIZONTAL) {
                int dx=dir.getStepX(), dz=dir.getStepZ();
                for (int i=0;i<4;i++) {
                    float u=i==1 || i==2?half:-half;
                    float h=bottom+(i<2?0:height);
                    vertex(.5f+half*dx+u*dz,h,.5f+half*dz-u*dx,dir,.5f+u,1-h);
                }
            }
            for (int side=-1;side<=1;side+=2) {
                for (int i=0;i<4;i++) {
                    float x=.5f+(i==1 || i==2?half:-half),z=.5f+(i>=2?-side:side)*half;
                    vertex(x,bottom+(side==1?height:0),z,side==1?Direction.UP:Direction.DOWN,x,z);
                }
            }
        }
        private void vertex(float x,float y,float z,Direction dir,float u,float v) {
            out.addVertex(pose,x,y,z).setColor(color).setUv(sprite.getU(u),sprite.getV(v)).setOverlay(overlay)
                    .setLight(light).setNormal(pose,dir.getStepX(),dir.getStepY(),dir.getStepZ());
        }
    }
}
