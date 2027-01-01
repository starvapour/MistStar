package cn.miststar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

public final class RocketLaunchView {
    public record Shot(Vec3 eye,float yaw,float pitch) {}
    private static final int[] ANGLES={-17,-33,-48,-160,-144,-130,14,160,36,135};
    private static int tracked=-1,angle,controlsY;
    private static long checked;
    private static boolean released,useReleased,suppressUse;

    static void register() {
        var bus=NeoForge.EVENT_BUS;
        bus.addListener((ClientTickEvent.Post e)->input());
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e)->{
            reset();
            suppressUse=false;
        });
        bus.addListener((InputEvent.InteractionKeyMappingTriggered e)->{
            if (!e.isUseItem()) return;
            var seat=aboard();
            if (seat==null && !suppressUse) return;
            // 离舱按键也会触发原版主副手交互，松开按键后再恢复原版交互。
            e.setSwingHand(false);
            e.setCanceled(true);
            if (seat!=null) exit(seat);
        });
        bus.addListener((RenderPlayerEvent.Pre e)->{
            if (e.getEntity().getVehicle() instanceof Spaceflight.Seat seat && !seat.hatch()) e.setCanceled(true);
        });
        bus.addListener((RenderHandEvent e)->{
            if (aboard()!=null) e.setCanceled(true);
        });
        bus.addListener((ViewportEvent.ComputeFov e)->{
            if (!e.usedConfiguredFov()) return;
            var seat=aboard();
            if (seat!=null) e.setFOV(seat.descent()>=0 || seat.returning()?60:Math.toDegrees(2*Math.atan(27/distance())));
        });
        bus.addListener((RenderGuiLayerEvent.Pre e)->{
            var id=e.getName();
            if ((id.equals(VanillaGuiLayers.CROSSHAIR) || id.equals(VanillaGuiLayers.JUMP_METER)
                    || id.equals(VanillaGuiLayers.HOTBAR) || id.equals(VanillaGuiLayers.EXPERIENCE_BAR)
                    || id.equals(VanillaGuiLayers.EXPERIENCE_LEVEL) || id.equals(VanillaGuiLayers.SELECTED_ITEM_NAME))
                    && aboard()!=null) e.setCanceled(true);
        });
    }

    private static Spaceflight.Seat aboard() {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        return p!=null && mc.getCameraEntity()==p && p.isAlive()
                && p.getVehicle() instanceof Spaceflight.Seat s && !s.hatch()?s:null;
    }

    private static void reset() {
        tracked=-1;
        angle=0;
        checked=0;
        released=false;
        useReleased=false;
        controlsY=0;
    }

    private static void exit(Spaceflight.Seat seat) {
        var mc=Minecraft.getInstance();
        if (!useReleased || suppressUse || tracked!=seat.getId() || seat.descent()<Spaceflight.DESCENT
                || mc.screen!=null || mc.isPaused()) return;
        useReleased=false;
        suppressUse=true;
        Spaceflight.exit(seat);
    }

    private static void input() {
        var mc=Minecraft.getInstance();
        boolean use=mc.options.keyUse.isDown();
        if (!use) suppressUse=false;
        var seat=aboard();
        if (seat==null) {
            if (tracked!=-1) reset();
            return;
        }
        if (tracked!=seat.getId()) {
            reset();
            tracked=seat.getId();
        }
        if (mc.screen!=null || mc.isPaused()) {
            released=useReleased=false;
            return;
        }
        if (seat.descent()>=Spaceflight.DESCENT) {
            released=false;
            if (!use) useReleased=true;
            else exit(seat);
            return;
        }
        useReleased=false;
        if (seat.descent()>=0 || !seat.pilot() || !(seat.returning()?seat.returnTime()==-2:seat.waiting())) {
            released=false;
            return;
        }
        // 登舱时若仍按住跳跃键，必须先松开再确认
        if (!mc.options.keyJump.isDown()) released=true;
        else if (released && seat.tickCount>=5) {
            released=false;
            Spaceflight.ignite(seat);
        }
    }

    private static double distance() {
        return Math.clamp(Minecraft.getInstance().options.getEffectiveRenderDistance()*12.5,25,40);
    }

    private static Vec3 eye(Spaceflight.Seat seat,Vec3 target,int choice,double distance,double rise,double turn) {
        var front=seat.front();
        if (choice>=2*ANGLES.length) {
            // 四面都受阻时，着陆点正上方仍有降落所需的净空。
            double length=Math.hypot(distance,rise);
            distance=1.8;
            rise=Math.sqrt(length*length-distance*distance);
        } else if (choice>=ANGLES.length) {
            // 紧邻高墙时从斜上方越过障碍，保持镜头到舱体的距离。
            rise=Math.hypot(distance,rise)*.8;
            distance=rise*.75;
        }
        double theta=Math.toRadians(ANGLES[choice%ANGLES.length]+turn);
        double ahead=distance*Math.cos(theta),side=distance*Math.sin(theta);
        return target.add(front.getStepX()*ahead+front.getStepZ()*side,rise,
                front.getStepZ()*ahead-front.getStepX()*side);
    }

    private static boolean clear(Spaceflight.Seat seat,Vec3 from,Vec3 to) {
        var ray=new ClipContext(from,to,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,seat);
        return seat.level().clip(ray).getType()==HitResult.Type.MISS;
    }

    // 乘员本地与相机按同一份阶段包插值，旁观者直接读取起飞台同步的时间戳
    static float time(RocketCore pad,float partial) {
        var seat=aboard();
        if (seat!=null && seat.descent()<0 && !seat.returning()
                && seat.center().equals(pad.center()) && seat.front()==pad.facing()) {
            float t=RocketVisualFlight.elapsed(partial);
            if (t>=0 && t<Spaceflight.ORBIT) return t;
        }
        int tick=pad.flightTime();
        return tick<0?-1:tick+partial;
    }

    public static Shot shot(Entity viewer,float partial) {
        var seat=aboard();
        if (seat==null || viewer!=Minecraft.getInstance().player) return null;
        if (seat.descent()>=0 || seat.returning()) return lander(seat,partial);
        var base=seat.center();
        float tick=RocketVisualFlight.elapsed(partial);
        if (tick>=Spaceflight.ORBIT) return null;
        double lift=Spaceflight.lift(tick,base.getY(),seat.level().getMaxBuildHeight());
        double v=Math.clamp((tick-Spaceflight.IGNITION)/(Spaceflight.ORBIT-Spaceflight.IGNITION),0,1);
        double ascent=v*v*(3-2*v);
        var target=Vec3.atBottomCenterOf(base).add(0,lift+21.5-3*ascent,0);
        double range=distance(),ratio=range/40;
        double rise=(5.5-3.5*ascent)*ratio*ratio,turn=9*ascent;
        return track(seat,target,range,rise,turn,-16,16,false);
    }

    private static Shot lander(Spaceflight.Seat seat,float partial) {
        boolean descending=seat.descent()>=0;
        int tick=descending?seat.descent():seat.returnTime();
        if (!descending && tick>=Spaceflight.ORBIT) return null;
        // 与 LevelRenderer 绘制座位用相同的上一帧坐标。落脚块只用于计算尾焰离地余量。
        double p=seat.tickCount==0?1:partial;
        var floor=new Vec3(Mth.lerp(p,seat.xOld,seat.getX()),
                Mth.lerp(p,seat.yOld,seat.getY())-Spaceflight.SEAT_HEIGHT,Mth.lerp(p,seat.zOld,seat.getZ()));
        float open=descending && tick<Spaceflight.DESCENT && Planets.observer(seat.level())!=Orbits.SHUANGLIN
                ?Spaceflight.chute(tick,partial):0;
        // 伞绳先拉直、伞裙后展开，镜头跟随 LanderView 的吊索高度，收伞时回推到舱门。
        double canopy=1-(1-open)*(1-open)*(1-open);
        float power=descending?(tick<Spaceflight.DESCENT?Spaceflight.brake(tick,partial):0)
                :tick>=Spaceflight.IGNITION?RocketExhaust.thrust(tick+partial):0;
        double jet=Math.min(5.4*power,Math.max(0,floor.y-seat.center().getY()));
        double focus=2+5.3*canopy-.5*jet*(1-canopy);
        var target=floor.add(0,focus,0);
        double range=9.6+8.9*canopy+.22*jet*(1-canopy);
        return track(seat,target,range,2.2+.8*canopy,0,.4-focus,3.8+10.55*canopy-focus,true);
    }

    private static Shot track(Spaceflight.Seat seat,Vec3 target,double range,double rise,double turn,
                              double bottom,double top,boolean capsule) {
        var eye=eye(seat,target,angle,range,rise,turn);
        // 只在乘员所在客户端检查镜头遮挡，优先保留当前方位，避开塔架和邻近建筑
        long now=seat.level().getGameTime();
        if (now>=checked) {
            checked=now+(capsule?2:5);
            int count=capsule?2*ANGLES.length:ANGLES.length;
            int selected=capsule?count:angle;
            boolean placed=capsule && (seat.descent()>=Spaceflight.DESCENT
                    || seat.descent()<0 && seat.returnTime()<=Spaceflight.IGNITION);
            for (int i=0;i<count;i++) {
                int candidate=(angle+i)%ANGLES.length;
                if (i>=ANGLES.length) candidate+=ANGLES.length;
                var alternate=candidate==angle?eye:eye(seat,target,candidate,range,rise,turn);
                var point=target;
                if (placed) {
                    // 落地后着陆舱是实体方块，射线在靠镜头的舱壁截止，避免把舱本身当成障碍。
                    double x=alternate.x-target.x,z=alternate.z-target.z;
                    double scale=(LanderShape.RADIUS+.51)/Math.max(Math.abs(x),Math.abs(z));
                    point=target.add(x*scale,0,z*scale);
                }
                if (!clear(seat,alternate,point) || !clear(seat,alternate,point.add(0,bottom,0))
                        || !clear(seat,alternate,point.add(0,top,0))) continue;
                selected=candidate;
                eye=alternate;
                break;
            }
            if (capsule && selected==count) eye=eye(seat,target,selected,range,rise,turn);
            angle=selected;
        }
        var path=target.subtract(eye);
        return new Shot(eye,(float)Math.toDegrees(Math.atan2(-path.x,path.z)),
                (float)Math.toDegrees(Math.atan2(-path.y,path.horizontalDistance())));
    }

    // BiomeHud 把扫描条、环境和氧气余量面板的实际下沿传给乘员提示。
    static boolean reserve(int y) {
        controlsY=aboard()==null?0:y;
        return controlsY>0;
    }

    static void controls(GuiGraphics g,float tick) {
        var mc=Minecraft.getInstance();
        if (mc.screen!=null || mc.options.hideGui || mc.player==null || !mc.player.isAlive()) return;
        var seat=aboard();
        boolean descending=seat!=null && seat.descent()>=0;
        boolean orbit=!descending && tick>=Spaceflight.ORBIT;
        if (!orbit && seat==null) return;
        boolean landed=descending && seat.descent()>=Spaceflight.DESCENT;
        var leave=mc.options.keyShift.getTranslatedKeyMessage();
        Component action;
        if (descending) {
            action=Rocket.text(landed?"camera.landed":"camera.exit_hint",mc.options.keyUse.getTranslatedKeyMessage());
        } else if (orbit) action=Rocket.text("camera.skip",leave);
        else if (tick>=Spaceflight.IGNITION) action=Rocket.text("camera.orbit_hint",leave);
        else if (tick>=0) action=Rocket.text(seat.pilot()?"camera.abort":"camera.leave",leave);
        else if (!seat.pilot()) action=Rocket.text("camera.passenger",leave);
        else action=Rocket.text(seat.returning()?"camera.return":"camera.pilot",mc.options.keyJump.getTranslatedKeyMessage(),leave);

        var title=orbit?Rocket.text("camera.orbit"):descending || seat.returning()
                ?Rocket.block(Rocket.LANDER).getName():Rocket.text("camera.rocket");
        int accent=landed?0xff71efab:!descending && tick>=0 && tick<Spaceflight.IGNITION?0xffffbe58:0xff77e1fa;
        // 星际航段的航线栏高 25，世界中的提示沿用投影的定位、字形缩放与配色。
        int y=Math.max(controlsY,orbit?31:ScannerView.active()?29:6);
        int gui=(int)mc.getWindow().getGuiScale();
        float scale=gui>=3?Math.round(gui*.8f)/(float)gui:1f;
        int width=Math.clamp((int)(g.guiWidth()*.36f/scale),138,186);
        var font=mc.font;
        var names=font.split(title,width-16);
        var keys=font.split(action,width-16);
        int height=14+11*(names.size()+keys.size());
        scale=FactoryProjection.fitScale(g,y,height,scale);
        if (scale<=0) return;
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
        for (var line:keys) {
            g.drawString(font,line,8,row,0xffb2cedb,false);
            row+=11;
        }
        pose.popPose();
    }

    static void hud(GuiGraphics g,float tick) {
        var mc=Minecraft.getInstance();
        var seat=aboard();
        if (seat==null || mc.options.hideGui) return;
        boolean descending=seat.descent()>=0;
        if (!descending && seat.returning()) tick=seat.returnTime();
        if (!descending && tick>=Spaceflight.ORBIT) return;
        boolean waiting=!descending && tick<0;
        int w=g.guiWidth(),h=g.guiHeight();
        int seconds=Mth.ceil((Spaceflight.IGNITION-tick)/20);
        boolean countdown=!descending && !waiting && tick<Spaceflight.IGNITION;
        Component line=descending?Rocket.text(seat.descent()>=Spaceflight.DESCENT?"camera.grounded":"camera.descent")
                :waiting?Rocket.text("camera.ready"):countdown?Rocket.text("camera.countdown",seconds):Rocket.text("camera.ascent");
        int tint=countdown && seconds<=3?0xffffbe58:0xff92ecff;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(0,0,330);
        controls(g,tick);
        g.fill(0,h-25,w,h,0xe3071323);
        g.fill(0,h-26,w,h-25,0xff32506c);
        if (descending) {
            g.fill(0,h-26,w*seat.descent()/Spaceflight.DESCENT,h-25,tint);
        } else if (!waiting) {
            g.fill(0,h-26,(int)(w*tick/Spaceflight.LANDING),h-25,tint);
            String clock=countdown?"T−"+seconds+"s":"T+"+(int)((tick-Spaceflight.IGNITION)/20)+"s";
            g.drawString(mc.font,clock,w-10-mc.font.width(clock),h-16,tint);
        }
        int available=w-(waiting || descending?20:78);
        float size=Math.min(1f,available/(float)Math.max(1,mc.font.width(line)));
        pose.translate(10,h-12-4*size,0);
        pose.scale(size,size,1);
        g.drawString(mc.font,line,0,0,tint);
        pose.popPose();
    }
}
