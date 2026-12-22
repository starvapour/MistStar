package cn.miststar;

import static cn.miststar.BonecrackerBirdParts.*;

final class BonecrackerBirdGeometry extends RaptorRig {
    static final float SCALE=1/24f;
    static final int CYCLE=32;

    BonecrackerBirdGeometry() { super(BonecrackerBirdParts.values(),SCALE); }

    void animate(float age,boolean meal,boolean flight) {
        float p=age*(2*(float)Math.PI/CYCLE);
        float breath=.15f*(float)Math.sin(p);
        float beat=(float)Math.sin(4*p);
        float y=-9+breath+(flight?.55f*beat:0);
        at(BODY).translation(0,y,0).rotateX(meal?.065f:-.12f);
        at(TAIL).translation(0,y,5).rotateX(.15f+.07f*(float)Math.sin(2*p-.8f));
        at(NECK).translation(meal?.8f:0,y,-2).rotateX(meal?.18f:-.16f);
        if (meal) {
            float tap=.5f+.5f*(float)Math.cos(6*p);
            at(HEAD).translation(1.8f,-11.65f+.65f*tap,-4.9f).rotateX(.77f+.49f*tap);
        } else {
            float look=(float)Math.sin(p)*.21f;
            at(HEAD).translation(0,y-(flight?2f:3.36f),flight?-5.5f:-4.5f)
                    .rotateY(look).rotateX(.06f+.06f*(float)Math.sin(2*p));
        }
        side(-1,p,y,meal,flight);
        side(1,p,y,meal,flight);
    }

    private void side(int s,float p,float y,boolean meal,boolean flight) {
        var wing=at(s<0?WING_R:WING_L).translation(s*4.2f,y-1.9f,-4.6f);
        if (flight) wing.rotateZ(s*.47f*(float)Math.sin(4*p)).rotateY(-s*.10f);
        else wing.rotateY(-s*1.55f).rotateX(-1.45f+.03f*(float)Math.sin(p));
        var tip=at(s<0?TIP_R:TIP_L).set(wing).translate(s*5,0,.45f);
        if (flight) tip.rotateZ(s*.25f*(float)Math.sin(4*p-.8f));

        boolean raised=meal && s>0;
        float angle=flight?1.2f:raised?-1f:0;
        var leg=at(s<0?LEG_R:LEG_L).translation(s*1.85f,flight?y+3.5f:raised?-5f:-4.07f,raised?-4.1f:-1.5f)
                .rotateX(angle);
        at(s<0?FOOT_R:FOOT_L).set(leg).translate(0,4,0).rotateX(-angle);
    }

    static Snapshot frame(float age,boolean meal,boolean flight) {
        var bird=new BonecrackerBirdGeometry();
        bird.animate(age,meal,flight);
        return bird.snapshot();
    }
}
