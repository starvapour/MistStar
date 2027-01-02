package cn.miststar;

import cn.miststar.client.model.npc.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3f;

@EventBusSubscriber(modid = "miststar", value = Dist.CLIENT)
public final class LanxingNpcRenderer extends MobRenderer<LanxingNpc, LanxingNpcRenderer.Body> {
    private final ResourceLocation texture;
    private final Body regular;
    private final Body banker;
    private final ResourceLocation bankerTexture;
    private static final DustParticleOptions BLUE = new DustParticleOptions(new Vector3f(.37F, .74F, 1F), .36F);
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1F, .81F, .4F), .32F);
    private final WeakHashMap<LanxingNpc, Integer> lastSpark = new WeakHashMap<>();

    private record Rig(Supplier<LayerDefinition> layer, Function<ModelPart, NpcMotion> bind) {}

    private static Rig rig(NpcRole role) {
        return switch (role) {
            case XIHAI_WANDERER -> new Rig(XihaiMotionModel::createBodyLayer, XihaiMotionModel::new);
            case XIHAI_CHILD -> new Rig(XihaiMotionModel::createBodyLayer, XihaiMotionModel::new);
            case XIHAI_PATROL -> new Rig(XihaiMotionModel::createBodyLayer, XihaiMotionModel::new);
            case XIHAI_MECHANIC -> new Rig(Xihai_mechanicMotionModel::createBodyLayer, Xihai_mechanicMotionModel::new);
            case XIHAI_CONVOY -> new Rig(Xihai_convoyMotionModel::createBodyLayer, Xihai_convoyMotionModel::new);
            case XIHAI_ATTENDANT -> new Rig(Xihai_attendantMotionModel::createBodyLayer, Xihai_attendantMotionModel::new);
            case QIYUE_PRIEST -> new Rig(QiyueMotionModel::createBodyLayer, QiyueMotionModel::new);
            case QIYUE_FORAGER -> new Rig(Qiyue_foragerMotionModel::createBodyLayer, Qiyue_foragerMotionModel::new);
            case QIYUE_SCOUT -> new Rig(Qiyue_scoutMotionModel::createBodyLayer, Qiyue_scoutMotionModel::new);
            case QIYUE_GUARD -> new Rig(Qiyue_scoutMotionModel::createBodyLayer, Qiyue_scoutMotionModel::new);
            case QIYUE_SENTINEL -> new Rig(Qiyue_sentinelMotionModel::createBodyLayer, Qiyue_sentinelMotionModel::new);
            case QIYUE_APPRENTICE -> new Rig(Qiyue_apprenticeMotionModel::createBodyLayer, Qiyue_apprenticeMotionModel::new);
            case QIYUE_CHILD -> new Rig(Qiyue_apprenticeMotionModel::createBodyLayer, Qiyue_apprenticeMotionModel::new);
            case XINYU_RESIDENT -> new Rig(XinyuMotionModel::createBodyLayer, XinyuMotionModel::new);
            case XINYU_CHILD -> new Rig(XinyuMotionModel::createBodyLayer, XinyuMotionModel::new);
            case XINYU_FIELD -> new Rig(Xinyu_fieldMotionModel::createBodyLayer, Xinyu_fieldMotionModel::new);
            case XINYU_HOST -> new Rig(Xinyu_hostMotionModel::createBodyLayer, Xinyu_hostMotionModel::new);
            case XINYU_VOYAGER -> new Rig(Xinyu_voyagerMotionModel::createBodyLayer, Xinyu_voyagerMotionModel::new);
            case HENGGUANG_TRAVELER -> new Rig(HengguangMotionModel::createBodyLayer, HengguangMotionModel::new);
            case HENGGUANG_PHYSICIAN -> new Rig(Hengguang_physicianMotionModel::createBodyLayer, Hengguang_physicianMotionModel::new);
            case HENGGUANG_GUIDE -> new Rig(Hengguang_guideMotionModel::createBodyLayer, Hengguang_guideMotionModel::new);
            case HENGGUANG_CHILD -> new Rig(Hengguang_childMotionModel::createBodyLayer, Hengguang_childMotionModel::new);
        };
    }

    private static ModelLayerLocation layer(NpcRole role) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("miststar", "npc/" + role.id), "main");
    }

    private static Rig bankerRig(NpcRole role) {
        return switch (role) {
            case QIYUE_FORAGER -> new Rig(BankerQiyueMotionModel::createBodyLayer, BankerQiyueMotionModel::new);
            case XIHAI_WANDERER -> new Rig(BankerXihaiMotionModel::createBodyLayer, BankerXihaiMotionModel::new);
            case HENGGUANG_TRAVELER -> new Rig(BankerHengguangMotionModel::createBodyLayer, BankerHengguangMotionModel::new);
            case XINYU_RESIDENT -> new Rig(BankerXinyuMotionModel::createBodyLayer, BankerXinyuMotionModel::new);
            default -> null;
        };
    }

    private static ModelLayerLocation bankerLayer(NpcRole role) {
        return new ModelLayerLocation(Cocoon.id("npc/banker_" + role.race), "main");
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (NpcRole role : NpcRole.values()) {
            event.registerLayerDefinition(layer(role), rig(role).layer());
            var clerk = bankerRig(role);
            if (clerk != null) event.registerLayerDefinition(bankerLayer(role), clerk.layer());
        }
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        for (NpcRole role : NpcRole.values())
            event.registerEntityRenderer(role.type.get(), context -> new LanxingNpcRenderer(context, role));
    }

    private LanxingNpcRenderer(EntityRendererProvider.Context context, NpcRole role) {
        super(context, new Body(rig(role).bind().apply(context.bakeLayer(layer(role))), role, false), role.width * 0.55F);
        regular = model;
        if (role == NpcRole.QIYUE_PRIEST || role == NpcRole.XINYU_VOYAGER || role == NpcRole.HENGGUANG_TRAVELER) {
            regular.angler = new SeaAnglerLook(this, regular.motion, role);
            addLayer(regular.angler);
        }
        var clerk = bankerRig(role);
        banker = clerk == null ? null : new Body(clerk.bind().apply(context.bakeLayer(bankerLayer(role))), role, true);
        bankerTexture = clerk == null ? null : Cocoon.id("textures/entity/npc/banker_" + role.race + ".png");
        texture = ResourceLocation.fromNamespaceAndPath("miststar", "textures/entity/npc/" + role.id + ".png");
    }

    Body bodyFor(LanxingNpc npc) {
        return banker != null && Bank.isClerk(npc) ? banker : regular;
    }

    @Override
    public ResourceLocation getTextureLocation(LanxingNpc npc) {
        return bodyFor(npc) == banker ? bankerTexture : regular.outfit.texture(npc, texture);
    }

    @Override
    public void render(LanxingNpc npc, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        // 行员与同族居民共用实体类型，职业骨架只在本次绘制期间生效
        var previous = model;
        model = bodyFor(npc);
        try {
            if (model.xinyu) model.lift = hover(npc, partial);
            super.render(npc, yaw, partial, pose, buffers, light);
            if (npc.isAddedToLevel()) NpcBubbleView.draw(npc, partial, pose, buffers, entityRenderDispatcher.cameraOrientation(), model.lift);
        } finally {
            model = previous;
        }
    }

    private float hover(LanxingNpc npc, float partial) {
        // 图鉴样本没有物理移动，世界内的悬浮已计入实际脚位和眼高
        if (!npc.isAddedToLevel()) return npc.hoverTarget(partial);
        // 同一刻的多次绘制只发射一次
        int phase = npc.tickCount + npc.getId();
        if (phase % 11 == 0 && !npc.isInvisible() && !npc.onGround() && !npc.isPassenger() && !npc.isSleeping()
                && !npc.isInLiquid() && lastSpark.getOrDefault(npc, -1) != npc.tickCount) {
            lastSpark.put(npc, npc.tickCount);
            float time = npc.tickCount + partial + (npc.getId() & 127);
            var feet = npc.getPosition(partial);
            float x = Mth.cos(time) * .11F, z = Mth.sin(time) * .11F;
            npc.level().addParticle((phase & 1) == 0 ? BLUE : GOLD,
                    feet.x + x, feet.y - .05, feet.z + z, x * .1, -.01, z * .1);
        }
        return 0;
    }

    static final class Body extends EntityModel<LanxingNpc> {
        private final NpcMotion motion;
        private SeaAnglerLook angler;
        private final boolean xihai, qiyue, xinyu;
        private float lift;
        private final ModelPart torso;
        private int skinTint = -1;
        private final HengguangHair hair;
        private final NpcIdleMotion idle;
        private final CityYouth outfit;
        private final ModelPart head, leftArm, rightArm, leftLeg, rightLeg;

        Body(NpcMotion motion, NpcRole role, boolean banker) {
            this.motion = motion;
            xihai = role.id.startsWith("xihai_");
            qiyue = role.id.startsWith("qiyue_");
            xinyu = role.id.startsWith("xinyu_");
            torso = xinyu ? motion.bone("body") : null;
            hair = role.id.startsWith("hengguang_") ? new HengguangHair(motion) : null;
            idle = new NpcIdleMotion(motion, role);
            outfit = banker ? null : new CityYouth(motion, role);
            head = motion.bone("head");
            leftArm = motion.bone(xihai ? "armL" : "left_arm");
            rightArm = motion.bone(xihai ? "armR" : "right_arm");
            leftLeg = motion.bone(xihai ? "thighL" : "left_leg");
            rightLeg = motion.bone(xihai ? "thighR" : "right_leg");
        }

        @Override
        public void setupAnim(LanxingNpc npc, float walk, float speed, float age, float yaw, float pitch) {
            if (angler != null) angler.reset();
            int light = -1;
            if (qiyue && npc.isAddedToLevel()) {
                BlockPos eyes = BlockPos.containing(npc.getEyePosition());
                light = Math.max(npc.level().getBrightness(LightLayer.BLOCK, eyes),
                        npc.level().getBrightness(LightLayer.SKY, eyes));
            }
            int blink = (npc.tickCount + (npc.getId() & 63)) % 87;
            int lids = xihai || blink >= 4 ? 0 : blink == 0 || blink == 3 ? 1 : 2;
            int remaining = npc.expressionTicks();
            // 拟态解除时从当地植被色逐渐恢复
            skinTint = -1;
            if (outfit != null && !SeaAngler.is(npc) && (npc.role() == NpcRole.QIYUE_PRIEST || npc.role() == NpcRole.QIYUE_FORAGER)) {
                skinTint = remaining > 0 && remaining <= 40
                        ? net.minecraft.util.FastColor.ARGB32.lerp(remaining / 50F, -1,
                            0xff000000 | net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(npc.level(), npc.blockPosition()))
                        : -1;
            }
            motion.face(lids, xinyu && remaining > 0 && npc.hurtTime == 0 ? 1 : 0, light);

            // 咧腮轨道只在第 5 至 10 个半秒采样点之间有动作，将这段展开到五秒
            float time = age + (npc.getId() & 127);
            float gills = remaining > 0 ? 2.5F + (100 - remaining + (age - npc.tickCount)) * 0.025F : -1F;
            idle.reset();
            motion.pose(xihai ? gills : time * 0.05F);

            head.yRot = Mth.clamp(yaw, -45, 45) * Mth.DEG_TO_RAD;
            head.xRot = Mth.clamp(pitch, -30, 30) * Mth.DEG_TO_RAD;
            if (xinyu) {
                // 躯干绕腰前倾，双腿从各自髋关节同向后掠
                float glide = npc.isAddedToLevel() ? Math.min(1F, speed * 1.6F) : .45F;
                float sway = .045F * Mth.sin(time * .095F);
                motion.root().y = -16F * lift;
                torso.xRot = .21F * glide;
                head.xRot -= torso.xRot * .7F;
                leftLeg.xRot = .13F + .39F * glide + sway;
                rightLeg.xRot = -.05F + .39F * glide - sway;
                leftArm.zRot = -.17F - .15F * glide + sway;
                rightArm.zRot = -leftArm.zRot;
                leftArm.xRot = rightArm.xRot = .16F * glide - sway;
            } else {
                float stride = Mth.cos(walk * .6662F) * speed * (xihai ? .38F : .65F);
                leftLeg.xRot = rightArm.xRot = stride;
                rightLeg.xRot = leftArm.xRot = -stride;
            }
            float swing = Mth.sin(npc.getAttackAnim(age - npc.tickCount) * Mth.PI);
            float still = npc.isAddedToLevel() ? 1F - Mth.clamp(speed * 2.5F, 0F, 1F) : 1F;
            // 咧腮的起止各用五刻交接常态呼吸，攻击峰值完全交给职业动作
            float expression = Mth.clamp(Math.min(gills - 2.5F, 5F - gills) * 8F, 0F, 1F);
            idle.animate(time, still * (1F - swing), expression);
            rightArm.xRot -= 1.1F * swing;
            if (hair != null) hair.animate(time, walk, speed, Math.max(0, npc.hurtTime - (age - npc.tickCount)) * .1F,
                    swing, npc.role() == NpcRole.HENGGUANG_PHYSICIAN);
            if (npc.role() == NpcRole.QIYUE_PRIEST) head.xRot += .45F * swing;
            if (outfit != null) outfit.pose(npc, time, walk, speed, still);
            if (angler != null && SeaAngler.is(npc)) angler.pose(npc, time);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
            int tint = net.minecraft.util.FastColor.ARGB32.multiply(color, skinTint);
            motion.root().render(pose, buffer, light, overlay, tint);
            if (outfit != null) outfit.render(pose, buffer, light, overlay, tint);
        }
    }
}
