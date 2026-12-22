package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;

final class DrapeRenderer extends EntityRenderer<DrapeWorm> {
    private static final ResourceLocation RIBBON=ResourceLocation.parse("miststar:textures/entity/cave_drape_worm.png");
    DrapeRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(DrapeWorm worm) { return RIBBON; }
    @Override public void render(DrapeWorm worm,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (worm.isInvisible()) return;
        var dir=worm.wall();
        float time=worm.tickCount+partial+(worm.isAddedToLevel()?worm.getId()%104:0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-dir.toYRot()));
        pose.translate(0,.88,.2);
        pose.scale(1,-1,1);
        CaveDrapeWormParts.render(pose,draw.getBuffer(RenderType.entityCutoutNoCull(RIBBON)),light,
                OverlayTexture.NO_OVERLAY,time,worm.projecting()?1:.72f);
        pose.popPose();
        var mc=Minecraft.getInstance();
        if (worm.projecting() && mc.player!=null && mc.player.isUnderWater() && mc.player.distanceToSqr(worm)<225) {
            var anchor=worm.blockPosition();
            var rock=worm.level().getBlockState(anchor.relative(dir));
            if (!rock.isSolidRender(worm.level(),anchor.relative(dir)) || rock.hasBlockEntity()) rock=Blocks.STONE.defaultBlockState();
            var sideways=dir.getClockWise();
            double offset=.045*Math.sin(time*.08);
            for (int i=0;i<3;i++) for (int dy=-1;dy<=1;dy++) {
                var at=anchor.relative(dir.getOpposite(),i).above(dy);
                if (!worm.level().getBlockState(at).is(Blocks.WATER)) continue;
                pose.pushPose();
                pose.translate(at.getX()-worm.getX()+sideways.getStepX()*offset,at.getY()-worm.getY(),
                        at.getZ()-worm.getZ()+sideways.getStepZ()*offset);
                mc.getBlockRenderer().renderSingleBlock(rock,pose,draw,light,OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
        super.render(worm,yaw,partial,pose,draw,light);
    }

    static final class Mirage extends EntityRenderer<MirageBeast> {
        private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/mirage_beast.png");
        private final net.minecraft.client.model.geom.ModelPart root=MirageBeastParts.bake();
        Mirage(EntityRendererProvider.Context context) { super(context); }
        @Override public ResourceLocation getTextureLocation(MirageBeast beast) { return SKIN; }
        @Override public void render(MirageBeast beast,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
            if (beast.isInvisible() || beast.hidden() && !beast.isCurrentlyGlowing()) return;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.scale(1,-1,1);
            MirageBeastParts.animate(root,beast.tickCount+partial+beast.getId(),1,true);
            MirageBeastParts.renderWithCells(root,pose,draw.getBuffer(RenderType.entityTranslucent(SKIN)),light,OverlayTexture.NO_OVERLAY);
            pose.popPose();
            super.render(beast,yaw,partial,pose,draw,light);
        }
    }
}
