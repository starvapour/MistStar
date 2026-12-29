package cn.miststar;

import net.minecraft.client.Minecraft;
import static cn.miststar.weather.WeatherKind.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class BiomeHud {
    private static int depth,depthTick=-1;
    private static long lastColumn;
    private static java.lang.ref.WeakReference<Level> world=new java.lang.ref.WeakReference<>(null);

    static void toggle() {
        var option=Miststar.BIOME_HUD;
        option.set(!option.get());
        option.save();
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("miststar","biome_hud"),
                (graphics,delta) -> draw(graphics));
    }

    // Count a connected water column, including the fluid in kelp and seagrass.
    // Starting in the water also works below bridges and in underground lakes.
    static int waterDepth(Level level,BlockPos pos) {
        if (!level.hasChunkAt(pos)) return 0;
        var cursor=pos.mutable();
        if (!level.getFluidState(cursor).is(FluidTags.WATER)) {
            cursor.move(Direction.DOWN);
            if (!level.getFluidState(cursor).is(FluidTags.WATER)) {
                // Only the client-synced surface can be used when looking down from above.
                int top=level.getHeight(Heightmap.Types.MOTION_BLOCKING,pos.getX(),pos.getZ())-1;
                if (top>=pos.getY() || top<level.getMinBuildHeight()) return 0;
                cursor.setY(top);
                if (!level.getFluidState(cursor).is(FluidTags.WATER)) return 0;
            }
        }
        int start=cursor.getY(), count=1;
        while (cursor.getY()>level.getMinBuildHeight()
                && level.getFluidState(cursor.move(Direction.DOWN)).is(FluidTags.WATER)) count++;
        cursor.setY(start);
        while (cursor.getY()+1<level.getMaxBuildHeight()
                && level.getFluidState(cursor.move(Direction.UP)).is(FluidTags.WATER)) count++;
        return count;
    }

    static String weather(Level level,BlockPos pos) {
        var current=WeatherView.current();
        if (current!=null && current!=WARMTH && current!=RADIATION) return current.key;
        if (Transit.lunar(level)) return "calm";
        if (level.isRaining()) {
            var precipitation=PlanetEcology.nativeWorld(level)?LocalWeather.precipitation(level,pos)
                    :level.getBiome(pos).value().getPrecipitationAt(pos);
            if (precipitation==net.minecraft.world.level.biome.Biome.Precipitation.SNOW) return "snow";
            if (precipitation==net.minecraft.world.level.biome.Biome.Precipitation.RAIN)
                return level.isThundering()?"star_thunder":"rain";
        }
        if (current!=null) return current.key;
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling()?"clear":"calm";
    }

    // 检查副手、主背包和快捷栏，丢出最后一个终端时不保留上一帧的携带状态
    static boolean carryingPda(net.minecraft.world.entity.player.Player player) {
        var items=player.getInventory().items;
        var pda=Miststar.PDA.get();
        if (player.getOffhandItem().is(pda)) return true;
        for (int i=0;i<items.size();i++) if (items.get(i).is(pda)) return true;
        return false;
    }

    private static void draw(net.minecraft.client.gui.GuiGraphics g) {
        var mc=Minecraft.getInstance();
        if (!mc.options.hideGui) ScannerView.staticNoise(g,mc);
        ScannerView.draw(g);
        TransitView.flash(g);
        if (mc.level==null || mc.player==null || mc.options.hideGui) return;
        int y=ScannerView.active()?29:6;
        if (Miststar.BIOME_HUD.get() && carryingPda(mc.player)) y=environment(mc,g,y)+4;
        FactoryProjection.drawHud(mc,g,y);
    }

    // 将缩放后的实际底边交给装配提示，隐藏扫描栏时不留空位
    private static int environment(Minecraft mc,net.minecraft.client.gui.GuiGraphics g,int y) {
        var pos=mc.player.blockPosition();
        var id=mc.level.getBiome(pos).unwrapKey().orElseThrow().location();
        var biome=Component.translatableWithFallback(id.toLanguageKey("biome"),id.toString());
        if (depthTick!=mc.player.tickCount/5 || lastColumn!=pos.asLong() || world.get()!=mc.level) {
            depthTick=mc.player.tickCount/5;
            lastColumn=pos.asLong();
            if (world.get()!=mc.level) world=new java.lang.ref.WeakReference<>(mc.level);
            depth=waterDepth(mc.level,pos);
        }
        var font=mc.font;
        var coordinates="X "+pos.getX()+"   Y "+pos.getY()+"   Z "+pos.getZ();
        var water=Component.translatable("admin.miststar.depth",depth);
        var title=Component.translatable("pda.miststar.biome");
        var weather=Component.translatable(mc.level.dimension()==Cocoon.KEY
                ?"hud.miststar.cocoon_weather":"weather.miststar."+weather(mc.level,pos));
        int w=Math.max(font.width(coordinates)+18,font.width(biome)+font.width(weather)+30);
        w=Math.max(w,font.width(water)+font.width(title)+36);
        int h=46;
        int cyan=0xff63ede2;
        g.pose().pushPose();
        g.pose().translate(6,y,0);
        float scale=Math.min(1f,g.guiWidth()*.44f/w);
        g.pose().scale(scale,scale,1);
        g.fillGradient(0,0,w,h,0xd00a2334,0xae051322);
        g.fill(0,0,2,h,0xcc2e929b);
        g.fill(0,0,2,14,cyan);
        g.fill(2,0,w,1,0x6653b5c7);
        g.fill(w-12,h-1,w,h,cyan);
        g.fill(w-1,h-8,w,h-1,cyan);
        g.fill(8,16,w-8,17,0x6653b5c7);
        g.drawString(font,title,9,5,cyan,false);
        g.drawString(font,water,w-font.width(water)-8,5,0xffa9d7e5,false);
        g.drawString(font,biome,9,21,0xfff1fcff,false);
        g.drawString(font,weather,w-font.width(weather)-8,21,0xffa9d7e5,false);
        g.drawString(font,coordinates,9,34,cyan,false);
        g.pose().popPose();
        return y+(int)Math.ceil(h*scale);
    }

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class Session {
        @SubscribeEvent
        public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            StarMail.resetClient();
        }
    }
}
