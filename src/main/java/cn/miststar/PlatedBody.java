package cn.miststar;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

// 局部坐标沿用骨架的模型像素。先把原点放在脚下，再按实际身体朝向翻转模型轴。
final class PlatedBody {
    private PlatedBody() {}

    private static Matrix4f root(float yaw,float scale,float floor) {
        float unit=scale/16;
        return new Matrix4f().translation(0,floor*unit,0).rotateY((180-yaw)*Mth.DEG_TO_RAD).scale(-unit,-unit,unit);
    }

    static void build(WoodlandPlatedBeast mob,BodyBoxes out) {
        float age=mob.walkAnimation.position(1)*4.6f;
        float speed=Math.min(1,mob.walkAnimation.speed(1)*2);
        float bend=mob.bend(1);
        var trunk=root(mob.yBodyRot,mob.getScale()*WoodlandPlatedBeastGeometry.SCALE,WoodlandPlatedBeastGeometry.FLOOR);
        var limb=new Matrix4f();
        // 颈头、四条腿与短尾各自从躯干起步，链内按骨架顺序累乘关节。
        for (var s:WoodlandPlatedBeastGeometry.SECTIONS) {
            var p=WoodlandPlatedBeastGeometry.pose(s,age,bend,speed);
            if (s.parent().equals("trunk")) limb.set(trunk);
            var part=s.parent().isEmpty()?trunk:limb;
            part.translate(p.x(),p.y(),p.z()).rotateZYX(p.roll(),p.yaw(),p.pitch());
            switch (s.kind()) {
                case 0 -> {
                    out.box(part,-10,-10.7,-16.8,10,8.4,12.7);
                    out.box(part,-6.5,5.8,12.6,6.5,7.4,16.4);
                    out.box(part,-9,-10.6,9,9,5.9,23.1);
                    out.box(part,-11,-15.6,-16.8,11,-9,-4.8);
                    out.box(part,-10.5,-14,-5.8,10.5,-8.1,14.8);
                    out.box(part,-8.5,-13.1,14.4,8.5,-7,22.5);
                    out.box(part,-12.9,-9.9,-15.7,12.9,.1,14.6);
                    out.box(part,-11.2,-8.4,15.1,11.2,.25,22.2);
                    if (mob.loaded()) out.box(part,-7.5,-21.75,-5,7.5,-13.8,5.4);
                }
                case 1 -> out.box(part,-8,-10.2,-10.9,8,5.4,2.2);
                case 2 -> {
                    out.box(part,-7,-8.3,-11.7,7,6.4,1.7);
                    out.box(part,-8.8,-6,-13.75,8.8,1.9,-5.7);
                    out.box(part,-6,-4.3,-17.8,6,3.9,-10.3);
                }
                case 3 -> out.box(part,-4.5,-3.2,-4.6,4.5,11.3,4.6);
                case 4 -> out.box(part,-3.5,-1.3,-3.4,3.5,10.1,3.7);
                case 5 -> out.box(part,-3.3,-.9,-7,3.4,2.37,1.7);
                case 6 -> out.box(part,-4,-4.9,-1.5,4,4.6,7.6);
                case 7 -> out.box(part,-2.5,-3.3,-1.2,2.5,2.6,4.2);
            }
        }
    }

    static void build(SpiralHornDrake mob,BodyBoxes out) {
        float age=mob.tickCount;
        float walk=Math.min(1,mob.walkAnimation.speed(1)*3);
        float stride=mob.walkAnimation.position(1)*5.5f;
        float yaw=mob.getYRot();
        float look=mob.stance()==SpiralHornDrake.REST?Mth.wrapDegrees(mob.getYHeadRot()-yaw)*Mth.DEG_TO_RAD:0;
        float phase=(age+Math.floorMod(mob.getId(),160))%160;
        float toss=mob.stance()==SpiralHornDrake.BRAKE?.65f:phase<19?Mth.sin(phase*Mth.PI/19):0;
        var root=root(yaw,SpiralHornDrakeGeometry.SCALE,0);
        var part=new Matrix4f();
        for (var s:SpiralHornDrakeGeometry.SECTIONS) {
            if (!s.parent().isEmpty() && s.side()!=0) {
                // 两支角都在头部局部坐标内。沿螺线分段，保留角圈中央和双角之间的空隙。
                var horn=s.boxes();
                for (int i=0;i<horn.size();i+=3) {
                    var b=horn.get(i);
                    float x=b.x(),y=b.y(),z=b.z(),X=x+b.w(),Y=y+b.h(),Z=z+b.d();
                    for (int j=i+1;j<Math.min(i+3,horn.size());j++) {
                        var c=horn.get(j);
                        x=Math.min(x,c.x());y=Math.min(y,c.y());z=Math.min(z,c.z());
                        X=Math.max(X,c.x()+c.w());Y=Math.max(Y,c.y()+c.h());Z=Math.max(Z,c.z()+c.d());
                    }
                    out.box(part,x,y,z,X,Y,Z);
                }
                continue;
            }
            if (s.parent().isEmpty()) part.set(root);
            var p=SpiralHornDrakeGeometry.pose(s,s.side()==0?age:stride,walk,look,toss,mob.brace(1),3);
            part.translate(p.x(),p.y(),p.z()).rotateZYX(p.roll(),p.yaw(),p.pitch());
            switch (s.id()) {
                case "trunk" -> {
                    out.box(part,-11,-27,-12,11,-9.5,11);
                    out.box(part,-9.5,-28.3,9,9.5,-13,19);
                    out.box(part,-9.2,-30.6,-20.5,9.2,-11.3,-11);
                    out.box(part,-9,-32,-14,9,-26,4);
                    out.box(part,-1.5,-33.4,-16.7,1.5,-26,17.3);
                    out.box(part,-12.7,-26.2,-13,12.7,-16.2,-3);
                    out.box(part,-12.1,-24.7,6,12.1,-14.7,15);
                }
                case "tail" -> {
                    out.box(part,-6,-5,-2,6,5,9);
                    out.box(part,-5,-3.4,7,5,4.6,15);
                }
                case "tail_mid" -> {
                    out.box(part,-4,-3,-2,4,3,8);
                    out.box(part,-3,-2.4,6,3,2.6,14);
                }
                case "tail_tip" -> {
                    out.box(part,-2,-2,-2,2,2,6);
                    out.box(part,-1,-1.1,5,1,.9,11);
                }
                case "head" -> {
                    out.box(part,-8,-11,-15,8,7.6,0);
                    out.box(part,-10.2,-9,-16.3,10.2,5,-4.4);
                    out.box(part,-5,-7,-19,5,1,-14);
                    out.box(part,-6.3,-3.7,-23.3,6.3,6.2,-15);
                }
                default -> {
                    out.box(part,-4.8,-3.4,-5.2,4.8,13,4.9);
                    out.box(part,-3.5,11,-3.6,3.5,19,3.4);
                    out.box(part,-4,17,-7,4,20,4);
                }
            }
        }
    }

    static void build(FootmawDrake mob,BodyBoxes out) {
        float walk=Mth.clamp(mob.walkAnimation.speed(1)*3,0,1);
        // 翻身时所有骨节会整体抬升至最低的足缘，需使用同一帧的姿态。
        var frame=FootmawDrakeGeometry.frame(mob.tickCount,walk,mob.blend(FootmawDrake.DRINK,1),
                mob.blend(FootmawDrake.KICK,1),mob.blend(FootmawDrake.ROLL,1),mob.blend(FootmawDrake.FEAR,1),
                mob.blend(FootmawDrake.FEED,1),mob.blend(FootmawDrake.LOOK,1));
        var root=root(mob.yBodyRot,mob.getScale()*FootmawDrakeGeometry.SCALE,0);
        var part=new Matrix4f();
        for (int i=0;i<frame.length;i++) {
            var s=FootmawDrakeGeometry.SECTIONS.get(i);
            var p=frame[i];
            part.set(root).translate(p.x(),p.y(),p.z()).rotateZYX(p.roll(),p.yaw(),p.pitch()).scale(p.sx(),p.sy(),p.sz());
            switch (s.kind()) {
                case FootmawDrakeGeometry.RIBS -> {
                    out.box(part,-10.2,-8.4,-15,10.2,7,15);
                    out.box(part,-9,-6,-17,9,6,17);
                    out.box(part,-8,-9.7,-11,8,9,11);
                    out.box(part,-11.9,-4.7,-11.1,11.9,4.4,11.2);
                }
                case FootmawDrakeGeometry.NECK -> {
                    float r=s.boxes().getFirst().w()*.5f;
                    double w=r+(s.index()%2==0?.9:.15);
                    out.box(part,-w,-r-.5,-2.55,w,r+.82,2.54);
                }
                case FootmawDrakeGeometry.HEAD -> {
                    out.box(part,-5.7,-4.5,-6.55,5.7,3.5,2.4);
                    out.box(part,-5,-4.2,-3,5,3.5,5);
                    out.box(part,-3,-2.2,-7.2,3,4.15,2);
                }
                case FootmawDrakeGeometry.TAIL -> {
                    float r=s.boxes().getFirst().w()*.5f;
                    out.box(part,-r-.1,-r-.34,-2.62,r+.1,r+(s.index()<5?.45:.1),2.54);
                }
                case FootmawDrakeGeometry.UPPER -> out.box(part,-4.7,-2.35,-4.7,4.7,9.6,4.7);
                case FootmawDrakeGeometry.LOWER -> out.box(part,-3.12,-1.32,-3.12,3.12,8.31,3.12);
                case FootmawDrakeGeometry.FOOT -> out.box(part,-4,-1,-5.1,4,4,5.1);
            }
        }
    }

    static void build(Waveblade mob,BodyBoxes out) {
        float phase=mob.walkAnimation.position(1)*.18f+mob.tickCount*.016f;
        float gait=Math.min(1,mob.walkAnimation.speed(1)*2);
        float cross=mob.cross(1),slash=mob.slash(1);
        var root=root(mob.getYRot(),WavebladeGeometry.SCALE,0);
        var body=new Matrix4f(root);
        var head=new Matrix4f();
        var part=new Matrix4f();
        for (var s:WavebladeGeometry.SECTIONS) {
            int kind=s.kind();
            if (kind!=1 && kind!=2 && kind!=4 && kind!=5 && kind!=8 && kind!=9 && kind!=10 && kind!=12) continue;
            var p=WavebladeGeometry.pose(s,phase,gait,cross,slash);
            // 触须从头部逐节弯曲，步足和前肢已在整虫坐标中单独解算。
            var pose=kind==1?body:kind==2?head:part;
            if (kind==2 || kind==5) pose.set(body);
            if (kind==4 && s.index()==0) pose.set(head);
            if (kind>=8) pose.set(root);
            pose.translate(p.x(),p.y(),p.z()).rotateZYX(p.roll(),p.yaw(),p.pitch()).scale(p.sx(),p.sy(),p.sz());
            switch (kind) {
                case 1 -> {
                    out.box(pose,-8,-17,-16,8,-3,15);
                    out.box(pose,-7.5,-15.4,12.7,7.5,-5.4,19.7);
                    out.box(pose,-7.2,-21.1,-21.3,7.2,-7,-15);
                    out.box(pose,-11.2,-17,-20.4,11.2,-6,17.6);
                    out.box(pose,-9.3,-23.7,-17.1,9.3,-15,17.6);
                    out.box(pose,-3,-25,-17.8,3,-21,15);
                }
                case 2 -> {
                    out.box(pose,-6.8,-4.7,-5.9,6.8,3,2.2);
                    out.box(pose,-5.7,-4.7,-7.5,5.7,3,-5.8);
                }
                case 4 -> {
                    var b=s.boxes().getFirst();
                    out.box(pose,b.x(),b.y(),b.z(),b.x()+b.w(),b.y()+b.h(),b.z()+b.d());
                }
                case 5 -> {
                    // 两侧长绒向外斜垂，沿根部独立取形，保留步足间的净空。
                    int j=s.index();
                    double bottom=Math.max(8.16+j%3,9+(j+1)%3);
                    out.box(pose,s.side()<0?-4.43:-.3,-2.15,-3.1,s.side()<0?.3:4.72,bottom,2.26);
                }
                case 8 -> out.box(pose,-2.1,-.57,-1.61,2.1,8.25,1.64);
                case 9 -> {
                    if (s.index()==0) {
                        out.box(pose,-1.6,-.75,-1.5,1.4,3.25,1.5);
                        out.box(pose,-1.28,3.2,-.87,.72,9.2,1.13);
                    } else out.box(pose,-1.6,-.75,-1.5,1.4,9.2,1.5);
                }
                case 10 -> out.box(pose,-2,-1.3,-4.3,2,0,1.9);
                case 12 -> {
                    // 刀足的金属刃尖随腕转动，只取实体一次，不计发光层和离体冲击。
                    out.box(pose,-1.5,-.9,-1.6,1.5,1.1,1.4);
                    out.box(pose,-1.05,.9,-1.89,1.04,6,1);
                    out.box(pose,-.48,5.69,-1.8,.61,8.07,-.62);
                }
            }
        }
    }

    // 翼膜按实色轮廓分为内外半片。各折轴的前缘另有厚实的翼骨，末缘的透明缺口留空。
    private static final int[] OPEN={-12,-6,-4,6,13,15};
    private static final int[] LEADING={-8,-10,-12,-13,-10,-6};
    private static final int[] INNER={13,21,22,27,23,13};
    private static final int[] OUTER={15,25,26,22,23,12};

    static void build(GeothermalDrake mob,BodyBoxes out) {
        float open=Math.min(10,mob.display())*.1f;
        float crouch=Math.max(0,mob.display()-10)*.1f;
        var root=root(mob.getYRot(),1.04f,11);
        var body=new Matrix4f(root).translate(0,1.7f*crouch,0);
        out.box(body,-7,-7,-14,7,4,-1);
        out.box(body,-6.5,-6,-2,6.5,5,17);
        out.box(body,-4,-6,-21,4,2,-13);
        out.box(body,-3,-8,-13,3,-6,-4);
        var part=new Matrix4f(body).translate(0,-4+1.6f*crouch,-20-.8f*crouch).rotateX(.08f*crouch);
        out.box(part,-6,-5.5,-8,6,3,2);
        out.box(part,-4.5,-3.5,-12,4.5,1,-7);
        part.translate(0,1.25f,-5.5f).rotateX(.04f*open+.43f*crouch);
        out.box(part,-4,0,-6,4,2,0);
        part.set(body).translate(0,0,16).rotateX(-.13f+.04f*crouch);
        out.box(part,-3,-3,0,3,3,10);
        out.box(part,-2,-1.5,9,3,3.5,18);
        out.box(part,0,0,17,4,4,25);
        part.translate(2,2,24).rotateY(-.39f+.07f*(float)Math.sin(mob.tickCount*.065f)).rotateX(.11f);
        out.box(part,-1.5,-1.5,0,1.5,1.5,7);
        out.box(part,-1,0,6,1,2,13);
        out.box(part,-.5,.5,12,.5,1.5,21);
        for (int side=-1;side<=1;side+=2) {
            // 伏低时肩随躯干下移，脚掌仍留在地面。
            for (int z=-9;z<=10;z+=19) {
                out.box(body,side*6.5-2.5,-3,z-3,side*6.5+2.5,6,z+3);
                out.box(root,side*7-1.5,4,z-1.5,side*7+1.5,10,z+1.5);
                out.box(root,side*7-2.5,8.75,z-5,side*7+2.5,11,z+2);
            }
            part.set(body).scale(side,1,1).translate(4,-6,-1);
            float previous=0;
            for (int k=0;k<OPEN.length;k++) {
                int folded=k%2==0?-79:76;
                float angle=folded+open*(OPEN[k]-folded);
                part.rotateZ((angle-previous)*Mth.DEG_TO_RAD);
                previous=angle;
                int front=LEADING[k];
                out.box(part,0,-1,front,6,1,front+3);
                if (k==3) out.box(part,0,-2,-14,3,2,-10);
                out.box(part,0,-.35,front,3,.35,INNER[k]);
                out.box(part,3,-.35,front,6,.35,OUTER[k]);
                part.translate(6,0,0);
            }
        }
    }
}
