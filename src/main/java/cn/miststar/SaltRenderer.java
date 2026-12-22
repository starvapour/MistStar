package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;

final class SaltRenderer<T extends PathfinderMob> extends EntityRenderer<T> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/mirror_snake.png");
    private static final ResourceLocation CARAPACE=ResourceLocation.parse(SaltGrinderBugGeometry.TEXTURE);
    private static final ResourceLocation CRYSTAL=ResourceLocation.parse("miststar:textures/block/salt_crust_top.png");
    private final MirrorSnakeParts snake;
    private final SaltGrinderBugParts bug;
    private static final ModelPart grain=grain();

    SaltRenderer(EntityRendererProvider.Context ctx,boolean isSnake) {
        super(ctx);
        snake=isSnake?new MirrorSnakeParts():null;
        bug=isSnake?null:new SaltGrinderBugParts();
    }
    private static ModelPart grain() {
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("grain",CubeListBuilder.create().texOffs(2,2).addBox(-1,-1,-1,2,2,2),PartPose.ZERO);
        return LayerDefinition.create(mesh,16,16).bakeRoot().getChild("grain");
    }
    @Override public ResourceLocation getTextureLocation(T mob) { return snake==null?CARAPACE:SKIN; }

    private static int tint(MirrorSnake animal,boolean preview) {
        if (preview) return 0xffffffff;
        var ray=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(animal.position()).normalize();
        var w=animal.level();
        var p=animal.blockPosition();
        int floor=SaltFlat.salt(w,p.below())?0xfffffff9:0xffe4cb9e;
        if (!w.canSeeSky(p)) return 0xffadb1be;
        float up=(float)Math.clamp((ray.y-.24)*1.5,0,1);
        int sky=net.minecraft.util.FastColor.ARGB32.lerp(.4f,0xff000000 | w.getBiome(p).value().getSkyColor(),0xffffffff);
        int reflected=net.minecraft.util.FastColor.ARGB32.lerp(up,floor,sky);
        // The salt seen through the shallow layer stands in for the reflected crust at grazing angles.
        if (animal.mode()==MirrorSnake.BURIED) return (int)(48+164*up*up)<<24 | reflected & 0xffffff;
        return reflected;
    }
    private void snake(MirrorSnake animal,PoseStack pose,MultiBufferSource buffers,float t,int light,int overlay) {
        boolean preview=!animal.isAddedToLevel();
        byte mode=animal.mode();
        float elapsed=Math.max(0,t-animal.poseAge);
        float fan=preview?Mth.clamp(.75f+Mth.sin(t*.09f),0,1):mode==MirrorSnake.FAN?Math.min(1,elapsed*.34f):0;
        float raise=mode==MirrorSnake.RAISE?Mth.clamp(elapsed*.25f,0,1):0;
        if (mode==MirrorSnake.BURIED) pose.translate(0,-.110,0);
        float sway=mode==MirrorSnake.BURIED?.12f:mode==MirrorSnake.SPIN?0:1;
        if (mode==MirrorSnake.SPIN) {
            // Rotate about the last ring, rather than the midpoint.
            var tip=MirrorSnakeGeometry.pose(MirrorSnakeGeometry.SECTIONS.get(MirrorSnakeGeometry.RINGS-1),t,sway,0);
            double x=-tip.x()*MirrorSnakeGeometry.SCALE/16,z=tip.z()*MirrorSnakeGeometry.SCALE/16;
            pose.translate(x,0,z);
            pose.mulPose(Axis.YP.rotationDegrees(Math.min(20,elapsed)*Math.min(20,elapsed)*2.7f));
            pose.translate(-x,0,-z);
        }
        if (mode==MirrorSnake.CLIMB) pose.mulPose(Axis.XP.rotationDegrees(48));
        // Two sign changes preserve outward winding for the reflective pass.
        pose.scale(-1,-1,1);
        snake.animate(t,sway,fan,raise);
        var material=mode==MirrorSnake.BURIED?RenderType.entityTranslucentCull(SKIN):RenderType.entityCutoutNoCull(SKIN);
        snake.root.render(pose,buffers.getBuffer(material),light,overlay,tint(animal,preview));
        if (mode==MirrorSnake.RAISE && elapsed%7<4) {
            pose.pushPose();
            snake.root.translateAndRotate(pose);
            snake.root.getChild("ring0").translateAndRotate(pose);
            pose.translate(0,-1.68,-8.1);
            pose.scale(.20f,.13f,.97f);
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(CRYSTAL));
            grain.render(pose,out,light,overlay,0xff704355);
            for (int i=-1;i<=1;i+=2) {
                pose.pushPose();
                pose.translate(i*1.44,0,-1.64);
                pose.scale(.6f,.8f,.8f);
                grain.render(pose,out,light,overlay,0xff8a4656);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    private void grinder(SaltGrinder insect,PoseStack pose,MultiBufferSource buffers,float t,int light,int overlay) {
        boolean preview=!insect.isAddedToLevel(),feeding=preview || insect.state()!=SaltGrinder.WALK;
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(CRYSTAL));
        if (!preview && insect.state()==SaltGrinder.CLUSTER) {
            for (int i=0;i<10;i++) {
                float angle=i*2.4f+t*.032f,r=.12f+.095f*(i%4);
                pose.pushPose();
                pose.translate(r*Mth.cos(angle),.027,r*Mth.sin(angle));
                pose.scale(.32f,.22f,.49f);
                grain.render(pose,out,light,overlay,0xff312526);
                pose.popPose();
            }
        }
        float scale=SaltGrinderBugGeometry.SCALE*(preview?1:4);
        pose.translate(0,.21f*scale,0);
        pose.scale(scale,-scale,scale);
        if (feeding) {
            pose.pushPose();
            pose.translate(.34,.04,-.76);
            pose.scale(.68f,.65f,.75f);
            grain.render(pose,out,light,overlay);
            pose.popPose();
        }
        bug.pose(t,feeding).render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(CARAPACE)),light,overlay);
    }

    @Override public void render(T mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float t=mob.tickCount+partial;
        if (mob instanceof MirrorSnake animal) snake(animal,pose,buffers,t,light,overlay);
        if (mob instanceof SaltGrinder insect) grinder(insect,pose,buffers,t,light,overlay);
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
