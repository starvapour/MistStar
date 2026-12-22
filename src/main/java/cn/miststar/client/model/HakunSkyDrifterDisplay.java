package cn.miststar.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.client.model.HakunSkyDrifterGeometry.*;

/** Client-only inspection adapter. Caller binds cutout texture, camera and light. */
public final class HakunSkyDrifterDisplay {
    public static final String TEXTURE="miststar:textures/entity/hakun_sky_drifter.png";
    private HakunSkyDrifterDisplay(){}
    public static void draw(PoseStack stack,VertexConsumer sink,Pose pose,double turns,int light,int overlay){
        for(Face f:mesh(pose,turns)){
            V a=f.a(),b=f.b(),d=f.d();
            double x=b.x()-a.x(),y=b.y()-a.y(),z=b.z()-a.z();
            double i=d.x()-a.x(),j=d.y()-a.y(),k=d.z()-a.z();
            double nx=y*k-z*j,ny=z*i-x*k,nz=x*j-y*i;
            double len=Math.sqrt(nx*nx+ny*ny+nz*nz);
            int n=0;
            for(V p:new V[]{a,b,f.c(),d}){
                float u=(f.u()+((n==1||n==2)?f.w():0))/(float)ATLAS;
                float v=(f.v()+(n>1?f.h():0))/(float)ATLAS;
                sink.addVertex(stack.last().pose(),(float)p.x()/16,(float)p.y()/16,(float)p.z()/16)
                    .setColor(255,255,255,255).setUv(u,v).setOverlay(overlay).setLight(light)
                    .setNormal(stack.last(),(float)(nx/len),(float)(ny/len),(float)(nz/len));
                n++;
            }
        }
    }
}
