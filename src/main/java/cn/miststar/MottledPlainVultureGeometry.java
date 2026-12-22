package cn.miststar;

import static cn.miststar.MottledPlainVultureMesh.*;

final class MottledPlainVultureGeometry extends RaptorRig {
    static final int CYCLE=48;
    static final float SCALE=1/32f;

    MottledPlainVultureGeometry() { super(MottledPlainVultureMesh.values(),SCALE); }

    void animate(float age,float bank,float stroke,float fold) {
        float p=age*(2*(float)Math.PI/CYCLE);
        float free=1-fold;
        float beat=stroke*free*(float)Math.sin(2*p);
        float trail=stroke*free*(float)Math.sin(2*p-.75f);
        var body=at(BODY).rotationZ(.22f*bank*free+.016f*beat);
        var neck=at(NECK).set(body).translate(0,-1.80f,-6).rotateX(fold*(.62f+.10f*(float)Math.sin(6*p)));
        at(HEAD).set(neck).translate(0,0,-4.5f).rotateY(.09f*(float)Math.sin(p)*free);
        at(TAIL).set(body).translate(0,0,8).rotateX(.09f+.055f*(float)Math.sin(p));
        side(-1,fold,beat,trail);
        side(1,fold,beat,trail);
    }

    private void side(int s,float fold,float beat,float trail) {
        var wing=at(s<0?WING_R:WING_L).set(at(BODY)).translate(s*4.1f,-1.35f,-3.6f)
                .rotateZ(s*.13f*beat).rotateY(-s*fold*1.50f).rotateX(-1.35f*fold);
        at(s<0?TIP_R:TIP_L).set(wing).translate(s*8f,0,0).rotateZ(s*.09f*trail);
        float tuck=1.35f*(1-fold);
        var leg=at(s<0?LEG_R:LEG_L).translation(s*2f,3.22f,1.4f).rotateX(tuck);
        at(s<0?FOOT_R:FOOT_L).set(leg).translate(0,5,0).rotateX(-tuck);
    }

    static Snapshot frame(float age,float bank,float stroke,float fold) {
        var bird=new MottledPlainVultureGeometry();
        bird.animate(age,bank,stroke,fold);
        return bird.snapshot();
    }
}
