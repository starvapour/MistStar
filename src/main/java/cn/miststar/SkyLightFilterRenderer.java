package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class SkyLightFilterRenderer extends EntityRenderer<SkyLightFilter> {
    private static final ResourceLocation VEIL=ResourceLocation.parse("miststar:textures/entity/sky_light_filter_volume.png");
    SkyLightFilterRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(SkyLightFilter filter){return VEIL;}
    @Override public void render(SkyLightFilter e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(e.isInvisible())return;
        boolean world=e.isAddedToLevel(),scan=world?ScannerView.active():e.form()==1;
        float age=e.tickCount+partial;
        float disturbance=world?Math.max(0,e.hurtTime-partial)/10f:0;
        float sun=world?SkyLightFilterMesh.solar(e.level().getSunAngle(partial)):1;
        int alpha=world?(scan?138+Math.round(52*sun):16):Math.round(80+125*(.5f+.5f*(float)Math.sin(age*.05f)));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var out=buffers.getBuffer(RenderType.entityTranslucent(VEIL));
        pose.pushPose();
        pose.translate(0,e.getBbHeight()/2,0);
        pose.scale(e.getScale(),e.getScale(),e.getScale());
        for(int i=0;i<SkyLightFilterMesh.PLANES.length;i++){
            float[] box=SkyLightFilterMesh.PLANES[i];
            int axis=(int)box[0];
            float offset=SkyLightFilterMesh.offset(i,age,disturbance);
            float k=SkyLightFilterMesh.spread(i,age,disturbance);
            for(int j=0;j<4;j++){
                boolean right=j==1 || j==2,top=j>=2;
                float x=k*box[right?4:1]+(axis==0?offset:0);
                float y=k*box[top?5:2]+(axis==1?offset:0);
                float z=k*box[(axis==0?right:!top)?6:3]+(axis==2?offset:0);
                float u=(i%4*64+(right?63.5f:.5f))/256;
                float v=(i/4*64+(top?.5f:63.5f))/256;
                out.addVertex(pose.last(),x,y,z).setColor(255,255,255,alpha).setUv(u,v).setLight(light).setOverlay(overlay)
                        .setNormal(pose.last(),axis==0?1:0,axis==1?1:0,axis==2?1:0);
            }
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
