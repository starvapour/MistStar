package cn.miststar.client.model;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;

final class GlacierShadowBeastGeometry {
    private GlacierShadowBeastGeometry() {}

    static void build(PartDefinition root) {
        var body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4f, -2f, -4f, 8, 5, 12)
                .texOffs(40, 0).addBox(-3f, 2f, -3f, 6, 2, 9)
                .texOffs(70, 0).addBox(-4.5f, -4f, -2f, 9, 3, 5)
                .texOffs(98, 0).addBox(-1.5f, -4.7f, -1f, 3, 1, 3)
                .texOffs(0, 17).addBox(-4f, -3.3f, 1f, 8, 3, 5)
                .texOffs(26, 17).addBox(-1.5f, -4f, 2f, 3, 1, 3)
                .texOffs(38, 17).addBox(-3.5f, -2.6f, 4f, 7, 3, 5)
                .texOffs(62, 17).addBox(-1.5f, -3.3f, 5f, 3, 1, 3),
                PartPose.offset(0f, 19f, 0f));
        var train = body.addOrReplaceChild("train", CubeListBuilder.create()
                .texOffs(74, 17).addBox(-3f, -1f, 0f, 6, 3, 5)
                .texOffs(96, 17).addBox(-2f, -0.7f, 4f, 4, 2, 5)
                .texOffs(114, 17).addBox(-1f, 0.1f, 8f, 2, 1, 3)
                .texOffs(0, 25).addBox(-2.5f, 0.5f, 4.3f, 1, 1, 6)
                .texOffs(14, 25).addBox(1.5f, 0.5f, 4.3f, 1, 1, 6),
                PartPose.offset(0f, 0.5f, 7f));
        var bust = body.addOrReplaceChild("bust", CubeListBuilder.create()
                .texOffs(28, 25).addBox(-2.5f, -7f, -2f, 5, 8, 5)
                .texOffs(48, 25).addBox(-4f, -10f, -2.5f, 8, 5, 5)
                .texOffs(74, 25).addBox(-1.5f, -8f, -3f, 3, 3, 1)
                .texOffs(82, 25).addBox(-0.5f, -5.2f, -2.6f, 1, 2, 1)
                .texOffs(86, 25).addBox(-2f, -12f, -2f, 4, 3, 4),
                PartPose.offset(0f, 0f, -2.5f));
        var mask = bust.addOrReplaceChild("mask", CubeListBuilder.create()
                .texOffs(0, 38).addBox(-3.5f, -6.5f, -5.5f, 7, 7, 8)
                .texOffs(30, 38).addBox(-2.5f, -5.3f, -6f, 5, 6, 2)
                .texOffs(44, 38).addBox(-1.5f, 0.45f, -5.8f, 3, 1, 2)
                .texOffs(54, 38).addBox(-3f, -6.7f, -6.3f, 6, 2, 3)
                .texOffs(72, 38).addBox(-2f, -7.15f, -4f, 4, 1, 5)
                .texOffs(90, 38).addBox(-1.85f, -5.5f, -6.5f, 2, 2, 1)
                .texOffs(96, 38).addBox(-1.75f, -4f, -6.4f, 1, 2, 1)
                .texOffs(100, 38).addBox(-4.25f, -5.6f, -6.15f, 2, 6, 3)
                .texOffs(110, 38).addBox(-4f, -6.1f, -3f, 1, 2, 6)
                .texOffs(0, 53).addBox(-4.1f, -7.7f, 0.4f, 1, 3, 2)
                .texOffs(6, 53).addBox(-4.2f, -6.7f, 2f, 1, 2, 2)
                .texOffs(12, 53).addBox(2.25f, -5.6f, -6.15f, 2, 6, 3)
                .texOffs(22, 53).addBox(3f, -6.1f, -3f, 1, 2, 6)
                .texOffs(36, 53).addBox(3.1f, -7.7f, 0.4f, 1, 3, 2)
                .texOffs(42, 53).addBox(3.2f, -6.7f, 2f, 1, 2, 2),
                PartPose.offset(0f, -10f, -0.5f));
        var shawl = mask.addOrReplaceChild("shawl", CubeListBuilder.create()
                .texOffs(48, 53).addBox(-4f, -0.5f, 0f, 8, 9, 3)
                .texOffs(70, 53).addBox(-3f, 8f, 0.6f, 6, 4, 2)
                .texOffs(86, 53).addBox(-1f, 11.5f, 1f, 2, 2, 1)
                .texOffs(92, 53).addBox(-5f, 1f, 0.5f, 2, 10, 2)
                .texOffs(100, 53).addBox(-5f, 10.7f, 1f, 1, 3, 1)
                .texOffs(104, 53).addBox(3f, 1f, 0.5f, 2, 10, 2)
                .texOffs(112, 53).addBox(4f, 10.7f, 1f, 1, 3, 1),
                PartPose.offset(0f, -4f, 1.5f));
        var tressL = mask.addOrReplaceChild("tressL", CubeListBuilder.create()
                .texOffs(116, 53).addBox(-1f, -0.2f, -1f, 2, 7, 2)
                .texOffs(124, 53).addBox(-0.9f, 6.3f, -0.6f, 1, 3, 1)
                .texOffs(0, 65).addBox(-1.25f, 0f, 0.8f, 2, 6, 2),
                PartPose.offset(-3.2f, -0.75f, -5f));
        var armL = bust.addOrReplaceChild("armL", CubeListBuilder.create()
                .texOffs(8, 65).addBox(-1.5f, -1f, -1.5f, 3, 9, 3)
                .texOffs(20, 65).addBox(-2f, -1.7f, -2f, 4, 3, 4)
                .texOffs(36, 65).addBox(-2.2f, 0.2f, -0.7f, 1, 5, 3),
                PartPose.offset(-5.1f, -8f, 0f));
        var foreL = armL.addOrReplaceChild("foreL", CubeListBuilder.create()
                .texOffs(44, 65).addBox(-1f, 0f, -1f, 2, 8, 2)
                .texOffs(52, 65).addBox(-1.4f, 0.4f, -1.5f, 1, 6, 3)
                .texOffs(60, 65).addBox(-0.4f, 5f, -1.2f, 1, 3, 1),
                PartPose.offset(0f, 7f, 0f));
        var handL = foreL.addOrReplaceChild("handL", CubeListBuilder.create()
                .texOffs(64, 65).addBox(-1.5f, -0.6f, -1f, 3, 2, 3)
                .texOffs(76, 65).addBox(0.5f, 0.35f, -3f, 1, 1, 2)
                .texOffs(82, 65).addBox(-0.5f, 0.35f, -4f, 1, 1, 3)
                .texOffs(90, 65).addBox(-1.5f, 0.35f, -3f, 1, 1, 2),
                PartPose.offset(0f, 7.6f, 0f));
        var leg0L = body.addOrReplaceChild("leg0L", CubeListBuilder.create()
                .texOffs(96, 65).addBox(-3f, -0.8f, -1.5f, 4, 3, 3)
                .texOffs(110, 65).addBox(-3.8f, 0.4f, -0.8f, 2, 3, 2)
                .texOffs(0, 77).addBox(-4f, 2.7f, -2f, 3, 1, 3)
                .texOffs(12, 77).addBox(-2.25f, 2.65f, -3f, 1, 1, 2)
                .texOffs(18, 77).addBox(-3.65f, 2.65f, -3f, 1, 1, 2),
                PartPose.offset(-4f, 1.3f, 0f));
        var leg1L = body.addOrReplaceChild("leg1L", CubeListBuilder.create()
                .texOffs(24, 77).addBox(-3f, -0.8f, -1.5f, 4, 3, 3)
                .texOffs(38, 77).addBox(-3.8f, 0.4f, -0.8f, 2, 3, 2)
                .texOffs(46, 77).addBox(-4f, 2.7f, -2f, 3, 1, 3)
                .texOffs(58, 77).addBox(-2.25f, 2.65f, -3f, 1, 1, 2)
                .texOffs(64, 77).addBox(-3.65f, 2.65f, -3f, 1, 1, 2),
                PartPose.offset(-3.5f, 1.3f, 5f));
        var tressR = mask.addOrReplaceChild("tressR", CubeListBuilder.create()
                .texOffs(70, 77).addBox(-1f, -0.2f, -1f, 2, 9, 2)
                .texOffs(78, 77).addBox(-0.1f, 8.3f, -0.6f, 1, 3, 1)
                .texOffs(82, 77).addBox(-0.75f, 0f, 0.8f, 2, 6, 2),
                PartPose.offset(3.2f, -0.75f, -5f));
        var armR = bust.addOrReplaceChild("armR", CubeListBuilder.create()
                .texOffs(90, 77).addBox(-1.5f, -1f, -1.5f, 3, 9, 3)
                .texOffs(102, 77).addBox(-2f, -1.7f, -2f, 4, 3, 4)
                .texOffs(118, 77).addBox(1.2f, 0.2f, -0.7f, 1, 5, 3),
                PartPose.offset(5.1f, -8f, 0f));
        var foreR = armR.addOrReplaceChild("foreR", CubeListBuilder.create()
                .texOffs(0, 89).addBox(-1f, 0f, -1f, 2, 8, 2)
                .texOffs(8, 89).addBox(0.4f, 0.4f, -1.5f, 1, 6, 3)
                .texOffs(16, 89).addBox(-0.6f, 5f, -1.2f, 1, 3, 1),
                PartPose.offset(0f, 7f, 0f));
        var handR = foreR.addOrReplaceChild("handR", CubeListBuilder.create()
                .texOffs(20, 89).addBox(-1.5f, -0.6f, -1f, 3, 2, 3)
                .texOffs(32, 89).addBox(-1.5f, 0.35f, -3f, 1, 1, 2)
                .texOffs(38, 89).addBox(-0.5f, 0.35f, -4f, 1, 1, 3)
                .texOffs(46, 89).addBox(0.5f, 0.35f, -3f, 1, 1, 2),
                PartPose.offset(0f, 7.6f, 0f));
        var leg0R = body.addOrReplaceChild("leg0R", CubeListBuilder.create()
                .texOffs(52, 89).addBox(-1f, -0.8f, -1.5f, 4, 3, 3)
                .texOffs(66, 89).addBox(1.8f, 0.4f, -0.8f, 2, 3, 2)
                .texOffs(74, 89).addBox(1f, 2.7f, -2f, 3, 1, 3)
                .texOffs(86, 89).addBox(1.25f, 2.65f, -3f, 1, 1, 2)
                .texOffs(92, 89).addBox(2.65f, 2.65f, -3f, 1, 1, 2),
                PartPose.offset(4f, 1.3f, 0f));
        var leg1R = body.addOrReplaceChild("leg1R", CubeListBuilder.create()
                .texOffs(98, 89).addBox(-1f, -0.8f, -1.5f, 4, 3, 3)
                .texOffs(112, 89).addBox(1.8f, 0.4f, -0.8f, 2, 3, 2)
                .texOffs(0, 99).addBox(1f, 2.7f, -2f, 3, 1, 3)
                .texOffs(12, 99).addBox(1.25f, 2.65f, -3f, 1, 1, 2)
                .texOffs(18, 99).addBox(2.65f, 2.65f, -3f, 1, 1, 2),
                PartPose.offset(3.5f, 1.3f, 5f));
    }
}
