package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;

import static cn.miststar.GeothermalDrakeGeometry.*;

final class GeothermalDrakeParts {
    private static final float[] OPEN_ANGLES={-12,-6,-4,6,13,15};
    final ModelPart root=bake();
    private final ModelPart body=root.getChild("body");
    private final ModelPart head=body.getChild("head");
    private final ModelPart jaw=head.getChild("jaw");
    private final ModelPart tail=body.getChild("tail");
    private final ModelPart tip=tail.getChild("tip");
    private final ModelPart[][] wings=new ModelPart[2][FOLDS];

    GeothermalDrakeParts() {
        for (int i=0;i<2;i++) {
            int side=2*i-1;
            ModelPart parent=body;
            for (int k=0;k<FOLDS;k++) {
                parent=parent.getChild("fold"+side+"_"+k);
                wings[i][k]=parent;
            }
        }
    }

    void pose(int display,float age) {
        float open=Math.min(10,display)*.1f;
        float crouch=Math.max(0,display-10)*.1f;
        body.y=1.7f*crouch;
        head.y=-4+1.6f*crouch;
        head.z=-20-.8f*crouch;
        head.xRot=.08f*crouch;
        jaw.xRot=.04f*open+.43f*crouch;
        tail.xRot=-.13f+.04f*crouch;
        tip.yRot=-.39f+.07f*(float)Math.sin(age*.065f);
        tip.xRot=.11f;
        for (int i=0;i<2;i++) {
            float prev=0;
            for (int k=0;k<FOLDS;k++) {
                float folded=(k%2==0?-79:76);
                float angle=folded+open*(OPEN_ANGLES[k]-folded);
                wings[i][k].zRot=(2*i-1)*(float)Math.toRadians(angle-prev);
                prev=angle;
            }
        }
    }
}
