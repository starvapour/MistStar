package cn.miststar;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

// 从物品栏实绘投影量得的位移，单位是 16 像素槽位中的一个像素。只在烘焙时按 ID 查表。
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class InventoryPose extends BakedModelWrapper<BakedModel> {
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void bake(ModelEvent.ModifyBakingResult event) {
        try (var file=Minecraft.getInstance().getResourceManager().openAsReader(Cocoon.id("icon_centers.json"))) {
            Map<String,float[]> entries=new Gson().fromJson(file,new TypeToken<Map<String,float[]>>(){});
            entries.forEach((id,offset)->event.getModels().computeIfPresent(
                    new ModelResourceLocation(Cocoon.id(id),"inventory"),(key,base)->new InventoryPose(base,offset)));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private final float[] offset;
    private final ItemOverrides variants;

    private InventoryPose(BakedModel base,float[] offset) {
        super(base);
        this.offset=offset;
        var selection=base.getOverrides();
        // 简模、磨损和镶边替换的是整个模型。沿用原有选择器，缓存最近一次替换，避免逐帧分配。
        variants=selection==ItemOverrides.EMPTY?selection:new ItemOverrides() {
            private InventoryPose last;

            @Override public BakedModel resolve(BakedModel model,ItemStack stack,ClientLevel level,LivingEntity owner,int seed) {
                var next=selection.resolve(base,stack,level,owner,seed);
                if (next==base) return InventoryPose.this;
                if (next==null || stack.has(DataComponents.CUSTOM_MODEL_DATA)) return next;
                if (last==null || last.originalModel!=next) last=new InventoryPose(next,offset);
                return last;
            }
        };
    }

    @Override public ItemOverrides getOverrides() { return variants; }

    @Override public BakedModel applyTransform(ItemDisplayContext view,PoseStack pose,boolean left) {
        if (view==ItemDisplayContext.GUI) {
            int i=offset.length==4 && ModelPreferences.simpleMachines()?2:0;
            pose.translate(offset[i]/16f,offset[i+1]/16f,0f);
        }
        return originalModel.applyTransform(view,pose,left);
    }
}
