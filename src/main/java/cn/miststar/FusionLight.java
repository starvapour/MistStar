package cn.miststar;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

// 反应腔以机头为原点。与整机共用 32 单位一格的坐标，点火时间由核心同步。
final class FusionLight {
    private static final RenderType PLASMA=RenderType.create("miststar_plasma",
            DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,32768,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .createCompositeState(false));
    private static final int N=32;
    private static final float TURN=Mth.TWO_PI;
    private static final float[] X=new float[N],Z=new float[N];
    static {
        for (int i=0;i<N;i++) {
            X[i]=Mth.cos(TURN*i/N);
            Z[i]=Mth.sin(TURN*i/N);
        }
    }

    static void draw(PoseStack pose,MultiBufferSource buffers,Direction face,double ticks) {
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
        pose.scale(1/32f,1/32f,1/32f);
        pose.translate(-32,83,-64);
        float age=(float)Math.max(0,ticks);
        float t=TURN*(float)(ticks%240)/240;
        float growth=smooth((age-5)/17);
        float radius=age<5?0:2.3f+15.6f*growth+2.4f*Mth.sin(growth*Mth.PI)+.4f*Mth.sin(t*5);
        if (radius>0) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(t));
            ball(pose.last(),buffers.getBuffer(PLASMA),t,radius);
            corona(pose,buffers.getBuffer(VeinEmission.FILAMENTS),t,radius);
            pose.popPose();
        }
        if (age<24) {
            var out=buffers.getBuffer(VeinEmission.FILAMENTS);
            float reach=smooth(age/5);
            float power=(.35f+.65f*reach)*(1-smooth((age-14)/10));
            for (int i=0;i<4;i++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotation((i+.5f)*Mth.HALF_PI));
                ray(pose.last(),out,33.94f,reach,power);
                pose.popPose();
            }
            for (int sign=-1;sign<=1;sign+=2) {
                pose.pushPose();
                pose.mulPose(Axis.XP.rotation(sign*Mth.HALF_PI));
                ray(pose.last(),out,26,reach,power);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private static float smooth(float x) {
        x=Mth.clamp(x,0,1);
        return x*x*(3-2*x);
    }

    // 相邻纬圈共用采样点，避免经线接缝。热斑随不同纬度的环流错开。
    private static void ball(PoseStack.Pose pose,VertexConsumer out,float t,float radius) {
        float[] r=new float[2*N];
        int[] colors=new int[2*N];
        float lastY=0;
        for (int j=0;j<=N/2;j++) {
            int row=(j&1)*N,prev=N-row;
            float theta=TURN*j/N-Mth.HALF_PI;
            float h=Mth.sin(theta),width=Mth.cos(theta);
            float y=h*radius;
            for (int i=0;i<N;i++) {
                float a=TURN*i/N;
                float curl=Mth.sin(3*a+t*2+4*h)*width;
                float wave=Mth.sin(12*h+t*3+2*curl);
                float filaments=Mth.cos(7*a-2*t+3*wave)*width;
                float heat=smooth(.64f+.26f*wave+.32f*filaments+.22f*curl);
                r[row+i]=width*radius*(1+.038f*curl+.025f*filaments);
                colors[row+i]=0xffff0000|((int)(89+166*heat)<<8)|(int)(20+186*heat*heat);
            }
            if (j>0) for (int i=0;i<N;i++) {
                int k=(i+1)%N;
                out.addVertex(pose,X[i]*r[prev+i],lastY,Z[i]*r[prev+i]).setColor(colors[prev+i]);
                out.addVertex(pose,X[i]*r[row+i],y,Z[i]*r[row+i]).setColor(colors[row+i]);
                out.addVertex(pose,X[k]*r[row+k],y,Z[k]*r[row+k]).setColor(colors[row+k]);
                out.addVertex(pose,X[k]*r[prev+k],lastY,Z[k]*r[prev+k]).setColor(colors[prev+k]);
            }
            lastY=y;
        }
    }

    private static void corona(PoseStack pose,VertexConsumer out,float t,float radius) {
        for (int j=0;j<7;j++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(j*2.4f));
            pose.mulPose(Axis.XP.rotation(j*.43f+.18f*Mth.sin(2*t+j)));
            var frame=pose.last();
            float last=0,lastY=0;
            float phase=j%2==0?t:-t;
            for (int i=0;i<=N;i++) {
                int k=i%N;
                float a=TURN*k/N;
                float y=radius*.14f*Mth.sin(3*a+phase+j);
                float sweep=Mth.sin(2*a-3*phase+j)+.38f*Mth.cos(5*a+2*phase);
                float mid=radius*(1.025f+.077f*sweep);
                if (i>0) {
                    float u0=(i-1f)/N+phase/TURN,u1=i/(float)N+phase/TURN;
                    float edge=radius*.20f;
                    flare(frame,out,i-1,last-edge,lastY,u0,0);
                    flare(frame,out,i-1,last+edge,lastY,u0,.5f);
                    flare(frame,out,k,mid+edge,y,u1,.5f);
                    flare(frame,out,k,mid-edge,y,u1,0);
                }
                last=mid;
                lastY=y;
            }
            pose.popPose();
        }
    }

    private static void flare(PoseStack.Pose pose,VertexConsumer out,int k,float r,float y,float u,float v) {
        out.addVertex(pose,X[k]*r,y,Z[k]*r).setUv(u,v).setColor(0xffff7821);
    }

    // 两组正交的光束截面固定在透镜上，光心和辉光共用出射点。
    private static void ray(PoseStack.Pose pose,VertexConsumer out,float distance,float reach,float power) {
        float end=distance*(1-reach);
        for (int i=0;i<4;i++) {
            float w=i<2?1.4f:5;
            float x=i%2==0?w:0,y=w-x;
            int color=((int)(255*power)<<24)|(i<2?0xd8ffff:0x419bff);
            out.addVertex(pose,-x,-y,distance).setUv(.75f,.5f).setColor(color);
            out.addVertex(pose,x,y,distance).setUv(.75f,1).setColor(color);
            out.addVertex(pose,x,y,end).setUv(.75f,1).setColor(color);
            out.addVertex(pose,-x,-y,end).setUv(.75f,.5f).setColor(color);
        }
    }
}
