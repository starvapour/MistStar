package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.WaterAnimal;

final class CoastRenderer<T extends WaterAnimal> extends EntityRenderer<T> {
    private final ResourceLocation normal,variant;
    private final CleanerSuckerfishParts cleaner;
    private final boolean reef;
    CoastRenderer(EntityRendererProvider.Context context,String id) {
        super(context);
        normal=texture(id);
        reef=id.equals("roaming_reef");
        cleaner=id.equals("cleaner_suckerfish")?new CleanerSuckerfishParts():null;
        variant=reef?normal:texture(id+(cleaner==null?"_silver":"_warm"));
        shadowRadius=reef?.4f:cleaner==null?.17f:.08f;
    }
    private static ResourceLocation texture(String id) {
        return ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+id+".png");
    }
    @Override public ResourceLocation getTextureLocation(T mob) {
        return (mob.getUUID().getLeastSignificantBits()&1)==0?normal:variant;
    }
    @Override protected float getShadowRadius(T mob) {
        return reef || cleaner!=null?shadowRadius:shadowRadius*mob.getScale();
    }
    @Override public void render(T mob,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        float age=mob.tickCount+partial;
        float speed=Mth.clamp((float)mob.getDeltaMovement().length()*6,0,1);
        boolean dry=mob.onGround() && !mob.isInWater();
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        if(mob instanceof RoamingReef colony && colony.stage()==RoamingReef.FRESH){
            stack.pushPose();
            stack.translate(0,colony.getBbHeight()*.5,0);
            stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
            ReefSprout.draw(stack,buffers,colony,light,overlay);
            stack.popPose();
            super.render(mob,yaw,partial,stack,buffers,light);
            return;
        }
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(mob)));
        stack.pushPose();
        stack.translate(0,dry && cleaner==null && !reef?0:mob.getBbHeight()*.5,0);
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (reef) {
            stack.scale(-1,-1,1);
            var colony=(RoamingReef)mob;
            if(!colony.isAddedToLevel() && colony.stage()==RoamingReef.DIVIDING){
                float ratio=2.45f/3.9375f;
                for(int sign:new int[]{-1,1}){
                    stack.pushPose();
                    stack.translate(sign*1.345,0,0);
                    if(sign>0)stack.mulPose(Axis.YP.rotationDegrees(180));
                    stack.scale(ratio,ratio,ratio);
                    RoamingReefParts.draw(stack,out,colony,age,light,overlay);
                    stack.popPose();
                }
            }else RoamingReefParts.draw(stack,out,colony,age,light,overlay);
        } else if (cleaner!=null) {
            if (dry) stack.mulPose(Axis.ZP.rotationDegrees(90));
            stack.scale(-1,-1,1);
            cleaner.animate(age,speed);
            cleaner.root.render(stack,out,light,overlay);
        } else {
            float scale=mob.getScale();
            stack.scale(scale,scale,scale);
            SevenstripeFishMesh.render(stack.last(),out,light,overlay,age+Math.floorMod(mob.getId(),37),speed,dry);
        }
        stack.popPose();
        super.render(mob,yaw,partial,stack,buffers,light);
    }
}
