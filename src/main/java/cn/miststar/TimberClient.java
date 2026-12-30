package cn.miststar;

import com.mojang.datafixers.util.Pair;
import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class TimberClient {
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ThunderChime.TYPE.get(),ctx->new ThunderChimeRenderer());
        var plain=new Boats(false);
        var chest=new Boats(true);
        for (var wood : Timber.ALL) {
            Sheets.addWoodType(wood.type);
            wood.boats.forEach((key,type)->{
                var texture=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+key+"/"+wood.name+".png");
                var boats=key.equals("chest_boat")?chest:plain;
                boats.textures.put(type.get(),texture);
                event.registerEntityRenderer(type.get(),boats);
            });
        }
    }

    // 每轮资源加载按普通船、箱船各烘焙一次全套船型。工厂不保活上轮的上下文与模型
    private static final class Boats implements EntityRendererProvider<Boat> {
        private final boolean chest;
        private final Map<EntityType<?>,ResourceLocation> textures=new IdentityHashMap<>();
        private WeakReference<Context> owner=new WeakReference<>(null);
        private WeakReference<BoatRenderer> last=new WeakReference<>(null);

        Boats(boolean chest) { this.chest=chest; }

        @Override public BoatRenderer create(Context ctx) {
            var renderer=last.get();
            if (renderer==null || owner.get()!=ctx) {
                renderer=new BoatRenderer(ctx,chest) {
                    @Override public Pair<ResourceLocation,ListModel<Boat>> getModelWithLocation(Boat boat) {
                        return Pair.of(textures.get(boat.getType()),super.getModelWithLocation(boat).getSecond());
                    }
                };
                owner=new WeakReference<>(ctx);
                last=new WeakReference<>(renderer);
            }
            return renderer;
        }
    }
}
