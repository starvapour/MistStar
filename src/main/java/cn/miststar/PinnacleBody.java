package cn.miststar;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

// 实体判定和模型共用动作，坐标使用极天鸟骨架的原始单位
final class PinnacleBody {
    private final BodyBoxes out;
    private final Matrix4f body,limb=new Matrix4f();

    @FunctionalInterface
    interface Joint {
        void pose(PinnacleBirdGeometry.Section part,float x,float y,float z,float pitch,float yaw,float roll,float width,float height);
    }

    private static float smooth(float v) {
        v=Mth.clamp(v,0,1);
        return v*v*(3-2*v);
    }

    static void animate(PinnacleBird mob,float partial,boolean frontSeat,Joint target) {
        float age=mob.poseAge(partial);
        float glide=mob.spread(partial);
        float bank=Mth.clamp(Mth.wrapDegrees(mob.getYRot()-mob.yRotO)*.12f,-1,1);
        float ground=mob.grounded(partial);
        float flare=mob.braking(partial);
        float lift=mob.liftAngle(partial);
        float launch=mob.preparing()?glide:mob.climbing()?1-smooth(lift/85):0;
        float contact=mob.feeding() || mob.preparing()?1:flare;
        float landing=mob.feeding()?1-smooth(ground/10):flare;
        float squat=mob.feeding()?Mth.sin(Mth.PI*smooth(ground/13)):0;
        float peck=mob.feeding() && ground>=31 ? (float)Math.pow(Math.max(0,Mth.cos((ground-40)*Mth.TWO_PI/90)),3):0;
        // 接矿和认主各有一次俯身，共用落脚补偿以免与自行啄食叠加
        float meal=mob.mealAge(partial),look=0;
        if (meal>=0) {
            float release=1-smooth((meal-16)/4);
            float bite=smooth(meal/3)*(1-smooth((meal-5)/4));
            look=mob.mealSide()*smooth((meal-6)/5)*release;
            float bow=mob.bows()?smooth((meal-10)/5)*release:0;
            squat=Mth.lerp(smooth(meal/3)*release,squat,bow);
            peck=peck*(1-smooth(meal/3)*release)+.8f*bite+.42f*bow;
        }
        float legs=glide*(1-contact);
        float sink=3.1f*squat+3.6f*peck;
        float beat=Mth.sin(age*.46f)*.13f*landing;
        float bodyPitch=0;
        for (var s:PinnacleBirdGeometry.SECTIONS) {
            var p=PinnacleBirdGeometry.pose(s,age,glide,glide,bank*(1-contact));
            float y=p.y(),z=p.z(),pitch=p.pitch(),yaw=p.yaw(),roll=p.roll(),width=1,height=1;
            int side=s.side();
            switch (s.id()) {
                case "body" -> {
                    y+=4*glide*contact+sink;
                    pitch=pitch*(1-contact)-.12f*landing*(1-contact)+.43f*peck;
                    bodyPitch=pitch;
                    roll*=1-contact;
                }
                case "head" -> {
                    // 前座第一人称单独让出视线，实际头颈判定保持外部观察者所见的位置
                    if (frontSeat) {
                        y+=5;
                        pitch+=.32f;
                    } else pitch+=.17f*landing+.76f*peck-.68f*launch;
                    yaw+=.33f*look;
                    roll+=.24f*look;
                    z-=2*peck;
                    y+=3*peck;
                }
                case "tail" -> {
                    pitch+=.38f*landing-.28f*launch;
                    width+=.42f*landing;
                }
                case "arm_n","arm_p" -> {
                    height+=.044f*glide*Mth.sin(age*.32f);
                    roll-=side*(.38f*landing+beat+.23f*launch);
                }
                case "fore_n","fore_p" -> roll+=side*(.14f*landing-beat*.55f);
                case "hand_n","hand_p" -> {
                    pitch-=.46f*landing;
                    yaw+=side*.24f*landing;
                }
                case "foot_n","foot_p" -> {
                    // 逆转躯干俯仰，啄食时脚踝固定在落点
                    pitch=-.89f*legs-bodyPitch;
                    float ankleY=14.9f-6.35f*legs-sink;
                    float ankleZ=-.85f+4.35f*legs-2*landing*(1-contact);
                    float tilt=bodyPitch*contact;
                    y=ankleY*Mth.cos(tilt)+ankleZ*Mth.sin(tilt);
                    z=ankleZ*Mth.cos(tilt)-ankleY*Mth.sin(tilt);
                }
            }
            target.pose(s,p.x(),y,z,pitch,yaw,roll,width,height);
        }
    }

    private PinnacleBody(PinnacleBird mob,BodyBoxes out) {
        this.out=out;
        float unit=PinnacleBirdGeometry.SCALE/16;
        body=new Matrix4f().rotationY((180-mob.getYRot())*Mth.DEG_TO_RAD).scale(PinnacleBird.SIZE)
                .translate(0,1.5f,0).rotateX(mob.liftAngle(1)*Mth.DEG_TO_RAD);
        if (mob.deathTime>0) body.rotateZ(Math.min(90,5*(mob.deathTime+1))*Mth.DEG_TO_RAD);
        body.translate(0,-1.5f,0).scale(unit,-unit,unit);
    }

    static void build(PinnacleBird mob,BodyBoxes out) {
        animate(mob,1,false,new PinnacleBody(mob,out)::joint);
    }

    private void joint(PinnacleBirdGeometry.Section s,float x,float y,float z,float pitch,float yaw,float roll,float width,float height) {
        // 翼按肱、前臂、腕顺序下传变换，头、尾、双脚和另一翼各自从躯干重新起算
        var pose=s.parent().isEmpty()?body:limb;
        if (s.parent().equals("body")) pose.set(body);
        pose.translate(x,y,z).rotateZYX(roll,yaw,pitch).scale(width,height,1);
        if (s.side()<0) pose.scale(-1,1,1);
        switch (s.id()) {
            case "body" -> {
                // 胸腹轮廓和收细的尾根
                out.box(pose,-8.55,-8.7,-18.35,8.55,9.85,10.65);
                out.box(pose,-7.25,-6,-20.4,7.25,6.55,-18.2);
                out.box(pose,-5.9,-10.75,-11,5.9,-8.5,12.25);
                out.box(pose,-6.35,9.4,-11,6.35,10.65,5.1);
                out.box(pose,-4.55,10.45,-9,4.55,13.35,4.2);
                out.box(pose,-7.3,-9.2,10,7.3,5.7,16.3);
                out.box(pose,-6.35,-5.5,16.2,6.35,4.25,23.9);
            }
            case "head" -> {
                // 头冠、脸颊和下钩的喙尖
                out.box(pose,-6.68,-4.2,-7.2,6.68,4.2,8.69);
                out.box(pose,-5,-6.35,-5.55,5,-4,4.5);
                out.box(pose,-4.75,-3.8,-8,4.75,6.65,2.1);
                out.box(pose,-3.32,-2.55,-13.4,3.32,3.35,-7.9);
                out.box(pose,-1.7,-1.35,-15.8,1.7,3.45,-13.3);
            }
            case "tail" -> {
                // 尾端中间短，两侧长羽分别延伸
                out.box(pose,-9.85,-1.92,-3,9.85,1.3,10.35);
                out.box(pose,-10.3,-1.1,10.3,10.3,.8,20.8);
                out.box(pose,-10.85,-.5,20.7,-4.2,.72,24.95);
                out.box(pose,4.2,-.5,20.7,10.85,.72,24.95);
            }
            case "arm_n","arm_p" -> {
                // 肩部保留腹面的气孔，后缘只覆盖次级飞羽
                out.box(pose,-.9,-2.95,-5.1,21.5,2.3,12.5);
                out.box(pose,1.15,-4.2,-4.2,18,3.5,5.85);
                out.box(pose,1,-1.9,-6.35,18,1,-5);
                out.box(pose,-.5,-1.9,12.4,20.35,1.1,16.5);
                out.box(pose,0,-.75,16.4,20.5,1.1,23.7);
            }
            case "fore_n","fore_p" -> {
                // 前臂和两层覆羽
                out.box(pose,-4.2,-2.7,-5.55,17.85,1.95,9.7);
                out.box(pose,-1.85,-1.7,9.6,17.9,1.1,12.9);
                out.box(pose,-1.4,-.75,12.8,18.2,1.1,23.6);
            }
            case "hand_n","hand_p" -> {
                // 腕段主羽逐级收尖，外侧最长的翼尖独立伸出
                out.box(pose,-3.6,-1.9,-3.3,11.5,.85,5);
                out.box(pose,-1.9,-1.55,3.75,16,1.3,10.4);
                out.box(pose,11.4,-.9,-3.3,22.3,1,3.8);
                out.box(pose,15.9,0,3.7,20.9,1.15,8);
                out.box(pose,-1.2,-.6,10.3,16.8,1.1,16.55);
                out.box(pose,-.4,-.5,16.5,11.6,.85,20.95);
            }
            case "foot_n","foot_p" -> {
                // 足踝、前趾和后钩
                out.box(pose,-1.95,-3.55,-1.9,2.1,5.4,2.1);
                out.box(pose,-1.9,5.15,-8.2,1.9,7.1,1.35);
                out.box(pose,-.96,5.65,1.3,.35,7.11,4.55);
            }
        }
        if (s.side()<0) pose.scale(-1,1,1);
    }
}
