package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.CavernMantisCrabGeometry.*;

final class CavernMantisCrabRenderer extends EntityRenderer<CavernMantisCrab> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/cavern_mantis_crab.png");
    private static final ResourceLocation HEAD=ResourceLocation.parse("miststar:textures/block/cavern_mantis_crab_wild_head.png");
    private static final ResourceLocation DOMESTIC=ResourceLocation.parse(DomesticCavernMantisCrabDisplay.TEXTURE);
    private static final ResourceLocation YOUNG=ResourceLocation.parse("miststar:textures/entity/cavern_mantis_crab_cave_juvenile.png");
    @Override protected float getShadowRadius(CavernMantisCrab mob) {
        return mob.isBaby()?.75f:super.getShadowRadius(mob);
    }
    private static void juvenile(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,float age,float climb,float bite) {
        BurrowCrabShape.emit(age,climb,bite,(x,y,z,u,v,nx,ny,nz)->
                out.addVertex(pose,x,y,z).setColor(-1).setUv(u,v).setOverlay(overlay).setLight(light)
                        .setNormal(pose,nx,ny,nz));
    }
    private final ModelPart root=CavernMantisCrabParts.bake();
    CavernMantisCrabRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=3; }
    @Override public ResourceLocation getTextureLocation(CavernMantisCrab mob) { return mob.isBaby()?YOUNG:mob.domestic()?DOMESTIC:SKIN; }
    @Override public void render(CavernMantisCrab mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var age=mob.tickCount+partial;
        float slash=(float)Math.sin(Math.max(0,mob.stroke()-partial)*Math.PI/14);
        var motion=mob.getDeltaMovement();
        float climb=Math.min(1,(float)(motion.horizontalDistance()+Math.max(0,motion.y))*8);
        if(mob.isBaby()) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            float scale=mob.getScale();
            pose.scale(scale,scale,scale);
            juvenile(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(YOUNG)),light,
                    LivingEntityRenderer.getOverlayCoords(mob,0),age,climb,slash);
            pose.popPose();
            super.render(mob,yaw,partial,pose,buffers,light);
            return;
        }
        if(mob.domestic()) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            float scale=mob.getScale();
            pose.scale(scale,scale,scale);
            DomesticCavernMantisCrabDisplay.draw(pose.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(DOMESTIC)),
                    light,LivingEntityRenderer.getOverlayCoords(mob,0),age/32,climb,Math.max(mob.bow(partial),slash*.7));
            pose.popPose();
            super.render(mob,yaw,partial,pose,buffers,light);
            return;
        }
        CavernMantisCrabParts.animate(root,age/29,climb,slash);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
        pose.translate(0,FLOOR*SCALE/16,CENTER*SCALE/16);
        pose.scale(-1,-1,1);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        root.translateAndRotate(pose);
        root.getChild("axis").translateAndRotate(pose);
        pose.scale(.0625f,.0625f,.0625f);
        var dst=buffers.getBuffer(RenderType.entityCutoutNoCull(HEAD));
        for(var b:CavernMantisCrabHead.BOXES) {
            for(int i=0;i<6;i++) if((b.mask()&(1<<i))!=0) {
                var order=FACES[i];
                for(int n=0;n<4;n++) {
                    int k=order[n];
                    dst.addVertex(pose.last(),(k&1)==0?b.x():b.X(),(k&2)==0?b.y():b.Y(),(k&4)==0?b.z():b.Z())
                        .setColor(-1).setUv((b.u()+(n==1||n==2?1.5f:0))/16,(b.v()+(n>1?1.5f:0))/16)
                        .setOverlay(overlay).setLight(light).setNormal(pose.last(),order[4],order[5],order[6]);
                }
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
    private static final int[][] FACES={
        {1,0,2,3,0,0,-1},{4,5,7,6,0,0,1},{0,4,6,2,-1,0,0},
        {5,1,3,7,1,0,0},{0,1,5,4,0,-1,0},{6,7,3,2,0,1,0}
    };
}
