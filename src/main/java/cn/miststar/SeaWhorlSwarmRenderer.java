package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

final class SeaWhorlSwarmRenderer extends EntityRenderer<SeaWhorlSwarm> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/sea_whorl_swarm.png");
    private static final ResourceLocation WHEEL=ResourceLocation.parse("miststar:textures/entity/sea_whorl_swarm_wheel.png");
    private final net.minecraft.client.model.geom.ModelPart model=SeaWhorlSwarmParts.bake();
    SeaWhorlSwarmRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(SeaWhorlSwarm mob) { return SKIN; }
    private void individual(PoseStack pose,VertexConsumer out,int light,int overlay,float age,float yaw) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-.4f,-.4f,.4f);
        SeaWhorlSwarmParts.applyVisualPose(model,age);
        model.render(pose,out,light,overlay,-1);
        pose.popPose();
    }
    private void corner(PoseStack.Pose p,VertexConsumer out,float x,float z,float c,float s,int light,int overlay,int layer) {
        float u=.5f+(x*c+z*s)/200f,v=.5f+(z*c-x*s)/200f;
        float h=(float)(.14*Math.sin(x*.27+z*.3+s*4)+.13*Math.cos(x*.22-z*.26-c*4))+(layer==0?-.18f:.18f);
        out.addVertex(p,x,h,z).setColor(255,255,255,255).setUv(Math.clamp(u,0f,1f),Math.clamp(v,0f,1f))
                .setOverlay(overlay).setLight(light).setNormal(p,0,1,0);
    }
    @Override public void render(SeaWhorlSwarm mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float time=mob.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        float scale=mob.getScale();
        pose.scale(scale,scale,scale);
        if (!mob.wheel()) {
            individual(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay,time,yaw);
        } else {
            var disk=buffers.getBuffer(RenderType.entityCutoutNoCull(WHEEL));
            var center=mob.position().add(0,mob.getBbHeight()*.5,0);
            var camera=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            // Both layers share a water mask, with finer cuts close to the viewer
            float[] cos=new float[2],sin=new float[2];
            for (int layer=0;layer<2;layer++) {
                double angle=time*(.036+.003*layer)+layer*.72;
                cos[layer]=(float)Math.cos(angle);
                sin[layer]=(float)Math.sin(angle);
            }
            for (int x=-100;x<100;x+=8) for (int z=-100;z<100;z+=8) {
                float X=x+4,Z=z+4;
                if (X*X+Z*Z>11100) continue;
                double dx=center.x+X*scale-camera.x,dz=center.z+Z*scale-camera.z;
                int step=!mob.isAddedToLevel() ? 8 : dx*dx+dz*dz<144 ? 1 : dx*dx+dz*dz<900 ? 4 : 8;
                for(int i=x;i<x+8;i+=step) for(int j=z;j<z+8;j+=step) {
                    if (mob.isAddedToLevel() && !SeaWhorlSwarm.wet(mob.level(),BlockPos.containing(
                            center.x+(i+step*.5)*scale,center.y,center.z+(j+step*.5)*scale))) continue;
                    for (int layer=0;layer<2;layer++) {
                        float c=cos[layer],s=sin[layer];
                        corner(pose.last(),disk,i,j,c,s,light,overlay,layer);
                        corner(pose.last(),disk,i,j+step,c,s,light,overlay,layer);
                        corner(pose.last(),disk,i+step,j+step,c,s,light,overlay,layer);
                        corner(pose.last(),disk,i+step,j,c,s,light,overlay,layer);
                    }
                }
            }
            if (mob.isAddedToLevel() && mob.distanceToSqr(camera)<96*96 && Math.abs(center.y-camera.y)<12) {
                var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
                var local=camera.subtract(mob.position()).scale(1/scale).multiply(1,0,1);
                double spin=time*.039;
                var cell=local.yRot((float)-spin);
                local=new Vec3(Math.rint(cell.x/3)*3,0,Math.rint(cell.z/3)*3).yRot((float)spin);
                for(int i=0;i<16;i++) {
                    double a=time*.13+i*2.4;
                    double r=i<8?.15+.084*i:.48+.21*(i-8);
                    var pt=(i<8?Vec3.ZERO:local).add(Math.sin(a)*r,.24*Math.cos(i+time*.17),Math.cos(a)*r);
                    if ((i<8 && local.lengthSqr()>256) || pt.lengthSqr()>96*96 || !SeaWhorlSwarm.wet(mob.level(),BlockPos.containing(mob.position().add(pt.scale(scale)).add(0,mob.getBbHeight()*.5,0)))) continue;
                    pose.pushPose();
                    pose.translate(pt.x,pt.y,pt.z);
                    individual(pose,out,light,overlay,time+i*5,(float)(-90-Math.toDegrees(a)));
                    pose.popPose();
                }
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
