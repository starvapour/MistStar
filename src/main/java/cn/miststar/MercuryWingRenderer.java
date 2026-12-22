package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.MercuryWingButterflyGeometry.*;

final class MercuryWingRenderer extends EntityRenderer<MercuryWing> {
    static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/mercury_wing_butterfly.png");
    static final ResourceLocation SPECKS=ResourceLocation.parse("miststar:textures/entity/mercury_wing_butterfly_silver_specks.png");
    private static final List<List<Face>> POSES=new ArrayList<>();
    static{
        for(int a=0;a<=75;a++)POSES.add(poseAtDegrees(3+a));
    }
    MercuryWingRenderer(EntityRendererProvider.Context ctx){super(ctx);}
    @Override public ResourceLocation getTextureLocation(MercuryWing m){return BODY;}
    @Override public void render(MercuryWing m,float yaw,float t,PoseStack pose,MultiBufferSource buffers,int light){
        if(m.isInvisible() || m.opacity()<=0)return;
        float age=m.tickCount+t,opacity=m.opacity(),scale=m.getScale();
        double a=degrees(age/36.,m.close(t));
        var faces=POSES.get(Mth.clamp((int)Math.round(a)-3,0,75));
        int overlay=LivingEntityRenderer.getOverlayCoords(m,0);
        int color=((int)(opacity*255)<<24)|0xffffff;
        pose.pushPose();
        pose.translate(0,LIFT*scale,0);
        pose.scale(scale,scale,scale);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        var out=buffers.getBuffer(opacity<1?RenderType.entityTranslucent(BODY):RenderType.entityCutoutNoCull(BODY));
        var matrix=pose.last();
        for(var face:faces){
            var n=face.normal();
            for(int i=0;i<4;i++){
                var p=face.at(i);var v=p.v();
                out.addVertex(matrix,(float)(UNIT*v.x()),(float)(UNIT*v.y()),(float)(UNIT*v.z()))
                   .setColor(color).setUv((float)p.u(),(float)p.t()).setOverlay(overlay)
                   .setLight(light).setNormal(matrix,(float)n.x(),(float)n.y(),(float)n.z());
            }
        }
        pose.popPose();
        if(m.mode()==MercuryWing.DANCE){
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            var dust=buffers.getBuffer(RenderType.entityTranslucent(SPECKS));
            for(int i=0;i<9;i++){
                var mark=speck(i,age);
                for(int j=0;j<4;j++){
                    int x=j==0 || j==3?0:1,y=j<2?1:0;
                    dust.addVertex(pose.last(),(float)(mark.x()+(x-.5)*mark.size()),(float)(mark.y()+(.5-y)*mark.size()),0)
                        .setColor(0xffffffff).setUv((mark.u()+5*x)/16f,(mark.v()+5*y)/16f).setOverlay(overlay)
                        .setLight(light).setNormal(pose.last(),0,0,1);
                }
            }
        }
        pose.popPose();
        super.render(m,yaw,t,pose,buffers,light);
    }
}
