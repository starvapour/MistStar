package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class DuskFireflyRenderer extends EntityRenderer<DuskFirefly> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/dusk_bark_firefly.png");
    private static final ResourceLocation FAINT=ResourceLocation.parse("miststar:textures/entity/dusk_bark_firefly_faint.png");
    private static final int COUNT=6;
    private static final float UNIT=DuskBarkFireflyGeometry.SCALE/16;
    private final float[] x=new float[COUNT],y=new float[COUNT],tilt=new float[COUNT],feelers=new float[COUNT];

    DuskFireflyRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override public ResourceLocation getTextureLocation(DuskFirefly band) { return SKIN; }

    // 以头部和腹端的接触点逐段转折，六对支点始终落在同一树皮表面
    private void chain(float seed,float age) {
        float u=0,v=0;
        float phase=age*Mth.TWO_PI/DuskBarkFireflyGeometry.CYCLE;
        for (int i=0;i<COUNT;i++) {
            float wave=phase-i*.74f+seed;
            float a=.12f*Mth.sin(seed)+.19f*Mth.sin(i*.97f+seed)+.09f*Mth.sin(wave);
            float dx=UNIT*Mth.cos(a),dy=UNIT*Mth.sin(a);
            tilt[i]=a-Mth.HALF_PI;
            x[i]=u+4.05f*dx;
            y[i]=v+4.05f*dy;
            u+=DuskBarkFireflyGeometry.STEP*dx;
            v+=DuskBarkFireflyGeometry.STEP*dy;
            feelers[i]=.5f+.5f*Mth.sin(phase*2+i*1.67f+seed);
        }
        for (int i=0;i<COUNT;i++) {
            x[i]-=u*.5f;
            y[i]-=v*.5f;
        }
    }

    private void draw(PoseStack pose,VertexConsumer buffer,int light,int overlay,boolean far,float glow) {
        for (int i=0;i<COUNT;i++) {
            pose.pushPose();
            pose.translate(x[i],y[i],0);
            pose.mulPose(Axis.ZP.rotation(tilt[i]));
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            DuskBarkFireflyParts.draw(pose,buffer,light,overlay,far,feelers[i],glow);
            pose.popPose();
        }
    }

    @Override public void render(DuskFirefly band,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (band.isInvisible()) return;
        boolean preview=!band.isAddedToLevel();
        boolean far=!preview && entityRenderDispatcher.distanceToSqr(band)>9*9;
        long clock=preview?band.tickCount:band.level().getGameTime();
        long day=preview?12000:band.level().getDayTime();
        float glow=Mth.lerp(partial,DuskFirefly.glow(day,clock),DuskFirefly.glow(day,clock+1));
        float seed=preview?.55f:(band.getUUID().hashCode()&255)*Mth.TWO_PI/256;
        chain(seed,band.tickCount%DuskBarkFireflyGeometry.CYCLE+partial);
        pose.pushPose();
        if (preview || band.attached()) {
            pose.mulPose(Axis.YP.rotationDegrees(preview?-yaw:-band.face().toYRot()));
            pose.translate(0,band.getBbHeight()*.5,preview?0:-band.getBbWidth()*.5+.002);
        } else {
            pose.translate(0,.002,0);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
        }
        int overlay=LivingEntityRenderer.getOverlayCoords(band,0);
        draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,overlay,far,0);
        if (glow>.003f) {
            int warm=LightTexture.pack(Math.max(13,LightTexture.block(light)),LightTexture.sky(light));
            draw(pose,buffers.getBuffer(RenderType.entityTranslucentEmissive(FAINT)),warm,overlay,far,glow);
        }
        pose.popPose();
        super.render(band,yaw,partial,pose,buffers,light);
    }
}
