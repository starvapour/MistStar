package cn.miststar;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

// 巨岩龙的甲片、七节尾和四足都以模型像素为单位。客户端骨架和命中共用同一组关节角
record RockplatePose(float rise,float sip,float stride,float phase,float sway) {
    static RockplatePose at(RockplateGiantDrake mob,float partial) {
        float stride=mob.previewGait>=0?1:mob.isAddedToLevel()?Mth.clamp(mob.walkAnimation.speed(partial)*6,0,1):0;
        float phase=mob.previewGait>=0?mob.previewGait*Mth.TWO_PI:mob.walkAnimation.position(partial)*.76f;
        return new RockplatePose(mob.rise(partial),mob.sip(partial),stride,phase,Mth.sin(phase)*stride);
    }

    float bodyY() { return -42.4f-29*rise+1.2f*sway*sway; }
    float neckPitch() { return .11f-.58f*rise+.57f*sip; }
    float neckZ() { return -46-6*sip; }
    float headPitch() { return .075f*sip-neckPitch(); }
    float headYaw() { return .035f*sway; }
    float jawPitch() { return .024f*sip; }
    float tailPitch(int i) { return i==0?-.20f-.19f*rise:.016f; }
    float tailYaw(int i) { return .009f*Mth.sin(i*.9f)+.022f*stride*Mth.sin(phase-i*.5f); }

    // 背甲升降时反求膝角，让支撑腿始终踩在地上
    record Leg(float hip,float knee,float foot) {}
    Leg leg(int i) {
        float diagonal=(i==0 || i==3)?1:-1;
        float down=-bodyY()-12-4*Math.max(0,diagonal*sway);
        float dz=8*diagonal*stride*Mth.cos(phase);
        double bend=Math.acos(Math.min(1,Math.hypot(down,dz)/60))*(i<2?1:-1);
        double tilt=Math.atan2(dz,down);
        return new Leg((float)(tilt+bend),(float)(-2*bend),(float)(bend-tilt));
    }

    private static final int[] BACK={-56,-37,-14,13,34,56},TOP={-29,-32,-34,-32,-29,-24};
    private static final int[] LENGTH={20,24,28,22,23,20},WIDTH={21,26,27,25,23,20},HEIGHT={12,13,14,12,12,10};
    private static final int[] TAIL={68,20,21,21,22,21,22},END={21,22,22,23,22,23,22};
    private static final float[] RX={13.5f,11.5f,9.5f,8,6,4.5f,3},RY={13,11,9,7.5f,6,4.5f,3};
    private static final float[] CAP={19,16,13,10.5f,9,6.5f,5};

    void build(RockplateGiantDrake mob,BodyBoxes out) {
        float s=mob.getScale()/16;
        var body=new Matrix4f().rotateY((180-mob.getYRot())*Mth.DEG_TO_RAD).scale(-s,-s,s).translate(0,bodyY(),0);
        var p=new Matrix4f();
        out.box(body,-18,-22,-54,18,22,36);
        out.box(body,-14,-1,-41,14,25,31);
        out.box(body,-16,-19,35,16,20,65);
        out.box(body,-14,-15,63,14,16,75);
        for (int i=0;i<6;i++) {
            float w=WIDTH[i]*.5f;
            int d=LENGTH[i],y=TOP[i],z=BACK[i];
            p.set(body).translate(0,y,z).rotateX((2-i)*.035f);
            out.box(p,-w,0,-1.5,w,HEIGHT[i],d-1.5);
            for (int sign=-1;sign<=1;sign+=2) {
                p.set(body).translate((w+2)*sign,y+10,z).rotateZ(.71f*sign).rotateX(.04f*(2-i));
                out.box(p,-8,-6,-2.4,8,6,d-3.4);
                p.set(body).translate((w+7.7f)*sign,y+24,z).rotateZ(.14f*sign);
                out.box(p,-4,-11,-.35,4,10,d-2.35);
            }
        }
        p.set(body).translate(0,2,neckZ()).rotateX(neckPitch());
        out.box(p,-12,-12,-42,12,13,3);
        out.box(p,-9,10,-34,9,16,-2);
        out.box(p,-15,-17,-22,15,-4,0);
        out.box(p,-13,-17.6,-36,13,-7.6,-21);
        p.translate(0,0,-36).rotateY(headYaw()).rotateX(headPitch());
        out.box(p,-13,-12,-23,13,10,3);
        out.box(p,-14,-15,-18,14,-6,4);
        out.box(p,-9,-13,-26,9,-6,-14);
        out.box(p,-11,-6,-34,11,5,-19);
        for (int x=-12;x<=12;x+=24) {
            out.box(p,x-2,-6,-24,x+2,0,-18);
            out.box(p,x-3,-11,-25,x+3,-6,-12);
            out.box(p,x-2.8,.5,-20,x+2.2,7.5,-7);
        }
        p.translate(0,4,-12).rotateX(jawPitch());
        out.box(p,-10,0,-21,10,7,3);
        out.box(p,-8,6,-18,8,9,2);
        p.set(body);
        for (int i=0;i<7;i++) {
            p.translate(0,i==0?4:0,TAIL[i]).rotateY(tailYaw(i)).rotateX(tailPitch(i));
            float w=RX[i],h=RY[i];
            out.box(p,-w,-h,-2,w,h,END[i]);
            out.box(p,-w-.5,-CAP[i],.4,w+.5,-CAP[i]+(int)h,END[i]-.6);
        }
        for (int i=0;i<4;i++) {
            boolean left=i%2==0;
            var angles=leg(i);
            p.set(body).translate(left?-17:17,5,i<2?-34:47).rotateX(angles.hip);
            out.box(p,-8,-7,-10,8,31,10);
            out.box(p,left?-11:3,-8,-11,left?-3:11,12,11);
            p.translate(0,30,0).rotateX(angles.knee);
            out.box(p,-6,-5,-7,6,29,7);
            out.box(p,left?-9:1,-6,-9,left?-1:9,9,9);
            out.box(p,-6.5,16,-8.5,6.5,23,8.5);
            p.translate(0,30,0).rotateX(angles.foot);
            out.box(p,-8,-2,-10,8,7,8);
            for (int toe=-1;toe<=1;toe++) out.box(p,5*toe-2,2,toe==0?-15:-14,5*toe+2,7,toe==0?-9:-8);
        }
    }
}
