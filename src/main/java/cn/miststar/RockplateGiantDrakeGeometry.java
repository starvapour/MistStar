package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class RockplateGiantDrakeGeometry {
    private RockplateGiantDrakeGeometry() {}
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(1,1).addBox(-18,-22,-54,36,44,90)
                .texOffs(254,1).addBox(-14,-1,-41,28,26,72)
                .texOffs(594,1).addBox(-16,-19,35,32,39,30)
                .texOffs(652,136).addBox(-14,-15,63,28,31,12),PartPose.offset(0,0,0));
        body.addOrReplaceChild("ridge0",CubeListBuilder.create()
                .texOffs(460,269).addBox(-10.5f,0,-1.5f,21,12,20),PartPose.offsetAndRotation(0,-29,-56,0.07f,0,0));
        body.addOrReplaceChild("slopea0",CubeListBuilder.create()
                .texOffs(634,269).addBox(-8,-6,-2.4f,16,12,19),PartPose.offsetAndRotation(-12.5f,-19,-56,0.08f,0,-0.71f));
        body.addOrReplaceChild("flanka0",CubeListBuilder.create()
                .texOffs(647,186).addBox(-4,-11,-0.35f,8,21,18),PartPose.offsetAndRotation(-18.2f,-5,-56,0,0,-0.14f));
        body.addOrReplaceChild("slopeb0",CubeListBuilder.create()
                .texOffs(705,269).addBox(-8,-6,-2.4f,16,12,19),PartPose.offsetAndRotation(12.5f,-19,-56,0.08f,0,0.71f));
        body.addOrReplaceChild("flankb0",CubeListBuilder.create()
                .texOffs(700,186).addBox(-4,-11,-0.35f,8,21,18),PartPose.offsetAndRotation(18.2f,-5,-56,0,0,0.14f));
        body.addOrReplaceChild("ridge1",CubeListBuilder.create()
                .texOffs(155,229).addBox(-13f,0,-1.5f,26,13,24),PartPose.offsetAndRotation(0,-32,-37,0.035f,0,0));
        body.addOrReplaceChild("slopea1",CubeListBuilder.create()
                .texOffs(329,229).addBox(-8,-6,-2.4f,16,12,23),PartPose.offsetAndRotation(-15f,-22,-37,0.04f,0,-0.71f));
        body.addOrReplaceChild("flanka1",CubeListBuilder.create()
                .texOffs(733,136).addBox(-4,-11,-0.35f,8,21,22),PartPose.offsetAndRotation(-20.7f,-8,-37,0,0,-0.14f));
        body.addOrReplaceChild("slopeb1",CubeListBuilder.create()
                .texOffs(408,229).addBox(-8,-6,-2.4f,16,12,23),PartPose.offsetAndRotation(15f,-22,-37,0.04f,0,0.71f));
        body.addOrReplaceChild("flankb1",CubeListBuilder.create()
                .texOffs(794,136).addBox(-4,-11,-0.35f,8,21,22),PartPose.offsetAndRotation(20.7f,-8,-37,0,0,0.14f));
        body.addOrReplaceChild("ridge2",CubeListBuilder.create()
                .texOffs(855,136).addBox(-13.5f,0,-1.5f,27,14,28),PartPose.offset(0,-34,-14));
        body.addOrReplaceChild("slopea2",CubeListBuilder.create()
                .texOffs(753,186).addBox(-8,-6,-2.4f,16,12,27),PartPose.offsetAndRotation(-15.5f,-24,-14,-0f,0,-0.71f));
        body.addOrReplaceChild("flanka2",CubeListBuilder.create()
                .texOffs(419,136).addBox(-4,-11,-0.35f,8,21,26),PartPose.offsetAndRotation(-21.2f,-10,-14,0,0,-0.14f));
        body.addOrReplaceChild("slopeb2",CubeListBuilder.create()
                .texOffs(840,186).addBox(-8,-6,-2.4f,16,12,27),PartPose.offsetAndRotation(15.5f,-24,-14,-0f,0,0.71f));
        body.addOrReplaceChild("flankb2",CubeListBuilder.create()
                .texOffs(488,136).addBox(-4,-11,-0.35f,8,21,26),PartPose.offsetAndRotation(21.2f,-10,-14,0,0,0.14f));
        body.addOrReplaceChild("ridge3",CubeListBuilder.create()
                .texOffs(685,229).addBox(-12.5f,0,-1.5f,25,12,22),PartPose.offsetAndRotation(0,-32,13,-0.035f,0,0));
        body.addOrReplaceChild("slopea3",CubeListBuilder.create()
                .texOffs(1,269).addBox(-8,-6,-2.4f,16,12,21),PartPose.offsetAndRotation(-14.5f,-22,13,-0.04f,0,-0.71f));
        body.addOrReplaceChild("flanka3",CubeListBuilder.create()
                .texOffs(450,186).addBox(-4,-11,-0.35f,8,21,20),PartPose.offsetAndRotation(-20.2f,-8,13,0,0,-0.14f));
        body.addOrReplaceChild("slopeb3",CubeListBuilder.create()
                .texOffs(76,269).addBox(-8,-6,-2.4f,16,12,21),PartPose.offsetAndRotation(14.5f,-22,13,-0.04f,0,0.71f));
        body.addOrReplaceChild("flankb3",CubeListBuilder.create()
                .texOffs(507,186).addBox(-4,-11,-0.35f,8,21,20),PartPose.offsetAndRotation(20.2f,-8,13,0,0,0.14f));
        body.addOrReplaceChild("ridge4",CubeListBuilder.create()
                .texOffs(487,229).addBox(-11.5f,0,-1.5f,23,12,23),PartPose.offsetAndRotation(0,-29,34,-0.07f,0,0));
        body.addOrReplaceChild("slopea4",CubeListBuilder.create()
                .texOffs(780,229).addBox(-8,-6,-2.4f,16,12,22),PartPose.offsetAndRotation(-13.5f,-19,34,-0.08f,0,-0.71f));
        body.addOrReplaceChild("flanka4",CubeListBuilder.create()
                .texOffs(1,186).addBox(-4,-11,-0.35f,8,21,21),PartPose.offsetAndRotation(-19.2f,-5,34,0,0,-0.14f));
        body.addOrReplaceChild("slopeb4",CubeListBuilder.create()
                .texOffs(857,229).addBox(-8,-6,-2.4f,16,12,22),PartPose.offsetAndRotation(13.5f,-19,34,-0.08f,0,0.71f));
        body.addOrReplaceChild("flankb4",CubeListBuilder.create()
                .texOffs(60,186).addBox(-4,-11,-0.35f,8,21,21),PartPose.offsetAndRotation(19.2f,-5,34,0,0,0.14f));
        body.addOrReplaceChild("ridge5",CubeListBuilder.create()
                .texOffs(90,303).addBox(-10f,0,-1.5f,20,10,20),PartPose.offsetAndRotation(0,-24,56,-0.105f,0,0));
        body.addOrReplaceChild("slopea5",CubeListBuilder.create()
                .texOffs(776,269).addBox(-8,-6,-2.4f,16,12,19),PartPose.offsetAndRotation(-12f,-14,56,-0.12f,0,-0.71f));
        body.addOrReplaceChild("flanka5",CubeListBuilder.create()
                .texOffs(927,186).addBox(-4,-11,-0.35f,8,21,18),PartPose.offsetAndRotation(-17.7f,0,56,0,0,-0.14f));
        body.addOrReplaceChild("slopeb5",CubeListBuilder.create()
                .texOffs(847,269).addBox(-8,-6,-2.4f,16,12,19),PartPose.offsetAndRotation(12f,-14,56,-0.12f,0,0.71f));
        body.addOrReplaceChild("flankb5",CubeListBuilder.create()
                .texOffs(1,229).addBox(-4,-11,-0.35f,8,21,18),PartPose.offsetAndRotation(17.7f,0,56,0,0,0.14f));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create()
                .texOffs(455,1).addBox(-12,-12,-42,24,25,45)
                .texOffs(54,229).addBox(-9,10,-34,18,6,32)
                .texOffs(580,229).addBox(-15,-17,-22,30,13,22)
                .texOffs(879,303).addBox(-13,-17.6f,-36,26,10,15),PartPose.offset(0,2,-46));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(102,136).addBox(-13,-12,-23,26,22,26)
                .texOffs(918,269).addBox(-14,-15,-18,28,9,22)
                .texOffs(392,335).addBox(-9,-13,-26,18,7,12)
                .texOffs(739,303).addBox(-11,-6,-34,22,11,15),PartPose.offset(0,0,-36));
        head.addOrReplaceChild("cheek0",CubeListBuilder.create()
                .texOffs(531,335).addBox(-2,-6,-4,4,6,6)
                .texOffs(453,335).addBox(-3,-11,-5,6,5,13)
                .texOffs(318,335).addBox(-2.8f,0.5f,0,5,7,13),PartPose.offset(-12,0,-20));
        head.addOrReplaceChild("cheek2",CubeListBuilder.create()
                .texOffs(552,335).addBox(-2,-6,-4,4,6,6)
                .texOffs(492,335).addBox(-3,-11,-5,6,5,13)
                .texOffs(355,335).addBox(-2.8f,0.5f,0,5,7,13),PartPose.offset(12,0,-20));
        head.addOrReplaceChild("jaw",CubeListBuilder.create()
                .texOffs(1,303).addBox(-10,0,-21,20,7,24)
                .texOffs(245,335).addBox(-8,6,-18,16,3,20),PartPose.offset(0,4,-12));
        var tail0=body.addOrReplaceChild("tail0",CubeListBuilder.create()
                .texOffs(1,136).addBox(-13.5f,-13f,-2,27,26,23)
                .texOffs(151,269).addBox(-14f,-19f,0.4f,28,13,20),PartPose.offset(0,4,68));
        var tail1=tail0.addOrReplaceChild("tail1",CubeListBuilder.create()
                .texOffs(557,136).addBox(-11.5f,-11f,-2,23,22,24)
                .texOffs(543,269).addBox(-12f,-16f,0.4f,24,11,21),PartPose.offset(0,0,20));
        var tail2=tail1.addOrReplaceChild("tail2",CubeListBuilder.create()
                .texOffs(119,186).addBox(-9.5f,-9f,-2,19,18,24)
                .texOffs(171,303).addBox(-10f,-13f,0.4f,20,9,21),PartPose.offset(0,0,21));
        var tail3=tail2.addOrReplaceChild("tail3",CubeListBuilder.create()
                .texOffs(564,186).addBox(-8f,-7.5f,-2,16,15,25)
                .texOffs(315,303).addBox(-8.5f,-10.5f,0.4f,17,7,22),PartPose.offset(0,0,21));
        var tail4=tail3.addOrReplaceChild("tail4",CubeListBuilder.create()
                .texOffs(256,229).addBox(-6f,-6f,-2,12,12,24)
                .texOffs(394,303).addBox(-6.5f,-9f,0.4f,13,6,21),PartPose.offset(0,0,22));
        var tail5=tail4.addOrReplaceChild("tail5",CubeListBuilder.create()
                .texOffs(934,229).addBox(-4.5f,-4.5f,-2,9,9,25)
                .texOffs(814,303).addBox(-5f,-6.5f,0.4f,10,4,22),PartPose.offset(0,0,21));
        tail5.addOrReplaceChild("tail6",CubeListBuilder.create()
                .texOffs(254,303).addBox(-3f,-3f,-2,6,6,24)
                .texOffs(962,303).addBox(-3.5f,-5f,0.4f,7,4,21),PartPose.offset(0,0,22));
        var hip0=body.addOrReplaceChild("hip0",CubeListBuilder.create()
                .texOffs(719,1).addBox(-8,-7,-10,16,38,20)
                .texOffs(206,186).addBox(-11,-8,-11,8,20,22),PartPose.offset(-17,5,-34));
        var knee0=hip0.addOrReplaceChild("knee0",CubeListBuilder.create()
                .texOffs(207,136).addBox(-6,-5,-7,12,34,14)
                .texOffs(248,269).addBox(-9,-6,-9,8,15,18)
                .texOffs(1,335).addBox(-6.5f,16,-8.5f,13,7,17),PartPose.offset(0,30,0));
        knee0.addOrReplaceChild("foot0",CubeListBuilder.create()
                .texOffs(463,303).addBox(-8,-2,-10,16,9,18)
                .texOffs(573,335).addBox(-7,2,-14,4,5,6)
                .texOffs(594,335).addBox(-2,2,-15,4,5,6)
                .texOffs(615,335).addBox(3,2,-14,4,5,6),PartPose.offset(0,30,0));
        var hip1=body.addOrReplaceChild("hip1",CubeListBuilder.create()
                .texOffs(792,1).addBox(-8,-7,-10,16,38,20)
                .texOffs(267,186).addBox(3,-8,-11,8,20,22),PartPose.offset(17,5,-34));
        var knee1=hip1.addOrReplaceChild("knee1",CubeListBuilder.create()
                .texOffs(260,136).addBox(-6,-5,-7,12,34,14)
                .texOffs(301,269).addBox(1,-6,-9,8,15,18)
                .texOffs(62,335).addBox(-6.5f,16,-8.5f,13,7,17),PartPose.offset(0,30,0));
        knee1.addOrReplaceChild("foot1",CubeListBuilder.create()
                .texOffs(532,303).addBox(-8,-2,-10,16,9,18)
                .texOffs(636,335).addBox(-7,2,-14,4,5,6)
                .texOffs(657,335).addBox(-2,2,-15,4,5,6)
                .texOffs(678,335).addBox(3,2,-14,4,5,6),PartPose.offset(0,30,0));
        var hip2=body.addOrReplaceChild("hip2",CubeListBuilder.create()
                .texOffs(865,1).addBox(-8,-7,-10,16,38,20)
                .texOffs(328,186).addBox(-11,-8,-11,8,20,22),PartPose.offset(-17,5,47));
        var knee2=hip2.addOrReplaceChild("knee2",CubeListBuilder.create()
                .texOffs(313,136).addBox(-6,-5,-7,12,34,14)
                .texOffs(354,269).addBox(-9,-6,-9,8,15,18)
                .texOffs(123,335).addBox(-6.5f,16,-8.5f,13,7,17),PartPose.offset(0,30,0));
        knee2.addOrReplaceChild("foot2",CubeListBuilder.create()
                .texOffs(601,303).addBox(-8,-2,-10,16,9,18)
                .texOffs(699,335).addBox(-7,2,-14,4,5,6)
                .texOffs(720,335).addBox(-2,2,-15,4,5,6)
                .texOffs(741,335).addBox(3,2,-14,4,5,6),PartPose.offset(0,30,0));
        var hip3=body.addOrReplaceChild("hip3",CubeListBuilder.create()
                .texOffs(938,1).addBox(-8,-7,-10,16,38,20)
                .texOffs(389,186).addBox(3,-8,-11,8,20,22),PartPose.offset(17,5,47));
        var knee3=hip3.addOrReplaceChild("knee3",CubeListBuilder.create()
                .texOffs(366,136).addBox(-6,-5,-7,12,34,14)
                .texOffs(407,269).addBox(1,-6,-9,8,15,18)
                .texOffs(184,335).addBox(-6.5f,16,-8.5f,13,7,17),PartPose.offset(0,30,0));
        knee3.addOrReplaceChild("foot3",CubeListBuilder.create()
                .texOffs(670,303).addBox(-8,-2,-10,16,9,18)
                .texOffs(762,335).addBox(-7,2,-14,4,5,6)
                .texOffs(783,335).addBox(-2,2,-15,4,5,6)
                .texOffs(804,335).addBox(3,2,-14,4,5,6),PartPose.offset(0,30,0));
        return LayerDefinition.create(mesh,1024,512).bakeRoot();
    }
}
