package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;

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
        var pose=RockplatePose.at(mob,partial);
        body.y=pose.bodyY();
        neck.xRot=pose.neckPitch();
        neck.z=pose.neckZ();
        head.xRot=pose.headPitch();
        head.yRot=pose.headYaw();
        head.getChild("jaw").xRot=pose.jawPitch();
        for (int i=0;i<tail.length;i++) {
            tail[i].xRot=pose.tailPitch(i);
            tail[i].yRot=pose.tailYaw(i);
        }
        for (int i=0;i<hip.length;i++) {
            var leg=pose.leg(i);
            hip[i].xRot=leg.hip();
            knee[i].xRot=leg.knee();
            foot[i].xRot=leg.foot();
        }
    }
}
