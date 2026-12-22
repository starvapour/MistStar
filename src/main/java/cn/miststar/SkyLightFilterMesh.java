package cn.miststar;

// Authored as orthogonal gas sections in the source volume. Distances are world units.
final class SkyLightFilterMesh {
    static final float[][] PLANES={
        {0,-0.834375f,-0.7875f,-1.25625f,-0.834375f,0.80625f,1.25625f},
        {0,-0.525f,-0.7875f,-1.25625f,-0.525f,0.80625f,1.25625f},
        {0,-0.215625f,-0.7875f,-1.25625f,-0.215625f,0.80625f,1.25625f},
        {0,0.140625f,-0.7875f,-1.25625f,0.140625f,0.80625f,1.25625f},
        {0,0.45f,-0.7875f,-1.25625f,0.45f,0.80625f,1.25625f},
        {0,0.84375f,-0.7875f,-1.25625f,0.84375f,0.80625f,1.25625f},
        {1,-1.3125f,-0.35625f,-1.25625f,1.3125f,-0.35625f,1.25625f},
        {1,-1.3125f,-0.178125f,-1.25625f,1.3125f,-0.178125f,1.25625f},
        {1,-1.3125f,0.0f,-1.25625f,1.3125f,0.0f,1.25625f},
        {1,-1.3125f,0.16875f,-1.25625f,1.3125f,0.16875f,1.25625f},
        {1,-1.3125f,0.34125f,-1.25625f,1.3125f,0.34125f,1.25625f},
        {2,-1.3125f,-0.7875f,-0.571875f,1.3125f,0.80625f,-0.571875f},
        {2,-1.3125f,-0.7875f,-0.28125f,1.3125f,0.80625f,-0.28125f},
        {2,-1.3125f,-0.7875f,0.0f,1.3125f,0.80625f,0.0f},
        {2,-1.3125f,-0.7875f,0.28125f,1.3125f,0.80625f,0.28125f},
        {2,-1.3125f,-0.7875f,0.57f,1.3125f,0.80625f,0.57f}
    };
    static float offset(int i,float age,float disturbance){
        return (.03125f+.038f*disturbance)*(float)Math.sin(age*.045+i*1.26);
    }
    static float spread(int i,float age,float disturbance){
        return .995f+.026f*disturbance+.023f*(float)Math.sin(age*.035+i*.81);
    }
    static float solar(float sun){
        return Math.max(0,(float)Math.cos(sun));
    }
}
