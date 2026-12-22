package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

/** Visual client draws only: neutral base and opt-in tiny low-alpha ventral masks. */
public final class PelagicWindDancerMesh {
    private PelagicWindDancerMesh(){}
    public static final String COLOR="miststar:textures/entity/pelagic_wind_dancer.png";
    public static final String WEAK_MASK="miststar:textures/entity/pelagic_wind_dancer_gland_weak.png";
    public static RenderType weakType(ResourceLocation mask){return RenderType.entityTranslucent(mask);}
    static void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,
                     PelagicWindDancerGeometry.Snapshot frame,boolean gland){
        if(gland)light=LightTexture.FULL_BRIGHT;
        float s=PelagicWindDancerGeometry.SCALE;
        Vector3f p=new Vector3f(),n=new Vector3f();
        for(var f:frame.quads()){
            if((f.surface()==PelagicWindDancerGeometry.Surface.GLAND)!=gland)continue;
            for(int k=0;k<4;k++){
                int i=f.vertex(k);var a=frame.positions().get(i);var b=frame.normals().get(i);var uv=f.uv(k);
                pose.pose().transformPosition((float)a.x()*s,(float)a.y()*s,(float)a.z()*s,p);
                pose.normal().transform(n.set((float)b.x(),(float)b.y(),(float)b.z())).normalize();
                out.addVertex(p.x(),p.y(),p.z()).setColor(255,255,255,255).setUv(uv.u(),uv.v())
                   .setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
            }
        }
    }
}
