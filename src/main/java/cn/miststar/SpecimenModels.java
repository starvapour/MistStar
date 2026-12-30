package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class SpecimenModels {
    static final ModelResourceLocation VELVET=new ModelResourceLocation(
            ResourceLocation.parse("miststar:block/seafloor_velvet_individual_exhibit"),"standalone");
    static final ModelResourceLocation EROSION_FILM=new ModelResourceLocation(
            ResourceLocation.parse("miststar:item/seafloor_velvet_colony_eroded_reef_section_film"),"standalone");
    static void erosion(GuiGraphics g) {
        render(g,EROSION);
        var mc=Minecraft.getInstance();
        var film=mc.getModelManager().getModel(EROSION_FILM);
        var layer=net.minecraft.client.renderer.RenderType.entityTranslucentCull(
                net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
        mc.getItemRenderer().renderModelLists(film,ItemStack.EMPTY,15728880,
                OverlayTexture.NO_OVERLAY,g.pose(),g.bufferSource().getBuffer(layer));
    }
    static final ModelResourceLocation EROSION=new ModelResourceLocation(
            ResourceLocation.parse("miststar:item/seafloor_velvet_colony_eroded_reef_section_display"),"standalone");
    static final ModelResourceLocation DEN=new ModelResourceLocation(
            ResourceLocation.parse("miststar:block/snow_crystal_rabbit_cavity_huddle"),"standalone");
    static final ModelResourceLocation WRECK=new ModelResourceLocation(
            ResourceLocation.fromNamespaceAndPath("miststar","item/"+PlanetLoot.WRECK+"_display"),"standalone");
    static final ModelResourceLocation INFLATED=new ModelResourceLocation(
            ResourceLocation.parse("miststar:item/floating_thornfruit_inflated_whole_study_display"),"standalone");
    static final ModelResourceLocation RESIN=new ModelResourceLocation(
            ResourceLocation.parse("miststar:block/ironbark_tree_resin_seal_study"),"standalone");
    static final ModelResourceLocation STREAMER=new ModelResourceLocation(
            ResourceLocation.parse("miststar:block/dream_pollen_branchstreamer_grove_flag"),"standalone");
    static final ModelResourceLocation STUDY=new ModelResourceLocation(
            ResourceLocation.parse("miststar:item/forgewire_vine_ironbark_living_display"),"standalone");

    static final ModelResourceLocation ALOFT=tuft("aloft"),LANDED=tuft("landed");

    private static final String[] SHAPES={"narrow","oval","wide","double"};
    static final ModelResourceLocation[] PITS=pits(""),RIMS=pits("_rim");

    private static ModelResourceLocation[] pits(String suffix) {
        var models=new ModelResourceLocation[SHAPES.length];
        for (int i=0;i<SHAPES.length;i++) models[i]=new ModelResourceLocation(
                ResourceLocation.parse("miststar:block/trident_crab_tideflat_pits_exhibit_"+SHAPES[i]+suffix),"standalone");
        return models;
    }

    private static ModelResourceLocation tuft(String form) {
        return new ModelResourceLocation(ResourceLocation.parse("miststar:block/tram_vine_tethered_pappus_"+form),"standalone");
    }

    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) {
        event.register(VELVET);
        event.register(EROSION);
        event.register(EROSION_FILM);
        event.register(DEN);
        DishBloomRenderer.register(event);
        AlgaRaftRenderer.register(event);
        event.register(WRECK);
        event.register(INFLATED);
        event.register(RESIN);
        event.register(STREAMER);
        event.register(STUDY);
        event.register(ALOFT);
        event.register(LANDED);
        for (var pit:PITS) event.register(pit);
        for (var rim:RIMS) event.register(rim);
    }

    static void render(GuiGraphics g,ModelResourceLocation model) {
        render(g.pose(),g.bufferSource(),model,15728880);
    }

    static void render(PoseStack pose,net.minecraft.client.renderer.MultiBufferSource buffers,
                       ModelResourceLocation model,int light) {
        var mc=Minecraft.getInstance();
        var out=buffers.getBuffer(Sheets.cutoutBlockSheet());
        mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(model),ItemStack.EMPTY,light,
                OverlayTexture.NO_OVERLAY,pose,ItemFaceBatch.forModel(out));
    }
}
