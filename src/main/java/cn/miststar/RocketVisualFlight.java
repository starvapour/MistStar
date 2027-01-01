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
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;

final class RocketVisualFlight {
    private static final ResourceLocation SKY=Cocoon.id("textures/gui/rocket_sky.png");
    private record Body(String id,ResourceLocation texture,float orbit,float side,int color) {
        Body(Orbits site,float side,int color) {
            this(site.name().toLowerCase(java.util.Locale.ROOT),site,side,color);
        }

        private Body(String id,Orbits site,float side,int color) {
            this(id,MistSky.moonTexture(site),
                    Planets.centerDistance(site),side,color);
        }

        Component title() { return Component.translatable("atlas.miststar."+id).withColor(color&0xffffff); }
    }

    private static final Body STAR=new Body("planet",MistSky.PLANET,0,.2f,0xff9dc8ef);
    private static final Body ICE=new Body(Orbits.SHUANGLIN,.124f,0xff8ef5fc);
    private static final Body FIRE=new Body(Orbits.GANGLI,.094f,0xffffad5e);
    private static final Body STORM=new Body(Orbits.QINGSHANG,.073f,0xffc9abff);
    private static final Body[] SYSTEM={STAR,ICE,FIRE,STORM};
    private record Rotation(float angle,float speed) {}
    private static final java.util.Map<Body,Rotation> rotations=new java.util.IdentityHashMap<>();
    private static long start;
    private static int stageStart;
    private static Body from,to;
    private static Component itinerary;

    static void register(IEventBus bus) {
        bus.addListener((RegisterGuiLayersEvent event)->event.registerAboveAll(Cocoon.id("launch_view"),
                (graphics,delta)->render(graphics,delta.getGameTimeDeltaPartialTick(false))));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event)->to=null);
    }

    static String origin() { return to==null?"":from.id; }
    static String destination() { return to==null?"":to.id; }

    static void start(int tick,String route) {
        var level=Minecraft.getInstance().level;
        boolean home=route.equals("moon_return");
        if (tick==-1 || level==null || !(home?Transit.lunar(level):Transit.rocketRoute(level,route))) {
            to=null;
            return;
        }
        // 同一趟登舱、点火、入轨沿用各自的转角，避免同步阶段时跳变
        if (to==null) {
            var random=RandomSource.create();
            float base=random.nextFloat()*90;
            for (int i=0;i<SYSTEM.length;i++) {
                float angle=base+22.5f*i+90*random.nextInt(4)+random.nextFloat()*6-3;
                float speed=(random.nextBoolean()?1:-1)*(.008f+random.nextFloat()*.012f);
                rotations.put(SYSTEM[i],new Rotation(angle,speed));
            }
        }
        stageStart=tick;
        start=level.getGameTime()-tick;
        // 乘员到着陆前始终留在发射维度，重登收到的阶段包也按当前维度恢复起点
        var site=Planets.observer(level);
        from=site==null?STAR:switch (site) {
            case SHUANGLIN -> ICE;
            case GANGLI -> FIRE;
            case QINGSHANG -> STORM;
        };
        String target=home?STAR.id:Transit.MOONS.get(route).location().getPath();
        for (var body:SYSTEM) if (body.id.equals(target)) {
            to=body;
            itinerary=Component.empty().append(from.title()).append("  →  ").append(to.title());
            break;
        }
    }

    // 跟拍、倒计时和巡航只用服务端同步的同一条时间轴
    static float elapsed(float partial) {
        var client=Minecraft.getInstance();
        if (client.level==null || client.player==null || !client.player.isAlive()) return -1;
        if (client.player.getVehicle() instanceof Spaceflight.Seat seat && seat.returning() && seat.descent()<0) {
            int tick=seat.returnTime();
            if (tick>=Spaceflight.ORBIT && to!=STAR) start(tick,"moon_return");
            return tick<0?tick:Math.min(tick+partial,Spaceflight.LANDING-.001f);
        }
        if (to==null || to==STAR) return -1;
        if (stageStart==-2) return -2;
        // 点火和入轨都有独立同步包，服务端慢于客户端时也要等真实升空完成
        int limit=stageStart<Spaceflight.IGNITION?Spaceflight.IGNITION:
                stageStart<Spaceflight.ORBIT?Spaceflight.ORBIT:Spaceflight.LANDING;
        return Math.min(client.level.getGameTime()-start+partial,limit-.001f);
    }

    private static float phase(float t,float begin,float duration) { return Math.clamp((t-begin)/duration,0f,1f); }
    private static float smooth(float v) { return v*v*(3-2*v); }

    private static void render(GuiGraphics g,float partial) {
        float t=elapsed(partial);
        var mc=Minecraft.getInstance();
        if (mc.player!=null && mc.player.getVehicle() instanceof Spaceflight.Seat seat
                && (seat.descent()>=0 || seat.returning() && seat.returnTime()<Spaceflight.ORBIT)) {
            RocketLaunchView.hud(g,seat.returnTime());
            return;
        }
        if (t==-1) return;
        if (t<Spaceflight.ORBIT) {
            RocketLaunchView.hud(g,t);
            return;
        }
        int w=g.guiWidth(),h=g.guiHeight();
        float cruise=smooth(phase(t,400,350)),approach=smooth(phase(t,720,173));
        float landing=smooth(phase(t,784,56));
        var pose=g.pose();
        pose.pushPose();
        try {
            pose.translate(0,0,260);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            g.blit(SKY,-(int)(w*phase(t,400,600)*.25f),0,w+w/4,h,0,0,512,256,512,256);
            int haze=(int)(202*(1-smooth(phase(t,400,70))));
            if (haze>0 && from!=ICE) {
                int horizon=from==FIRE?0x9e3524:from==STORM?0x614887:0x417baf;
                g.fillGradient(0,0,w,h,(haze/5)<<24|0x0b1025,haze<<24|horizon);
                g.flush();
            }
            RenderSystem.enableBlend();
            system(g,t,w,h,cruise,approach);
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.disableBlend();
            g.flush();
            if (to==STAR) drawLander(g,t,w,h);
            else drawVehicle(g,t,w,h,landing);
            if (!Minecraft.getInstance().options.hideGui) hud(g,t,w,h);
        } finally {
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.disableBlend();
            pose.popPose();
        }
    }

    private static void system(GuiGraphics g,float t,int w,int h,float cruise,float approach) {
        float departure=smooth(phase(t,400,140));
        float size=Math.min(w*.31f,h*.46f);
        // 用视角变化和出画表现远离，保留天体实色像素对星空的遮挡
        float recede=from==STAR?1:.58f+from.side*2.2f;
        float diameter=size*(1.8f-.8f*departure-.83f*cruise)*recede;
        float left=w*(.065f+.16f*departure-.32f*cruise)-size*.27f*cruise*cruise;
        if (left+diameter>0) disc(g,from,left,h*(.8f-.26f*departure+.12f*cruise),12,diameter,t);
        int n=0;
        float drift=smooth(phase(t,572,149));
        for (var body:SYSTEM) {
            if (body==from || body==to) continue;
            float x=n==0?.38f:.67f,y=n==0?.192f-.42f*drift:.77f+.42f*drift;
            float r=body==STAR?body.side/from.orbit:body.side;
            disc(g,body,w*(x-.32f*cruise),h*(y+.04f*cruise),23+9*n,h*r*(1-.48f*cruise),t);
            n++;
        }
        float base=to.side*1.16f;
        float reach=smooth(phase(t,518,263));
        float inbound=from.orbit>to.orbit?.135f*(1-reach):0;
        float x=w*(.865f-.138f*reach-.227f*approach),y=h*(.248f+inbound+.167f*reach+1.43f*approach);
        disc(g,to,x,y,48,h*(base+(.27f+to.side)*reach+1.88f*approach),t);
    }

    // 岚星的实色方形占 12/16。月相图首格的满月占 8/32，外围留给原有光晕
    private static void disc(GuiGraphics g,Body body,float x,float y,float z,float side,float t) {
        var pose=g.pose();
        var rotation=rotations.get(body);
        pose.pushPose();
        pose.translate(x,y,z);
        pose.mulPose(Axis.ZP.rotationDegrees(rotation.angle+(t-Spaceflight.ORBIT)*rotation.speed));
        float scale=side/(body==STAR?12:8);
        pose.scale(scale,scale,1);
        RenderSystem.setShaderColor(1,1,1,1);
        if (body==STAR) g.blit(body.texture,-8,-8,0,0,16,16,16,16);
        else g.blit(body.texture,-16,-16,0,0,32,32,128,128);
        if (body==STORM) fragments(g,t);
        pose.popPose();
    }

    private static void fragments(GuiGraphics g,float t) {
        var pose=g.pose();
        for (int i=0;i<7;i++) {
            float r=1.48f+.08f*(i%4);
            float a=i*2.4f+(t-Spaceflight.ORBIT)*.003f/(r*Mth.sqrt(r));
            float size=i%3==0?.45f:i%3==1?.3f:.21f;
            pose.pushPose();
            pose.translate(4*r*Mth.cos(a),4*r*Mth.sin(a),1);
            pose.scale(size,size,1);
            g.blit(STORM.texture,-1,-1,14,15,2,2,128,128);
            pose.popPose();
        }
    }

    private static void hud(GuiGraphics g,float t,int w,int h) {
        var client=Minecraft.getInstance();
        String key=to==STAR?(t<452?"ascent":t<720?"orbit":"approach"):t<452?"ascent":t<508?"boost":t<572?"separation":t<620?"shell":
                t<720?"orbit":"approach";
        g.pose().translate(0,0,330);
        g.fill(0,0,w,25,0xe3071323);
        g.fill(0,h-25,w,h,0xe3071323);
        g.fill(0,h-26,w,h-25,0xff32506c);
        g.fill(0,h-26,(int)(w*t/Spaceflight.LANDING),h-25,to.color);
        String clock="T+"+((int)t-Spaceflight.IGNITION)/20+"s";
        float scale=Math.min(1f,(w-34f-client.font.width(clock))/client.font.width(itinerary));
        g.pose().pushPose();
        g.pose().translate(10,13-4*scale,0);
        g.pose().scale(scale,scale,1);
        g.drawString(client.font,itinerary,0,0,0xffcfdfec);
        g.pose().popPose();
        g.drawString(client.font,clock,w-10-client.font.width(clock),9,0xffcfdfec);
        g.drawString(client.font,Rocket.text("camera."+key),10,h-16,0xffe2f1fa);
        RocketLaunchView.controls(g,t);
    }

    // 单舱返航保留落地后的展开外形，不再挂载已经回收的运载级
    private static void drawLander(GuiGraphics g,float t,int w,int h) {
        float turn=smooth(phase(t,410,126))-smooth(phase(t,691,133));
        float recede=smooth(phase(t,400,174)),approach=smooth(phase(t,713,127));
        float size=h*(.092f-.047f*recede+.045f*approach);
        float power=.82f*(1-smooth(phase(t,487,75)))+.52f*smooth(phase(t,718,48))*(1-smooth(phase(t,785,42)));
        var pose=g.pose();
        pose.pushPose();
        Lighting.setupForEntityInInventory();
        try {
            pose.translate(w*(.49-.073*turn),h*(.438+.062*recede-.038*approach),150);
            pose.last().pose().scale(1,1,.15f);
            pose.scale(size,-size,size);
            pose.mulPose(Axis.ZP.rotationDegrees(-72*turn));
            pose.mulPose(Axis.XP.rotationDegrees(10+8*turn));
            pose.mulPose(Axis.YP.rotationDegrees(-23+49*recede-42*approach));
            pose.translate(0,-Spaceflight.SEAT_HEIGHT,0);
            LanderView.cabin(g.bufferSource(),pose,net.minecraft.core.Direction.SOUTH,LightTexture.FULL_BRIGHT);
            if (power>0) RocketExhaust.landerJet(pose,g.bufferSource(),t,power,8,ModelPreferences.simpleMachines());
            g.flush();
        } finally {
            pose.popPose();
            Lighting.setupFor3DItems();
        }
    }

    private static void drawVehicle(GuiGraphics g,float t,int w,int h,float landing) {
        float tilt=smooth(phase(t,400,169))-smooth(phase(t,732,144));
        float orbital=smooth(phase(t,523,129)),zoom=smooth(phase(t,755,145));
        float size=h*(.0176f+.011f*orbital+.044f*zoom);
        var pose=g.pose();
        pose.pushPose();
        Lighting.setupForEntityInInventory();
        try {
            pose.translate(w*(.5-.075*tilt),h*(.49+.13*landing),150);
            pose.last().pose().scale(1,1,.15f);
            pose.scale(size,-size,size);
            float turn=from.orbit>to.orbit?69+11*(1-smooth(phase(t,550,180))):69;
            pose.mulPose(Axis.ZP.rotationDegrees(-turn*tilt));
            pose.mulPose(Axis.XP.rotationDegrees(9+5*zoom));
            pose.mulPose(Axis.YP.rotationDegrees(-25+46*phase(t,400,600)));
            pose.translate(0,-21-6*orbital-5*zoom,0);
            var f=new RocketVisuals.Frame(pose,g.bufferSource(),ModelPreferences.simpleMachines(),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            if (t<508) for (int i=-1;i<=1;i+=2) {
                float v=phase(t,452,56);
                pose.pushPose();
                pose.translate(i*10*v,-48*v*v,0);
                pose.mulPose(Axis.ZP.rotationDegrees(i*12*v));
                RocketVisuals.stage(f,i<0?1:2);
                pose.popPose();
            }
            if (t<575) {
                pose.pushPose();
                float v=phase(t,508,67);
                pose.translate(-4*v,-48*v*v,0);
                RocketVisuals.stage(f,0);
                pose.popPose();
            }
            if (t<702) {
                pose.pushPose();
                float v=phase(t,635,67);
                pose.translate(0,-43*v*v,0);
                RocketVisuals.stage(f,3);
                pose.popPose();
            }
            if (t<Spaceflight.LANDING) {
                pose.pushPose();
                float v=phase(t,784,56);
                pose.translate(-4*v,-27*v*v,0);
                RocketVisuals.stage(f,4);
                pose.popPose();
            }
            RocketVisuals.stage(f,5);
            if (t<639) for (int i=-1;i<=1;i+=2) {
                float v=phase(t,572,67);
                pose.pushPose();
                pose.translate(i*38*v,-14*v*v,0);
                pose.translate(0,30,0);
                pose.mulPose(Axis.ZP.rotationDegrees(-i*72*v));
                pose.translate(0,-30,0);
                if (i<0) pose.mulPose(Axis.YP.rotationDegrees(180));
                f.part("fairing");
                pose.popPose();
            }
            RocketExhaust.cruise(pose,g.bufferSource(),t,f.simple());
            g.flush();
        } finally {
            pose.popPose();
            Lighting.setupFor3DItems();
        }
    }
}
