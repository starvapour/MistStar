package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class OceanSquidRenderer extends EntityRenderer<OceanSquid> {
    private static final ResourceLocation YOUNG=skin("shatterbone_squid_young");
    @Override protected float getShadowRadius(OceanSquid mob) {return mob.isBaby()?.39f:super.getShadowRadius(mob);}
    private static final ResourceLocation SPOTS=skin("abyssal_lantern_squid_spots");
    private final ResourceLocation texture;
    private final ModelPart body;
    private final java.util.LinkedHashMap<Integer,java.util.List<AbyssalLanternSquidGeometry.Face>> poses=new java.util.LinkedHashMap<>();

    OceanSquidRenderer(EntityRendererProvider.Context ctx,boolean lantern) {
        super(ctx);
        texture=skin(lantern?"abyssal_lantern_squid":"shatterbone_squid");
        body=lantern?null:ShatterboneSquidParts.bake();
        shadowRadius=lantern?.16f:.85f;
    }
    private static ResourceLocation skin(String id) {
        return ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+id+".png");
    }
    @Override public ResourceLocation getTextureLocation(OceanSquid squid) { return squid.isBaby()?YOUNG:texture; }

    @Override public void render(OceanSquid mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(mob.isInvisible())return;
        float age=mob.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(1,-1,1);
        if(mob.isBaby()) {
            pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(YOUNG));
            YoungShatter.draw(age,mob.brace(),(x,y,z,u,v,nx,ny,nz)->out.addVertex(pose.last(),x,y,z)
                    .setColor(-1).setUv(u,v).setOverlay(overlay).setLight(light).setNormal(pose.last(),nx,ny,nz));
            pose.popPose();
            super.render(mob,yaw,partial,pose,buffers,light);
            return;
        }
        var base=buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        if (body==null) {
            // 同群共享每一刻的腕足网格，贴窗和自由游动各用一套
            int frame=(int)age%96;
            var mesh=poses.computeIfAbsent(frame+(mob.clinging()?96:0),
                    k->AbyssalLanternSquidParts.pose(frame,mob.clinging()?1:0));
            if (poses.size()>12) poses.pollFirstEntry();
            AbyssalLanternSquidParts.renderBase(pose,base,light,overlay,mesh);
            float tint=mob.clinging()?1:mob.chasing()?0:.22f+.19f*Mth.sin(age*.18f);
            var spots=mob.escaping()?RenderType.entityCutoutNoCull(SPOTS):RenderType.entityTranslucentEmissive(SPOTS,false);
            AbyssalLanternSquidParts.renderSpots(pose,buffers.getBuffer(spots),light,overlay,mesh,tint);
        } else {
            boolean jet=mob.chasing() || mob.escaping();
            ShatterboneSquidParts.animate(body,age,jet?1:0,jet?.22f:.88f,mob.chasing());
            body.render(pose,base,light,overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
