package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class RockplateGiantDrakeParts {
    final ModelPart root=RockplateGiantDrakeGeometry.bake();
    private final ModelPart body=root.getChild("body"),neck=body.getChild("neck"),head=neck.getChild("head");
    private final ModelPart[] tail=new ModelPart[7],hip=new ModelPart[4],knee=new ModelPart[4],foot=new ModelPart[4];

    RockplateGiantDrakeParts() {
        for (int i=0;i<tail.length;i++) tail[i]=(i==0?body:tail[i-1]).getChild("tail"+i);
        for (int i=0;i<hip.length;i++) {
            hip[i]=body.getChild("hip"+i);
            knee[i]=hip[i].getChild("knee"+i);
            foot[i]=knee[i].getChild("foot"+i);
        }
    }

    void animate(RockplateGiantDrake mob,float partial) {
        float rise=mob.rise(partial),sip=mob.sip(partial);
        float stride=mob.previewGait>=0?1:mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*6,0,1):0;
        float phase=mob.previewGait>=0?mob.previewGait*Mth.TWO_PI:mob.walkAnimation.position(partial)*.76f;
        float sway=Mth.sin(phase)*stride;
        body.y=-42.4f-29*rise+1.2f*sway*sway;
        neck.xRot=.11f-.58f*rise+.57f*sip;
        neck.z=-46-6*sip;
        head.xRot=.075f*sip-neck.xRot;
        head.yRot=.035f*sway;
        head.getChild("jaw").xRot=.024f*sip;
        for (int i=0;i<tail.length;i++) {
            tail[i].xRot=i==0?-.20f-.19f*rise:.016f;
            tail[i].yRot=.009f*Mth.sin(i*.9f)+.022f*stride*Mth.sin(phase-i*.5f);
        }
        for (int i=0;i<hip.length;i++) {
            float diagonal=(i==0 || i==3)?1:-1;
            float down=-body.y-12-4*Math.max(0,diagonal*sway);
            float forward=8*diagonal*stride*Mth.cos(phase);
            plant(i,down,forward);
        }
    }

    // 背甲升降时反求膝角，让支撑腿始终踩在地上
    private void plant(int i,float down,float dz) {
        double bend=Math.acos(Math.min(1,Math.hypot(down,dz)/60))*(i<2?1:-1);
        double tilt=Math.atan2(dz,down);
        hip[i].xRot=(float)(tilt+bend);
        knee[i].xRot=(float)(-2*bend);
        foot[i].xRot=(float)(bend-tilt);
    }
}
