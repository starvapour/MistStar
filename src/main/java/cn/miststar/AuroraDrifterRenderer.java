package cn.miststar;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.StellarAuroraDrifterGeometry.*;

final class AuroraDrifterRenderer extends EntityRenderer<AuroraDrifter> {
    private static final ResourceLocation BODY=ResourceLocation.parse(TEXTURE);
    private static final ResourceLocation TRAIL=ResourceLocation.parse("miststar:textures/entity/stellar_aurora_drifter_ambient_ribbon.png");
    private static final int FRAMES=24;
    private static final Form ADULT=new Form(false), YOUNG=new Form(true);
    private static final Mesh RIBBON=trail();

    AuroraDrifterRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(AuroraDrifter mob) { return BODY; }

    @Override public void render(AuroraDrifter mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        boolean baby=mob.isBaby();
        var form=baby?YOUNG:ADULT;
        float frame=((mob.tickCount%96)+partial)*FRAMES/96;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-mob.getViewXRot(partial)));
        pose.scale(1f/16,1f/16,1f/16);
        var matrix=pose.last();
        form.hull.draw(matrix,buffers.getBuffer(RenderType.entityCutoutNoCull(BODY)),light,overlay,0);
        var glass=buffers.getBuffer(RenderType.entityTranslucent(BODY));
        form.veil.draw(matrix,glass,light,overlay,0);
        form.wings.draw(matrix,glass,light,overlay,frame);
        if (!baby && mob.ionized()) RIBBON.draw(matrix,buffers.getBuffer(RenderType.entityTranslucentEmissive(TRAIL,false)),LightTexture.FULL_BRIGHT,overlay,frame);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    private static final class Form {
        final Mesh hull=new Mesh(104+5*90,1),veil=new Mesh(56,1),wings=new Mesh(6*14*6,FRAMES);

        Form(boolean baby) {
            emit(0,(part,a,b,c,d)-> {
                if (part<7) (part==6?veil:hull).quad(0,baby?part:-1,a,b,c,d);
            });
            for (int i=0;i<FRAMES;i++) {
                int index=i;
                membranes(2*Math.PI*i/FRAMES,(part,a,b,c,d)->wings.quad(index,baby?part:-1,a,b,c,d));
            }
        }
    }

    // 尾迹的每根纵线随对应膜缘移动并保持素材中的弯曲轮廓
    private static Mesh trail() {
        var mesh=new Mesh(6*12*4,FRAMES);
        String path="/assets/miststar/assembly/stellar_aurora_drifter_ambient_ribbon.json";
        try (var reader=new InputStreamReader(AuroraDrifterRenderer.class.getResourceAsStream(path),StandardCharsets.UTF_8)) {
            for (var sheet:JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("surface_sheets")) {
                var data=sheet.getAsJsonObject();
                int part=data.get("base_part_index").getAsInt();
                var raw=data.getAsJsonArray("vertices_xyz_uv");
                var points=new P[raw.size()];
                for (int i=0;i<points.length;i++) {
                    var q=raw.get(i).getAsJsonArray();
                    var v=new V(q.get(0).getAsDouble(),q.get(1).getAsDouble(),q.get(2).getAsDouble());
                    points[i]=new P(v,q.get(3).getAsDouble()/256,q.get(4).getAsDouble()/256);
                }
                for (int frame=0;frame<FRAMES;frame++) {
                    var moved=new P[points.length];
                    for (int j=0;j<5;j++) {
                        var offset=edge(part,j+1,2*Math.PI*frame/FRAMES).add(points[j].loc().mul(-1));
                        for (int i=j;i<points.length;i+=5) {
                            var p=points[i];
                            moved[i]=new P(p.loc().add(offset),p.u(),p.v());
                        }
                    }
                    for (int i=0;i<60;i++) if (i%5!=4)
                        mesh.quad(frame,-1,moved[i],moved[i+5],moved[i+6],moved[i+1]);
                }
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return mesh;
    }

    // 共用静态横坐标与纹理坐标，动态帧仅存高度、纵深和法线
    private static final class Mesh {
        final float[] xuv;
        final float[][] yz,normals;
        final int[] count;

        Mesh(int quads,int frames) {
            xuv=new float[quads*12];
            yz=new float[frames][quads*8];
            normals=new float[frames][quads*3];
            count=new int[frames];
        }

        void quad(int frame,int young,P... points) {
            int q=count[frame]++;
            for (int j=0;j<4;j++) {
                P p=young<0?points[j]:juvenile(young,points[j]);
                int v=q*4+j;
                if (frame==0) {
                    xuv[3*v]=(float)p.loc().x();
                    xuv[3*v+1]=(float)p.u();
                    xuv[3*v+2]=(float)p.v();
                }
                yz[frame][2*v]=(float)p.loc().y();
                yz[frame][2*v+1]=(float)p.loc().z();
                points[j]=p;
            }
            var a=points[1].loc().add(points[0].loc().mul(-1));
            var b=points[3].loc().add(points[0].loc().mul(-1));
            double x=a.y()*b.z()-a.z()*b.y(),y=a.z()*b.x()-a.x()*b.z(),z=a.x()*b.y()-a.y()*b.x();
            double length=Math.sqrt(x*x+y*y+z*z);
            normals[frame][q*3]=(float)(x/length);
            normals[frame][q*3+1]=(float)(y/length);
            normals[frame][q*3+2]=(float)(z/length);
        }

        void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,float frame) {
            int i=(int)frame%yz.length,j=(i+1)%yz.length;
            float t=frame-(int)frame;
            var a=yz[i];
            var b=yz[j];
            for (int q=0;q<count[i];q++) {
                int n=q*3;
                float x=Mth.lerp(t,normals[i][n],normals[j][n]);
                float y=Mth.lerp(t,normals[i][n+1],normals[j][n+1]);
                float z=Mth.lerp(t,normals[i][n+2],normals[j][n+2]);
                for (int v=q*4;v<q*4+4;v++) {
                    float py=Mth.lerp(t,a[2*v],b[2*v]);
                    float pz=Mth.lerp(t,a[2*v+1],b[2*v+1]);
                    out.addVertex(pose,xuv[3*v],py,pz).setColor(-1).setUv(xuv[3*v+1],xuv[3*v+2])
                            .setOverlay(overlay).setLight(light).setNormal(pose,x,y,z);
                }
            }
        }
    }
}
