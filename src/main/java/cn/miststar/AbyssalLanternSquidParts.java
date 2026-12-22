package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class AbyssalLanternSquidParts {
    private static final ResourceLocation SPOTS=ResourceLocation.parse("miststar:textures/entity/abyssal_lantern_squid_spots.png");
    private final ModelPart body=AbyssalLanternSquidGeometry.bake(0);
    private final ModelPart dots=AbyssalLanternSquidGeometry.bake(.018f);

    private static void animate(ModelPart model,float phase,boolean cling,boolean jet) {
        // 喷水收臂，贴玻璃时隔腕向前轻敲，吸盘的法线朝向腕束内部
        for(int i=0;i<8;i++) {
            float angle=(i+.5f)*Mth.TWO_PI/8;
            float wave=Mth.sin(phase+i*.76f);
            var arm=model.getChild("arm"+i);
            arm.setPos(-3.22f*Mth.sin(angle),2.53f*Mth.cos(angle),-5.5f);
            arm.zRot=angle;
            arm.xRot=cling?.18f+.05f*wave:jet?.045f+.03f*wave:.16f+.086f*wave;
            arm.yRot=.055f*Mth.sin(phase-angle);
            var tip=arm.getChild("tip");
            tip.xRot=cling?(i%2==0?.56f:.42f+.28f*wave):jet?-.05f:.12f*Mth.sin(phase+.9f*i-1);
            tip.yRot=.08f*Mth.cos(phase+angle);
        }
        float beat=.12f+.21f*Mth.sin(phase*2);
        model.getChild("fin1").zRot=beat;
        model.getChild("fin-1").zRot=-beat;
    }

    void render(OceanSquid mob,float age,PoseStack pose,MultiBufferSource buffers,RenderType skin,int light,int overlay) {
        float phase=age*Mth.TWO_PI/32;
        boolean cling=mob.clinging(),jet=mob.chasing() || mob.escaping();
        animate(body,phase,cling,jet);
        animate(dots,phase,cling,jet);
        pose.scale(.5f,.5f,.5f);
        body.render(pose,buffers.getBuffer(skin),light,overlay);
        float tint=cling?1:mob.chasing()?0:.27f+.2f*Mth.sin(phase);
        int color=0xff0000ff | (int)(180-97*tint)<<16 | (int)(121+126*tint)<<8;
        var glow=mob.escaping()?RenderType.entityCutoutNoCull(SPOTS):RenderType.entityTranslucentEmissive(SPOTS,false);
        dots.render(pose,buffers.getBuffer(glow),light,overlay,color);
    }
}
