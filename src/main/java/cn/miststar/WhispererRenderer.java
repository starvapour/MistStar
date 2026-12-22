package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import java.util.*;

/** 顶视长轴为 X。共用网格结点，保证隐足和晶簇在伸缩中保持相接。 */
final class WhispererRenderer extends EntityRenderer<Whisperer> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/crystal_whisperer_folk.png");
    private static final int[][] FACES={
        {2,3,7,6,0,1,0},{4,5,1,0,0,-1,0},{3,2,0,1,0,0,-1},{6,7,5,4,0,0,1},
        {2,6,4,0,-1,0,0},{7,3,1,5,1,0,0}};
    private static final class Point {
        final float x,y,z;
        float X,Y,Z;
        Point(int a,int b,int c){x=a-16.2f;y=b-2;z=c-16.5f;}
        void move(float wave,float tap,boolean raised,boolean replying) {
            float root=Mth.clamp(y/6,0,1);
            float tip=Mth.clamp((y-12)/15,0,1);
            float gait=wave+x*.44f+(z<0?0:Mth.PI);
            float step=raised?Mth.sin(gait):0;
            float opening=replying?tip*tip:0;
            X=x+.32f*(1-root)*step+.22f*tip*Mth.sin(tap+z*.4f)+.092f*opening*x;
            Y=y+.35f*root*Mth.sin(wave+x*.24f)+.40f*(1-root)*Math.max(0,step)
                    -.5f*tip*(1+Mth.sin(tap+x*.34f+z*.27f));
            Z=z+.18f*root*Mth.sin(wave+x*.35f)+.42f*tip*Mth.sin(tap+x*.4f)
                    +.17f*opening*z+(raised?.115f:0)*(1-root)*z;
        }
    }
    private record Face(Point[] points,int side,float u,float v,float U,float V,boolean crystal) {}
    private static final class Body {
        private final Point[] points;
        private final Face[] faces;
        Body(int[][][] chunks) {
            var vertices=new LinkedHashMap<Integer,Point>();
            var all=new ArrayList<Face>();
            for (var rows:chunks) for (var r:rows) {
                int x=r[0],y=r[1],z=r[2],X=r[3],Y=r[4],Z=r[5],texture=r[6];
                int[][] uv={{x,z,X,Z},{x,32-Z,X,32-z},{32-X,32-Y,32-x,32-y},
                        {x,32-Y,X,32-y},{z,32-Y,Z,32-y},{32-Z,32-Y,32-z,32-y}};
                for (int i=0;i<6;i++) if ((r[7]&(1<<i))!=0) {
                    Point[] corners=new Point[4];
                    for (int j=0;j<4;j++) {
                        int k=FACES[i][j],a=(k&1)==0?x:X,b=(k&2)==0?y:Y,c=(k&4)==0?z:Z;
                        corners[j]=vertices.computeIfAbsent(a+32*(b+32*c),ignored->new Point(a,b,c));
                    }
                    int u=32*(texture%4),v=32*(texture/4);
                    all.add(new Face(corners,i,(u+uv[i][0])/128f,(v+uv[i][1])/128f,
                            (u+uv[i][2])/128f,(v+uv[i][3])/128f,texture==5 || texture==6));
                }
            }
            points=vertices.values().toArray(Point[]::new);
            faces=all.toArray(Face[]::new);
        }
        void draw(PoseStack pose,VertexConsumer out,float t,int light,int overlay,boolean raised,boolean tapping) {
            float wave=t*(raised?.29f:.082f);
            float tap=t*(tapping?.81f:.12f);
            for (var p:points) p.move(wave,tap,raised,tapping);
            int lit=tapping && Mth.sin(tap)>.12f?LightTexture.pack(Math.max(10,LightTexture.block(light)),LightTexture.sky(light)):light;
            for (var f:faces) {
                var order=FACES[f.side];
                for(int j=0;j<4;j++){
                    var p=f.points[j];
                    out.addVertex(pose.last(),p.X,p.Y,p.Z).setColor(-1)
                            .setUv(j==1||j==2?f.U:f.u,j>1?f.V:f.v)
                            .setOverlay(overlay).setLight(f.crystal?lit:light)
                            .setNormal(pose.last(),order[4],order[5],order[6]);
                }
            }
        }
    }

    private final Body open=new Body(WhispererMesh.OPEN);
    private final Body folded=new Body(WhispererMesh.FOLDED);
    WhispererRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.25f;}
    @Override public ResourceLocation getTextureLocation(Whisperer e){return SKIN;}
    @Override public void render(Whisperer e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(e.isInvisible())return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-90-yaw));
        float s=Whisperer.SIZE*e.getScale()/32;
        pose.scale(s,s,s);
        boolean up=e.mode()!=Whisperer.REST;
        (up?open:folded).draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),
                e.tickCount+partial,light,LivingEntityRenderer.getOverlayCoords(e,0),up,e.mode()==Whisperer.REPLY);
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
