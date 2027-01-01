package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.model.data.ModelData;

final class LanderView extends EntityRenderer<Spaceflight.Seat> {
    private static final ResourceLocation CLOTH=ResourceLocation.withDefaultNamespace("textures/block/white_wool.png");
    private static final RenderType FABRIC=RenderType.entityCutoutNoCull(CLOTH);
    private final Canopy detailed=new Canopy(16,false),compact=new Canopy(8,true);

    LanderView(EntityRendererProvider.Context context) { super(context); }

    @Override public ResourceLocation getTextureLocation(Spaceflight.Seat seat) { return CLOTH; }

    private static boolean active(Spaceflight.Seat seat) {
        return seat.descent()>=0 || seat.returning() && seat.returnTime()<Spaceflight.ORBIT;
    }

    @Override public boolean shouldRender(Spaceflight.Seat seat,Frustum frustum,double x,double y,double z) {
        if (!active(seat) || seat.distanceToSqr(x,y,z)>128*128) return false;
        return frustum.isVisible(seat.getBoundingBox().inflate(7,8,7).expandTowards(0,6,0));
    }

    // 同一落点的座椅共享舱体，优先采用驾驶员，乘客先抵达时由实体编号最小的一位代绘
    private static boolean visible(Spaceflight.Seat seat) {
        return seat.level().getEntities(seat,seat.getBoundingBox().inflate(.5,5,.5),
                other->other instanceof Spaceflight.Seat s && active(s) && s.center().equals(seat.center())
                        && (s.pilot()!=seat.pilot()?s.pilot():s.getId()<seat.getId())).isEmpty();
    }

    @Override public void render(Spaceflight.Seat seat,float yaw,float partial,PoseStack pose,
                                 MultiBufferSource buffers,int light) {
        if (!active(seat) || !visible(seat)) return;
        boolean outgoing=seat.descent()<0;
        int tick=outgoing?seat.returnTime():seat.descent();
        boolean onGround=outgoing?tick<=Spaceflight.IGNITION:tick>=Spaceflight.DESCENT;
        boolean placed=onGround && seat.level().getBlockState(seat.center()).is(Rocket.block(Rocket.LANDER));
        if (placed && (!outgoing || tick<Spaceflight.EXHAUST)) return;
        boolean simple=ModelPreferences.simpleMachines() || entityRenderDispatcher.distanceToSqr(seat)>48*48;
        pose.pushPose();
        pose.translate(0,-Spaceflight.SEAT_HEIGHT,0);
        if (!placed) cabin(buffers,pose,seat.front(),light);
        float power=0;
        if (outgoing) {
            if (tick>=Spaceflight.EXHAUST) power=RocketExhaust.thrust(tick+partial);
        } else if (tick<Spaceflight.DESCENT) {
            float open=Spaceflight.chute(tick,partial);
            if (open>0 && Planets.observer(seat.level())!=Orbits.SHUANGLIN) {
                float time=ModelPreferences.animated() && !simple?tick+partial:0;
                (simple?compact:detailed).draw(pose.last(),buffers.getBuffer(FABRIC),light,open,time);
            }
            power=Spaceflight.brake(tick,partial);
        }
        if (power>0) {
            double y=seat.tickCount==0?seat.getY():Mth.lerp(partial,seat.yOld,seat.getY());
            float height=(float)(y-Spaceflight.SEAT_HEIGHT-seat.center().getY());
            RocketExhaust.embers(seat,seat.level(),seat.position().add(0,-Spaceflight.SEAT_HEIGHT,0),
                    seat.front(),true,power,Math.max(0,height)+.21);
            RocketExhaust.landerJet(pose,buffers,tick+partial,power,Math.max(0,height),simple);
        }
        pose.popPose();
    }

    static void cabin(MultiBufferSource buffers,PoseStack pose,net.minecraft.core.Direction facing,int light) {
        var state=Rocket.block(Rocket.LANDER).defaultBlockState().setValue(Machines.FACING,facing);
        pose.pushPose();
        try {
            pose.translate(-.5,0,-.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state,pose,buffers,light,OverlayTexture.NO_OVERLAY,ModelData.EMPTY,null);
        } finally {
            pose.popPose();
        }
    }

    private static final class Canopy {
        // 从顶端泄气孔到伞裙的裁片剖面，径向接缝下收，片中随充气鼓起
        private static final float[] R={.085f,.13f,.36f,.61f,.81f,.935f,.985f,1};
        private static final float[] H={1,.997f,.95f,.836f,.65f,.43f,.14f,0};
        private static final int IVORY=0xfffff5db,ORANGE=0xffef6028,BAND=0xff513f3a,CORD=0xffe4d8ba;
        private final boolean simple;
        private final int count;
        private final float[] x,y,z,cos,sin;

        Canopy(int panels,boolean simple) {
            this.simple=simple;
            count=panels*2;
            x=new float[R.length*count];
            y=new float[x.length];
            z=new float[x.length];
            cos=new float[count];
            sin=new float[count];
            for (int i=0;i<count;i++) {
                cos[i]=Mth.cos(i*Mth.TWO_PI/count);
                sin[i]=Mth.sin(i*Mth.TWO_PI/count);
            }
        }

        void draw(PoseStack.Pose frame,VertexConsumer out,int light,float open,float time) {
            // 先拉直伞绳再充气，收伞时先合拢伞裙再缩短吊索
            float lift=1-(1-open)*(1-open)*(1-open);
            float radius=6.16f*open;
            float skirt=4+6.6f*lift;
            float rise=3.95f*lift;
            float junction=3.87f+.78f*lift;
            float swayX=.28f*lift*Mth.sin(.083f*time),swayZ=.19f*lift*Mth.sin(.061f*time);
            for (int i=0;i<count;i++) {
                float seam=(i&1)==0?0:1;
                float flutter=.065f*Mth.sin(.21f*time+4*Mth.TWO_PI*i/count);
                for (int j=0;j<R.length;j++) {
                    int idx=j*count+i;
                    float r=radius*R[j]*(.98f+.036f*seam);
                    x[idx]=swayX+r*cos[i];
                    z[idx]=swayZ+r*sin[i];
                    y[idx]=skirt+rise*H[j]+lift*R[j]*(flutter+.17f*seam);
                }
            }
            for (int i=0;i<count;i++) {
                int next=(i+1)%count;
                int panel=((i/2)&1)==0?IVORY:ORANGE;
                for (int j=0;j<R.length-1;j++) {
                    if (simple && (j==1 || j==3 || j==5)) continue;
                    int end=simple && j<6?j+2:j+1;
                    int color=j==0 || j==6?BAND:panel;
                    int a=j*count+i,b=j*count+next,c=end*count+next,d=end*count+i;
                    float u=(i&1)*.5f;
                    cloth(frame,out,a,u,0,color,light);
                    cloth(frame,out,b,u+.5f,0,color,light);
                    cloth(frame,out,c,u+.5f,1,color,light);
                    cloth(frame,out,d,u,1,color,light);
                }
                if ((i&1)==0) {
                    int rim=(R.length-1)*count+i;
                    int group=(i+count/8)/(count/4)*(count/4)%count;
                    float ax=cos[group],az=sin[group];
                    cord(frame,out,ax*.83f,junction,az*.83f,x[rim],y[rim],z[rim],.019f,CORD,light);
                    if (i==group) cord(frame,out,ax*.72f,3.54f,az*.72f,ax*.83f,junction,az*.83f,.05f,BAND,light);
                }
            }
        }

        private void cloth(PoseStack.Pose frame,VertexConsumer out,int index,float u,float v,int color,int light) {
            int column=index%count;
            float r=R[index/count]*.89f;
            out.addVertex(frame,x[index],y[index],z[index]).setColor(color).setUv(u,v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(frame,cos[column]*r,Mth.sqrt(1-r*r),sin[column]*r);
        }

        private static void cord(PoseStack.Pose frame,VertexConsumer out,float x,float y,float z,float x1,float y1,
                                 float z1,float width,int color,int light) {
            for (int lane=0;lane<2;lane++) {
                float dx=lane==0?width:0,dz=lane==1?width:0;
                for (int i=0;i<4;i++) {
                    float side=i==0 || i==3?-1:1;
                    boolean high=i>1;
                    out.addVertex(frame,(high?x1:x)+dx*side,high?y1:y,(high?z1:z)+dz*side)
                            .setColor(color).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(light).setNormal(frame,0,1,0);
                }
            }
        }
    }
}
