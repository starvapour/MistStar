package cn.miststar;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.state.BlockState;

// 由方块实体渲染器复用，管段只保存传输记录，不为每帧、每条支路分配网格
final class ConduitSignal {
    static final RenderType CORE=layer(false),GLOW=layer(true);
    private static final int STEPS=8;
    private static final float[] SPLIT={0,0,.70f,.89f,.62f,.78f,.30f,0,0};
    private final Point[] arc=new Point[(STEPS+1)*6];
    private final float[] center=new float[3];

    ConduitSignal() {
        for (int i=0;i<arc.length;i++) arc[i]=new Point();
    }

    private static RenderType layer(boolean glow) {
        var state=RenderType.CompositeState.builder()
                .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader));
        if (glow) state.setWriteMaskState(RenderStateShard.COLOR_WRITE)
                .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY);
        return RenderType.create(glow?"miststar_signal_glow":"miststar_signal_core",
                DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,131072,state.createCompositeState(false));
    }

    boolean render(ConduitPulse pulse,ConduitEntity pipe,BlockState body,float partial,
                   PoseStack.Pose pose,MultiBufferSource buffers,boolean compact) {
        double time=pipe.getLevel().getGameTime()+(double)partial;
        int mask=pulse.mask(pipe,body,time);
        if (Integer.bitCount(mask)<2) return false;
        float fade=pulse.fade(mask,time);
        if (pipe.pipe().kind==Conduits.Kind.COMPUTE) {
            fiber(pulse,mask,time,fade,pose,buffers,compact);
        } else {
            var matrix=pose.pose();
            float x=matrix.m30(),y=matrix.m31(),z=matrix.m32();
            float distance=x*x+y*y+z*z;
            int steps=compact?1:distance<64?8:distance<256?4:2;
            electricity(pulse,pipe,mask,time,fade,steps,pose,buffers);
        }
        return true;
    }

    // 轴顺序和 Direction 的三对相反方向一致。任意两条臂共用同一个三维接点。
    private static float coordinate(ConduitGlass.Lane corner,int axis) {
        if (corner==null) return .5f;
        int sign=axis==0?corner.y():axis==1?corner.z():corner.x();
        return .5f+sign*(3.625f/32);
    }

    private void center(ConduitGlass.Lane lane) {
        for (int i=0;i<3;i++) center[i]=coordinate(lane,i);
    }

    // 算力只表示在线状态。单管居中、复合管走角落，全线一根光芯，同一节拍。
    private void fiber(ConduitPulse pulse,int mask,double time,float fade,PoseStack.Pose pose,MultiBufferSource buffers,boolean compact) {
        float breath=.5f-.5f*(float)Math.cos((time%44)*Math.PI/22);
        int color=0xff000000|(int)((174+74*breath)*fade)<<16|(int)((118+107*breath)*fade)<<8|(int)(255*fade);
        int glow=(int)((41+54*breath)*fade)<<24|0x852aff;
        center(pulse.corner);
        for (int layer=0;layer<(compact?1:2);layer++) {
            var out=buffers.getBuffer(layer==0?CORE:GLOW);
            float width=(layer==0?.0105f:.022f)*fade;
            float radius=pulse.corner==null?width:width*.69f;
            int tint=layer==0?color:glow;
            if (pulse.straight(mask)) {
                int axis=Integer.numberOfTrailingZeros(mask)>>1;
                float u=center[(axis+1)%3],v=center[(axis+2)%3];
                tube(pose,out,axis,0,u,v,radius,tint,1,u,v,radius,tint);
                continue;
            }
            hub(pose,out,mask,radius,tint);
            for (int bits=mask;bits!=0;bits&=bits-1) {
                int side=Integer.numberOfTrailingZeros(bits),axis=side>>1;
                int u=(axis+1)%3,v=(axis+2)%3;
                var target=pulse.target(side);
                float endU=coordinate(target,u),endV=coordinate(target,v);
                float endRadius=target==null?width:width*.69f;
                if ((side&1)==0) {
                    tube(pose,out,axis,0,endU,endV,endRadius,tint,center[axis]-radius,center[u],center[v],radius,tint);
                } else {
                    tube(pose,out,axis,center[axis]+radius,center[u],center[v],radius,tint,1,endU,endV,endRadius,tint);
                }
            }
        }
    }

    private void electricity(ConduitPulse pulse,ConduitEntity pipe,int mask,double time,float fade,int steps,
                             PoseStack.Pose pose,MultiBufferSource buffers) {
        center(pulse.corner);
        var pos=pipe.getBlockPos();
        int seed=pos.getX()*7349+pos.getY()*9127+pos.getZ()*4357;
        float power=0;
        for (int i=0;i<6;i++) if ((mask&1<<i)!=0) power=Math.max(power,pulse.power(i));
        boolean solo=pulse.corner==null;
        float peak=peak(-time*.158);
        float radius=(solo?.0073f:.0045f)*(.52f+.28f*power+.42f*peak)*fade;
        float value=brightness(power,peak,noise(seed,time*.39))*fade;
        for (int bits=mask;bits!=0;bits&=bits-1) {
            int side=Integer.numberOfTrailingZeros(bits);
            sample(pulse,side,seed+side*47,time,fade,steps,radius,value);
        }
        // 复合管每个通道只留一条主弧。单管靠近时才画电弧分叉。
        int layers=steps==8?3:steps==4?2:1;
        for (int layer=0;layer<layers;layer++) {
            var out=buffers.getBuffer(layer==0?CORE:GLOW);
            float scale=layer==0?1:layer==1?2.5f:solo?5.6f:3.75f;
            hub(pose,out,mask,radius*scale,color(layer,value));
            for (int bits=mask;bits!=0;bits&=bits-1) {
                int side=Integer.numberOfTrailingZeros(bits);
                int first=side*(STEPS+1);
                boolean negative=(side&1)==0;
                for (int j=0;j<steps;j++) {
                    Point a=arc[first+j+(negative?1:0)],b=arc[first+j+(negative?0:1)];
                    float x=a.x+(!negative && j==0?radius*scale:0);
                    float end=b.x-(negative && j==0?radius*scale:0);
                    tube(pose,out,side>>1,x,a.u,a.v,a.radius*scale,color(layer,a.brightness),
                            end,b.u,b.v,b.radius*scale,color(layer,b.brightness));
                    if (layer<2 && a.branch+b.branch>.02f)
                        tube(pose,out,side>>1,x,a.bu,a.bv,a.radius*scale*.74f*a.branch,a.forkColor(layer),
                                end,b.bu,b.bv,b.radius*scale*.74f*b.branch,b.forkColor(layer));
                }
            }
        }
    }

    private void sample(ConduitPulse pulse,int side,int seed,double time,float fade,int steps,float radius,float value) {
        int axis=side>>1,u=(axis+1)%3,v=(axis+2)%3,first=side*(STEPS+1);
        float end=side&1;
        float power=pulse.power(side);
        var target=pulse.target(side);
        float targetU=coordinate(target,u),targetV=coordinate(target,v);
        boolean solo=pulse.corner==null;
        float spread=solo?1:.245f;
        float width=solo?.0073f:.0045f;
        float sign=pulse.outward(side)?1:-1;
        double t=time*.39;
        float flicker=solo && steps==STEPS?Math.clamp(.48f+.92f*noise(seed-924,time*.227),0f,1f):0;
        Point origin=arc[first];
        origin.set(center[axis],center[u],center[v],radius,value);
        for (int j=1;j<=steps;j++) {
            float f=j/(float)steps;
            float x=center[axis]+f*(end-center[axis]);
            Point p=arc[first+j];
            // 每条臂占半个电流周期，入臂 -0.5 和出臂 +0.5 相位相同，端面在同一点相接
            float spike=peak(sign*.5*f-time*.158);
            if (j==steps) {
                float boundary=(target==null?.0073f:.0045f)*(.73f+.42f*spike);
                p.set(end,targetU,targetV,boundary*fade,(.45f+.55f*spike)*fade);
                continue;
            }
            int n=seed+j*STEPS/steps;
            float bulge=Math.min(1,Math.min(f,1-f)*4);
            float rough=spread*bulge*(.51f+.49f*power);
            float dy=.026f*noise(n,t)+.022f*(float)Math.sin(6*f-sign*time*.49)+.010f*noise(n>>1,t*.45);
            float dz=.028f*noise(n+331,t*.87)+.015f*(float)Math.sin(4*f-sign*time*.41);
            float r=width*(.52f+.28f*power+.42f*spike);
            p.set(x,center[u]+f*(targetU-center[u])+rough*dy,center[v]+f*(targetV-center[v])+rough*dz,
                    r*fade,brightness(power,spike,noise(n>>1,t))*fade);
            if (flicker>0) {
                float split=SPLIT[j];
                p.branch=split*(.38f+.62f*power)*Math.min(1,flicker+.4f*spike);
                p.bu+=((seed&1)==0?1:-1)*spread*split*(.064f+.015f*noise(n+121,t));
                p.bv+=spread*split*(.029f+.022f*noise(n-56,t));
            }
        }
    }

    private static float peak(double phase) {
        double d=phase-Math.rint(phase);
        return (float)Math.exp(-43*d*d);
    }

    private static float brightness(float power,float spike,float noise) {
        return Math.min(1,.24f+.41f*power+(.35f+.22f*power)*spike+.09f*noise);
    }

    private static float noise(int seed,double t) {
        int frame=(int)Math.floor(t);
        float f=(float)(t-frame);
        f=f*f*(3-2*f);
        return rand(seed,frame)*(1-f)+rand(seed,frame+1)*f;
    }

    private static float rand(int n,int frame) {
        int v=(n*0x7feb352d)^(frame*0x846ca68b);
        v^=v>>>16;
        v*=0x7feb352d;
        v^=v>>>15;
        return v*0x1.0p-31f;
    }

    private static int color(int layer,float value) {
        if (layer==0) {
            int r=(int)(232*value*value),g=(int)(255*Math.sqrt(value)),b=(int)(255*value);
            return 0xff000000|r<<16|g<<8|b;
        }
        return (int)((layer==1?108:39)*value)<<24|(layer==1?0x05ff82:0x07ee71);
    }

    private static final class Point {
        float x,u,v,bu,bv,brightness,radius,branch;

        void set(float x,float u,float v,float radius,float value) {
            this.x=x;
            this.u=bu=u;
            this.v=bv=v;
            this.radius=radius;
            brightness=value;
            branch=0;
        }

        int forkColor(int layer) {
            return color(layer,brightness*(.51f+.49f*branch)*(layer==0?1:branch));
        }
    }

    // 接点只封闭未接通的面。接臂从各自的开口延伸至方块边界，不重画内部截面。
    private void hub(PoseStack.Pose pose,VertexConsumer out,int mask,float r,int tint) {
        for (int i=0;i<6;i++) if ((mask&1<<i)==0) {
            int axis=i>>1;
            float x=center[axis]+((i&1)==0?-r:r),u=center[(axis+1)%3],v=center[(axis+2)%3];
            float d=(i&1)==0?-r:r;
            point(pose,out,axis,x,u-r,v-d,tint);
            point(pose,out,axis,x,u+r,v-d,tint);
            point(pose,out,axis,x,u+r,v+d,tint);
            point(pose,out,axis,x,u-r,v+d,tint);
        }
    }

    // 使用右手局部坐标绘制四面折线，管道转向只需轮换坐标轴
    private static void tube(PoseStack.Pose pose,VertexConsumer out,int axis,
                             float x,float u,float v,float r,int color,
                             float end,float endU,float endV,float endR,int endColor) {
        for (int i=0;i<4;i++) {
            int a=i==0 || i==3?-1:1,b=i<2?-1:1;
            point(pose,out,axis,x,u+a*r,v+b*r,color);
            point(pose,out,axis,x,u-b*r,v+a*r,color);
            point(pose,out,axis,end,endU-b*endR,endV+a*endR,endColor);
            point(pose,out,axis,end,endU+a*endR,endV+b*endR,endColor);
        }
    }

    private static void point(PoseStack.Pose pose,VertexConsumer out,int axis,float x,float u,float v,int color) {
        switch (axis) {
            case 0 -> out.addVertex(pose,v,x,u);
            case 1 -> out.addVertex(pose,u,v,x);
            default -> out.addVertex(pose,x,u,v);
        }
        out.setColor(color);
    }
}
