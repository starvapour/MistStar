package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class XinglanRig {
    private final CityPortrait.Rig rig;
    private final ModelPart feet,clasp,lip,parted,mouth;
    private final Side left,right;
    private final List<ModelPart> near=new ArrayList<>(),middle=new ArrayList<>();
    private int range=-1;
    private boolean charged;

    XinglanRig(String key,ResourceLocation texture) {
        rig=CityPortrait.load(key,texture,this::inspect);
        feet=rig.bone("root");
        clasp=rig.bone("stellar_eye");
        lip=rig.bone("lip_closed");
        parted=rig.bone("lip_slight");
        mouth=rig.bone("lip_open");
        left=new Side("left",1);
        right=new Side("right",-1);
    }

    // 面积以模型像素平方计算，眼睑、虹膜和口型在各档同时保留。
    private void inspect(String bone,ModelPart part,float area) {
        if (bone.startsWith("iris_") || bone.startsWith("eyes_") ||
                bone.startsWith("lid_") || bone.startsWith("lip_")) return;
        boolean jewel=bone.equals("stellar_eye"),audio=bone.startsWith("headset");
        if (area<=(jewel?.033f:audio?.03f:.11f)) near.add(part);
        else if (area<=(jewel?.12f:audio?.16f:.65f)) middle.add(part);
    }

    void detail(double distance) {
        // 进出分界留出两格缓冲，避免玩家停在边缘时反复切换。
        int a=range>0?15:17,b=range>1?31:33;
        int next=distance>b*b?2:distance>a*a?1:0;
        if (next==range) return;
        range=next;
        for (var leaf:near) leaf.visible=range==0;
        for (var leaf:middle) leaf.visible=range<=1;
    }

    static final class Motion {
        private int last=-1;
        private float start;
        private final float[] previous=new float[7],weights=new float[7];

        // 动作状态以服务端同步值为准。在旧动作结束前接下一招时从当前混合姿势过渡。
        float[] read(Xinglan actor,float age) {
            int action=Mth.clamp(actor.action(),0,6);
            if (action!=last || age<start) {
                start=last<0?age-6:age;
                last=action;
                System.arraycopy(weights,0,previous,0,weights.length);
            }
            float mix=actor.isAddedToLevel()?Mth.clamp((age-start)/(action==2?2f:5f),0,1):1;
            mix=mix*mix*(3-2*mix);
            for (int i=0;i<weights.length;i++) weights[i]=Mth.lerp(mix,previous[i],action==i?1:0);
            return weights;
        }
    }

    void pose(Xinglan actor,Motion motion,float walk,float speed,float age,float yaw,float pitch) {
        float[] act=motion.read(actor,age);
        float time=age+(actor.getId()&127);
        float talk=act[1],push=act[2],ring=act[3],salvo=act[4],finish=act[5],returning=act[6];
        float attack=push+ring+salvo+finish;
        boolean combat=actor.battlePhase()>0;
        float breath=Mth.sin(time*.107f);
        float stride=Mth.cos(walk*.69f)*Mth.clamp(speed,0,1)*.52f*(1-finish*.85f);
        // 常规步伐贴合靴底，施法与读条仅微幅离地悬浮，避免模型抬高脱离实体碰撞箱导致近战打空
        float step=Math.abs(stride);
        float hover=ring*(1.6f+.4f*Mth.sin(time*.24f))+finish*(1.4f+.5f*Mth.sin(time*.22f))+salvo*(1.0f+.3f*Mth.sin(time*.3f));
        rig.root.y=16*step*Math.min(.46f*step-.102f,.27f*step-.034f)-hover;
        float pain=Mth.clamp((actor.hurtTime-age+actor.tickCount)*.125f,0,1);
        rig.play(time*.05f);
        // 全身躯干联动：侧身前倾导引、旋身震环、交错控轨与凌空展臂
        float sweep=Mth.sin(time*.34f);
        float sway=Mth.cos(time*.28f);
        rig.body.xRot=.014f*breath+(combat?.08f:0f)+.06f*talk+.06f*push-.12f*ring+.09f*salvo*sweep-.18f*finish+.26f*returning-.08f*pain;
        rig.body.yRot=.08f*stride+.22f*push+.52f*ring*sweep+.30f*salvo*sway-.06f*pain;
        rig.body.zRot=.02f*breath+.03f*talk-.04f*push+.18f*ring*sway+.14f*salvo*sweep+.08f*returning*Mth.sin(time*.7f);
        rig.head.yRot=Mth.clamp(yaw,-46,46)*Mth.DEG_TO_RAD-rig.body.yRot*.85f;
        rig.head.xRot=Mth.clamp(pitch,-36,36)*Mth.DEG_TO_RAD-.45f*rig.body.xRot
                +.034f*talk*Mth.sin(time*.27f)-.18f*finish+.32f*returning-.12f*pain;
        rig.head.zRot=.06f*talk+.02f*breath-.09f*push+.08f*ring*sway;
        float blink=time%89;
        rig.shut.visible=blink>86 && blink<88 || returning>.67f;
        rig.lowered.visible=!rig.shut.visible && (blink>85 || finish>.6f || pain>.6f);
        rig.open.visible=!rig.shut.visible && !rig.lowered.visible;
        float speech=talk*(.52f+.42f*Mth.sin(time*1.02f)+.13f*Mth.cos(time*.6f))+.35f*push;
        mouth.visible=speech>.69f;
        parted.visible=!mouth.visible && speech>.24f;
        lip.visible=!mouth.visible && !parted.visible;
        left.pose(time,stride,act,attack,combat);
        right.pose(time,-stride,act,attack,combat);
        charged=ring+salvo+finish+push*.6f>.22f;
    }

    private final class Side {
        final ModelPart arm,elbow,hand,leg,knee,shoe,hem,flap;
        final int sign;

        Side(String name,int sign) {
            this.sign=sign;
            arm=rig.bone(name+"_arm");
            elbow=rig.bone(name+"_elbow");
            hand=rig.bone(name+"_hand");
            leg=rig.bone(name+"_leg");
            knee=rig.bone(name+"_knee");
            shoe=rig.bone(name+"_shoe");
            hem=rig.bone("tail_"+sign);
            flap=rig.bone("veil_"+sign);
        }

        void pose(float time,float stride,float[] act,float attack,boolean combat) {
            float talk=act[1],push=act[2],ring=act[3],salvo=act[4],finish=act[5],returning=act[6];
            float reach=Mth.sin(time*.42f+sign*.9f);
            float sweep=Mth.cos(time*.34f);
            float wave=Mth.cos(time*.125f+sign);
            boolean right=sign<0;
            // 腿部动作：常规迈步、侧身弓步导引、凌空优雅微屈悬腿与过载屈膝
            float hoverLeg=(ring*.35f+finish*.85f)*(right?-.22f:.34f);
            leg.xRot=stride*(1-finish*.75f)+(right?-.24f:.28f)*push+hoverLeg+.24f*returning;
            knee.xRot=Math.max(0,stride)*.48f+.38f*push+(right?.52f:.26f)*(finish+ring*.5f)+.42f*returning;
            shoe.xRot=-stride*.34f-knee.xRot*.45f+.35f*(finish+ring*.4f);
            // 手臂全身联动：2=右手平举电磁手枪笔直瞄准前方、3=动子晶格挥掷、4=S 形控场施法、5=高举全视者之羽展开护盾
            float pushArmX=right?(-1.65f):(.26f-.08f*sweep);
            float pushArmZ=right?(-(0.044f+(combat?.12f:0f))+.04f):(.42f-.08f*sweep);
            float ringArmX=right?(-1.25f+.45f*reach):(-.35f-.45f*reach);
            float ringArmZ=sign*(.78f+.32f*sweep);
            float salvoArmX=-.78f+reach*.52f;
            float salvoArmZ=-sign*(.52f+.38f*Mth.cos(time*.42f+sign));
            float finishArmX=right?(-2.25f+.08f*wave):(-.38f+.12f*wave);
            float finishArmZ=right?(-.28f):(-sign*(1.12f+.12f*Mth.sin(time*.24f)));
            arm.xRot=-stride*(.65f-.45f*attack)+.04f*wave
                    -(right?.45f:.08f)*talk+pushArmX*push+ringArmX*ring+salvoArmX*salvo+finishArmX*finish-.65f*returning;
            arm.yRot=right?(-.22f*push):0f;
            arm.zRot=-sign*(.044f+(combat?.12f:0f)+.02f*wave)+pushArmZ*push+ringArmZ*ring+salvoArmZ*salvo+finishArmZ*finish+sign*.22f*returning;
            elbow.xRot=-.085f*(1-push)-(right?.76f:.24f)*talk-(right?.06f:.52f)*push-(.42f+.22f*reach)*ring
                    -(.55f-.28f*reach)*salvo-(right?.18f:.35f)*finish-1.15f*returning;
            elbow.yRot=sign*(.21f*talk+.58f*returning+.35f*salvo*sweep);
            hand.zRot=sign*(.34f*talk+.65f*ring+.42f*salvo-.32f*finish);
            hand.xRot=.18f*ring+.36f*salvo-.18f*finish-.28f*returning;
            // 衣摆与腰帆随机动和悬空大幅飘扬
            hem.xRot+=.12f*Math.abs(stride)+.22f*attack+(combat?.12f:0f)+.08f*Mth.sin(time*.28f+sign);
            flap.zRot-=sign*(.16f*ring+.32f*finish+.18f*push+.14f*salvo);
        }
    }

    void draw(PoseStack pose,VertexConsumer out,int light,int overlay,int tint) {
        if (!charged) {
            rig.root.render(pose,out,light,overlay,tint);
            return;
        }
        // 施招时单独提亮星之眸，沿躯干的真实矩阵定位，其他衣料继续接收当地光照。
        clasp.visible=false;
        try {
            rig.root.render(pose,out,light,overlay,tint);
        } finally {
            clasp.visible=true;
        }
        pose.pushPose();
        rig.root.translateAndRotate(pose);
        feet.translateAndRotate(pose);
        rig.body.translateAndRotate(pose);
        clasp.render(pose,out,LightTexture.FULL_BRIGHT,overlay,tint);
        pose.popPose();
    }

    // 将 PoseStack 对齐至星岚右手末端骨骼，供手持电磁手枪与全视者之羽精确贴合
    void transformRightHand(PoseStack pose) {
        rig.root.translateAndRotate(pose);
        feet.translateAndRotate(pose);
        rig.body.translateAndRotate(pose);
        right.arm.translateAndRotate(pose);
        right.elbow.translateAndRotate(pose);
        right.hand.translateAndRotate(pose);
    }
}
