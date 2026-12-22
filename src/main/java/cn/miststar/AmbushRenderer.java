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
    private static final DeepGelGeometry.Mesh[] SHAPES=new DeepGelGeometry.Mesh[40];
    private final ModelPart needle;
    AmbushRenderer(EntityRendererProvider.Context ctx,boolean gel) {
        super(ctx);
        needle=gel?null:AbyssalNeedleSwimmerParts.bake();
    }
    @Override public ResourceLocation getTextureLocation(AmbushAnimal mob) { return needle==null?FILM:BODY; }

    private static void vertex(PoseStack.Pose pose,VertexConsumer out,DeepGelGeometry.Vertex p,double u,double v,
                               int light,int overlay,Vector3f normal,float visibility) {
        normal.set((float)p.nx(),(float)p.ny(),(float)p.nz());
        pose.normal().transform(normal).normalize();
        float edge=1-Math.abs(normal.z);
        int opacity=Math.round(visibility>0 ? visibility*(.48f+.52f*edge*edge)
                : -visibility*(.08f+.92f*edge*edge));
        out.addVertex(pose.pose(),(float)p.x(),(float)p.y(),(float)p.z()).setColor(255,255,255,opacity)
                .setUv((float)u,(float)v).setOverlay(overlay).setLight(light).setNormal(normal.x,normal.y,normal.z);
    }
    private static void film(AmbushAnimal mob,PoseStack stack,MultiBufferSource buffers,int light,int overlay) {
        int frame=Math.floorMod(mob.tickCount+mob.getId()*11,160)/4;
        if (SHAPES[frame]==null) SHAPES[frame]=DeepGelGeometry.atSeconds(frame*.2);
        var mesh=SHAPES[frame];
        var pose=stack.last();
        var n=new Vector3f();
        var player=Minecraft.getInstance().player;
        boolean scan=player!=null && player.isHolding(Miststar.PDA.get());
        float visibility=scan || mob.holding() || !mob.isAddedToLevel()?255:176;
        // 1.21.1 entityTranslucent discards the original film's 15–25/255 alpha values.
        draw(mesh,pose,n,buffers.getBuffer(RenderType.entityNoOutline(FILM)),light,overlay,visibility);
        float glint=!mob.isAddedToLevel()?242:scan?182:mob.holding()?145:56;
        draw(mesh,pose,n,buffers.getBuffer(RenderType.entityNoOutline(SHINE)),light,overlay,-glint);
    }
    private static void draw(DeepGelGeometry.Mesh mesh,PoseStack.Pose pose,Vector3f n,VertexConsumer out,
                             int light,int overlay,float visibility) {
        var points=mesh.vertices();
        for (var f:mesh.faces()) {
            vertex(pose,out,points[f.a()],f.au(),f.av(),light,overlay,n,visibility);
            vertex(pose,out,points[f.b()],f.bu(),f.bv(),light,overlay,n,visibility);
            vertex(pose,out,points[f.c()],f.cu(),f.cv(),light,overlay,n,visibility);
            vertex(pose,out,points[f.c()],f.cu(),f.cv(),light,overlay,n,visibility);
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
            pose.scale(1.31f,1.36f,1.31f);
            film(mob,pose,buffers,light,overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
