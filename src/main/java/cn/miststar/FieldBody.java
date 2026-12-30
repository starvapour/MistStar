package cn.miststar;

import net.minecraft.ChatFormatting;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

// 按关节分段，保留颈下、腹下和尾巴两侧的空隙。坐标原点取脚点。
final class FieldBody {
    private FieldBody() {}

    private static final float LEAF_SIZE=2.35f;

    static void build(Wildlife.Leafback mob,BodyBoxes out) {
        boolean sitting=mob.isPassenger() && mob.getVehicle()!=null && mob.getVehicle().shouldRiderSit();
        float body=mob.yBodyRot;
        if (sitting && mob.getVehicle() instanceof LivingEntity mount) {
            float turn=Mth.clamp(Mth.wrapDegrees(mob.yHeadRot-mount.yBodyRot),-85,85);
            body=mob.yHeadRot-turn+(Math.abs(turn)>50?turn*.2f:0);
        }
        float look=Mth.wrapDegrees(mob.yHeadRot-body)*Mth.DEG_TO_RAD;
        float nod=mob.getXRot()*Mth.DEG_TO_RAD;
        if (mob.isFullyFrozen()) body+=(float)(Math.cos(mob.tickCount*3.25)*Math.PI*.4);
        var root=new Matrix4f().rotationY((180-body)*Mth.DEG_TO_RAD);
        if (mob.hasCustomName()) {
            var name=ChatFormatting.stripFormatting(mob.getName().getString());
            if ("Dinnerbone".equals(name) || "Grumm".equals(name)) {
                root.translate(0,mob.getBbHeight()+.1f,0).rotateZ(Mth.PI);
                look=-look;
                nod=-nod;
            }
        }
        // WildRenderer 的像素坐标向下，脚底在第 24 行。
        float scale=mob.getScale(),pixel=LEAF_SIZE*(mob.isBaby()?.55f:1)*scale/16;
        root.translate(0,24*pixel+.001f*scale,0).scale(-pixel,-pixel,pixel);
        float beat=mob.tickCount+(mob.getId()&63);
        float amount=sitting?0:Math.min(1,mob.walkAnimation.speed());
        float step=sitting?0:mob.walkAnimation.position()*(mob.isBaby()?3:1)*.34f;
        float fold=mob.fold(1);
        var trunk=new Matrix4f(root).translate(0,(4.4f+.13f*Mth.sin(beat*1.7f))*fold,0);
        var joint=new Matrix4f();
        out.box(trunk,-6.5,4.35,-9,6.5,16,9);
        out.box(trunk,-5.5,7,-10,5.5,15,10);
        out.box(trunk,-4.5,14.4,-7,4.5,16.4,7);
        for (int i=0;i<4;i++) {
            boolean front=i<2;
            float swing=Mth.cos(step+(i==0 || i==3?0:Mth.PI))*amount*.38f;
            joint.set(root).translate(i%2==0?4:-4,14+2.45f*fold,front?-6:6)
                    .rotateX(Mth.lerp(fold,swing,front?-.99f:.99f));
            out.box(joint,-2.5,-3,-2.5,2.5,10,2.5);
        }
        // 头和尾尖绕上一级关节旋转，不能直接把端点绕躯干旋转。
        joint.set(trunk).translate(0,9,-7).rotateY(.14f*Mth.sin(beat*.041f))
                .rotateX(Mth.lerp(fold,.49f+.04f*Mth.sin(beat*.09f),1.36f));
        out.box(joint,-3,-6,-3,3,2,3);
        out.box(joint,-2.5,-12,-2.6,2.5,-4,2.4);
        joint.translate(0,-12,0).rotateY(Mth.clamp(look,-.82f,.82f)*(1-fold))
                .rotateX(Mth.lerp(fold,-.53f+Mth.clamp(nod,-.41f,.52f)+.036f*Mth.sin(beat*.14f),-1.3f));
        double half=fold<.77f?3.22:3;
        out.box(joint,-half,-3,-4,half,2,2);
        out.box(joint,-2.5,-1,-7,2.5,2,-3);
        out.box(joint,-2,.9,-6.6,2,2.9,-2.6);
        float sway=.12f+amount*.14f;
        joint.set(trunk).translate(0,9,8).rotateY(sway*Mth.sin(beat*.13f)).rotateX(-.33f+.31f*fold);
        out.box(joint,-3,-3,0,3,3,6);
        out.box(joint,-2,-2,5,2,2,11);
        joint.translate(0,0,10).rotateY(sway*Mth.sin(beat*.13f-.9f)).rotateX(-.11f);
        out.box(joint,-1.5,-1.5,0,1.5,1.5,5);
        out.box(joint,-1,-1,5,1,1,9);
        out.box(joint,-.5,-.5,9,.5,.5,12);

        // 只取背上蕨叶和泡菌的冠部，剪掉的菌盖不再截住射线。
        for (int i=0;i<9;i++) {
            int x=(i*7)%9-4,z=i*2-8,h=2+i%4;
            float roll=(i%3-1)*.17f+.09f*Mth.sin(beat*.11f+z)+amount*.12f*Mth.sin(step);
            joint.set(trunk).translate(x,5,z).rotateZ(roll).rotateY(i*.82f);
            out.box(joint,-2,-h-1,-1.5,2,-h+2,1.5);
        }
        if (!mob.isSheared()) for (int i=0;i<5;i++) {
            int x=i%2==0?4:-4,z=i*3-6,h=4+i%3;
            out.box(trunk,x-1.5,3.4-h,z-1.5,x+1.5,6-h,z+1.5);
        }
    }

    static void build(BlueSpineDrake mob,BodyBoxes out) {
        float age=mob.wings.hit(mob);
        boolean dive=mob.diving();
        var root=new Matrix4f().translation(0,mob.getBbHeight()*.55f,0)
                .rotateY((180-mob.getYRot())*Mth.DEG_TO_RAD).rotateX(-mob.getViewXRot(1)*Mth.DEG_TO_RAD);
        float flight=dive?.45f:1,beat=dive?0:.8f;
        float floor=dive?BlueSpineDrakeGeometry.groundOffset(age,flight,beat,1,0):0;
        float pixel=BlueSpineDrakeGeometry.SCALE/16;
        root.translate(0,-.64f,0).scale(-pixel,-pixel,pixel).translate(0,floor,0);
        var joint=new Matrix4f();
        var wing=new Matrix4f();
        for (var s:BlueSpineDrakeGeometry.SECTIONS) {
            var id=s.id();
            // 头颈、尾羽和腿沿前一关节累乘。翼膜、外翼与覆羽分别从同侧翼根出发。
            if (s.parent().isEmpty() || s.parent().equals("body")) joint.set(root);
            else if (s.parent().equals("wing_n") || s.parent().equals("wing_p")) joint.set(wing);
            var p=BlueSpineDrakeGeometry.pose(s,age,flight,beat,dive?1:0,0);
            joint.translate(p.x(),p.y(),p.z()).rotateZYX(p.roll(),p.yaw(),p.pitch());
            switch (id) {
                case "body" -> {
                    root.set(joint);
                    out.box(joint,-4.8,-3.5,-8,4.8,4.5,8);
                    out.box(joint,-3.9,-5.15,-5.8,4.1,6,5.2);
                    out.box(joint,-2.8,-2.1,6.2,2.8,3.3,11.2);
                }
                case "head" -> {
                    out.box(joint,-2.8,-3.2,-4.6,2.8,2,3);
                    out.box(joint,-1.9,-1.58,-11,2.1,1.69,-4);
                    out.box(joint,-1.42,-1.1,-13.88,1.58,1.2,-10);
                    out.box(joint,-.91,-.48,-16.01,1.09,.52,-13);
                }
                case "chin_spine" -> {
                    out.box(joint,-.98,-.73,-.94,1.08,13.22,1.09);
                    out.box(joint,-.56,13.15,-.45,.46,29.98,.55);
                }
                case "wing_n", "wing_p" -> {
                    wing.set(joint);
                    joint.scale(s.side(),1,1);
                    out.box(joint,-.81,-1.05,-4.08,7.19,1.95,1.92);
                    out.box(joint,6.1,-.85,-1.9,26.4,.24,1.4);
                    out.box(joint,21.7,-1.65,-2.3,25.7,1.35,2.7);
                }
                case "wing_n_inner_canvas", "wing_p_inner_canvas", "wing_n_outer_canvas", "wing_p_outer_canvas" -> {
                    joint.scale(s.side(),1,BlueSpineDrakeGeometry.membraneTension(flight));
                    membrane(joint,out,id.endsWith("_outer_canvas"));
                }
                case "leg_n", "leg_p" -> {
                    double x=s.side()*.64;
                    out.box(joint,x-2,-2.38,-1.8,x+2,6.62,2.2);
                    out.box(joint,-.94,4.27,-.91,1.06,8.27,1.09);
                }
                case "foot_n", "foot_p" -> {
                    out.box(joint,-.85,-1.88,-.77,1.15,2.12,1.23);
                    out.box(joint,-.54,.88,-.48,.46,5.88,.52);
                    out.box(joint,-1.33,5.38,-2.36,1.33,6.45,.67);
                }
                default -> {
                    if (id.contains("_plume_")) {
                        joint.scale(s.side(),1,1);
                        out.box(joint,-.45,-.49,0,2.05,.53,7);
                    } else for (var b:s.boxes()) {
                        out.box(joint,b.x(),b.y(),b.z(),b.x()+b.w(),b.y()+b.h(),b.z()+b.d());
                    }
                }
            }
        }
    }

    // 贴图透明的翼尖前后缘留空。内外翼用各自纹理岛的像素坐标，从翼根向外分段。
    private static void membrane(Matrix4f joint,BodyBoxes out,boolean outer) {
        double y=-.68+BlueSpineDrakeGeometry.MEMBRANE_INSET,Y=.32-BlueSpineDrakeGeometry.MEMBRANE_INSET;
        if (outer) {
            joint.translate(-3.75f,0,-3.16f);
            out.box(joint,0,y,0,9,Y,15.5);
            out.box(joint,9,y,1,17,Y,13.6);
            out.box(joint,17,y,1,27,Y,11);
            out.box(joint,27,y,1,30,Y,9);
            out.box(joint,30,y,2,34,Y,6.8);
            out.box(joint,34,y,3,36,Y,5);
        } else {
            joint.translate(-.84f,0,-3.8f);
            out.box(joint,0,y,0,10,Y,23.7);
            out.box(joint,10,y,0,17,Y,20.6);
            out.box(joint,17,y,1,23,Y,18.5);
            out.box(joint,23,y,1,27,Y,16.5);
        }
    }

    private static final float FLOOR=IridescentArmoredDrakeGeometry.groundOffset(0,0);

    static void build(RainbowDrake mob,BodyBoxes out) {
        float lower=mob.graze(1);
        float stride=Mth.clamp(mob.walkAnimation.speed()*3.5f,0,1)*(1-lower);
        float age=mob.walkAnimation.position()*3.1f;
        float pixel=mob.getScale()*IridescentArmoredDrakeGeometry.SCALE/16;
        var root=new Matrix4f().rotationY((180-mob.yBodyRot)*Mth.DEG_TO_RAD)
                .scale(pixel,-pixel,pixel).translate(0,FLOOR,0);
        var joint=new Matrix4f();
        // 共享虹甲龙的关节表和步态。颈后紧跟头、腿后紧跟脚掌、尾根后紧跟尾尖。
        for (var section:IridescentArmoredDrakeGeometry.SECTIONS) {
            var id=section.id();
            if (id.startsWith("seam_")) continue;
            var p=IridescentArmoredDrakeGeometry.pose(section,age,stride,lower);
            if (section.parent().isEmpty() || section.parent().equals("body")) joint.set(root);
            joint.translate(p.x(),p.y(),p.z()).rotateZYX(p.roll(),p.yaw(),p.pitch());
            switch (id) {
                case "body" -> {
                    out.box(joint,-7.49,-6.31,-13.9,7.52,6.69,15.2);
                    out.box(joint,-5.92,3.94,-13.21,6.08,8.94,13.79);
                    out.box(joint,-6.86,-4.98,11.13,7.14,7.02,21.13);
                    out.box(joint,-5.73,-4.35,17.66,6.27,5.65,23.66);
                }
                case "head" -> {
                    out.box(joint,-4.08,-4.35,-4.62,4.08,3.16,3.38);
                    out.box(joint,-3.21,-1.45,-7.79,3.14,2.96,-2.79);
                    out.box(joint,-2.45,-.72,-9.06,2.55,2.28,-7.06);
                }
                case "neck", "tail_root", "tail_end" -> {
                    for (var b:section.boxes()) out.box(joint,b.x(),b.y(),b.z(),b.x()+b.w(),b.y()+b.h(),b.z()+b.d());
                }
                default -> {
                    if (id.startsWith("plate_row_")) {
                        double half=id.charAt(id.length()-1)>='5'?6.5:8.5;
                        out.box(joint,-half,-2.35,-2,half,2.45,2);
                    } else if (id.endsWith("_paw")) {
                        double x=section.side()*1.39;
                        out.box(joint,x-2.8,-1.7,-3,x+2.8,4.3,3);
                        out.box(joint,x-3,2.55,-5.75,x+3,5.55,2.15);
                    } else {
                        double x=section.side()*(id.startsWith("fore_")?2.4:2.9);
                        out.box(joint,x-3.12,-1.92,-3.94,x+3.12,9.25,4.06);
                    }
                }
            }
        }
    }
}
