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
        V[] points=new V[8];
        for (var b:scene.boxes()) {
            if ((b.tile()==7)!=tail) continue;
            for (int i=0;i<8;i++) points[i]=b.point(i);
            float u=(b.tile()%4)*.25f,v0=(b.tile()/4)*.25f;
            for (int[] side:EmeraldGlintAntGeometry.SIDES) {
                var a=points[side[0]].scale(-1);
                var normal=points[side[1]].add(a).cross(points[side[3]].add(a)).unit();
                pose.normal().transform(n.set((float)normal.x(),(float)normal.y(),(float)normal.z())).normalize();
                for(int i=0;i<4;i++) {
                    var p=points[side[i]];
                    pose.pose().transformPosition((float)p.x()*SIZE,(float)(p.y()-scene.floor())*SIZE,(float)p.z()*SIZE,v);
                    float tu=u+((i==1 || i==2)?.249f:.001f),tv=v0+(i>=2?.249f:.001f);
                    out.addVertex(v.x(),v.y(),v.z(),tail?(tailAlpha<<24)|0xFFFFFF:0xFFFFFFFF,tu,tv,overlay,
                            tail?LightTexture.FULL_BRIGHT:light,n.x(),n.y(),n.z());
                }
            }
        }
    }
}
