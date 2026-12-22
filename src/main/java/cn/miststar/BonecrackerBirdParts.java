package cn.miststar;

// 碎骨鸟的肩翼、初级飞羽和凿嘴分件
enum BonecrackerBirdParts implements RaptorRig.Part {
    BODY(new RaptorRig.Box(0,0,-4,-4,-6,8,8,12),
            new RaptorRig.Box(41,0,-3.5f,-3,-7.5f,7,6,2),
            new RaptorRig.Box(60,0,-3,-2,5.5f,6,5,3)),
    HEAD(new RaptorRig.Box(79,0,-3,-6,-5,6,6,6),
            new RaptorRig.Box(104,0,-2.5f,-5.5f,0.5f,5,3,2),
            new RaptorRig.Box(0,21,-2,-3.2f,-7.7f,4,2,3),
            new RaptorRig.Box(15,21,-1,-2.8f,-10.55f,2,2,3),
            new RaptorRig.Box(26,21,-1.5f,-1.2f,-8.4f,3,1,4)),
    NECK(new RaptorRig.Box(41,21,-2.5f,-4.5f,-5,5,6,6)),
    TAIL(new RaptorRig.Box(64,21,-2,-1,0,4,1,10),
            new RaptorRig.Box(93,21,-3.5f,-0.65f,0,2,1,8),
            new RaptorRig.Box(93,21,1.5f,-0.65f,0,2,1,8)),
    WING_R(new RaptorRig.Box(0,34,-5.4f,-1,-1,6,2,6),
            new RaptorRig.Box(25,34,-5,-0.6f,4.7f,5,1,2)),
    TIP_R(new RaptorRig.Box(40,34,-5.35f,-0.8f,-0.55f,6,2,5),
            new RaptorRig.Box(63,34,-9,-0.5f,-0.3f,4,1,2),
            new RaptorRig.Box(76,34,-8,-0.45f,1.7f,3,1,2),
            new RaptorRig.Box(76,34,-7,-0.37f,3.7f,3,1,2)),
    LEG_R(new RaptorRig.Box(87,34,-1,-1,-1,2,3,3),
            new RaptorRig.Box(98,34,-0.5f,1,-0.5f,1,3,1)),
    FOOT_R(new RaptorRig.Box(103,34,-1.5f,-1,-1,3,1,2),
            new RaptorRig.Box(114,34,-1.5f,-0.93f,-3,1,1,2),
            new RaptorRig.Box(114,34,0.5f,-0.93f,-3,1,1,2),
            new RaptorRig.Box(114,34,-0.5f,-0.96f,0.95f,1,1,2)),
    WING_L(new RaptorRig.Box(0,43,-0.6f,-1,-1,6,2,6),
            new RaptorRig.Box(25,34,0,-0.6f,4.7f,5,1,2)),
    TIP_L(new RaptorRig.Box(25,43,-0.65f,-0.8f,-0.55f,6,2,5),
            new RaptorRig.Box(48,43,5,-0.5f,-0.3f,4,1,2),
            new RaptorRig.Box(61,43,5,-0.45f,1.7f,3,1,2),
            new RaptorRig.Box(61,43,4,-0.37f,3.7f,3,1,2)),
    LEG_L(new RaptorRig.Box(87,34,-1,-1,-1,2,3,3),
            new RaptorRig.Box(98,34,-0.5f,1,-0.5f,1,3,1)),
    FOOT_L(new RaptorRig.Box(103,34,-1.5f,-1,-1,3,1,2),
            new RaptorRig.Box(114,34,-1.5f,-0.93f,-3,1,1,2),
            new RaptorRig.Box(114,34,0.5f,-0.93f,-3,1,1,2),
            new RaptorRig.Box(114,34,-0.5f,-0.96f,0.95f,1,1,2));

    private final RaptorRig.Box[] boxes;
    BonecrackerBirdParts(RaptorRig.Box... boxes) { this.boxes=boxes; }
    @Override public RaptorRig.Box[] boxes() { return boxes; }
}
