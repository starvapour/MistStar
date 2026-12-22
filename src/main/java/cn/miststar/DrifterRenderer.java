package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class DrifterRenderer extends EntityRenderer<Drifter> {
    private final ModelPart body;
    private final ResourceLocation skin;
    private static final ResourceLocation SPECTRUM=texture("air_sac_jellyfish_iridescent");
    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+name+".png");
    }

    DrifterRenderer(EntityRendererProvider.Context context,String id) {
        super(context);
        boolean jelly=id.equals("air_sac_jellyfish");
        skin=texture(id);
        body=jelly?null:id.equals("nightglow_butterfly")?NightglowParts.bake():CelestialSongbirdParts.bake();
        shadowRadius=jelly?.15f:.09f;
    }
    @Override public ResourceLocation getTextureLocation(Drifter mob) { return skin; }
    @Override public void render(Drifter mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(1,-1,1);
        if (body==null) {
            pose.translate(0,-.42,0);
            var type=AirSacJellyfishParts.tissueType(skin,SPECTRUM,mob.level().isDay() && mob.level().canSeeSky(mob.blockPosition()));
            if (mob.leaking()) pose.scale(1.1f,.34f,1.12f);
            float shrink=mob.leaking() || mob.hurtTime>0 || mob.getDeltaMovement().y<-.2?1:0;
            AirSacJellyfishParts.renderTissue(pose,buffers.getBuffer(type),light,overlay,age,shrink,.6f);
        } else if (mob.butterfly()) {
            float active=Drifter.moonlit(mob.level()) && (!PlanetEcology.nativeWorld(mob.level()) || WeatherView.visibleSky(mob.level(),mob.blockPosition()))?1:0;
            NightglowParts.animate(body,age,active);
            body.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(skin)),light,overlay);
            var wings=buffers.getBuffer(RenderType.entityTranslucent(texture("nightglow_butterfly_wings")));
            NightglowParts.drawWings(pose,wings,null,age,active,0,light,overlay);
            if (active>0) {
                var dots=buffers.getBuffer(RenderType.entityTranslucent(texture("nightglow_butterfly_emissive")));
                NightglowParts.drawWings(pose,null,dots,age,active,1,light,overlay);
            }
        } else {
            CelestialSongbirdParts.animate(body,age,mob.onGround()?0:1,mob.getDeltaMovement().lengthSqr()<.003?1:0);
            body.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(skin)),light,overlay);
            boolean far=mob.isAddedToLevel() && entityRenderDispatcher.distanceToSqr(mob)>16;
            SongbirdPlumes.render(body,age,!mob.onGround(),far,pose,buffers,light,overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
