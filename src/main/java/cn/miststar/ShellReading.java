package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** 本地近观。弱光只在图上的十三个内部像素显现，复看不会给物品重新计龄。 */
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class ShellReading {
    private static final ResourceLocation BASE=ResourceLocation.parse("miststar:textures/item/radiant_sea_scorpion_shell_fragment.png");
    private static final ResourceLocation SPOTS=ResourceLocation.parse("miststar:textures/gui/radiant_sea_scorpion_shell_afterglow.png");
    private static WeakReference<Level> world=new WeakReference<>(null);
    private static InteractionHand hand;
    private static long start=-1;

    static void begin(Player p,InteractionHand used) {
        if (p!=Minecraft.getInstance().player) return;
        long now=p.level().getGameTime();
        if (world.get()==p.level() && hand==used && now>=start && now-start<RadiantScorpion.Shell.STUDY) return;
        hand=used;
        world=new WeakReference<>(p.level());
        start=now;
    }

    @SubscribeEvent public static void register(RegisterGuiLayersEvent e) {
        e.registerAboveAll(ResourceLocation.fromNamespaceAndPath("miststar","shell_reading"),(g,t)->draw(g));
    }

    private static void draw(GuiGraphics g) {
        if (hand==null) return;
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (mc.level==null || mc.level!=world.get() || p==null || !p.isAlive() || p.isSpectator()
                || !p.getItemInHand(hand).is(Wildlife.get(RadiantScorpion.SHELL)) || p.isUsingItem()) {
            hand=null;
            return;
        }
        long age=mc.level.getGameTime()-start;
        if (age<0 || age>=RadiantScorpion.Shell.STUDY) {hand=null;return;}
        if (mc.options.hideGui || mc.screen!=null) return;
        int light=RadiantScorpion.Shell.ambient(p);
        int unit=Math.clamp(g.guiHeight()/70,2,5);
        int side=16*unit;
        var a=Component.translatable("hud.miststar.shell_light",light);
        var b=Component.translatable("hud.miststar.shell_replay");
        int w=Math.max(side,Math.max(mc.font.width(a),mc.font.width(b)))+10;
        int x=g.guiWidth()-w-7,y=Math.max(6,(g.guiHeight()-side-30)/2);
        g.fill(x,y,x+w,y+side+30,0xc10a1923);
        g.drawCenteredString(mc.font,b,x+w/2,y+4,0xffd5e7ee);
        float l=.27f+.042f*light;
        float alpha=RadiantScorpion.Shell.fade(age)*(1-light/18f);
        int left=x+(w-side)/2;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            g.setColor(l,l,l,1);
            g.blit(BASE,left,y+14,side,side,0,0,16,16,16,16);
            g.setColor(1,1,1,alpha);
            g.blit(SPOTS,left,y+14,side,side,0,0,16,16,16,16);
        } finally {
            g.setColor(1,1,1,1);
            RenderSystem.disableBlend();
        }
        g.drawCenteredString(mc.font,a,x+w/2,y+side+17,0xff94ddc5);
    }
}
