package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

final class CreativeReservoirRenderer implements BlockEntityRenderer<CreativeReservoir.Unit> {
    private static final ResourceLocation WHITE=ResourceLocation.withDefaultNamespace("block/snow");

    static void register(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers e)->
                e.registerBlockEntityRenderer(CreativeReservoir.TYPE.get(),context->new CreativeReservoirRenderer()));
    }

    @Override public int getViewDistance() { return 56; }

    @Override public void render(CreativeReservoir.Unit unit,float partial,PoseStack pose,MultiBufferSource buffers,
                                 int light,int overlay) {
        var level=unit.getLevel();
        if (level==null || unit.isRemoved()) return;
        var fluid=unit.sample();
        if (fluid.isEmpty()) return;
        var pos=unit.getBlockPos();
        var style=IClientFluidTypeExtensions.of(fluid.getFluid());
        var texture=style.getStillTexture(fluid);
        if (texture==null) texture=style.getFlowingTexture(fluid);
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var sprite=atlas.apply(texture==null?WHITE:texture);
        int tint=ARGB32.opaque(style.getTintColor(fluid));
        boolean animate=ModelPreferences.animated();
        float time=animate?level.getGameTime()%2400+partial:0;
        boolean detailed=!ModelPreferences.simpleMachines() && MachineDetail.range(pos,12,56)==0
                && CreativeField.draw(pose,buffers,pos,unit.gas?3:2,time,animate?unit.activity(partial):0,tint,sprite);
        TankRenderer.creative(pose,buffers,fluid,unit.gas,detailed,light,overlay,sprite,tint);
    }
}
