package cn.miststar;

final class OrbMotion {
    static final int CYCLE=48;
    static boolean visible(int group,int state) {
        return group<2 || group==2 && state==1 || group==3 && state==3 || group==4 && state>=2;
    }
    static float[][] pose(float[][] vertices,int phase,int state) {
        double a=phase*2*Math.PI/CYCLE;
        double cx=switch(state){case 1->-4.88;case 2,3->5.91;default->1.02*Math.sin(a);};
        // The pass takes one second. Its wake unfurls in the same direction as the departing body.
        double progress=state==2?Math.min(1,phase/19.0):1;
        progress=progress*progress*(3-2*progress);
        if (state==2)cx=-4.88+10.79*progress;
        double cy=15.2+(state>=2?3.4*progress:0);
        double drift=.70*Math.cos(a);
        var out=new float[vertices.length][3];
        for(int i=0;i<vertices.length;i++){
            double x=vertices[i][0],y=vertices[i][1],z=vertices[i][2];
            int g=(int)vertices[i][3];
            if(g==0){
                double pulse=.078*Math.sin(2*a+1.1*x-.57*y+.32*z)+.041*Math.cos(a+.44*x+.84*z);
                double crest=state==3 && x<0 && y<0?.08*Math.max(0,1-Math.abs(y-x)*.18):0;
                x=cx+x*(1+pulse+crest);
                y=cy+drift+y*(1+pulse+crest);
                z=z*(1+pulse)+.36;
            }
            if(g==2){
                double k=1-.086*Math.cos(a);
                x=6.3+(x-6.3)*k;
                y=15.35+(y-15.35)*k;
                z+=.28*Math.sin(2*a+y*.27);
            }
            if(g==3){
                double t=Math.clamp(-y/9,0,1);
                x+=3.37-t*(.8+1.5*Math.cos(a));
                y+=14.49+drift-t*(1+.9*Math.cos(a));
                z+=2.42+.35*Math.cos(a*2+x);
            }
            if(g==4){
                double t=Math.clamp(-x/18,0,1);
                double step=.74*Math.sin(a);
                y+=cy+drift+t*(2.2*Math.sin(a+2*t)+.62*Math.sin(t*7-a));
                z+=.64+t*(.47*Math.cos(a*2+t));
                x=-3+(x+3)*(.23+.77*progress)+cx+step*t;
            }
            out[i][0]=(float)x/16;out[i][1]=(float)y/16;out[i][2]=(float)z/16;
        }
        return out;
    }
}
