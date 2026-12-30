package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import static cn.miststar.weather.WeatherKind.*;

/** Actual world-space volumes. The camera only supplies the origin of the render coordinates. */
final class GroundStorm {
    private static final int ROOF_WIDTH=72,ROOF_DEPTH=48;
    private static GroundStorm incoming,outgoing;
    private static long switched;
    private final WeatherPhysics.Track path;
    private final int[] roofs=new int[ROOF_WIDTH*ROOF_DEPTH];
    private float base;
    private long previous=Long.MIN_VALUE;
    private GroundStorm(WeatherPhysics.Track path) { this.path=path; }
    static void clear() { incoming=outgoing=null; }
    static void draw(RenderLevelStageEvent event,WeatherPhysics.Track path) {
        long now=Minecraft.getInstance().level.getGameTime();
        if (incoming==null || !incoming.path.equals(path)) {
            outgoing=incoming!=null && incoming.path.kind()==path.kind() && incoming.previous>=now-1
                    && incoming.path.near(event.getCamera().getBlockPosition(),now,64)?incoming:null;
            incoming=new GroundStorm(path);
            switched=now;
        }
        // 只在接续时短暂显示两条独立轨迹，保持各自的中心和地表高度
        float mix=outgoing==null?1:Mth.clamp((now-switched+event.getPartialTick().getGameTimeDeltaPartialTick(false))/12,0,1);
        if (mix>=1) outgoing=null;
        else outgoing.draw(event,1-mix);
        incoming.draw(event,mix);
    }
    private void draw(RenderLevelStageEvent event,float mix) {
        var w=Minecraft.getInstance().level;
        var eye=event.getCamera().getPosition();
        long now=w.getGameTime();
        float age=now-path.born()+event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (age<0 || age>=WeatherPhysics.LIFE) return;
        var column=path.column(now);
        if (!w.hasChunkAt(column)) return;
        float ground=w.getHeight(Heightmap.Types.MOTION_BLOCKING,column.getX(),column.getZ());
        if (ground<=w.getMinBuildHeight()) return;
        if (previous<now-4) base=ground;
        else if (previous!=now) base=Mth.approach(base,ground,1.35f);
        previous=now;
        float a=mix*WeatherView.strength(path.kind())*Mth.clamp(Math.min(age,WeatherPhysics.LIFE-age)/WeatherPhysics.FADE,0,1);
        if (a<=0) return;
        float light=.38f+.62f*w.getSkyDarken(1);
        var m=new Matrix4f().translate((float)(path.x(age)-eye.x),(float)(base-eye.y)-.15f,(float)(path.z(age)-eye.z));
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        var b=new RoofClip(buffer,w,path.x(age),base-.15f,path.z(age));
        if (path.kind()==SANDSTORM) dust(b,m,age,light,a);
        else if (path.kind()==BLIZZARD) snow(b,m,age,light,a,event.getCamera().getYRot());
        else tornado(b,m,age,light,a);
        var mesh=buffer.build();
        if (mesh!=null) BufferUploader.drawWithShader(mesh);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
    // 用整个四边形投影内最高的屋顶裁下沿，防止长旋臂跨过顶点之间的窄屋檐
    private final class RoofClip {
        private final BufferBuilder buffer;
        private final net.minecraft.client.multiplayer.ClientLevel level;
        private final double cx,cz;
        private final int originX,originZ;
        private final float base;
        private final float[] x=new float[4],y=new float[4],z=new float[4],colors=new float[16];
        private final net.minecraft.core.BlockPos.MutableBlockPos pos=new net.minecraft.core.BlockPos.MutableBlockPos();
        private Matrix4f matrix;
        private int n;
        RoofClip(BufferBuilder buffer,net.minecraft.client.multiplayer.ClientLevel level,double cx,float base,double cz) {
            this.buffer=buffer;
            this.level=level;
            this.cx=cx;
            this.base=base;
            this.cz=cz;
            originX=Mth.floor(cx)-ROOF_WIDTH/2;
            originZ=Mth.floor(cz)-ROOF_DEPTH/2;
            // 前后两道风暴各用自己的数组。仅复用这次绘制的列，下一帧立即反映屋顶变化
            Arrays.fill(roofs,Integer.MIN_VALUE);
        }
        private int roof(int u,int v) {
            int dx=u-originX,dz=v-originZ;
            if (dx<0 || dz<0 || dx>=ROOF_WIDTH || dz>=ROOF_DEPTH) return read(u,v);
            int slot=dx+dz*ROOF_WIDTH;
            int value=roofs[slot];
            if (value==Integer.MIN_VALUE) roofs[slot]=value=read(u,v);
            return value;
        }
        private int read(int u,int v) {
            return level.hasChunkAt(pos.set(u,0,v))?level.getHeight(Heightmap.Types.MOTION_BLOCKING,u,v):Integer.MAX_VALUE;
        }
        RoofClip addVertex(Matrix4f m,float u,float h,float v) {
            matrix=m;
            x[n]=u;
            y[n]=h;
            z[n]=v;
            return this;
        }
        void setColor(float r,float g,float b,float a) {
            int j=n*4;
            colors[j]=r;
            colors[j+1]=g;
            colors[j+2]=b;
            colors[j+3]=a;
            if (++n<4) return;
            n=0;
            float minX=x[0],maxX=x[0],maxY=y[0],minZ=z[0],maxZ=z[0];
            for (int i=1;i<4;i++) {
                minX=Math.min(minX,x[i]);
                maxX=Math.max(maxX,x[i]);
                maxY=Math.max(maxY,y[i]);
                minZ=Math.min(minZ,z[i]);
                maxZ=Math.max(maxZ,z[i]);
            }
            float floor=level.getMinBuildHeight()-base;
            for (int u=Mth.floor(cx+minX);u<=Mth.floor(cx+maxX);u++)
                for (int v=Mth.floor(cz+minZ);v<=Mth.floor(cz+maxZ);v++) {
                    int height=roof(u,v);
                    if (height==Integer.MAX_VALUE) return;
                    floor=Math.max(floor,height-base);
                    if (floor>=maxY) return;
                }
            for (int i=0;i<4;i++)
                buffer.addVertex(matrix,x[i],Math.max(floor,y[i]),z[i])
                        .setColor(colors[4*i],colors[4*i+1],colors[4*i+2],colors[4*i+3]);
        }
    }

    private static float fract(float v) { return v-Mth.floor(v); }
    private static void tornado(RoofClip b,Matrix4f m,float t,float lit,float fade) {
        float height=48;
        for (int arm=0;arm<10;arm++) {
            float phase=arm*2.4f+t*.107f;
            for (int i=0;i<80;i++) {
                for (int j=0;j<4;j++) {
                    float f=(i+(j==1 || j==2?1:0))/80f;
                    float y=height*f;
                    float a=phase+f*31;
                    float r=1.45f+f*f*9;
                    r+=Mth.sin(a*2+arm+t*.037f)*.38f+arm*.087f;
                    float sway=4*f*Mth.sin(3*f+t*.035f);
                    float width=3.2f+f*3.2f;
                    float shade=.66f+.18f*Mth.cos(a)+.09f*Mth.sin(i*.37f+arm+t*.14f);
                    float alpha=fade*(1-f*f)*.31f*(j>=2?.04f:1);
                    float c=lit*shade;
                    b.addVertex(m,r*Mth.cos(a)+sway,y+(j>=2?width:0),r*Mth.sin(a))
                            .setColor(c*.41f,c*.5f,c*.55f,alpha);
                }
            }
        }
        grains(b,m,t,lit,fade,true,48);
    }

    // Wind-blown powder rises in ragged spirals, then spills downwind in low plumes.
    private static void snow(RoofClip b,Matrix4f m,float t,float lit,float fade,float yaw) {
        float rightX=Mth.cos(yaw*Mth.DEG_TO_RAD),rightZ=Mth.sin(yaw*Mth.DEG_TO_RAD);
        for (int i=0;i<240;i++) {
            float seed=i*2.39996f, u=fract(i*.618034f+t*(.009f+.002f*Mth.sin(i)));
            float angle=seed+u*14+t*.044f;
            float r=1.25f+u*3.9f+Mth.sin(angle*3+t*.079f)*.61f+fract(i*.37f)*1.65f;
            float loft=13+3*Mth.sin(seed);
            float x=Mth.cos(angle)*r+u*u*4+1.4f*Mth.sin(u*4+t*.05f);
            float y=u*u*loft;
            float z=Mth.sin(angle)*r;
            float c=lit*(.73f+.23f*Mth.cos(angle)+.04f*Mth.sin(seed*3));
            float alpha=fade*.38f*(1-u*u)*Math.min(u*14,1);
            float width=1.5f+u*1.8f;
            // Soft edges in all directions without a texture or a particle entity.
            for (int edge=0;edge<6;edge++) {
                b.addVertex(m,x,y,z).setColor(c*.87f,c*.94f,c,alpha);
                for (int j=0;j<3;j++) {
                    float a=(edge+j*.5f)*Mth.TWO_PI/6+seed;
                    float d=width*Mth.cos(a);
                    b.addVertex(m,x+d*rightX,y+width*.72f*Mth.sin(a)+d*.22f,z+d*rightZ)
                            .setColor(c*.87f,c*.94f,c,0f);
                }
            }
        }
        grains(b,m,t,lit,fade,false,16);
    }
    private static void grains(RoofClip b,Matrix4f m,float t,float lit,float fade,boolean tall,float height) {
        for (int i=0;i<420;i++) {
            float k=fract(i*.33731f+t*(tall?.011f:.018f));
            float theta=i*2.39996f+t*(.165f+.049f*Mth.sin(i));
            float h=height*k*k;
            float r=1.18f+(tall?8:4)*k*k+fract(i*.71429f)*2.9f;
            float x=r*Mth.cos(theta),z=r*Mth.sin(theta);
            float size=.023f+fract(i*.431f)*(tall?.13f:.09f);
            float c=lit*(tall?.49f:.99f);
            float alpha=fade*(1-k*k)*.87f;
            for (int v=0;v<4;v++) {
                float d=(v==1 || v==2?1:-1)*size;
                b.addVertex(m,x-d*Mth.sin(theta)*2.3f,h+(v<2?0:size)+d*.62f,z+d*Mth.cos(theta)*2.3f)
                        .setColor(c,tall?c*.93f:c,tall?c*.73f:c,alpha);
            }
        }
    }
    private static void dust(RoofClip b,Matrix4f m,float t,float light,float fade) {
        // A broad, scalloped, advancing front. Ground and crest travel at different speeds.
        for (int layer=0;layer<13;layer++) for (int i=-35;i<35;i++) {
            for (int v=0;v<4;v++) {
                float x=i+(v==1 || v==2?1:0);
                float lump=Mth.sin(x*.29f+.034f*t)+.46f*Mth.sin(x*.78f-layer*.2f+.063f*t);
                float z=layer*.71f-x*.26f+lump*2;
                float h=v<2?-6:5+layer*.66f+2*lump;
                float shade=light*(.65f+.11f*lump+.05f*Mth.sin(x*.9f-layer+.12f*t));
                b.addVertex(m,x,h,z).setColor(shade,shade*.61f,shade*.28f,fade*(1-Math.abs(x)/36)*(v<2?.57f:.06f));
            }
        }
    }
}
