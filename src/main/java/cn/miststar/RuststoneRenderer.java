package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class RuststoneRenderer extends EntityRenderer<Ruststone> {
    private static final ModelResourceLocation WATCH=part("watch"),NUDGE=part("nudge");
    private static ModelResourceLocation part(String name) {
        return new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("miststar","item/ruststone_pebble_creature_"+name),"standalone");
    }
    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) {
        event.register(WATCH);
        event.register(NUDGE);
    }

    private static final ResourceLocation MASS=ResourceLocation.parse("miststar:textures/entity/ruststone_colossus.png");
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/ruststone_creature.png");
    private final ModelPart root=RuststoneCreatureParts.bake();
    RuststoneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.57f;
    }
    @Override public ResourceLocation getTextureLocation(Ruststone mob) { return mob.giant()?MASS:SKIN; }
    @Override public void render(Ruststone mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float walk=mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*10,0,1):.8f;
        shadowRadius=mob.giant()?2.1f:mob.combatAvatar()?1.35f:.57f*mob.getScale();
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        if (mob.giant()) {
            RuststoneColossusDisplay.render(pose.last(),buffers.getBuffer(RenderType.entitySolid(MASS)),
                    light,overlay,mob.walkAnimation.position(partial)*.45);
        } else if (mob.combatAvatar()) {
            // 巨型锈蚀怪战斗分体：直接参照锈蚀怪本体精细建模按大型比例呈现
            RuststoneCreatureParts.animate(root,age,Math.max(.35f,walk));
            float scale=2.5f;
            pose.scale(scale,-scale,scale);
            root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        } else if (mob.pebble() && entityRenderDispatcher.distanceToSqr(mob)<64) {
            var mc=Minecraft.getInstance();
            boolean shift=mob.shifting() || walk>.1f && Mth.sin(age*.55f)>0;
            pose.scale(.31f,.31f,.31f);
            pose.translate(-.5,0,-.5);
            mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(shift?NUDGE:WATCH),ItemStack.EMPTY,
                    light,overlay,pose,buffers.getBuffer(Sheets.cutoutBlockSheet()));
        } else {
            RuststoneCreatureParts.animate(root,age,walk);
            float scale=mob.getScale();
            pose.scale(scale,-scale,scale);
            root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
