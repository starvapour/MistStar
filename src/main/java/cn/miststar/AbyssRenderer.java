package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import cn.miststar.LongbodyTwistwormGeometry.Pass;
import cn.miststar.LongbodyTwistwormParts.Glow;

final class AbyssRenderer<T extends Mob> extends EntityRenderer<T> {
    private final ResourceLocation texture;
    private final ModelPart fish;
    private final BipolarEelMesh eel;
    private final ModelPart[] layers;
    private static final ResourceLocation GLOW=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/longbody_twistworm_glow.png");
    AbyssRenderer(EntityRendererProvider.Context ctx,String key) {
        super(ctx);
        texture=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+key+".png");
        fish=key.equals(AbyssFish.TUBE)?TripleTubeFishParts.bake():null;
        eel=key.equals(AbyssFish.EEL)?new BipolarEelMesh():null;
        layers=key.equals(RockbedAnimal.WORM)?new ModelPart[]{LongbodyTwistwormParts.bake(Pass.CORE),
                LongbodyTwistwormParts.bake(Pass.GLOW),LongbodyTwistwormParts.bake(Pass.SKIN)}:null;
    }
    @Override public ResourceLocation getTextureLocation(T mob) { return texture; }

    @Override public void render(T mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        if (mob instanceof AbyssFish animal) {
            pose.translate(0,mob.getBbHeight()*.5f,0);
            pose.mulPose(Axis.XP.rotationDegrees(-mob.getXRot()));
            if (mob.isAddedToLevel() && !mob.isInWater()) pose.mulPose(Axis.ZP.rotationDegrees(82));
            pose.scale(1,-1,1);
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
            if (fish!=null) {
                TripleTubeFishParts.animate(fish,age/26f);
                fish.render(pose,out,light,overlay);
            } else {
                float phase=age%BipolarEelGeometry.TURN_CYCLE/BipolarEelGeometry.TURN_CYCLE;
                float flip=mob.isAddedToLevel()?animal.roll(partial)
                        :Math.clamp(.5f-(float)Math.cos(phase*2*Math.PI),0,1);
                eel.render(pose.last(),out,light,overlay,age,.65f,flip);
            }
        } else if (mob instanceof RockbedAnimal animal) {
            float tuck=animal.curled()?1:0;
            if (animal.disc()) {
                if (!mob.isAddedToLevel()) {
                    var timer=net.minecraft.client.Minecraft.getInstance().getTimer();
                    age=mob.level().getGameTime()%RockbedDiscStarfishGeometry.CYCLE+timer.getGameTimeDeltaPartialTick(false);
                }
                else age=mob.tickCount%RockbedDiscStarfishGeometry.CYCLE+partial;
                float scale=mob.getScale();
                pose.scale(scale,-scale,scale);
                RockbedDiscStarfishParts.draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(texture)),age,tuck,light,overlay);
            } else {
                pose.translate(0,.04,0);
                pose.scale(1,-1,1);
                for (int i=0;i<3;i++) {
                    boolean glow=i==1;
                    if (glow && Math.sin(age*.18)<-.25) continue;
                    var pass=i==0?Pass.CORE:glow?Pass.GLOW:Pass.SKIN;
                    LongbodyTwistwormParts.animate(layers[i],pass,age,.85f,tuck,Glow.ON);
                    var type=glow?RenderType.eyes(GLOW):i==0?RenderType.entityCutoutNoCull(texture):RenderType.entityTranslucent(texture);
                    layers[i].render(pose,buffers.getBuffer(type),glow?LightTexture.FULL_BRIGHT:light,overlay);
                }
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
