package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

final class AmbushRenderer extends EntityRenderer<AmbushAnimal> {
    private static final ResourceLocation FILM=ResourceLocation.parse("miststar:textures/entity/deep_gel_creature.png");
    private static final ResourceLocation SHINE=ResourceLocation.parse("miststar:textures/entity/deep_gel_highlights.png");
    private static final ResourceLocation BODY=ResourceLocation.parse("miststar:textures/entity/abyssal_needle_swimmer.png");
    private final DeepGelGeometry.Pose film;
    private final ModelPart needle;
    AmbushRenderer(EntityRendererProvider.Context ctx,boolean gel) {
        super(ctx);
        film=gel?new DeepGelGeometry.Pose():null;
        needle=gel?null:AbyssalNeedleSwimmerParts.bake();
    }
    @Override public ResourceLocation getTextureLocation(AmbushAnimal mob) { return needle==null?FILM:BODY; }

    private void vertex(PoseStack.Pose pose,VertexConsumer out,DeepGelGeometry.Corner p,
                        int light,int overlay,Vector3f normal,int opacity) {
        out.addVertex(pose.pose(),film.value(0,p.x()),film.value(1,p.y()),film.value(2,p.z()))
                .setColor(255,255,255,opacity).setUv(p.u(),p.v()).setOverlay(overlay).setLight(light)
                .setNormal(normal.x,normal.y,normal.z);
    }

    private void gel(AmbushAnimal mob,float partial,PoseStack stack,MultiBufferSource buffers,int light,int overlay) {
        boolean preview=!mob.isAddedToLevel();
        int period=preview?32:160;
        int tick=mob.tickCount+(preview?0:mob.getId()*11);
        film.animate((Math.floorMod(tick,period)+partial)/period);
        var player=Minecraft.getInstance().player;
        boolean scan=player!=null && player.isHolding(Miststar.PDA.get());
        // 浅色外膜保持透光，斜对视线的边缘折光最强
        float visibility=preview || scan || mob.holding()?255:108;
        float glint=preview?242:scan?182:mob.holding()?145:56;
        draw(stack.last(),buffers.getBuffer(RenderType.entityNoOutline(FILM)),light,overlay,visibility,false);
        draw(stack.last(),buffers.getBuffer(RenderType.entityNoOutline(SHINE)),light,overlay,glint,true);
    }

    private void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,float strength,boolean shine) {
        var normal=new Vector3f();
        for(var f:DeepGelGeometry.SHELL) {
            int a=f.axis(),s=f.sign();
            normal.set(a==0?s:0,a==1?s:0,a==2?s:0);
            pose.normal().transform(normal).normalize();
            float edge=1-Math.abs(normal.z);
            float low=shine?.44f:.55f;
            int opacity=Math.round(strength*(low+(1-low)*edge*edge));
            vertex(pose,out,f.a(),light,overlay,normal,opacity);
            vertex(pose,out,f.b(),light,overlay,normal,opacity);
            vertex(pose,out,f.c(),light,overlay,normal,opacity);
            vertex(pose,out,f.d(),light,overlay,normal,opacity);
        }
    }
    @Override public void render(AmbushAnimal mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.translate(0,mob.getBbHeight()*.5,0);
        if (needle!=null) {
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partial,mob.xRotO,mob.getXRot())));
            pose.scale(1,-1,1);
            needle.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(BODY)),light,overlay);
        } else {
            gel(mob,partial,pose,buffers,light,overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
