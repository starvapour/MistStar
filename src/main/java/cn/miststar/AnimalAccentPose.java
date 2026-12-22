package cn.miststar;

// 原作第 133 章的双翎与第 910 章的散热白雾
final class AnimalAccentPose {
    static final int COOL=12;
    static final long RUN=-1;
    static final int SPANS=8;

    // 只在实际追击时出汽，正值为余汽消散时刻
    static long transition(long previous,long tick,boolean air,boolean chasing,double dx,double dz,double toward) {
        if (!air) return 0;
        if (chasing && toward>0 && dx*dx+dz*dz>=.23*.23) return RUN;
        if (previous==RUN) return tick+COOL;
        return previous>tick?previous:0;
    }

    static float remaining(long state,long tick,float partial) {
        if (state==RUN) return 1;
        return Math.clamp((state-tick-partial)/COOL,0f,1f);
    }

    static float pitch(int side,float age,boolean flight) {
        return (flight?.044f:.023f)*(float)Math.sin(age*.31+side*.82);
    }

    static float sweep(int side,float age,boolean flight) {
        return (flight?.071f:.04f)*(float)Math.sin(age*.205-side*.56);
    }

    // 局部坐标原点为滑鳞中心，+Y 向上，+Z 向后
    interface Section {
        void accept(int index,float x,float y,float z,float width,float height);
    }

    static void plume(int side,float age,boolean sprint,float remaining,Section section) {
        for (int i=0;i<=SPANS;i++) {
            float t=(float)i/SPANS;
            float swirl=(float)Math.sin(t*10-age*.49+side*.61);
            float bend=(float)Math.sin(t*6-age*.33+side);
            float x=side*(1.04f+t*(sprint?5.2f:3.5f)+.45f*bend*t);
            float y=-.63f+t*(sprint?4.9f:2.1f+(1-remaining)*2.4f)+t*(.55f*bend+.39f*swirl);
            float z=.72f+t*(sprint?30-side*1.3f:5+remaining*2.5f);
            float radius=.25f+(float)Math.sqrt(t)*(sprint?2.82f:1.95f)*(1+.12f*swirl);
            section.accept(i,x,y,z,radius*.69f,radius);
        }
    }
}
