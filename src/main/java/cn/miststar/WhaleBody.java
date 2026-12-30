package cn.miststar;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;

final class WhaleBody {
    private WhaleBody() {}

    private static Matrix4f center(Entity mob) {
        return new Matrix4f().translation(0,mob.getBbHeight()*.5f,0)
                .rotateY((180-mob.getYRot())*Mth.DEG_TO_RAD);
    }

    // 诱音鲸按两刻一帧游动，幼鲸的关节与轮廓都不同
    static void build(EchoBasinWhale mob,BodyBoxes out) {
        boolean calf=mob.isBaby();
        int cycle=calf?96:160;
        int tick=GiantBody.cycle(mob,cycle)/2*2;
        var joints=EchoBasinWhaleGeometry.joints((double)tick/cycle,1,calf);
        float unit=EchoBasinWhaleGeometry.ADULT_SCALE*EchoBasinWhaleGeometry.VISUAL_SCALE*mob.getScale()/16;
        var base=center(mob).scale(-unit,-unit,unit);
        for (var joint:joints) base.mul(joint,joint);
        for (var box:calf?CALF:WHALE) {
            out.box(joints[box[0]],box[1],box[2],box[3],box[1]+box[4],box[2]+box[5],box[3]+box[6]);
        }
    }

    // PelagicArt 的关节编号、起始像素和尺寸，省去贴图及逐面顶点
    private static final int[][] WHALE={
            {0,-23,-17,-42,46,34,62},{0,-21,-14,-90,42,18,48},{0,-20,4,-89,40,11,47},
            {1,-17,-13,16,34,26,32},{2,-10,-9,45,20,18,29},{0,-18,-18,-78,36,5,36},
            {4,-47,4,-36,26,6,25},{5,21,4,-36,26,6,25},{3,-7,-5,72,14,10,16},
            {6,-32,-3,73,29,6,20},{7,3,-3,73,29,6,20},{0,-3,-26,5,6,10,15},
            {4,-64,5,-31,17,4,16},{5,47,5,-31,17,4,16},{6,-47,-2,78,15,4,14},
            {7,32,-2,78,15,4,14},{0,-2,-30,11,4,5,10}
    };
    private static final int[][] CALF={
            {0,-21,-16,-27,42,32,39},{0,-19,-15,-59,38,19,32},{1,-15,-12,9,30,24,20},
            {0,-18,4,-58,36,11,31},{2,-10,-8,27,20,16,18},{0,-16,-19,-52,32,5,25},
            {4,-39,4,-24,20,6,19},{5,19,4,-24,20,6,19},{3,-6,-5,43,12,10,11},
            {0,-3,-23,1,6,8,12},{6,-23,-3,44,20,6,14},{7,3,-3,44,20,6,14},
            {4,-51,5,-20,12,4,13},{5,39,5,-20,12,4,13},{6,-34,-2,47,11,4,10},
            {7,23,-2,47,11,4,10}
    };

    static void build(SighWhale mob,BodyBoxes out) {
        float unit=SighWhaleGeometry.SCALE*mob.getScale()/16;
        float turn=mob.roll()==0?0:(24-mob.roll())/24f*Mth.TWO_PI;
        float age=GiantBody.cycle(mob,SighWhaleGeometry.CYCLE);
        var body=center(mob).rotateZ(turn).scale(unit,-unit,unit);
        sighHull(body,out);
        var stem=new Matrix4f();
        var limb=new Matrix4f();
        for (var part:SighWhaleGeometry.SECTIONS) {
            // 背须和怀抱幼鲸的动作不填充母鲸上方的空间
            if (part.id().equals("body")) continue;
            if (part.id().startsWith("whisker")) break;
            var pose=SighWhaleGeometry.pose(part,age,1);
            float pitch=pose.pitch();
            if (part.id().equals("peduncle")) pitch+=.45f*Mth.sin(turn);
            limb.set(part.parent().equals("peduncle")?stem:body)
                    .translate(pose.x(),pose.y(),pose.z()).rotateZYX(pose.roll(),pose.yaw(),pitch);
            if (part.id().equals("peduncle")) stem.set(limb);
            for (var b:part.boxes()) out.box(limb,b.x(),b.y(),b.z(),b.x()+b.w(),b.y()+b.h(),b.z()+b.d());
        }
    }

    // 息鲸躯干每层原有八段，由中线向外按宽度合并，保留口鼻与鳃的凸起
    private static void sighHull(Matrix4f body,BodyBoxes out) {
        tier(body,out,-9,-7,5,1);
        tier(body,out,-7,-4,2,0);
        tier(body,out,-4,1,0,0);
        tier(body,out,1,4,1,0);
        tier(body,out,4,7,3,1);
        tier(body,out,7,9,5,2);
        out.box(body,-5.46,-3.13,-30.41,5.54,.87,-25.41);
        out.box(body,-6.11,.41,-29.35,5.89,2.41,-22.35);
        out.box(body,-5.73,2.37,-29.01,5.27,4.37,-23.01);
        out.box(body,-12.27,-2.75,-22.72,12.27,2.25,-13.72);
        out.box(body,-13.18,-1.29,-21.71,13.18,.71,-18.71);
        out.box(body,-14.71,-2.19,-14.52,14.71,3.91,-2.23);
    }

    private static void tier(Matrix4f body,BodyBoxes out,int low,int high,int taper,int z) {
        out.box(body,-7.18+taper,low,-28+z,6.97-taper,high,17+z);
        out.box(body,-10.18+taper,low,-25+z,9.97-taper,high,12+z);
        out.box(body,-11.88+taper,low,-20+z,12.12-taper,high,6+z);
        out.box(body,-13.18+taper,low,-14+z,12.97-taper,high,-1+z);
    }

    static void build(OceanSquid mob,BodyBoxes out) {
        if (mob.lantern() || mob.isBaby()) return;
        boolean bones=mob.chasing(),jet=bones || mob.escaping();
        float unit=ShatterboneSquidGeometry.SCALE/16;
        var body=center(mob).scale(unit,-unit,unit);
        var head=new Matrix4f();
        var limb=new Matrix4f();
        for (var part:ShatterboneSquidGeometry.SECTIONS) {
            // 每条腕沿头部依次累积四段旋转，追击时外露的骨片并入对应腕段
            if (part.id().endsWith("_bone")) continue;
            var pose=ShatterboneSquidGeometry.pose(part,mob.tickCount,jet?1:0,jet?.22f:.88f,bones);
            var joint=switch (part.id()) {
                case "body" -> body;
                case "head" -> head.set(body);
                case "fin_n","fin_p" -> limb.set(body);
                default -> part.parent().equals("head")?limb.set(head):limb;
            };
            joint.translate(pose.x(),pose.y(),pose.z()).rotateZYX(pose.roll(),pose.yaw(),pose.pitch());
            var boxes=part.boxes();
            if (part.id().startsWith("arm")) {
                var arm=boxes.getFirst();
                var seam=boxes.get(1);
                boolean plate=bones && boxes.size()==2;
                out.box(joint,arm.x()-(plate?.51:0),arm.y()-(plate?.46:0),arm.z(),
                        arm.x()+arm.w()+(plate?.54:0),arm.y()+arm.h()+(plate?.30:0),seam.z()+seam.d());
                if (boxes.size()>2) {
                    var tip=boxes.getLast();
                    out.box(joint,tip.x(),tip.y(),tip.z(),tip.x()+tip.w(),tip.y()+tip.h(),tip.z()+tip.d());
                }
            } else {
                for (var b:boxes) out.box(joint,b.x(),b.y(),b.z(),b.x()+b.w(),b.y()+b.h(),b.z()+b.d());
            }
        }
    }

    static void build(Bladefin mob,BodyBoxes out) {
        // 刀鳍鱼在世界中俯仰，实际分段模型只用交付曲面的一半倍率
        float unit=BladefinPelagicFishGeometry.SCALE/32;
        var body=mob.isAddedToLevel()?center(mob).rotateX(-mob.getXRot()*Mth.DEG_TO_RAD)
                :new Matrix4f().translation(0,mob.getBbHeight()*.5f,0);
        body.scale(unit,-unit,unit);
        var frame=BladefinPelagicFishGeometry.joints(mob.swim.hit(mob)*1.6f);
        out.box(body,-5,-5,-22,5,6,8);
        out.box(body,-4,-7,-19,4,-5,8);
        out.box(body,-4,6,-17,4,7,3);
        out.box(body,-4,-4,-29,4,5,-22);
        out.box(body,-3,-3,-33,3,2,-29);
        out.box(body,-3,2.1,-32,3,4.1,-29);
        out.box(body,-4,-4,8,4,5,12);
        out.box(body,-1,-9,-9,1,-7,8);
        out.box(body,-1,-11,-6,1,-9,4);
        out.box(body,-1,-12,-5,1,-11,0);
        var wing=new Matrix4f();
        for (int side=-1;side<=1;side+=2) {
            int hip=side<0?-7:3;
            out.box(body,hip,4,2,hip+4,5,9);
            wing.set(body).translate(4*side,1,-9).rotateZ(side<0?frame.left():frame.right());
            // 每段的刃饰沿鳍前缘再向前伸一像素
            for (int i=0;i<7;i++) {
                int x=side<0?-3*(i+1):3*i;
                out.box(wing,x,-.12,-7+3*i,x+3,1.08,9+i);
            }
        }
        var tail=body.translate(0,0,10).rotateY(frame.mid());
        out.box(tail,-3,-4,-1,3,4,8);
        out.box(tail,-2,-3,8,2,3,15);
        out.box(tail,-1.5,-2,15,1.5,2,19);
        out.box(tail,-.5,3,3,.5,5,11);
        tail.translate(0,0,17).rotateY(frame.end());
        out.box(tail,-1.5,-2,-1,1.5,2,7);
        for (int i=0;i<4;i++) {
            out.box(tail,-1,-4-2*i,2+3*i,1,-2-2*i,9+2*i);
            out.box(tail,-1,2+2*i,2+3*i,1,4+2*i,9+2*i);
        }
    }
}
