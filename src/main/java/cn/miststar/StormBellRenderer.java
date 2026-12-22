package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.BellCrownDrifterGeometry.*;

final class StormBellRenderer extends EntityRenderer<StormBell> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private static final ResourceLocation GLOW=ResourceLocation.parse("miststar:textures/entity/bell_crown_drifter_filament_emissive.png");
    private static final int THREADS=11;
    private static final class Depths {
        final float[] depth=new float[THREADS];
        int last=-100;
        float raisedAt=-100;
        float lift(StormBell bell,float partial) {
            float now=bell.tickCount+partial;
            if (bell.mode()==StormBell.CHARGING) {
                raisedAt=now;
                return Mth.clamp((bell.elapsed()+partial)/24,0,1);
            }
            return Mth.clamp(1-(now-raisedAt)/24,0,1);
        }
        Depths() { Arrays.fill(depth,StormBell.REACH); }
        void update(StormBell bell) {
            if (!bell.isAddedToLevel() || bell.tickCount-last<15) return;
            last=bell.tickCount;
            for (int i=0;i<THREADS;i++) {
                double a=i*Math.PI*2/THREADS+.37;
                var p=BlockPos.containing(bell.getX()+Math.cos(a)*4,bell.getY()+1,bell.getZ()+Math.sin(a)*4);
                if (!bell.level().hasChunkAt(p)) continue;
                int d=0;
                while(d<StormBell.REACH && bell.level().isWaterAt(p.below(d))) d++;
                depth[i]=Math.max(.2f,d-.12f);
            }
        }
    }
    private final Map<StormBell,Depths> beds=new WeakHashMap<>();
    private record Piece(float x,float y,float z,float w,float h,float d,int tile,int tint) {}
    private static final List<Piece> SHELL=build();
    private static List<Piece> build() {
        var pieces=new ArrayList<Piece>();
        // 台阶外壳按交付模型的不同高度截面取样，顶球纹样独立展开
        double[][] rings={{1.15,1.65,1.22,MANTLE},{1.65,2.23,1.75,MANTLE},{2.23,3.92,2.17,MANTLE},
                {3.92,4.97,1.93,MANTLE},{4.8,5.74,1.36,MANTLE},
                {4.55,4.86,4.19,DOME_LIP},{4.86,5.36,4.04,DOME},{5.36,6.01,3.64,DOME},
                {6.01,6.6,3.13,DOME},{6.6,7.03,2.47,DOME},{7.03,7.25,1.65,CROWN_BASE},
                {7.2,7.67,1.15,CROWN},{7.67,8.08,1.53,CROWN},{8.08,9.33,1.81,CROWN_STRIPE_UV},
                {9.33,9.88,1.57,CROWN},{9.88,10.32,1.2,CROWN},{10.32,10.58,.74,CROWN}};
        for (var layer:rings) {
            float bottom=(float)layer[0],top=(float)layer[1],r=(float)layer[2];
            int tile=(int)layer[3];
            int count=tile==CROWN_STRIPE_UV?1:r>3?7:3;
            float step=2*r/count;
            for (int j=0;j<count;j++) {
                float z=-r+step*(j+.5f);
                float x=r*(float)Math.sqrt(1-z*z/(r*r));
                float span=count==1?2*r*.84f:step;
                int shade=tile==DOME_LIP?198:(int)(244-17*Math.abs(z)/r);
                if (bottom<5.36 && r>3 && Math.abs(z)<2.9f) {
                    float w=x-2.4f;
                    for(int sign:new int[]{-1,1}) pieces.add(new Piece(sign*(x-w/2),bottom,z,w,top-bottom,span,tile,shade));
                } else pieces.add(new Piece(0,bottom,z,2*x,top-bottom,span,tile,shade));
            }
        }
        return List.copyOf(pieces);
    }
    StormBellRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(StormBell s) { return SKIN; }

    @Override public void render(StormBell bell,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (bell.isInvisible()) return;
        float time=bell.tickCount+partial;
        float phase=(float)(time*Mth.TWO_PI/(STUDY_CYCLE*20));
        var depth=beds.computeIfAbsent(bell,b->new Depths());
        float up=depth.lift(bell,partial);
        depth.update(bell);
        int overlay=LivingEntityRenderer.getOverlayCoords(bell,0);
        var skin=draw.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        pose.pushPose();
        if (!bell.isAddedToLevel()) pose.translate(0,5.2,0);
        float bob=.15f*Mth.sin(phase);
        pose.pushPose();
        pose.translate(0,bob,0);
        pose.mulPose(Axis.ZP.rotation(.026f*Mth.sin(phase+.45f)));
        var m=pose.last();
        for (var part:SHELL)
            box(m,skin,part.x,part.y,part.z,part.w,part.h,part.d,part.tile,part.tint,light,overlay);
        for (int row=0;row<2;row++) for(int k=0;k<8+row;k++) {
            float angle=Mth.TWO_PI*k/(8+row)+.18f+row*.31f;
            eye(m,skin,2.11f*Mth.cos(angle),2.68f+.89f*row,2.11f*Mth.sin(angle),angle,light,overlay);
        }
        for(int i=0;i<7;i++) {
            float a=Mth.TWO_PI*i/7;
            float x=Mth.cos(a)*1.62f,z=Mth.sin(a)*1.62f,y=2.74f;
            for(int k=1;k<=9;k++) {
                float f=k/9f;
                float shift=f*Mth.sin(phase+i+k*.5f)*.29f*(1-up);
                float r=1.62f+f*(2.34f+1.24f*up)+up*1.7f*Mth.sin(f*Mth.PI);
                float nx=r*Mth.cos(a)-shift*Mth.sin(a),nz=r*Mth.sin(a)+shift*Mth.cos(a);
                float ny=Mth.lerp(up,2.74f-f*(1.82f+.31f*Mth.sin(phase+i)),2.74f+f*f*9.7f);
                segment(pose,skin,x,y,z,nx,ny,nz,.35f-.23f*f,TENDRIL,244,light,overlay);
                x=nx; y=ny; z=nz;
            }
            if (i==0 || i==2 || i==5) eye(m,skin,x,y,z,a,light,overlay);
        }
        pose.popPose();
        var glow=draw.getBuffer(RenderType.eyes(GLOW));
        for(int i=0;i<THREADS;i++) {
            float a=Mth.TWO_PI*i/THREADS+.37f;
            float x=Mth.cos(a),y=1.63f+bob,z=Mth.sin(a);
            float reach=depth.depth[i];
            for(int k=1;k<=9;k++) {
                float f=k/9f;
                float wave=Mth.sin(phase*.87f+2*i-k*.6f);
                float r=1+f*(3.75f+.72f*wave+1.85f*up);
                float nx=r*Mth.cos(a)+.41f*f*wave,nz=r*Mth.sin(a)+.36f*f*Mth.cos(i+phase);
                float ny=1.63f+(.37f-reach)*f;
                float flash=bell.mode()==StormBell.PULSE?1:bell.mode()==StormBell.WARNING?.5f+.5f*Mth.sin(time*.7f+i):0;
                int tint=(int)(126+14*wave+110*flash);
                segment(pose,glow,x,y,z,nx,ny,nz,.129f-.048f*f+.052f*flash,FILAMENT,tint,LightTexture.FULL_BRIGHT,overlay);
                x=nx; y=ny; z=nz;
            }
        }
        pose.popPose();
        super.render(bell,yaw,partial,pose,draw,light);
    }
    private static void eye(PoseStack.Pose p,VertexConsumer out,float x,float y,float z,float a,int l,int o) {
        box(p,out,x,y,z,.36f,.32f,.36f,PIP,230,l,o);
        box(p,out,x+.15f*Mth.cos(a),y+.034f,z+.15f*Mth.sin(a),.24f,.24f,.24f,LENS,254,l,o);
        box(p,out,x+.244f*Mth.cos(a),y+.09f,z+.244f*Mth.sin(a),.14f,.14f,.14f,PUPIL,214,l,o);
    }
    private static void segment(PoseStack pose,VertexConsumer out,float x,float y,float z,float X,float Y,float Z,
                                float w,int tile,int color,int light,int overlay) {
        float dx=X-x,dy=Y-y,dz=Z-z;
        float h=Mth.sqrt(dx*dx+dz*dz);
        pose.pushPose();
        pose.translate(x,y,z);
        pose.mulPose(Axis.YP.rotation((float)Math.atan2(dx,dz)));
        pose.mulPose(Axis.XP.rotation((float)Math.atan2(h,dy)));
        box(pose.last(),out,0,-w*.22f,0,w,Mth.sqrt(h*h+dy*dy)+w*.44f,w,tile,color,light,overlay);
        pose.popPose();
    }
    private static void box(PoseStack.Pose m,VertexConsumer out,float x,float y,float z,float w,float h,float d,
                            int tile,int tint,int light,int overlay) {
        for (int side=0;side<6;side++) {
            int axis=side/2,sign=side%2==0?1:-1;
            int color=tile==FILAMENT?tint:tint*(axis==1?sign>0?255:157:axis==0?216:238)/255;
            boolean stripe=tile==CROWN_STRIPE_UV && axis==2;
            int mat=tile==CROWN_STRIPE_UV?CROWN:tile;
            for(int k=0;k<4;k++) {
                int a=k==0||k==3?-1:1,b=k<2?-1:1;
                int dx=axis==0?sign:axis==1?b:a*sign;
                int dy=axis==1?sign:axis==0?a*sign:b;
                int dz=axis==2?sign:axis==0?b:a*sign;
                float u=stripe?(dx>0?55:9):mat%8*16+(a>0?15.5f:.5f);
                float v=stripe?(dy>0?60:68):mat/8*16+(b>0?.5f:15.5f);
                out.addVertex(m.pose(),x+dx*w*.5f,y+(dy+1)*h*.5f,z+dz*d*.5f)
                        .setColor(color,color,color,255).setUv(u/128,v/128)
                        .setOverlay(overlay).setLight(light).setNormal(m,axis==0?sign:0,axis==1?sign:0,axis==2?sign:0);
            }
        }
    }
}
