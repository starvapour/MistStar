package cn.miststar;

import java.util.List;

final class ShimmerMoteColonyGeometry {
    static final int COUNT=24;
    static final float PIXEL=.072f/16;
    static final int THORAX=0,ABDOMEN=1,LEFT=2,RIGHT=3;
    record Box(int part,int u,int v,float x,float y,float z,int w,int h,int d){}
    static final List<Box> BOXES=List.of(
            new Box(THORAX,0,0,-2,-1.5f,-4,4,3,3),
            new Box(THORAX,16,0,-1.5f,-1.5f,-1,3,3,3),
            new Box(ABDOMEN,32,0,-2,-1.5f,2,4,3,4),
            new Box(LEFT,0,8,0,0,-1,7,0,4),
            new Box(RIGHT,0,8,-7,0,-1,7,0,4));
    static final float HINGE=1.32f;
    static final class Mote {
        float x,y,z,yaw,pitch,flap,scale;
        int hue,light;
    }
    // 夜间轨迹错开相位，离群后按三层八路渐次展开
    static void sample(Mote m,int i,float age,float spread){
        double seed=i*2.39996323,t=age*.036,phase=seed+t;
        double angle=i*Math.PI/12+.14*Math.sin(4.13*i)+t+.11*Math.sin(i+t*1.6);
        int row=i/8;
        double direction=i%8*Math.PI/4+.56*(row-1)+.32*Math.sin(i*2.23)+t*.41;
        double radius=.205+.044*Math.sin(i*2.2)+.022*Math.cos(phase);
        double loose=.143+.091*(i*41%11)/10+.043*row;
        double ringX=radius*Math.cos(angle);
        double ringY=.048*Math.sin(i*4.16+t*2)-ringX*.32;
        double ringZ=radius*Math.sin(angle);
        double bob=.022*Math.sin(i+age*.154);
        m.x=(float)(ringX+(loose*Math.cos(direction)-ringX)*spread+.013*Math.sin(phase));
        m.y=(float)(ringY+(.191*(row-1)+.032*Math.sin(i*2.73+phase)-ringY)*spread+bob);
        m.z=(float)(ringZ+(loose*Math.sin(direction)-ringZ)*spread+.015*Math.cos(i+phase));
        m.yaw=(float)(Math.PI-angle+spread*.8*Math.sin(phase));
        m.pitch=(float)(.34*Math.cos(age*.154+i));
        m.flap=(float)(-.25+.86*Math.sin(age*1.78+seed));
        m.scale=(.86f+.024f*(i*53%13))*PIXEL;
        m.hue=i%7==2 || i%7==6?2:i%3==0?1:0;
        m.light=(int)Math.round(10+2*Math.sin(phase*3.1+i));
    }
}
