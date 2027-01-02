package cn.miststar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import static cn.miststar.weather.WeatherKind.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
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
        boolean orbit=RocketVisualFlight.elapsed(0)>=Spaceflight.ORBIT;
        int y=RocketLaunchView.hudTop(orbit);
        if (!orbit && Miststar.BIOME_HUD.get() && carryingPda(mc.player)) y=environment(mc,g,y)+4;
        if (Transit.lunar(mc.level) && !mc.player.isCreative() && !mc.player.isSpectator()
                && mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).getItem() instanceof Suit)
            y=lifeSupport(mc,g,y);
        if (!RocketLaunchView.reserve(y) && !SpinningClient.controls(mc,g,y)) FactoryProjection.drawHud(mc,g,y);
    }

    private static int airTick,seconds=-1;
    private static java.lang.ref.WeakReference<Player> wearer=new java.lang.ref.WeakReference<>(null);
    private static Component reserve;

    // 只采样客户端已同步的气瓶余量，断开密封时读数归零。避免按帧遍历背包。
    private static int lifeSupport(Minecraft mc,net.minecraft.client.gui.GuiGraphics g,int y) {
        var p=mc.player;
        if (wearer.get()!=p || airTick!=p.tickCount/5) {
            if (wearer.get()!=p) wearer=new java.lang.ref.WeakReference<>(p);
            airTick=p.tickCount/5;
            int air=Suit.sealed(p)?Suit.supply(p,false):0;
            if (seconds!=air) reserve=Component.translatable("suit.miststar.remaining",air);
            seconds=air;
        }
        int ink=seconds<=60?0xffff9966:0xff84f8ee;
        int w=Math.max(94,mc.font.width(reserve)+20);
        float scale=Math.min(1f,g.guiWidth()*.44f/w);
        g.pose().pushPose();
        g.pose().translate(6,y,0);
        g.pose().scale(scale,scale,1);
        g.fill(0,0,w,20,0xcf081c2e);
        g.fill(0,0,2,20,ink);
        g.drawString(mc.font,reserve,9,4,ink,false);
        // 一整条代表一瓶。多瓶时按总剩余秒数显示，进入最后一瓶后进度回落。
        g.fill(9,15,w-9,17,0xff294958);
        if (seconds>0) g.fill(9,15,9+Math.ceilDiv((w-18)*Math.min(seconds,DiveSuit.CAPACITY),DiveSuit.CAPACITY),17,ink);
        g.pose().popPose();
        return y+(int)Math.ceil(20*scale)+4;
    }

    private static Panel panel;

    @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resources->panel=null);
    }

    // 每帧仍取当前群系和天气。只有内容与字体均未变时，才复用上一帧排版。
    private static final class Panel {
        final long position;
        final ResourceLocation id;
        final String condition,coordinates;
        final Font font;
        final Language language;
        final Component biome,water,title,weather;
        final int depth,width,waterWidth,weatherWidth;

        Panel(Font font,BlockPos pos,ResourceLocation id,int depth,String condition) {
            this.position=pos.asLong();
            this.id=id;
            this.depth=depth;
            this.condition=condition;
            this.font=font;
            language=Language.getInstance();
            coordinates="X "+pos.getX()+"   Y "+pos.getY()+"   Z "+pos.getZ();
            biome=Component.translatableWithFallback(id.toLanguageKey("biome"),id.toString());
            water=Component.translatable("admin.miststar.depth",depth);
            title=Component.translatable("pda.miststar.biome");
            weather=Component.translatable(condition==null?"hud.miststar.cocoon_weather":"weather.miststar."+condition);
            waterWidth=font.width(water);
            weatherWidth=font.width(weather);
            width=Math.max(font.width(coordinates)+18,Math.max(font.width(biome)+weatherWidth+30,
                    waterWidth+font.width(title)+36));
        }

        boolean matches(Font font,BlockPos pos,ResourceLocation id,int depth,String condition) {
            return this.font==font && language==Language.getInstance() && position==pos.asLong()
                    && this.depth==depth && this.id.equals(id) && java.util.Objects.equals(this.condition,condition);
        }
    }

    // 将缩放后的实际底边交给装配提示，隐藏扫描栏时不留空位
    private static int environment(Minecraft mc,net.minecraft.client.gui.GuiGraphics g,int y) {
        var pos=mc.player.blockPosition();
        var id=mc.level.getBiome(pos).unwrapKey().orElseThrow().location();
        if (depthTick!=mc.player.tickCount/5 || lastColumn!=pos.asLong() || world.get()!=mc.level) {
            depthTick=mc.player.tickCount/5;
            lastColumn=pos.asLong();
            if (world.get()!=mc.level) world=new java.lang.ref.WeakReference<>(mc.level);
            depth=waterDepth(mc.level,pos);
        }
        var font=mc.font;
        String condition=mc.level.dimension()==Cocoon.KEY?null:weather(mc.level,pos);
        var text=panel;
        if (text==null || !text.matches(font,pos,id,depth,condition))
            panel=text=new Panel(font,pos,id,depth,condition);
        int w=text.width;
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
        g.drawString(font,text.title,9,5,cyan,false);
        g.drawString(font,text.water,w-text.waterWidth-8,5,0xffa9d7e5,false);
        g.drawString(font,text.biome,9,21,0xfff1fcff,false);
        g.drawString(font,text.weather,w-text.weatherWidth-8,21,0xffa9d7e5,false);
        g.drawString(font,text.coordinates,9,34,cyan,false);
        g.pose().popPose();
        return y+(int)Math.ceil(h*scale);
    }

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class Session {
        @SubscribeEvent
        public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            panel=null;
            StarMail.resetClient();
        }
    }
}
