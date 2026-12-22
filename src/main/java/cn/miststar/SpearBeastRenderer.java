package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class SpearBeastRenderer extends EntityRenderer<SpearBeast> {
    private static final ResourceLocation[] IMAGES=new ResourceLocation[4];
    static {
        for(int i=0;i<4;i++) IMAGES[i]=ResourceLocation.parse("miststar:textures/entity/prismcoat_beast"+(i==0?"":"_"+i)+".png");
    }
    private final ModelPart body=PrismcoatBeastParts.bake();
    private final ModelPart barb;
    SpearBeastRenderer(EntityRendererProvider.Context ctx){
        super(ctx);
        shadowRadius=.32f;
        var mesh=new MeshDefinition();
        var cubes=CubeListBuilder.create();
        for (var b:PrismcoatBeastGeometry.QUILL) cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
        mesh.getRoot().addOrReplaceChild("point",cubes,PartPose.ZERO);
        barb=LayerDefinition.create(mesh,256,256).bakeRoot();
    }
    @Override public ResourceLocation getTextureLocation(SpearBeast mob) {return IMAGES[0];}
    @Override public void render(SpearBeast mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float face=Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot);
        float age=(mob.tickCount+partial)*2.8f;
        float aim=mob.lifted(partial);
        float walk=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*3.8f,0,1):.76f*(1-aim);
        int phase=light==0?0:Math.floorMod((int)(age/17+face/90),4);
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        var buffer=buffers.getBuffer(RenderType.entityCutoutNoCull(IMAGES[phase]));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-face));
        pose.scale(1,-1,1);
        PrismcoatBeastParts.animate(body,age,walk,aim);
        body.render(pose,buffer,light,overlay);
        pose.popPose();
        if (mob.action()!=SpearBeast.WATCH && (mob.action()!=SpearBeast.READY || aim>.57f)) {
            double a=Math.toRadians(face);
            Vec3 port=new Vec3(-.19*Math.cos(a),.42,-.19*Math.sin(a));
            Vec3 q=mob.action()==SpearBeast.READY?port:mob.relativeTip();
            Vec3 dir=mob.action()==SpearBeast.READY?port.normalize():q.subtract(port).normalize();
            if (mob.action()==SpearBeast.RETURN) dir=dir.scale(-1);
            pose.pushPose();
            pose.translate(q.x,q.y,q.z);
            pose.mulPose(Axis.YP.rotation((float)Math.atan2(dir.x,dir.z)));
            pose.mulPose(Axis.XP.rotation((float)-Math.atan2(dir.y,dir.horizontalDistance())));
            pose.scale(.55f,.55f,.55f);
            barb.render(pose,buffer,light,overlay);
            pose.popPose();
        }
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
