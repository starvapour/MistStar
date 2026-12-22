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
        float breath=Mth.sin(time*.107f);
        float stride=Mth.cos(walk*.69f)*Mth.clamp(speed,0,1)*.50f;
        // 三套共用靴底。用屈膝后的趾端和跟端高度拟合支撑点，使迈步时至少一只脚着地。
        float step=Math.abs(stride);
        rig.root.y=16*step*Math.min(.46f*step-.102f,.27f*step-.034f);
        float pain=Mth.clamp((actor.hurtTime-age+actor.tickCount)*.125f,0,1);
        rig.play(time*.05f);
        rig.body.xRot=.012f*breath+.06f*talk+.14f*push-.08f*finish+.1f*returning-.08f*pain;
        rig.body.yRot=.06f*stride-.15f*ring+.10f*salvo*Mth.cos(time*.56f);
        rig.body.zRot=.017f*breath+.03f*talk-.045f*ring;
        rig.head.yRot=Mth.clamp(yaw,-46,46)*Mth.DEG_TO_RAD-rig.body.yRot;
        rig.head.xRot=Mth.clamp(pitch,-36,36)*Mth.DEG_TO_RAD-.5f*rig.body.xRot
                +.034f*talk*Mth.sin(time*.27f)-.1f*finish+.22f*returning-.12f*pain;
        rig.head.zRot=.06f*talk+.02f*breath;
        float blink=time%89;
        rig.shut.visible=blink>86 && blink<88 || returning>.67f;
        rig.lowered.visible=!rig.shut.visible && (blink>85 || finish>.6f || pain>.6f);
        rig.open.visible=!rig.shut.visible && !rig.lowered.visible;
        float speech=talk*(.52f+.42f*Mth.sin(time*1.02f)+.13f*Mth.cos(time*.6f))+.35f*push;
        mouth.visible=speech>.69f;
        parted.visible=!mouth.visible && speech>.24f;
        lip.visible=!mouth.visible && !parted.visible;
        left.pose(time,stride,act,attack);
        right.pose(time,-stride,act,attack);
        charged=ring+salvo+finish>.24f;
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

        void pose(float time,float stride,float[] act,float attack) {
            float talk=act[1],push=act[2],ring=act[3],salvo=act[4],finish=act[5],returning=act[6];
            float reach=Mth.sin(time*.56f)*sign;
            float wave=Mth.cos(time*.125f+sign);
            boolean right=sign<0;
            leg.xRot=stride;
            knee.xRot=Math.max(0,stride)*.48f;
            shoe.xRot=-stride*.34f-knee.xRot*.56f;
            arm.xRot=-stride*(.67f-.48f*attack)+.036f*wave
                    -(right?.45f:.08f)*talk-1.59f*push-(right?1.72f:.53f)*ring
                    -(1.32f+reach*.27f)*salvo-2.33f*finish-.51f*returning;
            arm.zRot=-sign*(.044f+.02f*wave+.06f*push+.28f*ring+.18f*salvo+.32f*finish-.12f*returning);
            elbow.xRot=-.085f-(right?.76f:.24f)*talk-.12f*push-(right?.32f:.62f)*ring
                    -(.31f-.19f*reach)*salvo-.19f*finish-.95f*returning;
            elbow.yRot=sign*(.21f*talk+.43f*returning-.05f*push);
            hand.zRot=sign*(.34f*talk+.74f*ring+.33f*salvo-.46f*finish);
            hand.xRot=.46f*push+.08f*ring+.27f*salvo-.23f*returning;
            // 在常服原有的预制轨道上叠加步幅和施招时的摆动。
            hem.xRot+=.09f*Math.abs(stride)+.067f*attack;
            flap.zRot-=sign*(.07f*ring+.14f*finish);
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
}
