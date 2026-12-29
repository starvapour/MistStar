package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Locale;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

// 与单机共用 32 纹素的机架材料和光照。所有结构、图鉴和运行中的风扇复用重载时烘焙的面。
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ComputeRackModel {
    enum Part { CABINET, LOWER, UPPER, PATCH, BRIDGE, CHILLER, ROTOR, COLLAR }

    private static final ComputeRackModel[][] CACHE=new ComputeRackModel[7][Part.values().length];
    private final BakedQuad[] faces;

    private ComputeRackModel(BakedQuad[] faces) {
        this.faces=faces;
    }

    private static ModelResourceLocation location(int tier,Part part) {
        String age=tier==6?"ice":MachineGuide.TIERS.get(tier);
        return ModelResourceLocation.standalone(Cocoon.id("block/server/"+age+"_"+part.name().toLowerCase(Locale.ROOT)));
    }

    @SubscribeEvent public static void register(ModelEvent.RegisterAdditional event) {
        for (int t=0;t<CACHE.length;t++) for (var part:Part.values()) event.register(location(t,part));
    }

    @SubscribeEvent public static void bake(ModelEvent.BakingCompleted event) {
        var random=RandomSource.create(42L);
        for (int t=0;t<CACHE.length;t++) for (var part:Part.values()) {
            var model=event.getModels().get(location(t,part));
            var quads=model.getQuads(null,null,random,ModelData.EMPTY,null);
            CACHE[t][part.ordinal()]=new ComputeRackModel(quads.toArray(BakedQuad[]::new));
        }
    }

    static ComputeRackModel mesh(int tier,Part part) {
        return CACHE[tier][part.ordinal()];
    }

    void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,boolean active) {
        for (var face:faces) {
            boolean lamp=face.getTintIndex()==0;
            float brightness=lamp && !active?.22f:1;
            out.putBulkData(pose,face,brightness,brightness,brightness,1,
                    active && lamp?LightTexture.FULL_BRIGHT:light,overlay);
        }
    }
}
