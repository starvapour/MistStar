package cn.miststar;

import cn.miststar.client.model.npc.NpcMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class CityYouth {
    private static final ResourceLocation HUNTER = Cocoon.id("textures/entity/lodge_hunter.png");
    private final NpcMotion motion;
    private final NpcRole role;
    private final Map<String, CityYouthWear> looks = new HashMap<>();
    private final ModelPart body, head, root;
    private final ModelPart neck;
    private CityYouthWear active;
    private final GuardUniform guard;
    private final XihaiPatrolGear patrol;

    CityYouth(NpcMotion motion, NpcRole role) {
        this.motion = motion;
        this.role = role;
        root = motion.bone("root");
        body = motion.bone("body");
        head = motion.bone("head");
        neck = role.race.equals("xinyu") ? null : motion.bone("neck");
        guard = role == NpcRole.QIYUE_GUARD ? new GuardUniform(motion) : null;
        patrol = role == NpcRole.XIHAI_PATROL ? new XihaiPatrolGear(motion) : null;
        switch (role) {
            case XIHAI_CHILD -> youth("xihai_child", 1024);
            case XINYU_CHILD -> youth("xinyu_child", 256);
            case QIYUE_CHILD -> youth("qiyue_child", 256);
            case HENGGUANG_CHILD -> youth("hengguang_young", 512);
            case XIHAI_WANDERER -> jobs(1024, "teacher", "chef_xihai");
            case XIHAI_MECHANIC -> jobs(512, "engineer");
            case XIHAI_CONVOY -> jobs(1024, "scholar");
            case QIYUE_PRIEST -> jobs(512, "pilgrim", "chef_qiyue");
            case QIYUE_FORAGER -> jobs(512, "tailor", "trader");
            case QIYUE_SCOUT -> jobs(512, "innkeeper", "fisher");
            case XINYU_VOYAGER -> jobs(256, "shipwright");
            case XINYU_FIELD -> jobs(256, "researcher");
            case XINYU_RESIDENT -> jobs(256, "machinist", "chef_xinyu");
            case HENGGUANG_TRAVELER -> jobs(512, "botanist", "chef_hengguang");
        }
    }

    private void youth(String name, int size) {
        looks.put("a", new CityYouthWear(name, size));
        looks.put("b", new CityYouthWear(name + "_b", size));
    }

    private void jobs(int size, String... names) {
        for (String job : names) looks.put(job, new CityYouthWear("city_" + job, size));
    }

    private CityYouthWear look(LanxingNpc npc) {
        if (!role.young()) return looks.get(npc.cityJob());
        if (!npc.cityChild()) return null;
        return looks.get((npc.getUUID().getLeastSignificantBits() & 1) == 0 ? "a" : "b");
    }

    ResourceLocation texture(LanxingNpc npc, ResourceLocation original) {
        if (role == NpcRole.QIYUE_SENTINEL && (npc.landmark() == Landmark.LODGE || npc.cityJob().equals("hunter")))
            return HUNTER;
        CityYouthWear outfit = look(npc);
        return outfit == null ? original : outfit.texture;
    }

    private static void shape(ModelPart part, float width, float height, float depth) {
        part.xScale = width;
        part.yScale = height;
        part.zScale = depth;
    }

    private void student(float time, float walk, float speed, float still) {
        // 髋关节和肩胛分别下移，幼甲的颅宽相对胸宽更大，足底仍与地面相接
        body.y = -12.47F;
        shape(body, .60F, .625F, .66F);
        shape(head, 1.29F, 1.14F, 1.10F);
        shape(motion.bone("crown"), 1.03F, .88F, .98F);
        shape(motion.bone("pouch"), .83F, .84F, .90F);
        float stride = .49F * speed * Mth.cos(walk * .88F);
        head.xRot -= still * (.08F + .06F * Mth.sin(time * .11F));
        body.zRot += stride * .07F;
        for (int sign = -1; sign <= 1; sign += 2) {
            boolean left = sign > 0;
            ModelPart leg = motion.bone(left ? "thighL" : "thighR");
            leg.setPos(sign * 1.93F, -10.975F, 0);
            shape(leg, .60F, .585F, .65F);
            leg.xRot = sign * stride;
            ModelPart arm = motion.bone(left ? "armL" : "armR");
            shape(arm, .93F, .88F, .91F);
            arm.xRot -= sign * .25F * stride;
            ModelPart forearm = motion.bone(left ? "forearmL" : "forearmR");
            forearm.xRot -= .18F + still * .14F * Mth.sin(.12F * time + sign);
            motion.bone(left ? "gillL2" : "gillR2").zRot += sign * .10F * Mth.sin(time * .14F);
        }
    }

    private void floating(float time, float speed, float still) {
        // 昕羽额纹与双眼保持可辨尺寸，肩臂和下摆各自收短
        body.y = -7.66F;
        shape(body, .89F, .875F, .91F);
        shape(head, 1.12F, 1.07F, 1.08F);
        shape(motion.bone("skirt"), .95F, .85F, .97F);
        float wave = Mth.sin(.13F * time);
        head.zRot += .10F * still * wave;
        for (int sign = -1; sign <= 1; sign += 2) {
            boolean left = sign > 0;
            ModelPart leg = motion.bone(left ? "left_leg" : "right_leg");
            leg.setPos(sign * .92F, -6.73F, 0);
            shape(leg, .89F, .875F, .91F);
            leg.xRot += sign * (.14F + .1F * wave) * still;
            ModelPart arm = motion.bone(left ? "left_arm" : "right_arm");
            shape(arm, .93F, .89F, .95F);
            arm.zRot -= sign * (.08F + .12F * speed);
            motion.bone(left ? "left_sleeve" : "right_sleeve").xRot -= .22F * still;
            shape(motion.bone(left ? "left_mantle" : "right_mantle"), .9F, .82F, .95F);
        }
    }

    void pose(LanxingNpc npc, float time, float walk, float speed, float still) {
        active = look(npc);
        // 同一实体类型轮流绘制城市职业与野外居民，每次都恢复独有道具的可见性
        if (role == NpcRole.XIHAI_PATROL || role == NpcRole.XIHAI_ATTENDANT) {
            // 宽脚掌落地时保持水平，髋部随支撑腿的垂直投影下移
            var leg = motion.bone("thighL");
            float drop = (motion.bone("shinL").y + motion.bone("footL").y) * (1-Mth.cos(leg.xRot));
            root.y = root.getInitialPose().y + drop;
            motion.bone("footL").xRot = -leg.xRot;
            motion.bone("footR").xRot = -motion.bone("thighR").xRot;
        }
        switch (role) {
            case QIYUE_GUARD -> guard.pose(npc, time, walk, speed);
            case XIHAI_PATROL -> patrol.pose(npc, time, walk, speed);
            case XIHAI_CHILD -> student(time, walk, speed, still);
            case XINYU_CHILD -> floating(time, speed, still);
            case XIHAI_CONVOY -> {
                motion.bone("litter").visible = active == null;
                motion.bone("shoulder_yoke").visible = active == null;
            }
            case QIYUE_FORAGER -> motion.bone("creel").visible = active == null || active == looks.get("trader");
            case QIYUE_SCOUT -> motion.bone("leaf_pack").visible = !npc.cityJob().equals("innkeeper");
            case QIYUE_CHILD -> {
                motion.bone("pack").visible = active == looks.get("a");
                head.xRot += .13F * still;
                motion.bone("left_elbow").xRot -= .52F * still;
            }
            case HENGGUANG_CHILD -> {
                if (active != null) motion.bone("right_forearm").xRot -= .29F * still * (1 + Mth.sin(time * .1F));
            }
        }
    }

    void render(PoseStack pose, VertexConsumer buffer, int light, int overlay, int tint) {
        if (active == null && guard == null && patrol == null) return;
        pose.pushPose();
        motion.root().translateAndRotate(pose);
        root.translateAndRotate(pose);
        body.translateAndRotate(pose);
        if (patrol != null) {
            patrol.render(pose, buffer, light, overlay, tint);
            pose.popPose();
            return;
        }
        if (guard != null) guard.render(pose, buffer, light, overlay, tint);
        else active.body.render(pose, buffer, light, overlay, tint);
        if (neck != null) neck.translateAndRotate(pose);
        head.translateAndRotate(pose);
        if (guard != null) guard.renderHead(pose, buffer, light, overlay, tint);
        else active.head.render(pose, buffer, light, overlay, tint);
        pose.popPose();
    }
}
