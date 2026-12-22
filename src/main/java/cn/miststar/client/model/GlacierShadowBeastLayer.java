package cn.miststar.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

public final class GlacierShadowBeastLayer {
    public final ModelPart root;
    private final ModelPart bust, mask, shawl, train;
    private final Side left, right;

    public GlacierShadowBeastLayer() {
        var mesh = new MeshDefinition();
        GlacierShadowBeastGeometry.build(mesh.getRoot());
        root = LayerDefinition.create(mesh, 128, 128).bakeRoot();
        ModelPart body = root.getChild("body");
        bust = body.getChild("bust");
        mask = bust.getChild("mask");
        shawl = mask.getChild("shawl");
        train = body.getChild("train");
        left = new Side(body, "L", -1);
        right = new Side(body, "R", 1);
    }

    public void animate(float time, float cycle, float drive, float gaze, float bow, float breath) {
        float sway = Mth.sin(time * .084f);
        float stride = Mth.sin(cycle) * drive;
        float lift = Mth.cos(cycle) * drive;
        float pitch = .23f + .026f * sway + drive * (.39f + .045f * Mth.cos(2 * cycle));
        bust.xRot = Mth.lerp(bow, pitch, 1.01f) + .1f * breath;
        float tilt = .25f + sway * .035f - .12f * breath + .15f * bow;
        mask.setRotation(tilt - bust.xRot, gaze, -.064f + .04f * sway);
        shawl.xRot = .22f - tilt + .05f * Mth.sin(time * .13f) + .23f * drive;
        train.yRot = .13f * Mth.sin(time * .065f) - .24f * stride;
        left.animate(stride, lift, tilt, sway);
        right.animate(stride, lift, tilt, sway);
    }

    private final class Side {
        private final ModelPart arm, fore, hand, tress, mid, hind;
        private final int sign;

        Side(ModelPart body, String suffix, int sign) {
            this.sign = sign;
            arm = bust.getChild("arm" + suffix);
            fore = arm.getChild("fore" + suffix);
            hand = fore.getChild("hand" + suffix);
            tress = mask.getChild("tress" + suffix);
            mid = body.getChild("leg0" + suffix);
            hind = body.getChild("leg1" + suffix);
        }

        void animate(float stride, float lift, float tilt, float sway) {
            float fan = Mth.clamp((bust.xRot - .62f) * 1.9f, 0, .75f);
            tress.setRotation(.065f - tilt + .07f * stride + .4f * fan, 0, -(.08f + fan) * sign + .04f * sway);
            float step = sign * stride;
            float up = sign * lift;
            mid.z = -step;
            mid.y = 1.3f - Math.max(0, -up);
            hind.z = 5 + step;
            hind.y = 1.3f - Math.max(0, up);

            // 双臂按肩到掌的距离折叠，让抬身和俯食时的掌根仍能支在地面
            float dy = 22.6f - Math.max(0, up) - 19 + 8 * Mth.cos(bust.xRot);
            float dz = -10.5f + 1.7f * step + 2.5f + 8 * Mth.sin(bust.xRot);
            float distance = Mth.sqrt(dy * dy + dz * dz);
            float reach = (float) Math.atan2(dz, dy);
            float upper = reach + bend(distance, 7, 7.6f);
            float lower = reach - bend(distance, 7.6f, 7);
            arm.xRot = upper - bust.xRot;
            fore.xRot = lower - upper;
            hand.xRot = -lower;
        }

        private static float bend(float distance, float length, float other) {
            float cos = (distance * distance + length * length - other * other) / (2 * distance * length);
            return (float) Math.acos(Mth.clamp(cos, -1, 1));
        }
    }
}
