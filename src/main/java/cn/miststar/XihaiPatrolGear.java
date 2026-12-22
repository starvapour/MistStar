package cn.miststar;

import cn.miststar.client.model.npc.NpcMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

// 水下巡卫只在天然甲片间固定队徽、装置匣和弹射器
final class XihaiPatrolGear {
    private final ModelPart badge, cuff, launcher;
    private final ModelPart arm, elbow, hand, body, head, freeArm;

    XihaiPatrolGear(NpcMotion rig) {
        arm = rig.bone("armR");
        freeArm = rig.bone("armL");
        elbow = rig.bone("forearmR");
        hand = rig.bone("handR");
        body = rig.bone("body");
        head = rig.bone("head");
        rig.bone("pouch").visible = false;
        var gear = new CityYouthWear.Detail(1024);
        var brace = new CityYouthWear.Detail(1024);
        var bow = new CityYouthWear.Detail(1024);
        // 两股窄带从肩甲外侧扣入胸甲缝隙，正反两面都能认出队徽
        for (int s : new int[]{-1,1}) {
            float z = s*6.63F;
            for (int side : new int[]{-1,1}) {
                gear.box(1,side*3.35F,-10.14F,z,1.17F,6.28F,.36F,side*.94F);
                gear.box(2,side*3.59F,-9.78F,z+s*.21F,.19F,5.96F,.16F,side*.94F);
                gear.box(0,side*5.44F,-12.2F,s*5.22F,1.29F,1.36F,2.87F,side*.36F);
                gear.box(1,side*5.69F,-12.44F,s*2.15F,1.22F,.94F,4.34F,0);
            }
            gear.box(2,0,-7.84F,z+s*.3F,3.58F,3.58F,.54F,.7854F);
            gear.box(0,0,-7.84F,z+s*.62F,2.92F,2.92F,.32F,.7854F);
            for (int side : new int[]{-1,1})
                gear.box(5,side*.61F,-7.47F,z+s*.84F,.47F,1.63F,.22F,side*.91F);
            gear.box(7,0,-8.22F,z+s*.93F,.53F,2.03F,.22F,0);
        }
        // 腰侧三枚独立的电击装置由上下两道卡箍固定
        gear.box(1,4.17F,.75F,-4.79F,4.85F,4.21F,1.34F,0);
        for (int i=0;i<3;i++) {
            float x = 2.66F+i*1.47F;
            gear.box(3,x,.56F,-5.87F,1.13F,3.37F,1.28F,0);
            gear.box(5,x,-1.25F,-5.87F,.78F,.78F,.8F,0);
            gear.box(7,x,-1.68F,-5.87F,.42F,.2F,.46F,0);
            gear.box(6,x,2.29F,-5.87F,1.16F,.72F,1.34F,0);
        }
        for (float y:new float[]{-.44F,1.63F}) {
            gear.box(4,4.12F,y,-6.42F,4.69F,.58F,.63F,0);
            gear.box(2,4.12F,y,-6.79F,1.11F,.77F,.22F,0);
        }
        brace.box(1,-.24F,3.68F,0,6.04F,1.74F,7.72F,0);
        brace.box(2,-.24F,4.47F,0,6.16F,.41F,7.89F,0);
        brace.box(0,-3.27F,3.4F,0,.64F,2.27F,3.67F,0);
        brace.box(5,-3.67F,3.36F,0,.19F,.52F,2.52F,0);
        // 分叉前臂与外露的滑槽夹住一枚青白色电击镖
        bow.box(4,0,1.87F,0,1.49F,5.08F,1.82F,.08F);
        bow.box(6,0,4.37F,0,1.83F,.58F,2.06F,0);
        bow.box(0,0,-.69F,-1.09F,2.15F,1.84F,8.14F,0);
        bow.box(3,0,-.74F,-6.69F,1.02F,.92F,10.23F,0);
        bow.box(5,0,-.74F,-11.95F,.76F,.7F,1.46F,0);
        bow.box(7,0,-.74F,-12.99F,.46F,.4F,.77F,0);
        for (int s:new int[]{-1,1}) {
            bow.box(1,s*.96F,-.57F,-7.63F,.58F,1.11F,10.31F,0);
            bow.box(3,s*1.22F,-.78F,-7.79F,.25F,.42F,9.79F,0);
            bow.box(2,s*1.08F,-.51F,-12.1F,.97F,1.62F,1.31F,0);
            bow.box(0,s*1.74F,-.46F,-9.54F,1.08F,1.02F,3.46F,0);
            bow.box(5,s*1.81F,-1.02F,-9.74F,.52F,.24F,2.31F,0);
            bow.box(2,s*.96F,-.81F,-2.94F,.52F,2.21F,.69F,0);
        }
        bow.box(6,0,-.51F,2.99F,2.34F,1.67F,.91F,0);
        bow.box(2,0,-1.61F,1.79F,1.29F,.5F,.79F,0);
        badge = gear.bake();
        cuff = brace.bake();
        launcher = bow.bake();
    }

    void pose(LanxingNpc npc, float time, float walk, float speed) {
        int ticks = npc.aimTicks();
        float aim = Mth.clamp(Math.min((16-ticks)/8F,ticks/4F),0,1);
        float sway = (.05F*Mth.sin(time*.084F)+.18F*speed*Mth.cos(walk*.6662F))*(1-aim);
        float turn = head.yRot*aim;
        body.yRot += turn;
        head.yRot -= turn;
        float pitch = head.xRot*aim;
        arm.xRot = Mth.lerp(aim,-.13F,-1.14F)+pitch+sway;
        arm.zRot = .06F*(1-aim);
        if (ticks == 0 && npc.swinging) freeArm.xRot -= 1.33F*Mth.sin(npc.getAttackAnim(0)*Mth.PI);
        elbow.setRotation(Mth.lerp(aim,-.53F,-.79F),-.13F*aim,0);
        hand.setRotation(.08F,0,0);
        // 握点随掌心运动，补偿肘腕角度后令弹射器与视线对齐
        launcher.setPos(-.12F,2.63F,-.64F);
        launcher.xRot = Mth.lerp(aim,.72F,0)+pitch-arm.xRot-elbow.xRot-hand.xRot;
    }

    void render(PoseStack pose, VertexConsumer out, int light, int overlay, int tint) {
        badge.render(pose,out,light,overlay,tint);
        pose.pushPose();
        arm.translateAndRotate(pose);
        elbow.translateAndRotate(pose);
        cuff.render(pose,out,light,overlay,tint);
        hand.translateAndRotate(pose);
        launcher.render(pose,out,light,overlay,tint);
        pose.popPose();
    }
}
