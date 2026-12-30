package cn.miststar.client.model;

// 模型正面朝 -Z，成鸟的肩、肘、腕和前后翼分别有活动支点
public final class StellarMigrantAvianGeometry {
    public enum Form { ADULT, JUVENILE, ADULT_REST }
    public record V(double x,double y,double z) {}
    public record P(V loc,double u,double v) {}
    public interface Surface { void face(int id,P a,P b,P c,P d); }
    public interface BoxSink { void box(int id,double x,double y,double z,double w,double h,double d); }
    public static String texture(Form f) {
        return "miststar:textures/entity/stellar_migrant_avian_"+(f==Form.JUVENILE?"juvenile":"adult")+".png";
    }
    private final boolean young,rest;
    private final Surface out;
    private final BoxSink boxes;
    private StellarMigrantAvianGeometry(Form f,Surface s,BoxSink boxes) {
        young=f==Form.JUVENILE;
        rest=f==Form.ADULT_REST;
        out=s;
        this.boxes=boxes;
    }
    public static void emit(Form f,Surface s) { new StellarMigrantAvianGeometry(f,s,null).draw(); }
    public static void boxes(Form f,BoxSink sink) { new StellarMigrantAvianGeometry(f,null,sink).draw(); }

    // 每面按实际边长裁取像素，避免同一羽纹在长飞羽和短覆羽上拉伸
    private void face(int id,int mat,V a,V b,V c,V d,double w,double h) {
        double u=(mat%4*32)/128., v=(mat/4*32)/128.;
        double x=u+Math.clamp(Math.round(w*(young?1:2)),1,32)/128.;
        double y=v+Math.clamp(Math.round(h*(young?1:2)),1,32)/128.;
        out.face(id,new P(a,u,v),new P(b,x,v),new P(c,x,y),new P(d,u,y));
    }
    private void box(int id,int mat,double x,double y,double z,double w,double h,double d) {
        if (boxes!=null) {
            boxes.box(id,x,y,z,w,h,d);
            return;
        }
        V a=new V(x,y,z),b=new V(x+w,y,z),c=new V(x+w,y+h,z),e=new V(x,y+h,z);
        V f=new V(x,y,z+d),g=new V(x+w,y,z+d),i=new V(x+w,y+h,z+d),j=new V(x,y+h,z+d);
        face(id,mat,e,c,b,a,w,h);
        face(id,mat,i,j,f,g,w,h);
        face(id,mat,j,e,a,f,d,h);
        face(id,mat,c,i,g,b,d,h);
        face(id,mat,j,i,c,e,w,d);
        face(id,mat,a,b,g,f,w,d);
    }
    private void side(int id,int mat,int s,double x,double y,double z,double w,double h,double d) {
        box(id,mat,s<0?-x-w:x,y,z,w,h,d);
    }
    private void body() {
        if (young) {
            box(0,0,-2.5,-2.2,-3,5,4.5,6);
            box(0,3,-2,-2.6,-3.2,4,2,5);
            box(0,2,-2,0,-2,4,2.65,4);
            box(0,1,-1.8,-1.5,2.7,3.6,3,2);
        } else {
            box(0,0,-4,-3.5,-6,8,7,12);
            box(0,1,-3,-3,5,6,5.6,5);
            box(0,2,-3.5,2.6,-5,7,1.6,9);
            box(0,3,-3,-4,-6.4,6,2,7);
            box(0,1,-2.5,-2,-10,5,5,5);
            for (int s:new int[]{-1,1}) {
                side(0,2,s,2.3,-2.6,-8,1.3,4.5,3.8);
                for (int i=0;i<3;i++) side(0,i==0?4:2,s,3.6,-2.4+i*.8,-5+i,1.1-i*.14,.85,3+i);
            }
        }
        // 方头、阶梯喙和切去四角的银白镜眼
        double z=young?-6.4:-14, y=young?1.75:2.55, r=young?2.45:3.05;
        box(1,0,-r,y-r,z,2*r,2*r,2*r);
        box(1,2,-r+.5,y+r-.2,z+.7,2*r-1,.75,2*r-.3);
        box(1,young?4:3,-r+.33,y-r-.3,z-.12,2*r-.66,1.55,2*r-.6);
        box(1,11,-1.6,y-1,z-1.7,3.2,1.42,2);
        box(1,young?12:8,-1,y-1.04,z-(young?2.5:3.5),2,1,young?1:2);
        box(1,6,-1.32,y-1.57,z-(young?1.94:2.92),2.64,.56,young?2:3);
        for (int s:new int[]{-1,1}) {
            double e=z+1.85;
            side(1,6,s,r-.25,y-1.23,e-1.32,.54,2.57,2.93);
            side(1,8,s,r+.26,y-.75,e-1.15,.21,1.62,2.3);
            side(1,9,s,r+.28,y-1.04,e-.67,.22,2.16,1.34);
            side(1,9,s,r+.47,y-.54,e-.95,.12,1.2,1.9);
            side(1,10,s,r+.58,y+.07,e-.68,.07,.54,.64);
            side(1,young?3:4,s,r-.18,y+1.1,e-1.45,.61,.53,young?3.2:4);
            side(1,young?4:3,s,1.32,y+.18,z-.28,r-1.3,.58,.46);
            side(1,8,s,r-.72,y+.71,z-.21,.65,.4,.43);
            side(1,2,s,r-.37,y-.24,e+1.5,.71,1,young?2:3.8);
            side(1,young?3:1,s,r-1.14,y+r-.15,z+2.4,.96,young?.8:1.2,young?2.9:5.6);
        }
    }
    private void wing(int s,boolean hind) {
        int base=(s<0?10:11)+(hind?2:0);
        double y=young?.55:hind?-.95:1.2, z=young?-2:hind?3.3:-6;
        double a=young?1.5:3, b=hind?12:15, c=hind?21:26;
        double sweep=young?0:hind?2:-2;
        double chord=young?3:hind?5:6;
        for (int k=0;k<3;k++) {
            int id=base+k*4;
            double from=k==0?a:k==1?b:c, to=k==0?b:k==1?c:hind?27:33;
            double t=y+(k==1?.4:0), front=z+sweep*k;
            int cover=rest && s==1 && k<2?12:2;
            side(id,cover,s,from-.5,t-.55,front,to-from+1,1.7,chord);
            side(id,rest && s==1 && k<2?13:3,s,from,t+.6,front-.4,to-from,.98,1.8);
            side(id,1,s,from,t-.83,front+1,to-from,.57,chord-1);
            int count=k==2?4:3;
            for (int i=0;i<count;i++) {
                double pos=from+(to-from)*i/count;
                double width=(to-from)/count;
                double len=(young?3:5)+(k==0?i:k==1?2-i*.65:1-i*.8);
                double end=front+chord+len;
                int feather=rest && s==1 && k==0?13:i%2==0?0:1;
                side(id,feather,s,pos,t-.55+i*.045,front+chord-1.2,width,1,len+.12);
                side(id,feather,s,pos+.19,t-.53+i*.045,end-1.08,width-.38,.95,1.28);
                side(id,young?3:2,s,pos+width*.43,t+.45+i*.045,end-len*.5,.32,.1,len*.5);
                side(id,cover,s,pos,t+.36+i*.05,front+chord-.45,width,.61,1.1+len*.54);
                side(id,young?3:4,s,pos+.2,t-.52+i*.045,end-.26,width-.4,.93,.72);
                if (!young && (!rest || s<0)) {
                    double bar=front+chord+.43+len*.37;
                    side(id,3,s,pos,t+.98+i*.05,bar,width,.15,.96);
                    if (i==1 || k==1) side(id,4,s,pos+.16,t+1.01+i*.05,bar+.24,width*.55,.14,.64);
                }
            }
        }
        // 最长三根初级飞羽分级伸出，羽轴和羽端留有清晰色差
        for (int i=0;i<3;i++) {
            double start=hind?26:32, length=(hind?6:8)-i*1.6;
            double f=z+2*sweep+i*(young?1.4:2.1);
            side(base+8,i==0?2:1,s,start,y-.52-i*.09,f,length,1.17,young?1.22:1.83);
            side(base+8,4,s,start+length-1.3,y-.48-i*.09,f+.04,1.65,1.08,young?1.14:1.74);
        }
    }
    private void foot(int s) {
        int id=31+s;
        double x=young?s*1.44:s*3.7, y=young?-3.72:-5.6, z=young?(s==0?2.4:-.8):s==0?19.3:17.5;
        if (young) box(id,7,x-.42,-3.7,z-.22,.84,2.45,.87);
        else {
            box(id,7,x-.62,-4.1,3,1.24,1.62,7);
            box(id,8,x-.45,-5.7,8.7,.9,2.42,1.36);
            box(id,7,x-.52,-6,9,1.04,1.1,z-9);
        }
        // 足心由四条爪缘围成，保留中空喷口
        double r=young?.62:1.12;
        for (int k:new int[]{-1,1}) {
            box(id,11,x+(k==1?.45:-1)*r,y-.36,z-r,r*.55,.72,2*r);
            box(id,8,x-.45*r,y-.35,z+(k==1?.45:-1)*r,.9*r,.7,.55*r);
        }
        for (int k=-1;k<=1;k++)
            box(id,young?12:11,x+(k*.74-.22)*r,y-.52,z+(young?(k==0?-2.4:-1.8):.8)*r,
                    .44*r,.54,(k==0?1.7:1.13)*r);
    }
    private void membrane(int s) {
        int id=s>0?100:101;
        if (young) {
            box(id,14,-1.9,s>0?2.65:-2.76,-2,3.8,.12,4);
            return;
        }
        // 膜翼以阶梯边和加强筋表现透明的竖帆
        int[] heights={12,17,20,18,16,18,15,12,10,11,8,6};
        for (int k=0;k<heights.length;k++) {
            double h=heights[k],z=-6+2*k;
            double x=.12*(k%3-1);
            box(id,14,x-.12,s>0?1:-h,z,.24,h-1,2);
            if (k>0) box(id,14,-.24,s>0?1:-Math.min(h,heights[k-1]),z-.08,.48,Math.min(h,heights[k-1])-1,.16);
            box(id,15,x-.17,s>0?h-.48:-h,z,.34,.48,2);
            if (k==2 || k==5 || k==9) box(id,15,x-.18,s>0?1:-h+.5,z,.36,h-1.5,.32);
        }
    }
    private void draw() {
        body();
        for (int s:new int[]{-1,1}) {
            wing(s,false);
            if (!young) wing(s,true);
            membrane(s);
        }
        for (int i=-1;i<=1;i++) foot(i);
        for (int i=-2;i<=2;i++) {
            double w=young?.76:1.45, l=young?6-Math.abs(i):15-2*Math.abs(i);
            double y=.45-.22*Math.abs(i),z=young?2.8:6;
            box(24+i,i%2==0?2:1,(i-.5)*w,y,z,w,young?.59:.86,l);
            box(24+i,4,(i-.5)*w,y+.03,z+l-.18,w,young?.53:.8,young?.65:1.45);
        }
    }
}
