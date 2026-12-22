package cn.miststar;

// 两株之间的局部坐标以根首为原点，X 轴指向另一株，Z 轴沿根网展开
final class RootWeave {
    interface Strip {
        void station(float x,float y,float z,float radius,float u);
    }

    static void sweep(float span,float rise,float time,int band,boolean near,Strip strip) {
        int count=near?12:6;
        float bow=Math.min(.16f,span*.052f);
        for (int i=0;i<=count;i++) {
            float t=(float)i/count;
            float arc=4*t*(1-t);
            float sway=(float)Math.sin(7.1*t+.094*time);
            float twist=(float)Math.sin(14.5*t+.043*time);
            float y=t*rise+arc*(sway*.036f-bow);
            float z=arc*.049f*twist;
            float width=.102f+arc*.32f;
            if (band!=0) {
                y+=arc*(band*.05f*(float)Math.cos(14.5*t+.043*time)-.008f);
                z+=band*arc*.131f*twist;
                width=band==1?.029f:.023f;
            }
            strip.station(span*t,y,z,width,t);
        }
    }
}
