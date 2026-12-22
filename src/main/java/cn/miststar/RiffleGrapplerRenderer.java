package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import static cn.miststar.RiffleGrapplerGeometry.*;

final class RiffleGrapplerRenderer extends EntityRenderer<RiffleGrappler> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/riffle_grappler.png");
    private static final ResourceLocation ROOT=ResourceLocation.parse("miststar:textures/entity/riffle_grappler_bank_den.png");
    private static void root(RiffleGrappler mob,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(!mob.showing() && mob.bank()==null)return;
        pose.pushPose();
        if(!mob.showing()) {
            var bank=mob.bank();
            var shore=bank.relative(mob.opening());
            if(!mob.level().hasChunkAt(bank) || !mob.level().hasChunkAt(shore)
                    || !mob.level().isEmptyBlock(bank.above()) || !mob.level().isEmptyBlock(shore.above())
                    || !mob.level().getBlockState(bank).isCollisionShapeFullBlock(mob.level(),bank)
                    || !mob.level().getBlockState(shore).isCollisionShapeFullBlock(mob.level(),shore)){
                pose.popPose();
                return;
            }
            var offset=RiffleGrappler.top(bank).subtract(mob.getPosition(partial));
            pose.translate(offset.x,offset.y,offset.z);
            pose.mulPose(Axis.YP.rotationDegrees(-mob.opening().toYRot()));
            light=net.minecraft.client.renderer.LevelRenderer.getLightColor(mob.level(),bank.above());
        }else pose.translate(0,0,-.386);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(ROOT));
        int illumination=light;
        var p=pose.last();
        RiffleRoot.draw(mob.showing(),(x,y,z,u,v,nx,ny,nz)->out.addVertex(p,x,y,z).setColor(-1).setUv(u,v)
                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(illumination)
                .setNormal(p,nx,ny,nz));
        pose.popPose();
    }

    private final ModelPart model=RiffleGrapplerParts.bake();

    RiffleGrapplerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.095f;
    }
    @Override public ResourceLocation getTextureLocation(RiffleGrappler mob) { return SKIN; }
    @Override public void render(RiffleGrappler mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        root(mob,partial,pose,buffers,light);
        float age=mob.tickCount+partial;
        int stance=mob.tucked()?TUCK:mob.isInWater()?CURRENT:WALK;
        var anchor=mob.tether();
        Vec3 delta=anchor==null?null:RiffleGrappler.top(anchor).add(0,.008,0).subtract(mob.getPosition(partial));
        float reel=delta==null?0:Mth.clamp(1-(float)delta.length()/4,0,1);
        float step=mob.isAddedToLevel()?Math.min(1,mob.walkAnimation.speed(partial)*5):.55f;
        RiffleGrapplerParts.animate(model,age,step,reel,false,stance);
        if (delta!=null && delta.lengthSqr()<26) tether(delta,yaw,reel);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        // 母包单位是格，抵消 ModelPart 固有的十六分之一缩放
        pose.scale(-16,-16,16);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    // 四段带从尾根延伸到实际礁顶，轴向还原到模型空间，轻微拱起避开岩面
    private void tether(Vec3 delta,float yaw,float reel) {
        double a=Math.toRadians(yaw), c=Math.cos(a), s=Math.sin(a);
        V end=new V(c*delta.x+s*delta.z,-delta.y,s*delta.x-c*delta.z).scale(1/SCALE);
        V start=body(reel).add(TAIL_SOCKET);
        V span=end.sub(start);
        V prev=start;
        for (int i=0;i<4;i++) {
            double t=(i+1)*.25;
            V next=start.add(span.scale(t)).add(new V(0,-Math.min(4,span.len()*.035)*Math.sin(t*Math.PI),0));
            V d=next.sub(prev);
            var part=model.getChild("band"+i);
            part.visible=d.len()>.03;
            part.setPos((float)prev.x(),(float)prev.y(),(float)prev.z());
            part.xRot=(float)Math.atan2(d.z(),Math.hypot(d.x(),d.y()));
            part.zRot=(float)Math.atan2(-d.x(),d.y());
            part.yScale=(float)(d.len()/2.92);
            prev=next;
        }
    }
}
