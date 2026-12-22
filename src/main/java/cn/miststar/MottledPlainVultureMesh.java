package cn.miststar;

// 斑鹫的宽翼、指状飞羽和钩喙分件
enum MottledPlainVultureMesh implements RaptorRig.Part {
    BODY(new RaptorRig.Box(0,0,-4.5f,-3.5f,-7,9,8,15),
            new RaptorRig.Box(49,0,-3.5f,-2.75f,7.75f,7,6,4),
            new RaptorRig.Box(72,0,-4,-2.5f,-8,8,6,2)),
    NECK(new RaptorRig.Box(93,0,-3.5f,-3.25f,-3,7,6,4),
            new RaptorRig.Box(0,24,-2,-1.75f,-6,4,4,5)),
    HEAD(new RaptorRig.Box(19,24,-3,-3,-3.5f,6,5,6),
            new RaptorRig.Box(44,24,-2,-1,-6.25f,4,2,3),
            new RaptorRig.Box(59,24,-1.5f,0.9f,-5.5f,3,1,3),
            new RaptorRig.Box(72,24,-1,-0.75f,-7.5f,2,3,2)),
    TAIL(new RaptorRig.Box(81,24,-3,-1.5f,0,6,2,10),
            new RaptorRig.Box(0,37,-4.5f,-1.05f,0.5f,2,1,8),
            new RaptorRig.Box(0,37,2.5f,-1.05f,0.5f,2,1,8)),
    WING_R(new RaptorRig.Box(21,37,-8.3f,-1.25f,-4.3f,9,3,9),
            new RaptorRig.Box(58,37,-8.1f,-0.5f,4.45f,8,2,3)),
    TIP_R(new RaptorRig.Box(81,37,-7.45f,-0.85f,-3.9f,8,2,9),
            new RaptorRig.Box(0,50,-6.6f,-0.45f,5,7,1,3),
            new RaptorRig.Box(21,50,-12.25f,-0.65f,-3.4f,5,1,2),
            new RaptorRig.Box(36,50,-14.25f,-0.56f,-1.4f,7,1,2),
            new RaptorRig.Box(55,50,-13.25f,-0.47f,0.6f,6,1,2),
            new RaptorRig.Box(21,50,-12.25f,-0.35f,2.6f,5,1,2),
            new RaptorRig.Box(72,50,-10.25f,-0.25f,4.6f,4,1,2)),
    LEG_R(new RaptorRig.Box(85,50,-1,-0.5f,-1,2,3,3),
            new RaptorRig.Box(96,50,-0.5f,2,-0.5f,1,3,1)),
    FOOT_R(new RaptorRig.Box(101,50,-1.5f,-1,-1,3,1,3),
            new RaptorRig.Box(114,50,-1.5f,-0.98f,-3,1,1,2),
            new RaptorRig.Box(114,50,0.5f,-0.98f,-3,1,1,2),
            new RaptorRig.Box(0,57,-0.5f,-0.97f,-4,1,1,3),
            new RaptorRig.Box(9,57,-0.5f,-1.02f,1.8f,1,1,1)),
    WING_L(new RaptorRig.Box(14,57,-0.7f,-1.25f,-4.3f,9,3,9),
            new RaptorRig.Box(51,57,0.1f,-0.5f,4.45f,8,2,3)),
    TIP_L(new RaptorRig.Box(74,57,-0.55f,-0.85f,-3.9f,8,2,9),
            new RaptorRig.Box(0,70,-0.4f,-0.45f,5,7,1,3),
            new RaptorRig.Box(21,70,7.25f,-0.65f,-3.4f,5,1,2),
            new RaptorRig.Box(36,70,7.25f,-0.56f,-1.4f,7,1,2),
            new RaptorRig.Box(55,70,7.25f,-0.47f,0.6f,6,1,2),
            new RaptorRig.Box(21,70,7.25f,-0.35f,2.6f,5,1,2),
            new RaptorRig.Box(72,70,6.25f,-0.25f,4.6f,4,1,2)),
    LEG_L(new RaptorRig.Box(85,50,-1,-0.5f,-1,2,3,3),
            new RaptorRig.Box(96,50,-0.5f,2,-0.5f,1,3,1)),
    FOOT_L(new RaptorRig.Box(101,50,-1.5f,-1,-1,3,1,3),
            new RaptorRig.Box(114,50,-1.5f,-0.98f,-3,1,1,2),
            new RaptorRig.Box(114,50,0.5f,-0.98f,-3,1,1,2),
            new RaptorRig.Box(0,57,-0.5f,-0.97f,-4,1,1,3),
            new RaptorRig.Box(9,57,-0.5f,-1.02f,1.8f,1,1,1));

    private final RaptorRig.Box[] boxes;
    MottledPlainVultureMesh(RaptorRig.Box... boxes) { this.boxes=boxes; }
    @Override public RaptorRig.Box[] boxes() { return boxes; }
}
