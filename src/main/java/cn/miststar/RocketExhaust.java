package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;

final class RocketExhaust {
    private record Bell(float x,float y,float z,float radius,float length) {}

    // 位置和口径取各级箭体模型中的喷管下缘，助推器位于两侧
    private static final Bell[] FIRST={
            new Bell(-15/16f,22/16f,9/16f,.78f,10.5f),new Bell(15/16f,22/16f,9/16f,.78f,10.5f),
            new Bell(0,22/16f,-1,.78f,10.5f),new Bell(-61/16f,25/16f,0,.69f,8.8f),
            new Bell(61/16f,25/16f,0,.69f,8.8f)};
    private static final Bell SECOND=new Bell(0,246/16f,0,1.03f,11.5f);
    private static final Bell TRANSFER=new Bell(0,391/16f,0,.79f,8.7f);
    private static final Bell CREW=new Bell(0,4/16f,0,.39f,5.4f);
    private static final RenderType FIRE=NeoForgeRenderTypes.getUnlitTranslucent(
            ResourceLocation.withDefaultNamespace("textures/misc/white.png"));
    private static final Jet DETAIL=new Jet(10,10),SIMPLE=new Jet(6,6);

    private static final java.util.Map<Object,Long> PARTICLE_TICK=new java.util.WeakHashMap<>();

    // 沿用长明火散出余焰的节奏，普通火焰随喷流扩散，每台设备每刻只发射一批
    static void embers(Object source,Level world,Vec3 base,Direction front,boolean lander,float power,double clearance) {
        var mc=Minecraft.getInstance();
        if (power<.08f || !ModelPreferences.animated() || mc.isPaused() || mc.level!=world
                || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(base)>88*88) return;
        long tick=world.getGameTime();
        var last=PARTICLE_TICK.get(source);
        if (last!=null && last==tick) return;
        PARTICLE_TICK.put(source,tick);
        int samples=switch (mc.options.particles().get()) {
            case ALL -> lander?5:3;
            case DECREASED -> 1;
            case MINIMAL -> 0;
        };
        // 下降时火星要继承舱速，避免制动过程中舱体追上自己上一刻喷出的余焰
        double descent=0;
        if (source instanceof Spaceflight.Seat seat && seat.descent()>0) {
            int t=seat.descent(),top=world.getMaxBuildHeight()-20,floor=seat.center().getY();
            boolean air=Planets.observer(world)!=Orbits.SHUANGLIN;
            descent=Spaceflight.altitude(t-1,top,floor,air)-Spaceflight.altitude(t,top,floor,air);
        }
        var random=world.getRandom();
        int fx=front.getStepX(),fz=front.getStepZ();
        for (int i=0;i<(lander?1:FIRST.length);i++) {
            var bell=lander?CREW:FIRST[i];
            double x=base.x+fz*bell.x+fx*bell.z,z=base.z-fx*bell.x+fz*bell.z;
            for (int j=0;j<samples;j++) {
                if (random.nextFloat()>power) continue;
                float a=random.nextFloat()*Mth.TWO_PI;
                boolean core=random.nextInt(3)==0;
                float depth=bell.length*power*(core?.08f:.34f+random.nextFloat()*.62f);
                float spill=(float)Math.max(0,depth-clearance);
                float r=bell.radius*(core?.58f:1.22f)+Math.min(2.9f,spill*.66f);
                double vx=Mth.cos(a),vz=Mth.sin(a);
                double speed=spill>0?.13+.18*random.nextFloat():.035+.08*random.nextFloat();
                var ember=mc.particleEngine.createParticle(core?ParticleTypes.FLAME:ParticleTypes.SMALL_FLAME,
                        x+r*vx,base.y+bell.y-Math.min(depth,clearance)+spill*.052,z+r*vz,0,0,0);
                if (ember==null) continue;
                double vy=spill>0?.03+.06*random.nextFloat():-1.35*descent-.1-.16*random.nextFloat();
                ember.setParticleSpeed(speed*vx,vy,speed*vz);
                ember.setLifetime(6+random.nextInt(5));
            }
        }
    }

    static float thrust(float t) {
        float a=Math.clamp((t-Spaceflight.EXHAUST)/(Spaceflight.IGNITION-Spaceflight.EXHAUST),0f,1f);
        return .07f+.93f*a*a*(3-2*a);
    }

    static void shake(PoseStack pose,float t) {
        float vibration=thrust(t)*Math.clamp((Spaceflight.IGNITION+50-t)/50,0f,1f);
        if (vibration==0) return;
        pose.translate(.023*vibration*Mth.sin(1.39f*t),.014*vibration*Mth.sin(t*1.84f),.022*vibration*Mth.cos(t*1.03f));
        pose.mulPose(Axis.ZP.rotationDegrees(.085f*vibration*Mth.sin(t*.85f)));
        pose.mulPose(Axis.XP.rotationDegrees(.064f*vibration*Mth.cos(t*1.11f)));
    }

    static void launch(PoseStack pose,MultiBufferSource buffers,float t,double lift,boolean simple) {
        pose.pushPose();
        pose.translate(0,lift,0);
        shake(pose,t);
        var jet=simple?SIMPLE:DETAIL;
        var out=buffers.getBuffer(FIRE);
        for (int i=0;i<FIRST.length;i++) {
            var bell=FIRST[i];
            jet.emit(pose.last(),out,bell,i,t,thrust(t),Math.max(.04f,(float)lift+bell.y-1.04f));
        }
        pose.popPose();
    }

    // 飞行画面沿用世界中的喷口坐标，先停机再分离，滑行段不留悬空火焰
    static void cruise(PoseStack pose,MultiBufferSource buffers,float t,boolean simple) {
        var jet=simple?SIMPLE:DETAIL;
        var out=buffers.getBuffer(FIRE);
        if (t<508) {
            for (int i=0;i<FIRST.length;i++) {
                float power=Math.clamp(((i<3?508:452)-t)/4,0f,1f);
                if (power>0) jet.emit(pose.last(),out,FIRST[i],i,t,power,32);
            }
        } else if (t>=522 && t<635) {
            jet.emit(pose.last(),out,SECOND,5,t,window(t,522,635),32);
        } else if (t>=654 && t<764) {
            jet.emit(pose.last(),out,TRANSFER,6,t,window(t,654,764),32);
        }
    }

    private static float window(float t,int start,int stop) {
        return Math.clamp(Math.min(t-start,stop-t)/5,0f,1f);
    }

    static void landerJet(PoseStack pose,MultiBufferSource buffers,float tick,float power,float clearance,boolean simple) {
        (simple?SIMPLE:DETAIL).emit(pose.last(),buffers.getBuffer(FIRE),CREW,7,tick,power,clearance+.22f);
    }

    private static final class Jet {
        private final int sides,rows;
        private final float[] cos,sin,x,y,z;
        private final int[] color;

        Jet(int sides,int rows) {
            this.sides=sides;
            this.rows=rows;
            cos=new float[sides];
            sin=new float[sides];
            for (int i=0;i<sides;i++) {
                cos[i]=Mth.cos(i*Mth.TWO_PI/sides);
                sin[i]=Mth.sin(i*Mth.TWO_PI/sides);
            }
            // 只保留两圈相邻截面，主线程提交完当前喷口后复用
            x=new float[sides*2];
            y=new float[x.length];
            z=new float[x.length];
            color=new int[x.length];
        }

        void emit(PoseStack.Pose frame,VertexConsumer out,Bell bell,int id,float tick,float power,float floor) {
            if (power<=.001f) return;
            float time=ModelPreferences.animated()?tick:0;
            float phase=time+id*7.31f;
            float flicker=.93f+.045f*Mth.sin(phase*1.94f)+.025f*Mth.cos(phase*2.73f);
            float radius=bell.radius*Mth.sqrt(power);
            float length=bell.length*power*flicker;
            // 高温焰芯和较低温的外焰共用喷口，膨胀波沿轴线向下游移动
            skin(frame,out,bell,phase,radius*.69f,length*.72f,floor,true);
            skin(frame,out,bell,phase,radius,length,floor,false);
            int budget=switch (Minecraft.getInstance().options.particles().get()) {
                case ALL -> 26;
                case DECREASED -> 13;
                case MINIMAL -> 3;
            };
            if (this==SIMPLE) budget=Math.min(6,budget);
            for (int i=0;i<budget;i++) spark(frame,out,bell,phase,radius,length,floor,i);
        }

        private void skin(PoseStack.Pose frame,VertexConsumer out,Bell bell,float time,float radius,float length,
                          float floor,boolean core) {
            for (int j=0;j<=rows;j++) {
                float a=(float)j/rows;
                float pulse=Mth.sin(a*22-time*1.41f);
                float shear=a*a;
                float heat=.5f+.5f*pulse;
                float width=radius*(1+.13f*pulse*a+.25f*Mth.sin(a*Mth.PI))*(1-shear);
                float waveX=.26f*radius*shear*Mth.sin(time*1.17f-a*11);
                float waveZ=.22f*radius*shear*Mth.cos(time*1.42f-a*9);
                int base=core?ARGB32.lerp(a,0xfffffce3,0xffffb23f):ARGB32.lerp(a,0xffffca56,0xffd53504);
                int row=(j&1)*sides,prev=sides-row;
                for (int i=0;i<sides;i++) {
                    int v=row+i;
                    float eddy=Mth.sin(i*2.4f+a*12-time*1.55f)*Mth.cos(i*5.3f-a*6+time*.65f);
                    float travel=a*length*(1+.19f*eddy*a);
                    float spread=width*(1+.31f*eddy*a);
                    // 贴近导流板或月面时将剩余动量转向四周，中心束不会穿过地面
                    float spill=Math.max(0,travel-floor);
                    spread+=Math.min(spill*.68f,radius*3.7f);
                    x[v]=bell.x+waveX+spread*cos[i];
                    y[v]=bell.y-Math.min(travel,floor)+Math.min(spill*.15f,radius*.53f)*(.82f+.18f*eddy);
                    z[v]=bell.z+waveZ+spread*sin[i];
                    float brightness=.24f*heat+.13f*(1+eddy);
                    int fire=ARGB32.lerp(brightness,base,core?0xffffffff:0xffffeb8e);
                    float opacity=(core?233:88)*(1-shear)*(.74f+.2f*heat+.13f*eddy);
                    color[v]=ARGB32.color((int)opacity,fire);
                }
                if (j==0) continue;
                for (int i=0;i<sides;i++) {
                    int next=(i+1)%sides;
                    vertex(frame,out,prev+i);
                    vertex(frame,out,row+i);
                    vertex(frame,out,row+next);
                    vertex(frame,out,prev+next);
                }
            }
        }

        private void vertex(PoseStack.Pose frame,VertexConsumer out,int i) {
            point(frame,out,x[i],y[i],z[i],color[i]);
        }

        // 每颗火星按喷口、轨道和出生周期确定初速，拖尾串联前一时刻的位置，不创建世界实体
        private static void spark(PoseStack.Pose frame,VertexConsumer out,Bell bell,float time,float radius,
                                  float length,float floor,int i) {
            float life=8+(i*13%11);
            float cycle=time/life+i*.618034f;
            float age=Mth.frac(cycle);
            float seed=i*2.39996f+Mth.floor(cycle)*1.768f;
            float speed=.88f+.61f*(.5f+.5f*Mth.sin(seed*13.55f));
            float angle=seed+.24f*age;
            float c=Mth.cos(angle),s=Mth.sin(angle);
            float tail=Math.max(0,age-.065f);
            float travel=length*speed*age,previous=length*speed*tail;
            float spill=Math.max(0,travel-floor),trail=Math.max(0,previous-floor);
            float lateral=radius*(.62f+age*(1.2f+.65f*Mth.sin(seed*4.6f)))+.68f*spill;
            float past=radius*(.62f+tail*(1.2f+.65f*Mth.sin(seed*4.6f)))+.68f*trail;
            float x=bell.x+c*lateral,z=bell.z+s*lateral;
            float y=bell.y-Math.min(travel,floor)+spill*(.14f+.11f*Mth.cos(seed));
            float px=bell.x+c*past,pz=bell.z+s*past;
            float py=bell.y-Math.min(previous,floor)+trail*(.14f+.11f*Mth.cos(seed));
            float fade=Mth.sin(age*Mth.PI);
            float r=radius*(.052f+.028f*Mth.cos(seed*3.1f))*fade;
            int hot=ARGB32.color((int)(fade*253),ARGB32.lerp(age,0xfffffadb,0xffff781b));
            int glow=ARGB32.color((int)(fade*193),0xffffa337);
            int dim=ARGB32.color((int)(fade*31),0xffd04b10);
            // 四棱的火星头部和收尖的拖尾从任意观察方向均有体积
            float dx=x-px,dy=y-py,dz=z-pz;
            float inv=r/Mth.sqrt(dx*dx+dy*dy+dz*dz+.000001f);
            float ax=-s*r,ay=0,az=c*r,bx=-c*dy*inv,by=(c*dx+s*dz)*inv,bz=-s*dy*inv;
            float mx=x-.21f*dx,my=y-.21f*dy,mz=z-.21f*dz;
            for (int k=0;k<4;k++) {
                point(frame,out,mx+ax,my+ay,mz+az,glow);
                point(frame,out,x,y,z,hot);
                point(frame,out,mx+bx,my+by,mz+bz,glow);
                point(frame,out,px,py,pz,dim);
                float tmp=ax;
                ax=bx;
                bx=-tmp;
                tmp=ay;
                ay=by;
                by=-tmp;
                tmp=az;
                az=bz;
                bz=-tmp;
            }
        }

        private static void point(PoseStack.Pose frame,VertexConsumer out,float x,float y,float z,int color) {
            out.addVertex(frame,x,y,z).setColor(color).setUv(.5f,.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(frame,0,1,0);
        }
    }
}
