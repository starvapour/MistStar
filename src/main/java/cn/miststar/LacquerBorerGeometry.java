package cn.miststar;

import org.joml.Matrix4f;

// 无眼无足，三对壳瓣与体节沿同一列铰接，抬起后露出彩色裂口
enum LacquerBorerGeometry {
    END_A(0,0,3,3,4,-8.85f),
    BAND_A(16,0,4,4,6,-5.15f),
    MID(38,0,5,5,5,0),
    BAND_B(0,12,4,4,6,5.15f),
    END_B(22,12,3,3,4,8.85f),
    LIP_A_R(0,24,BAND_A,-1),
    LIP_A_L(12,24,BAND_A,1),
    LIP_M_R(24,24,MID,-1),
    LIP_M_L(36,24,MID,1),
    LIP_B_R(0,30,BAND_B,-1),
    LIP_B_L(12,30,BAND_B,1);

    static final float SCALE=.19f;
    static final int CYCLE=48;
    final int u,v,w,h,d,side;
    final float x,y,z,center;
    private final LacquerBorerGeometry base;

    LacquerBorerGeometry(int u,int v,int w,int h,int d,float center) {
        this.u=u;
        this.v=v;
        this.w=w;
        this.h=h;
        this.d=d;
        this.center=center;
        x=-w*.5f;
        y=-h;
        z=-d*.5f;
        base=this;
        side=0;
    }

    LacquerBorerGeometry(int u,int v,LacquerBorerGeometry stem,int side) {
        this.u=u;
        this.v=v;
        w=2;
        h=1;
        d=3;
        x=side<0?-2:0;
        y=-1;
        z=-3;
        center=stem.center;
        base=stem;
        this.side=side;
    }

    void position(Matrix4f matrix,float age,float lift) {
        float phase=age*(2*(float)Math.PI/CYCLE)-center*.36f;
        float bend=(float)Math.sin(phase);
        float surge=(float)Math.cos(phase);
        matrix.translation(.27f*bend,center==0?0:-.08f-.065f*bend,center+.28f*surge)
                .rotateY(-.068f*surge);
        if (side!=0) {
            float flutter=.075f*(float)Math.sin(phase*2+side*.8f);
            matrix.translate(side*.08f,-base.h+.19f,1.5f)
                    .rotateY(-side*(.05f+.36f*lift))
                    .rotateX(-(.14f+1.04f*lift+flutter));
        }
    }
}
