package cn.miststar;

/** Local units in the editable rig are sixteenths of a block. The chamber has no motion. */
final class EversleeperMotion {
    static final int CYCLE=40;
    static float[][] pose(float[][] vertices,int phase,int mode) {
        double a=phase*2*Math.PI/CYCLE;
        double strength=mode==2?1:mode==1?.53:mode==3?.05:.21;
        var out=new float[vertices.length][3];
        for(int i=0;i<vertices.length;i++) {
            var v=vertices[i];
            double x=v[0],y=v[1],z=v[2];
            int g=(int)v[3];
            if(g>=20 && g<40) {
                double u=(g-20)*Math.PI/10;
                double t=(40-y)/40;
                double wave=Math.sin(3*u-a);
                z+=t*(1.42*wave+(mode==3?-4.3:.63*Math.cos(5*u+2*a)));
                y+=t*(1.02*wave+1.2+.7*Math.cos(5*u+2*a)+(mode==3?3.8:0));
                double r=u+.04*t*Math.sin(a+2*u);
                double tx=x*Math.cos(r)+z*Math.sin(r);
                z=z*Math.cos(r)-x*Math.sin(r);x=tx;
            } else if (g>=40 && g<46) {
                int k=(g-40)/2;
                double side=g%2==0?-1:1;
                double t=Math.clamp((Math.abs(x)-4)/(13+3*k),0.,1.);
                double wave=Math.sin(a+.96*k+side*.81);
                x+=t*side*(2.28*wave+(mode==3?-9.5:0));
                z+=t*(1.56*Math.cos(a+1.15*k)+(mode==3?-8:0));
                y+=t*(1.93*wave+(mode==2?3.96:mode==3?-4:0));
            } else if (g>=1 && g<=10) {
                if (g>=7) {
                    int side=(g&1)==1?-1:1;
                    boolean rear=g>8;
                    double dist=Math.abs(x)-3.45, dz=z-(rear?-.61:5);
                    double swing=(rear?.67:-.49)*(.74+.26*strength);
                    double tilt=-(1-strength)*(rear?1.12:.87)+(rear?-.35:.04)+(.04+.12*strength)*Math.sin(a+1.7*g);
                    double length=dist*Math.cos(tilt)-(y-73)*Math.sin(tilt);
                    y=73+dist*Math.sin(tilt)+(y-73)*Math.cos(tilt);
                    x=side*(3.45+length*Math.cos(swing)+dz*Math.sin(swing));
                    z=(rear?-.61:5)+dz*Math.cos(swing)-length*Math.sin(swing);
                } else if (g==3 || g==4) {
                    double t=Math.max(0,Math.abs(x)-3)/8;
                    z+=t*1.75*Math.sin(a+g+y*.51);
                    y+=t*.4*Math.sin(a*2+z*.83);
                }
                double bend=g==1||g==3||g==4?Math.clamp((y-54)/17,0.,1.):1;
                z+=bend*(.91*Math.cos(a)+(mode==3?-4:mode==0?0:1.8));
                y+=bend*(.49*Math.cos(a)+(mode==3?-4.28:mode==0?0:-1.13));
                x+=bend*1.07*Math.sin(a+.54);
                if (g==2 || g>=7) {
                    double tilt=mode==0?.04:mode==3?-.1:.21;
                    double ty=(y-72)*Math.cos(tilt)-(z-3)*Math.sin(tilt)+72;
                    z=(z-3)*Math.cos(tilt)+(y-72)*Math.sin(tilt)+3;
                    y=ty;
                }
            }
            if (g<100)y+=1.32+.64*Math.sin(a);
            out[i][0]=(float)(x/16);out[i][1]=(float)(y/16);out[i][2]=(float)(z/16);
        }
        return out;
    }
}
