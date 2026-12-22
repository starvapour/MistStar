package cn.miststar;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class ScannerView {
    private static CameraType previous;
    private static int zoom,held;
    private static net.minecraft.world.entity.LivingEntity observed;
    private static boolean pressing;
    private static boolean resumeAudio;
    static boolean active() { return previous!=null; }

    @SubscribeEvent
    public static void pause(net.neoforged.neoforge.client.event.ScreenEvent.Opening event) {
        if (!active() || event.getCurrentScreen()!=null ||
            !(event.getNewScreen() instanceof net.minecraft.client.gui.screens.PauseScreen)) return;
        var mc=Minecraft.getInstance();
        if (!mc.isWindowActive()) return;
        event.setCanceled(true);
        exit();
        // pauseGame pauses integrated-server sound after the screen event has returned.
        resumeAudio=mc.getSingleplayerServer()!=null && !mc.getSingleplayerServer().isPublished();
    }
    private static SimpleSoundInstance pulse;

    private static void silence() {
        if (pulse!=null) Minecraft.getInstance().getSoundManager().stop(pulse);
        pulse=null;
    }

    static void result(boolean success) {
        if (previous==null) return;
        silence();
        pressing=false;
        held=success ? Survey.DURATION : 0;
    }

    private record Notice(String title,String body,WildSound cue) {}
    private static final java.util.ArrayDeque<Notice> pending=new java.util.ArrayDeque<>();
    private static int nextNotice;

    static void discovered(String id) {
        pending.addLast(new Notice("survey.miststar.discovery","atlas.miststar."+id,WildSound.SCAN_DONE));
    }

    static void newMail() {
        pending.addLast(new Notice("mail.miststar.inbox","mail.miststar.received",WildSound.MAIL_ARRIVED));
    }

    @SubscribeEvent
    public static void disconnect(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        pending.clear();
        nextNotice=0;
    }

    private static void notices() {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.level==null || mc.isPaused()) return;
        if (nextNotice>0) nextNotice--;
        if (nextNotice>0 || pending.isEmpty()) return;
        var notice=pending.removeFirst();
        mc.getToasts().addToast(new SystemToast(new SystemToast.SystemToastId(3500L),
                Component.translatable(notice.title()),Component.translatable(notice.body())));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(notice.cue().sound(),1,.42f));
        nextNotice=20;
    }
    private static final int[] STEPS={1,2,3,4,6,8,12};

    static void enter() {
        var mc=Minecraft.getInstance();
        previous=mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        zoom=1;
        held=0;
        pressing=false;
    }

    private static void release() {
        silence();
        if (pressing && Minecraft.getInstance().getConnection()!=null) Survey.request(false);
        pressing=false;
        held=0;
    }

    private static void exit() {
        release();
        Minecraft.getInstance().options.setCameraType(previous);
        observed=null;
        previous=null;
    }

    private static long nextClick;
    private static final net.minecraft.util.RandomSource counter=net.minecraft.util.RandomSource.create();

    // 按指数分布安排独立脉冲，帧间检查可听见短于一游戏刻的连响
    @SubscribeEvent
    public static void geiger(RenderFrameEvent.Post event) {
        var game=Minecraft.getInstance();
        if (game.isPaused() || !irradiated(game)) return;
        long now=net.minecraft.Util.getMillis();
        if (now<nextClick) return;
        nextClick=now+8+Math.round(-136*Math.log1p(-counter.nextDouble()));
        game.level.playLocalSound(game.player.getX(),game.player.getEyeY(),game.player.getZ(),
                WildSound.GEIGER.sound(),net.minecraft.sounds.SoundSource.AMBIENT,
                .067f+.016f*counter.nextFloat(),.992f+.016f*counter.nextFloat(),false);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        notices();
        if (resumeAudio) {
            resumeAudio=false;
            var client=Minecraft.getInstance();
            if (client.screen==null) client.getSoundManager().resume();
        }
        if (previous==null) return;
        var mc=Minecraft.getInstance();
        if (mc.screen!=null || mc.player==null || !mc.player.isAlive() || !mc.player.isHolding(Miststar.PDA.get())
                || !mc.options.getCameraType().isFirstPerson() || !mc.isWindowActive()) exit();
        else {
            observed=Survey.observed(mc.player);
            if (pressing) held=Math.min(Survey.DURATION,held+1);
        }
    }

    @SubscribeEvent
    public static void button(InputEvent.MouseButton.Pre event) {
        var mc=Minecraft.getInstance();
        if (mc.screen!=null || mc.getOverlay()!=null) return;
        if (!active() && event.getButton()==GLFW.GLFW_MOUSE_BUTTON_LEFT && event.getAction()==GLFW.GLFW_PRESS
                && mc.player!=null && mc.player.isCreative() && mc.mouseHandler.isMouseGrabbed()
                && mc.player.getMainHandItem().is(Miststar.COMPASS.get())) {
            event.setCanceled(true);
            if (BiomeCompass.data(mc.player.getMainHandItem()).getString("status").equals("found")) Survey.jumpToBiome();
            return;
        }
        if (!active()) {
            if (event.getButton()==GLFW.GLFW_MOUSE_BUTTON_LEFT && event.getAction()==GLFW.GLFW_PRESS
                    && mc.player!=null && mc.player.isAlive() && !mc.player.isSpectator()
                    && mc.player.getMainHandItem().is(Miststar.PDA.get()) && mc.mouseHandler.isMouseGrabbed()) {
                event.setCanceled(true);
                enter();
            }
            return;
        }
        if (event.getButton()==GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            event.setCanceled(true);
            if (event.getAction()==GLFW.GLFW_PRESS) exit();
        } else if (event.getButton()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            event.setCanceled(true);
            if (event.getAction()==GLFW.GLFW_PRESS) {
                held=0;
                pressing=true;
                pulse=SimpleSoundInstance.forUI(WildSound.SCAN.sound(),1,.32f);
                Minecraft.getInstance().getSoundManager().play(pulse);
                Survey.request(true);
            } else if (pressing) release();
        }
    }

    @SubscribeEvent
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        if (previous==null) return;
        zoom=Math.clamp(zoom+(int)Math.signum(event.getScrollDeltaY()),0,STEPS.length-1);
        event.setCanceled(true);
    }

    @SubscribeEvent public static void hand(RenderHandEvent event) {
        if (previous!=null || event.getHand()==net.minecraft.world.InteractionHand.OFF_HAND && CampGear.lanyard(event.getItemStack()))
            event.setCanceled(true);
    }

    @SubscribeEvent public static void fov(ViewportEvent.ComputeFov event) {
        if (previous!=null && event.usedConfiguredFov())
            event.setFOV(Math.toDegrees(2*Math.atan(Math.tan(Math.toRadians(event.getFOV())*.5)/STEPS[zoom])));
    }

    private static boolean irradiated(Minecraft mc) {
        return mc.player!=null && mc.level!=null && mc.player.hasEffect(Radiation.EFFECT);
    }

    // 雪花每两刻变换，只在屏幕外围绘制有限数量的短线
    static void staticNoise(GuiGraphics g,Minecraft mc) {
        if (!irradiated(mc)) return;
        int w=g.guiWidth(),h=g.guiHeight();
        int seed=mc.player.tickCount/2+71;
        for (int i=0;i<Math.min(110,w*h/2500);i++) {
            seed=seed*1664525+1013904223;
            int x=(seed>>>8)%w;
            seed=seed*1664525+1013904223;
            int y=(seed>>>8)%h;
            if (Math.abs(x-w/2)<w/4 && Math.abs(y-h/2)<h/4) continue;
            g.fill(x,y,x+1+((seed>>>6)&1),y+1,(seed&16)==0?0x48fff5cb:0x30d7ffff);
        }
    }

    private static String points(float value) {
        return value==(int)value?Integer.toString((int)value):String.format(java.util.Locale.ROOT,"%.1f",value);
    }

    private static void vitals(GuiGraphics g,Minecraft mc,int x,int y) {
        var mob=observed;
        if (mob==null || !mob.isAlive() || mob.level()!=mc.level) return;
        var label=Component.translatable("survey.miststar.vitals",points(mob.getHealth()),points(mob.getMaxHealth()),mob.getArmorValue());
        int half=mc.font.width(label)/2+7;
        g.fill(x-half,y-4,x+half,y+14,0xdf081e2a);
        g.fill(x-half,y+12,x+half,y+14,0xff25505c);
        g.fill(x-half,y+12,x-half+Math.round(2*half*mob.getHealth()/mob.getMaxHealth()),y+14,0xff62e2c2);
        g.drawCenteredString(mc.font,label,x,y,0xffd8ffff);
    }

    static void draw(GuiGraphics g) {
        if (previous==null) return;
        var mc=Minecraft.getInstance();
        int w=g.guiWidth(),h=g.guiHeight(),x=w/2,y=h/2;
        int ice=0xff95f5f1;
        g.fill(0,0,w,24,0xc3071924);
        g.fill(0,h-25,w,h,0xc3071924);
        g.drawString(mc.font,Component.translatable("survey.miststar.camera"),13,8,ice);
        g.drawString(mc.font,STEPS[zoom]+"×",w-37,8,ice);
        g.drawCenteredString(mc.font,Component.translatable("survey.miststar.controls"),x,h-17,0xffd8eeee);
        for (int s : new int[]{-1,1}) {
            for (int v : new int[]{-1,1}) {
                g.hLine(x+s*15,x+s*24,y+v*21,ice);
                g.vLine(x+s*24,y+v*12,y+v*21,ice);
            }
            for (int i=0;i<11;i++) g.hLine(x+s*55,x+s*(i%5==0 ? 65 : 60),y-40+8*i,0x906dbebe);
        }
        vitals(g,mc,x,y-59);
        g.fill(x-26,y+28,x+26,y+33,0xc8081f2d);
        g.fill(x-25,y+29,x-25+50*held/Survey.DURATION,y+32,ice);
    }
}
