package cn.miststar;

import cn.miststar.client.model.npc.NpcMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class GuardUniform {
    private final ModelPart cuirass, diadem, vambrace, musket;
    private final ModelPart body, head;
    private final Arm left, right;

    GuardUniform(NpcMotion rig) {
        body = rig.bone("body");
        head = rig.bone("head");
        left = new Arm(rig, "left_", 1);
        right = new Arm(rig, "right_", -1);
        rig.bone("leaf_pack").visible = false;
        rig.bone("sprig").visible = false;
        var root = rig.bone("root");
        root.xScale = root.yScale = root.zScale = 1.055F;
        var chest = new CityYouthWear.Detail(512);
        var band = new CityYouthWear.Detail(512);
        var cuff = new CityYouthWear.Detail(512);
        var gun = new CityYouthWear.Detail(512);
        // 叠压的铁灰胸甲、护肩和铜扣，腰侧留出活动的甲裙
        chest.box(1, 0,-2.42F,0, 4.53F,4.97F,3.61F,0);
        chest.box(5, 0,-4.54F,0, 4.91F,.97F,3.85F,0);
        chest.box(6, 0,.12F,0, 4.72F,.88F,3.9F,0);
        chest.box(2, 0,.12F,-2, 1.06F,.7F,.22F,0);
        for (int s : new int[]{-1,1}) {
            chest.box(0, s*1.08F,-3.07F,-1.82F, 2.23F,2.23F,.52F,-s*.14F);
            chest.box(3, s*1.13F,-3.92F,-2.08F, 2.09F,.32F,.12F,-s*.14F);
            chest.box(2, s*1.24F,-2.33F,-2.09F, 1.92F,.18F,.13F,-s*.24F);
            chest.box(1, s*2.65F,-3.55F,0, 1.9F,1.84F,3.4F,s*.19F);
            chest.box(3, s*2.61F,-4.23F,0, 2.08F,.76F,3.54F,s*.19F);
            chest.box(2, s*2.71F,-3.94F,0, 2.13F,.19F,3.6F,s*.19F);
            chest.box(0, s*3.22F,-3.17F,.21F, 1.68F,.73F,3.01F,s*.24F);
            chest.box(4, s*2.28F,.26F,-.37F, .94F,1.55F,2.29F,-s*.13F);
            chest.box(2, s*2.57F,.22F,-.4F, .47F,.39F,.62F,0);
        }
        for (int i=0; i<3; i++)
            chest.box(i==2 ? 1 : 0, 0,-1.86F+i*.52F,-1.89F, 4.31F-i*.22F,.41F,.32F,0);
        chest.box(2, 0,-3.16F,-2.22F, 1.1F,1.1F,.19F,.785F);
        chest.box(5, 0,-3.16F,-2.36F, .71F,.71F,.16F,.785F);
        // 护额中央的月牙由两层偏心的金属片构成
        band.box(1, 0,-3.71F,0, 5.8F,1.16F,5.76F,0);
        band.box(3, 0,-4.27F,0, 5.87F,.28F,5.85F,0);
        band.box(2, 0,-3.29F,-2.93F, 5.84F,.17F,.18F,0);
        band.box(2, 0,-3.84F,-3, 1.24F,1.24F,.28F,.785F);
        band.box(1, .19F,-4.03F,-3.17F, .93F,.93F,.14F,.785F);
        for (int s : new int[]{-1,1}) {
            band.box(2, s*2.48F,-3.6F,-2.98F, .39F,.47F,.26F,.785F);
            band.box(0, s*2.86F,-2.95F,-.91F, .47F,2.19F,1.66F,0);
        }
        cuff.box(1,0,1.44F,0,1.8F,2.5F,1.97F,0);
        cuff.box(3,0,1.41F,0,1.87F,1.63F,2.03F,0);
        cuff.box(2,0,2.55F,0,1.9F,.27F,2.05F,0);
        // 木托、箍圈、深色枪管与枪口分别占用不同的材质区
        gun.box(4,0,.61F,-2.32F, .94F,1.08F,4.6F,0);
        gun.box(6,0,.58F,-.12F, 1.06F,1.29F,.28F,0);
        gun.box(4,0,.35F,-6.73F, .86F,.58F,5.03F,0);
        gun.box(1,0,0,-7.27F, .7F,.71F,9.61F,0);
        gun.box(3,0,-.31F,-7.31F, .32F,.14F,9.42F,0);
        for (float z : new float[]{-3.55F,-7.61F,-8.99F})
            gun.box(2,0,.19F,z, 1.02F,1.24F,.31F,0);
        gun.box(0,0,0,-11.96F, .91F,.9F,.6F,0);
        gun.box(6,0,0,-12.28F, .54F,.55F,.09F,0);
        gun.box(2,0,-.48F,-11.5F, .19F,.3F,.26F,0);
        gun.box(2,-.51F,.24F,-3.55F, .22F,.68F,1.53F,0);
        gun.box(1,-.54F,-.31F,-3.48F, .33F,.81F,.44F,.14F);
        gun.box(6,0,.98F,-3.98F, .39F,.78F,.28F,0);
        gun.box(2,0,1.44F,-3.53F, .23F,.17F,1.08F,0);
        cuirass=chest.bake();
        diadem=band.bake();
        vambrace=cuff.bake();
        musket=gun.bake();
    }

    void pose(LanxingNpc npc, float time, float walk, float speed) {
        int ticks = npc.aimTicks();
        float aim = Mth.clamp(Math.min((16-ticks)/7F, ticks/4F), 0, 1);
        float kick = ticks > 0 && ticks <= 4 ? Mth.sin((5-ticks)*Mth.PI/5) : 0;
        float sway = (Mth.sin(time*.07F)*.06F + speed*Mth.sin(walk*.66F)*.13F)*(1-aim);
        float turn = head.yRot*aim;
        body.yRot += turn;
        head.yRot -= turn;
        musket.setPos(-1.97F, Mth.lerp(aim,-2.46F,-4.86F)+sway, Mth.lerp(aim,-1.83F,-.34F)+kick*.59F);
        musket.setRotation(Mth.lerp(aim,.63F,head.xRot)-kick*.12F+sway*.26F, -.48F*(1-aim),0);
        var rotation = new Quaternionf().rotationZYX(0,musket.yRot,musket.xRot);
        right.grip(musket,rotation, .92F,-3.01F);
        left.grip(musket,rotation, .8F,-5.91F);
    }

    private record Arm(ModelPart arm, ModelPart elbow, ModelPart hand, int side) {
        Arm(NpcMotion rig, String prefix, int side) {
            this(rig.bone(prefix+"arm"),rig.bone(prefix+"elbow"),rig.bone(prefix+"hand"),side);
        }

        void grip(ModelPart gun, Quaternionf rotation, float y, float z) {
            // 按枪托与前护木的两个握点解肘部位置，保持前臂长度与手掌接触
            var axis = new Vector3f(0,y,z).rotate(rotation).add(gun.x-arm.x,gun.y-arm.y,gun.z-arm.z);
            var upper = new Vector3f(elbow.x,elbow.y,elbow.z);
            var lower = new Vector3f(hand.x+side*.14F,hand.y+1,hand.z-.08F);
            float d = Math.min(axis.length(), upper.length()+lower.length()-.001F);
            float along = (d*d+upper.lengthSquared()-lower.lengthSquared())/(2*d);
            axis.normalize();
            var bend = new Vector3f(side*.64F,1,.12F);
            bend.fma(-bend.dot(axis),axis).normalize(Mth.sqrt(Math.max(0,upper.lengthSquared()-along*along))).fma(along,axis);
            var shoulder = new Quaternionf().rotationTo(upper,bend);
            var reach = new Quaternionf().rotationTo(lower,axis.mul(d).sub(bend));
            var angles = shoulder.getEulerAnglesZYX(bend);
            arm.setRotation(angles.x,angles.y,angles.z);
            shoulder.invert().mul(reach).getEulerAnglesZYX(angles);
            elbow.setRotation(angles.x,angles.y,angles.z);
            hand.setRotation(0,0,0);
        }

        void render(ModelPart cuff, PoseStack pose, VertexConsumer out, int light, int overlay, int tint) {
            pose.pushPose();
            arm.translateAndRotate(pose);
            elbow.translateAndRotate(pose);
            pose.translate(side*.46/16,0,0);
            pose.mulPose(new Quaternionf().rotateZ(-side*.31F));
            cuff.render(pose,out,light,overlay,tint);
            pose.popPose();
        }
    }

    void render(PoseStack pose, VertexConsumer out, int light, int overlay, int tint) {
        right.render(vambrace,pose,out,light,overlay,tint);
        left.render(vambrace,pose,out,light,overlay,tint);
        cuirass.render(pose,out,light,overlay,tint);
        musket.render(pose,out,light,overlay,tint);
    }

    void renderHead(PoseStack pose, VertexConsumer out, int light, int overlay, int tint) {
        diadem.render(pose,out,light,overlay,tint);
    }
}
