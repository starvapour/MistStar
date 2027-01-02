package cn.miststar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class ProbeHud {
    private static FieldProbe.MapReading map;
    private static int slot;
    private static int expires;
    private static java.lang.ref.WeakReference<net.minecraft.world.level.Level> world;

    static void show(FieldProbe.MapReading reading) {
        var p=Minecraft.getInstance().player;
        if (p==null) return;
        map=reading;
        world=new java.lang.ref.WeakReference<>(p.level());
        slot=p.getInventory().selected;
        expires=p.tickCount+100;
    }

    @SubscribeEvent public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath("miststar","light_map"),(g,delta)->draw(g));
    }

    private static void draw(GuiGraphics g) {
        if (map==null) return;
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (p==null || world.get()!=p.level() || p.tickCount>=expires || !p.getItemInHand(map.hand()).is(Wildlife.get("skyprint_slate"))
                || map.hand()==net.minecraft.world.InteractionHand.MAIN_HAND && p.getInventory().selected!=slot) {
            map=null;
            return;
        }
        if (mc.options.hideGui) return;
        int x=g.guiWidth()-64,y=g.guiHeight()/2-45;
        g.fill(x-60,y-23,x+60,y+82,0xDE101B28);
        g.drawCenteredString(mc.font,Component.translatable("hud.miststar.skyprint_slate"),x,y-19,0xFFE4F6FF);
        g.drawCenteredString(mc.font,Component.translatable("direction.miststar."+map.facing().getName()),x,y-9,0xFF99DCF4);
        for (int i=0;i<9;i++) {
            int u=x-45+i%3*30,v=y+1+i/3*26,light=map.light()[i];
            if (i==4) g.fill(u-1,v-1,u+29,v+25,0xFFFFDE83);
            g.fill(u,v,u+28,v+24,light<0?0xFF343841:(light&15)<8?0xFF792F39:0xFF205852);
            if (light<0) g.drawCenteredString(mc.font,"/",u+14,v+8,0xFFB9C0C5);
            else {
                g.drawCenteredString(mc.font,Integer.toString(light>>4),u+14,v+2,0xFFB7E7FF);
                g.drawCenteredString(mc.font,Integer.toString(light&15),u+14,v+13,0xFFFFE7A1);
            }
        }
    }
}
