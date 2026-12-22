package cn.miststar;

import com.mojang.datafixers.util.Pair;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class TimberClient {
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ThunderChime.TYPE.get(),ctx->new ThunderChimeRenderer());
        for (var wood : Timber.ALL) {
            Sheets.addWoodType(wood.type);
            wood.boats.forEach((key,type)->{
                var texture=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+key+"/"+wood.name+".png");
                event.registerEntityRenderer(type.get(),ctx->new BoatRenderer(ctx,key.equals("chest_boat")) {
                    @Override public Pair<ResourceLocation,ListModel<Boat>> getModelWithLocation(Boat boat) {
                        return Pair.of(texture,super.getModelWithLocation(boat).getSecond());
                    }
                });
            });
        }
    }
}
