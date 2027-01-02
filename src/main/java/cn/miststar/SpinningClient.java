package cn.miststar;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class SpinningClient implements IClientItemExtensions {
    private static final IKeyConflictContext FISHING=new IKeyConflictContext() {
        @Override public boolean isActive() {
            return active(Minecraft.getInstance()) && KeyConflictContext.IN_GAME.isActive();
        }
        @Override public boolean conflicts(IKeyConflictContext other) { return other==this; }
    };
    private static KeyMapping reel;
    private static final SpinningSound sound=new SpinningSound();
    private static SpinningPackets.Gauge gauge;
    private static int mode,hook=-1,refresh;
    private static float sway,lastSway,lastYaw;
    private static boolean blockUse,blockAttack,staySeated,exitRequested;
    private static LocalPlayer pulled;
    private static int start;

    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) {
        reel=new KeyMapping("key.miststar.spinning.reel",FISHING,InputConstants.Type.MOUSE,
                GLFW.GLFW_MOUSE_BUTTON_LEFT,"key.categories.gameplay");
        event.register(reel);
    }

    @SubscribeEvent public static void model(RegisterClientExtensionsEvent event) {
        event.registerItem(new SpinningClient(),Wildlife.get(SeaFishing.ROD));
    }

    private static boolean held(Minecraft mc) {
        return mc.player!=null && mc.player.isAlive() && !mc.player.isSpectator() && SeaFishing.rod(mc.player.getMainHandItem());
    }

    private static boolean active(Minecraft mc) { return held(mc) && mc.player.fishing!=null; }

    static void receive(SpinningPackets.Gauge data) {
        var mc=Minecraft.getInstance();
        if (!active(mc) || data.hook()!=mc.player.fishing.getId()) return;
        gauge=data;
        var h=mc.player.fishing;
        if (data.stamina()!=-1) {
            h.setPos(data.x(),data.y(),data.z());
            h.setDeltaMovement(0,.03,0);
        }
    }

    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered event) {
        var mc=Minecraft.getInstance();
        if (event.isPickBlock() || !held(mc)) return;
        // 线收尽后仍按着鼠标时不立即抛第二竿或砸碎面前的方块
        if (!active(mc) && !(event.isAttack()?blockAttack:blockUse)) return;
        if (active(mc) && event.isUseItem() && mc.options.keyShift.isDown()) exitRequested=true;
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    @SubscribeEvent public static void movement(MovementInputUpdateEvent event) {
        var mc=Minecraft.getInstance();
        if (!(event.getEntity().getVehicle() instanceof Boat) || !mc.options.keyShift.isDown()) staySeated=false;
        else if (active(mc)) staySeated=true;
        if (staySeated) event.getInput().shiftKeyDown=false;
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        gauge=null;
        hook=-1;
        pulled=null;
        mode=0;
        blockAttack=blockUse=staySeated=exitRequested=false;
        sound.reset();
        lastSway=sway=0;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        boolean ready=mc.screen==null && !mc.isPaused() && mc.isWindowActive();
        if (pulled!=null && (!ready || pulled!=mc.player || !pulled.isAlive() || pulled.tickCount-start>=36)) pulled=null;
        boolean cast=active(mc);
        blockAttack=held(mc) && (cast || blockAttack) && mc.options.keyAttack.isDown();
        blockUse=held(mc) && (cast || blockUse) && mc.options.keyUse.isDown();
        // 兼顾两次客户端刻之间完成的短按
        boolean wind=reel.isDown(),exit=exitRequested;
        exitRequested=false;
        while (reel.consumeClick()) wind=true;
        // 退竿后按键上下文会失效，鼠标松开事件可能晚于退竿
        if (!cast || !ready) reel.setDown(false);
        if (!cast) {
            sound.reset();
            hook=-1;
            gauge=null;
            mode=0;
            lastSway=sway=0;
            return;
        }
        var p=mc.player;
        if (hook!=p.fishing.getId()) {
            hook=p.fishing.getId();
            sound.reset();
            mode=0;
            lastYaw=p.getYRot();
            if (gauge!=null && gauge.hook()!=hook) gauge=null;
        }
        int next=!ready?0:(exit || mode==2)?2:wind?1:0;
        if (mode!=next || next!=0 && --refresh<=0) {
            mode=next;
            refresh=5;
            SpinningPackets.control(hook,mode);
        }
        if (ready && mode!=2) sound.tick(p,mode==1,gauge,pulled==p);
        else sound.reset();
        lastSway=sway;
        float turn=Mth.wrapDegrees(p.getYRot()-lastYaw);
        lastYaw=p.getYRot();
        sway=Mth.lerp(.38f,sway,Mth.clamp(turn/8f,-1f,1f));
    }

    @Override public boolean applyForgeHandTransform(PoseStack pose,LocalPlayer player,HumanoidArm arm,
                                                     ItemStack stack,float partial,float equip,float swing) {
        if (player.fishing==null || arm!=player.getMainArm()) return false;
        float sign=arm==HumanoidArm.RIGHT?1:-1;
        float t=player.tickCount+partial;
        float force=gauge==null?0:gauge.tension()*.01f;
        float drift=Mth.lerp(partial,lastSway,sway)+(gauge==null?0:gauge.side()*.28f*force);
        float payout=gauge==null?0:gauge.payout()*.01f;
        float lift=(mode==1?7+Mth.sin(t*.96f)*3:0)-payout*(7+Mth.sin(t*2.3f)*2)-force*(11+Mth.sin(t*1.7f)*3);
        float x=sign*.56f,y=-.52f-.6f*equip;
        pose.translate(x+.052f*drift,y,-.72f);
        pose.mulPose(Axis.YP.rotationDegrees(-drift*16));
        pose.mulPose(Axis.ZP.rotationDegrees(-drift*10));
        pose.mulPose(Axis.XP.rotationDegrees(lift));
        pose.translate(-x,-y,.72f);
        return false;
    }

    static void plunge() {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.screen!=null || mc.isPaused()) return;
        pulled=mc.player;
        start=pulled.tickCount;
    }

    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles event) {
        var mc=Minecraft.getInstance();
        if (pulled==null || pulled!=mc.player || mc.getCameraEntity()!=pulled || !pulled.isAlive()
                || mc.isPaused() || mc.screen!=null || !mc.options.getCameraType().isFirstPerson()) return;
        float t=pulled.tickCount-start+(float)event.getPartialTick();
        if (t<0 || t>=36) return;
        // 船身被拖偏、船舷倾覆和入水后回正分别使用不同的曲线
        float strength=(float)Math.min(mc.options.damageTiltStrength().get(),mc.options.screenEffectScale().get());
        float shake=strength*Mth.sin(Math.min(1,t/4)*Mth.HALF_PI)*Mth.clamp((21-t)/12,0,1);
        float tumble=Mth.sin(Mth.clamp((t-8)/28,0,1)*Mth.PI);
        tumble*=tumble*strength;
        event.setYaw(event.getYaw()+shake*(10*Mth.sin(t*1.2f)+5*Mth.sin(t*.7f)));
        event.setPitch(event.getPitch()+shake*8*Mth.sin(t*1.6f)+tumble*36);
        event.setRoll(event.getRoll()+shake*14*Mth.sin(t*.91f)+tumble*108);
    }

    private static Component text(String key,Object... args) {
        return Component.translatable("hud.miststar.spinning."+key,args);
    }

    static boolean controls(Minecraft mc,GuiGraphics g,int y) {
        if (!held(mc) || mc.screen!=null || mc.getCameraEntity()!=mc.player) return false;
        var font=mc.font;
        boolean cast=active(mc);
        boolean fight=cast && gauge!=null && gauge.stamina()>=0;
        int gui=(int)mc.getWindow().getGuiScale();
        float scale=gui>=3?Math.round(gui*.8f)/(float)gui:1f;
        int width=Math.clamp((int)(g.guiWidth()*.4f/scale),150,196);
        var title=cast?text("line",gauge==null?(int)mc.player.distanceTo(mc.player.fishing):gauge.line())
                :mc.player.getMainHandItem().getHoverName();
        var hint=cast?text("actions",reel.getTranslatedKeyMessage(),
                mc.options.keyShift.getTranslatedKeyMessage(),mc.options.keyUse.getTranslatedKeyMessage())
                :text("cast",mc.options.keyUse.getTranslatedKeyMessage());
        var names=font.split(title,width-16);
        var keys=font.split(hint,width-16);
        int height=14+11*(names.size()+keys.size())+(fight?41:0);
        scale=FactoryProjection.fitScale(g,y,height,scale);
        if (scale<=0) return false;
        int accent=!fight?0xff77e1fa:gauge.tension()>87?0xffff7259:gauge.tension()<9?0xffffbe58:0xff71efab;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(6,y,0);
        pose.scale(scale,scale,1);
        g.fillGradient(0,0,width,height,0xd00a2334,0xae051322);
        g.fill(0,0,2,height,accent);
        g.fill(2,0,width,1,0x6653b5c7);
        int row=5;
        for (var line:names) {
            g.drawString(font,line,8,row,0xffedfaff,false);
            row+=11;
        }
        g.fill(8,row+1,width-8,row+2,0x6653b5c7);
        row+=5;
        if (fight) {
            g.drawString(font,text(gauge.side()<0?"left":gauge.side()>0?"right":"steady"),8,row,accent,false);
            row+=13;
            meter(mc,g,"tension",gauge.tension(),accent,width,row);
            meter(mc,g,"stamina",gauge.stamina(),0xff77e1fa,width,row+13);
            row+=28;
        }
        for (var line:keys) {
            g.drawString(font,line,8,row,0xffb2cedb,false);
            row+=11;
        }
        pose.popPose();
        return true;
    }

    private static void meter(Minecraft mc,GuiGraphics g,String key,int amount,int color,int width,int y) {
        var label=text(key);
        int x=14+mc.font.width(label),end=width-8;
        g.drawString(mc.font,label,8,y,0xffedfaff,false);
        g.fill(x,y+2,end,y+7,0xff234355);
        g.fill(x,y+2,x+(end-x)*amount/100,y+7,color);
    }
}
