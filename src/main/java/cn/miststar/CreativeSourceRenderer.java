package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

final class CreativeSourceRenderer implements BlockEntityRenderer<CreativeSources.Unit> {
    static void register(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers e)->
                e.registerBlockEntityRenderer(CreativeSources.TYPE.get(),context->new CreativeSourceRenderer()));
    }

    @Override public int getViewDistance() { return 56; }

    @Override public void render(CreativeSources.Unit unit,float partial,PoseStack pose,MultiBufferSource buffers,
                                int light,int overlay) {
        var level=unit.getLevel();
        if (level==null || unit.isRemoved()) return;
        var pos=unit.getBlockPos();
        boolean small=ModelPreferences.simpleMachines() || MachineDetail.range(pos)>0;
        boolean animate=!small && ModelPreferences.animated();
        float ticks=animate?level.getGameTime()%2400+partial:0;
        CreativeField.draw(pose,buffers,pos,(unit.compute?1:0)+(small?4:0),ticks,animate?unit.activity(partial):0,-1,null);
    }
}
