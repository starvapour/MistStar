package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import cn.miststar.EmeraldGlintAntGeometry.*;

/** Shared frame for crystal cuticle and posterior light. Fold limbs before rolling the segmented abdomen inward. */
public final class EmeraldGlintAntMesh {
    private EmeraldGlintAntMesh(){}
    static final float SIZE=.004f;
    static final ResourceLocation COLOR=ResourceLocation.parse("miststar:textures/entity/emerald_glint_ant.png");
    static final ResourceLocation TAIL=ResourceLocation.parse("miststar:textures/entity/emerald_glint_ant_tail_glow.png");
    static void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,Scene scene,int tailAlpha) {
        boolean tail=tailAlpha>=0;
        Vector3f v=new Vector3f(),n=new Vector3f();
        // 同一块晶甲的八角供六面共用。法线从原双精度坐标求出，投影点只需变换一次
        var points=new double[24];
        var projected=new float[24];
        for (var b:scene.boxes()) {
            if ((b.tile()==7)!=tail) continue;
            for (int i=0;i<8;i++) {
                var p=b.point(i);
                points[3*i]=p.x();points[3*i+1]=p.y();points[3*i+2]=p.z();
                pose.pose().transformPosition((float)p.x()*SIZE,(float)(p.y()-scene.floor())*SIZE,(float)p.z()*SIZE,v);
                projected[3*i]=v.x;projected[3*i+1]=v.y;projected[3*i+2]=v.z;
            }
            float u=(b.tile()%4)*.25f,v0=(b.tile()/4)*.25f;
            for (int[] side:EmeraldGlintAntGeometry.SIDES) {
                normal(points,3*side[0],3*side[1],3*side[3],n);
                pose.normal().transform(n).normalize();
                for(int i=0;i<4;i++) {
                    int p=3*side[i];
                    float tu=u+((i==1 || i==2)?.249f:.001f),tv=v0+(i>=2?.249f:.001f);
                    out.addVertex(projected[p],projected[p+1],projected[p+2],tail?(tailAlpha<<24)|0xFFFFFF:0xFFFFFFFF,tu,tv,overlay,
                            tail?LightTexture.FULL_BRIGHT:light,n.x(),n.y(),n.z());
                }
            }
        }
    }

    private static void normal(double[] p,int a,int b,int d,Vector3f n) {
        double ux=p[b]-p[a],uy=p[b+1]-p[a+1],uz=p[b+2]-p[a+2];
        double vx=p[d]-p[a],vy=p[d+1]-p[a+1],vz=p[d+2]-p[a+2];
        double x=uy*vz-uz*vy,y=uz*vx-ux*vz,z=ux*vy-uy*vx;
        double scale=1/Math.max(1e-9,Math.sqrt(x*x+y*y+z*z));
        n.set((float)(x*scale),(float)(y*scale),(float)(z*scale));
    }
}
