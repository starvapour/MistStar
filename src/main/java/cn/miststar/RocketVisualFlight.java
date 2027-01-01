package cn.miststar;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;

// 以服务端登舱时刻为时间原点。重连时直接恢复对应的分级状态
final class RocketVisualFlight {
    private static final ResourceLocation SKY=Cocoon.id("textures/gui/rocket_sky.png");
    private static final ResourceLocation STAR=Cocoon.id("textures/gui/rocket_planet.png");
    private static long start;
    private static ResourceLocation moon,surface;
    private static Component body;
    private static int tint;

    static void register(IEventBus bus) {
        bus.addListener((RegisterGuiLayersEvent event)->event.registerAboveAll(Cocoon.id("launch_view"),
                (graphics,delta)->render(graphics,delta.getGameTimeDeltaPartialTick(false))));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event)->moon=null);
    }

    static void start(int tick,String route) {
        var level=Minecraft.getInstance().level;
        if (tick<0 || level==null) {
            moon=null;
            return;
        }
        start=level.getGameTime()-tick;
        String name=switch (route) {
            case "to_fire" -> "gangli";
            case "to_storm" -> "qingshang";
            default -> "shuanglin";
        };
        body=Component.translatable("atlas.miststar."+name);
        moon=Cocoon.id("textures/gui/rocket_disk_"+name+".png");
        surface=Cocoon.id("textures/gui/rocket_"+name+".png");
        tint=switch (route) {
            case "to_fire" -> 0xffffad5e;
            case "to_storm" -> 0xffc9abff;
            default -> 0xff8ef5fc;
        };
    }

    private static float phase(float t,float begin,float duration) { return Math.clamp((t-begin)/duration,0f,1f); }
    private static float smooth(float v) { return v*v*(3-2*v); }

    private static void render(GuiGraphics g,float partial) {
        var client=Minecraft.getInstance();
        if (moon==null || client.level==null || client.player==null || !client.player.isAlive()) return;
        float t=client.level.getGameTime()-start+partial;
        if (t<100 || t>930) return;
        int w=g.guiWidth(),h=g.guiHeight(),cx=w/2;
        float ascent=smooth(phase(t,100,205)),transfer=smooth(phase(t,380,340)),approach=smooth(phase(t,620,152));
        float landing=smooth(phase(t,762,133));
        int drift=(int)(w*phase(t,100,800)/4);
        g.pose().pushPose();
        g.pose().translate(0,0,260);
        g.blit(SKY,-drift,0,w+w/4,h,0,0,512,256,512,256);
        int opacity=(int)(245*(1-ascent));
        if (opacity>0) g.fillGradient(0,0,w,h,opacity<<24|0x1754a0,opacity<<24|0xbbecff);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (transfer<.96f) {
            int size=(int)(h*(3.4f-ascent*2.24f-transfer*.87f));
            int x=(int)(cx-w*(.41f*ascent+.26f*transfer))-size/2,y=(int)(h*(.82f-ascent*.21f));
            g.blit(STAR,x,y,size,size,0,0,256,256,256,256);
        }
        if (t>=340 && t<785) {
            int size=(int)(h*(.04+.44*transfer+2.7*approach));
            int x=(int)(w*(1.11-.36*transfer-.25*approach)),y=(int)(h*(.28+.07*transfer+1.9*approach));
            RenderSystem.setShaderColor(1,1,1,1-smooth(phase(t,713,72)));
            g.blit(moon,x-size/2,y-size/2,size,size,0,0,128,128,128,128);
            RenderSystem.setShaderColor(1,1,1,1);
        }
        if (t>714) {
            int height=(int)(h*(.62f+.21f*landing)),y=h-(int)(height*smooth(phase(t,714,110)));
            g.blit(surface,0,y,w,height,0,0,512,256,512,256);
        }
        RenderSystem.disableBlend();
        g.flush();
        drawVehicle(g,t,w,h,landing);
        if (!client.options.hideGui) {
            String key=t<304?"ascent":t<355?"boost":t<422?"separation":t<485?"shell":
                    t<650?"orbit":t<742?"approach":t<867?"descent":"touchdown";
            g.pose().translate(0,0,330);
            g.fill(0,0,w,25,0xe3071323);
            g.fill(0,h-24,w,h,0xe3071323);
            g.fill(0,h-25,w,h-24,0xff32506c);
            g.fill(0,h-25,(int)(w*phase(t,100,800)),h-24,tint);
            g.drawString(client.font,body,10,9,tint);
            g.drawString(client.font,"T+"+Math.max(0,((int)t-100)/20)+"s",w-44,9,0xffcfdfec);
            g.drawString(client.font,Rocket.text("camera."+key),10,h-15,0xffe2f1fa);
            if (t>=300) {
                var skip=Rocket.text("camera.skip",client.options.keyShift.getTranslatedKeyMessage());
                g.drawString(client.font,skip,w-10-client.font.width(skip),h-15,0xffa4b6d3);
            }
        }
        g.pose().popPose();
    }

    private static void drawVehicle(GuiGraphics g,float t,int w,int h,float landing) {
        float tilt=smooth(phase(t,190,250))-smooth(phase(t,610,124));
        float orbital=smooth(phase(t,376,145)),zoom=smooth(phase(t,648,185));
        float size=h*(.016f+.013f*orbital+.045f*zoom);
        var pose=g.pose();
        pose.pushPose();
        Lighting.setupForEntityInInventory();
        try {
            pose.translate(w*(.5-.10*tilt),h*(.46+.15*landing),125);
            pose.scale(size,-size,size);
            pose.mulPose(Axis.ZP.rotationDegrees(-69*tilt));
            pose.mulPose(Axis.XP.rotationDegrees(9+5*zoom));
            pose.mulPose(Axis.YP.rotationDegrees(-25+46*phase(t,100,800)));
            pose.translate(0,-21-6*orbital-5*zoom,0);
            var f=new RocketVisuals.Frame(pose,g.bufferSource(),ModelPreferences.simpleMachines(),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            if (t<382) for (int i=-1;i<=1;i+=2) {
                float v=phase(t,304,78);
                pose.pushPose();
                pose.translate(i*10*v,-48*v*v,0);
                pose.mulPose(Axis.ZP.rotationDegrees(i*12*v));
                RocketVisuals.stage(f,i<0?1:2);
                if (t<304) f.plume(3.8f*i,1.55f,.8f,t+i);
                pose.popPose();
            }
            if (t<436) {
                pose.pushPose();
                float v=phase(t,355,81);
                pose.translate(-4*v,-48*v*v,0);
                RocketVisuals.stage(f,0);
                if (t<355) f.plume(0,1.4f,1.8f,t);
                pose.popPose();
            }
            if (t<585) {
                pose.pushPose();
                float v=phase(t,506,79);
                pose.translate(0,-43*v*v,0);
                RocketVisuals.stage(f,3);
                if (t>=366 && t<506) f.plume(0,15.4f,1.4f,t);
                pose.popPose();
            }
            if (t<745) {
                pose.pushPose();
                float v=phase(t,667,78);
                pose.translate(-4*v,-27*v*v,0);
                RocketVisuals.stage(f,4);
                if (t>=526 && t<639) f.plume(0,24.45f,.96f,t);
                pose.popPose();
            }
            RocketVisuals.stage(f,5);
            if (t<500) for (int i=-1;i<=1;i+=2) {
                float v=phase(t,422,78);
                pose.pushPose();
                pose.translate(i*38*v,-14*v*v,0);
                pose.translate(0,30,0);
                pose.mulPose(Axis.ZP.rotationDegrees(-i*72*v));
                pose.translate(0,-30,0);
                if (i<0) pose.mulPose(Axis.YP.rotationDegrees(180));
                f.part("fairing");
                pose.popPose();
            }
            if (t>723 && t<885) f.plume(0,30.33f,.66f-.42f*landing,t);
            g.flush();
        } finally {
            pose.popPose();
            Lighting.setupFor3DItems();
        }
    }
}
