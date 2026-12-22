package cn.miststar;

/** Local Y up and +Z forward. Both forms share one controlled shell. */
final class ExcavatorShape {
    private ExcavatorShape() {}
    record P(double x,double y,double z) {
        P add(P b) {return new P(x+b.x,y+b.y,z+b.z);}
        P sub(P b) {return new P(x-b.x,y-b.y,z-b.z);}
        P mul(double f){return new P(x*f,y*f,z*f);}
        P mix(P b,double f){return mul(1-f).add(b.mul(f));}
        P cross(P b){return new P(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        P unit(){return mul(1/Math.max(1e-9,Math.sqrt(x*x+y*y+z*z)));}
    }
    interface Sink {void face(int light,int alpha,P a,P b,P c,P d,double u,double v,double U,double V);}
    private static final int[][] FACES={{4,5,7,6},{1,0,2,3},{0,4,6,2},{5,1,3,7},{6,7,3,2},{0,1,5,4}};
    private static final P UP=new P(0,1,0),X=new P(1,0,0),Z=new P(0,0,1);
    private static double sat(double f){return Math.clamp(f,0,1);}
    private static double ease(double d){double a=sat(d);return a*a*(3-2*a);}
    private static void rod(Sink dst,int slot,int light,P a,P b,double wide,double deep) {
        P line=b.sub(a);
        P u=(Math.abs(line.unit().y)>.95?Z:UP).cross(line).unit().mul(wide*.5);
        P v=line.cross(u).unit().mul(deep*.5);
        P x=a.sub(u).sub(v),y=a.add(u).sub(v),z=a.sub(u).add(v),w=a.add(u).add(v);
        P X=x.add(line),Y=y.add(line),Z=z.add(line),W=w.add(line);
        double p=128.05+16*slot,q=p+15.9;
        dst.face(light,255,X,Y,W,Z,p,64.05,q,79.95);
        dst.face(light,255,y,x,z,w,p,64.05,q,79.95);
        dst.face(light,255,x,X,Z,z,p,64.05,q,79.95);
        dst.face(light,255,Y,y,w,W,p,64.05,q,79.95);
        dst.face(light,255,Z,W,w,z,p,64.05,q,79.95);
        dst.face(light,255,x,y,Y,X,p,64.05,q,79.95);
    }
    private static void strand(Sink out,int tile,P from,P bend,P to,double width){
        P last=from;
        for(int i=1;i<=8;i++) {
            double t=i*.125;
            P now=from.mix(bend,t).mix(bend.mix(to,t),t);
            rod(out,tile,13,last,now,width,width);
            last=now;
        }
    }
    private static void sample(Sink out,P p) {
        // A single black hexagonal plate, with a cold rim and nested seams.
        P last=null;
        for(int i=0;i<=6;i++) {
            double t=i*Math.PI/3;
            P q=p.add(new P(Math.sin(t)*.29,Math.cos(t)*.29,0));
            if(last!=null) {
                rod(out,5,0,last,q,.07,.04);
                rod(out,5,0,last.mix(p,.42),q.mix(p,.42),.015,.015);
            }
            last=q;
        }
        rod(out,4,0,p.add(new P(0,-.13,0)),p.add(new P(0,.13,0)),.47,.075);
        rod(out,4,0,p.add(new P(0,-.22,0)),p.add(new P(0,.22,0)),.24,.067);
    }
    static void emit(float[][] cells,int mode,double t,double age,double gait,Sink out) {
        double open=mode==1?ease(t/23):mode==2?1-ease(t/20):0;
        double show=mode==2?ease((t-18)/28):mode==3?1-ease(t/18):0;
        double take=mode==2?ease((t-30)/26):show;
        double bob=.055*Math.sin(age*.093);
        double walk=Math.sin(age*.31)*gait;
        P image=new P(1.65,3.08+bob,3.18);
        P[] points=new P[8];
        for(var c:cells) {
            int tile=(int)c[0];
            boolean light=tile==8;
            if(light && open<.025)continue;
            int shine=light?14:tile==2?6:tile==5?11:tile==3?7:0;
            for(int i=0;i<8;i++){
                double x=c[(i&1)==0?1:4]-8,y=c[(i&2)==0?2:5],z=c[(i&4)==0?3:6];
                if(light) {
                    double a=.27*Math.sin(age*.04),s=Math.sin(a),r=Math.cos(a);
                    double dx=x*.22,dz=(z-8)*.22;
                    points[i]=new P(dx*r+dz*s,(y-9)*.236,dz*r-dx*s).mul(.4+.6*open)
                            .add(new P(0,3.85,.35).mix(image,open));
                } else {
                    double side=Math.signum(x);
                    double u=x*.31,v=(y-1.5)*.345,w=(z-7.5)*.31;
                    double foot=sat((1.05-v)/.85);
                    double hand=sat((w-.74)/.80)*sat(3.25-v)*sat(v-1);
                    double hood=sat((v-3.35)*1.25);
                    double outer=sat((Math.abs(u)-1.13)*1.7)*sat((2.67-v)*.85);
                    u+=side*(hood*.18*open+hand*(.30*open-.23*take)+outer*.035*open);
                    v+=Math.max(0,walk*side)*.11*foot-.21*show*hood+.32*show*outer-.18*take*hand;
                    w+=foot*walk*side*.17+show*(.14*hood+.21*outer+.18*hand);
                    points[i]=new P(u,v,w);
                }
            }
            for(int j=0;j<6;j++) {
                int n=7+j*4;
                if(c[n]<0)continue;
                var f=FACES[j];
                out.face(shine,light?(int)(192*open):255,points[f[0]],points[f[1]],points[f[2]],points[f[3]],
                        c[n],c[n+1],c[n+2],c[n+3]);
            }
        }
        P token=new P(1.47,2.27,1.52).mix(new P(0,1.88,1.87),take);
        for(int k:new int[]{-1,1}) {
            // A slender pair of arms arcs around the empty hood.
            double planted=Math.max(0,walk*k)*.11,slide=walk*k*.17;
            P heel=new P(.54*k,.12+planted,.26+slide);
            P toe=new P(.59*k,.12+planted,1.05+slide);
            rod(out,1,0,heel,toe,.66,.24);
            rod(out,0,0,heel.add(UP.mul(.14)),toe.add(UP.mul(.13)),.55,.17);
            rod(out,1,0,new P(.45*k,1.25,.53),toe.add(new P(-.08*k,.09,-.18)),.39,.19);
            rod(out,0,0,new P(.45*k,1.14,.61),toe.add(new P(-.08*k,.13,-.10)),.29,.16);
            // Layered breastplate and milky seams in the shell.
            for(int j=0;j<3;j++) {
                P mid=new P(.07*k,2.43+j*.18,1.12);
                P edge=new P(k*(.77+.13*j),2.67+.15*j,.95);
                rod(out,1,0,mid,edge,.145,.097);
                rod(out,0,0,mid.add(Z.mul(.06)),edge.add(Z.mul(.06)),.105,.085);
                if(j==2)strand(out,2,edge.add(Z.mul(.10)),new P(.39*k,2.87,1.18),mid.add(Z.mul(.1)),.037);
            }
            P pool=new P(.025*k,3.64-.06*show,.55);
            for(int j=0;j<4;j++) {
                P edge=new P(k*(.39-.04*j),3.6+.095*j+.025*Math.sin(age*.12+j),.46-.065*j);
                rod(out,2,11,pool.add(new P(0,.083*j,-.069*j)),edge,.102,.15);
            }
            double r=open*.25+Math.sin(age*.055+k)*.035;
            P shoulder=new P(.86*k,2.79,.25);
            P elbow=new P((1.48+r)*k,3.45,.21);
            P fore=new P((1.54+r)*k,4.01,.32);
            P curl=new P((1.28+r)*k,4.40,.54);
            P tip=new P((1.02+r)*k,4.61,.61);
            rod(out,1,0,shoulder,elbow,.32,.33);
            rod(out,0,0,shoulder.add(Z.mul(.08)),elbow.add(Z.mul(.09)),.27,.29);
            rod(out,0,0,elbow,fore,.21,.24);
            rod(out,0,0,fore,curl,.16,.19);
            rod(out,2,11,curl,tip,.08,.12);
            strand(out,2,shoulder.add(Z.mul(.24)),fore.add(new P(.45*k,0,.12)),tip,.031);
            // The forward edge of the lower sickle splits into light tendrils.
            P root=new P(1.67*k,1.72+.21*show,.59);
            P bend=new P(1.86*k,1.13+.39*show,.97);
            P end=new P((1.38+.20*open)*k,.73+.83*show,1.29);
            rod(out,0,0,root,bend,.29,.22);
            rod(out,1,0,bend,end,.23,.19);
            strand(out,2,root.add(Z.mul(.09)),new P(1.89*k,1.62+.20*show,.99),bend.add(Z.mul(.12)),.043);
            rod(out,2,9,bend.add(Z.mul(.12)),end.add(Z.mul(.09)),.07,.07);
            for(int i=0;i<3;i++) {
                P tipB=end.add(new P((- .22-.035*i)*k,-.12+.09*i,.02+.075*i));
                rod(out,0,0,end,tipB,.072,.065);
                if(k==1 && mode==2 && t>18 && t<56) {
                    double reach=ease((t-18)/10)*(1-ease((t-45)/11));
                    P dock=token.add(new P(.17,.08*(i-1),.03));
                    strand(out,3,tipB,tipB.mix(dock,.62*reach).add(new P(.23*reach,.34*reach,.07*i)),tipB.mix(dock,reach),.032);
                }
                // Central short arms with fingers made of light.
                P wrist=new P(k*(.65+.21*open-.14*take),1.92-.10*take,1.28+.12*take);
                P fingertip=new P(k*(.23+.31*open-.11*take),1.72+.14*i-.05*take,1.54+.27*take);
                strand(out,2,wrist,new P(.52*k,1.58+.16*i,1.55+.13*take),fingertip,.047);
                // The cavity contains moving white light. No eyes.
                P plume=new P(k*(.16+.07*i),3.58+.03*i,.71+.025*i);
                strand(out,2,plume,new P(k*(.38+.06*i),3.82+bob,.44),
                        new P(k*(.16+.11*i),4.05+.13*i+Math.sin(age*.08+k+i)*.09,.14),.047-.006*i);
                if(open>.025) {
                    P target=image.add(new P(.18*k,.51*(i-1),0));
                    strand(out,2,plume,plume.mix(target,open*.61).add(new P(.27*k*open,(.42-.45*i+bob)*open,0)),
                            plume.mix(target,open),.017+.004*i);
                }
            }
        }
        if(mode==2 && t>=28)sample(out,token);
    }
}
