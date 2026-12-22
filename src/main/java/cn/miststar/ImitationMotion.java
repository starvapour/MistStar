package cn.miststar;

/** Coordinates in 1/16 blocks on the observer's plane. The stepped lip remains stationary. */
final class ImitationMotion {
    static final int CYCLE=40;
    static float[][] pose(float[][] vertices,int phase,int mode) {
        double a=phase*2*Math.PI/CYCLE;
        double voice=mode==1?.5-.5*Math.cos(a):0;
        double stride=mode==2?Math.sin(a):0;
        var out=new float[vertices.length][3];
        for (int i=0;i<vertices.length;i++) {
            var v=vertices[i];
            double x=v[0],y=v[1],z=v[2];
            if (v[3]<2) {
                if (v[3]==1) {
                    double wave=Math.sin(a*2+x*.76);
                    z+=-2.12+voice*(5.12+.42*wave);
                    y-=voice*(.82+.44*wave);
                    x*=.84+.23*voice;
                }
                // Articulate only below the common pelvis, so one foot always bears weight.
                double lower=Math.clamp((11-y)/8,0,1);
                double side=Math.clamp(x/1.75,-1,1), leg=side*stride*lower;
                z+=leg*2.65;
                y+=Math.max(0,leg)*1.84;
                x-=stride*.44*(1-lower);
                double neck=Math.clamp((y-18)/5,0,1);
                double theta=neck*(.048*Math.sin(a)+.128*voice-.064*stride);
                double front=z*Math.cos(theta)+(y-18)*Math.sin(theta);
                y=18+(y-18)*Math.cos(theta)-z*Math.sin(theta);
                z=front;
                // Small breathing displacement at the shoulder, none on the soles.
                z+=.16*Math.sin(a+.2*x)*Math.clamp((y-6)/10,0,1);
            }
            out[i][0]=(float)x/16;
            out[i][1]=(float)y/16;
            out[i][2]=(float)z/16;
        }
        return out;
    }
}
