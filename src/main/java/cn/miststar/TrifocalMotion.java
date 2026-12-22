package cn.miststar;

/** The selected side and centre converge. The remaining eye wanders outwards. */
final class TrifocalMotion {
    static final int CYCLE=40;
    static float[][] pose(float[][] vertices,int phase,int mode) {
        double a=phase*2*Math.PI/CYCLE;
        int side=mode==1?-1:mode==2?1:0;
        boolean gift=mode==3;
        double walk=mode==4||mode==5?Math.sin(a):0;
        var out=new float[vertices.length][3];
        for(int i=0;i<vertices.length;i++) {
            var v=vertices[i];
            double x=v[0],y=v[1],z=v[2];
            int g=(int)v[3];
            if(g>=2 && g<=4) {
                int eye=g-3;
                if(side!=0) {
                    if (eye==0) x+=side*.78;
                    else if (eye==side) x+=side*.28;
                    else {x+=eye*(.57+.26*Math.sin(a));y+=.23*Math.cos(a);}
                } else {
                    x+=.33*Math.sin(a+eye*.47);
                    if(gift)y-=.24;
                }
            }
            if(g>=1 && g<=4) {
                double turn=side*.14+.023*Math.sin(a);
                double tx=x*Math.cos(turn)+z*Math.sin(turn);
                z=z*Math.cos(turn)-x*Math.sin(turn);
                x=tx;
                y+=.1*Math.sin(a);
            }
            if(g>=10 && g<=15) {
                int row=(g-10)%3;
                int s=g<13?-1:1;
                double px=4.2*s;
                double py=row==0?19.65:row==1?15.69:11.94;
                double reach=Math.clamp((Math.abs(x)-4.3)/4.4,0,1);
                double aim=(s==side?.44:0)*(1-row*.07);
                double bob=.036*Math.sin(a+row*.82+s*.53)+walk*s*.11;
                double lift=aim+bob-.09*row;
                if(mode==5)lift-=.15;
                double bend=gift && row==2?.9:gift&&row==1?.26:0;
                double angle=-s*(.12+row*.08+bend*reach);
                double dx=(x-px)*Math.cos(angle)+z*Math.sin(angle);
                z=z*Math.cos(angle)-(x-px)*Math.sin(angle);
                x=px+dx;
                double height=(y-py)*Math.cos(lift)+z*Math.sin(lift);
                z=z*Math.cos(lift)-(y-py)*Math.sin(lift);
                y=py+height;
                if(gift && row==2) {
                    x+=s*1.8*reach;
                    y+=4.28*reach;
                }
            }
            if(g==6 || g==7) {
                double sway=walk*(g==6?-1:1);
                double low=Math.clamp((9-y)/5,0,1);
                z+=sway*1.83*low;
                y+=Math.max(0,sway)*1.11*low;
            }
            out[i][0]=(float)x/16;
            out[i][1]=(float)y/16;
            out[i][2]=(float)z/16;
        }
        return out;
    }
}
