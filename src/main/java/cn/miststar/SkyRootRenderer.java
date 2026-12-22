package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class SkyRootRenderer implements RootWeave.Strip {
    private static final ResourceLocation MAP=ResourceLocation.parse("miststar:textures/entity/giant_sphere_alga_sky_forest_rootmat.png");
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final int light;
    private float x,y,z,r,u;
    private int band;
    private boolean vertical;

    private SkyRootRenderer(PoseStack.Pose pose,VertexConsumer out,int light) {
        this.pose=pose;
        this.out=out;
        this.light=light;
    }

    static void render(SphereAlga plant,float partial,PoseStack stack,MultiBufferSource buffers,int light,boolean near) {
        var to=plant.roots.partner();
        if (to==null || to.isInvisible()) return;
        var base=plant.getPosition(partial);
        var start=SkyRoots.endpoint(plant,base);
        var end=SkyRoots.endpoint(to,to.getPosition(partial));
        var delta=end.subtract(start);
        stack.pushPose();
        stack.translate(0,start.y-base.y,0);
        stack.mulPose(Axis.YP.rotation((float)-Math.atan2(delta.z,delta.x)));
        var mesh=new SkyRootRenderer(stack.last(),buffers.getBuffer(RenderType.entityTranslucent(MAP)),light);
        float time=plant.tickCount+partial+plant.getId()%47;
        for (int layer=0;layer<(near?5:2);layer++) {
            mesh.band=layer==0?0:layer<=2?1:-1;
            mesh.vertical=(layer&1)==1;
            RootWeave.sweep((float)delta.horizontalDistance(),(float)delta.y,time,mesh.band,near,mesh);
        }
        stack.popPose();
    }

    @Override public void station(float X,float Y,float Z,float R,float U) {
        if (U>0) {
            float v=band==0?.5f:band>0?65.5f:73.5f;
            float V=v+(band==0?63:5);
            pair(x,y,z,r,u,v,V);
            pair(X,Y,Z,-R,U,V,v);
        }
        x=X;y=Y;z=Z;r=R;u=U;
    }

    private void pair(float x,float y,float z,float r,float u,float v,float V) {
        float dy=vertical?r:0,dz=vertical?0:r;
        vertex(x,y-dy,z-dz,u,v);
        vertex(x,y+dy,z+dz,u,V);
    }

    private void vertex(float x,float y,float z,float u,float v) {
        out.addVertex(pose,x,y,z).setColor(-1).setUv((.5f+63*u)/64,v/80)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,vertical?0:1,vertical?1:0);
    }
}
