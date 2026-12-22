package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Black branch-perched bird. Visual contact with an inert already-cracked sample only. +Y down, -Z forward. */
public final class BonecrackerBirdGeometry {
    private BonecrackerBirdGeometry(){}
    public static final int ATLAS=128,CYCLE=60;
    public static final float SCALE=.71f;
    public static final String TEXTURE="miststar:textures/entity/bonecracker_bird.png";
    public record Vec(float x,float y,float z){
        public Vec add(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float r){return new Vec(x*r,y*r,z*r);}
        public float dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public float len(){return (float)Math.sqrt(dot(this));}
        public Vec unit(){float l=len();return l<1e-7f?new Vec(0,1,0):mul(1/l);}
    }
    public record Patch(int u,int v,int w,int h){}
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int limb,int kind){
        public Vec normal(){return b.sub(a).cross(c.sub(a)).unit();}
    }
    public record Unit(int id,String name,Vec root,List<Quad> mesh){}
    public record Digit(Vec root,Vec bend,Vec knuckle,Vec tip,boolean holdsBone){}
    public record State(List<Unit> parts,List<Digit> digits,Vec beakBase,Vec beakTip,Vec expectedBeakContact) {
        public List<Quad> faces(){return parts.stream().flatMap(p->p.mesh.stream()).toList();}
    }
    private static final Vec UP=new Vec(0,-1,0),OVER=new Vec(1,0,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float l(float a,float b,float t){return a+(b-a)*t;}
    private static Vec l(Vec a,Vec b,float t){return a.mul(1-t).add(b.mul(t));}
    private static float cl(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static float smooth(float f){return f*f*(3-2*f);}
    private static Patch tile(int k){return new Patch(3+17*(k%7),4+21*(k/7),14,16);}
    private static Quad q(Vec a,Vec b,Vec c,Vec d,boolean reverse,Patch t,int id,int art) {
        if(reverse){
            if(c.equals(d)){Vec x=b;b=c;c=x;d=x;}
            else{Vec x=b;b=d;d=x;}
        }
        return new Quad(a,b,c,d,t.u,t.v,t.w,t.h,id,art);
    }
    private static Unit loft(int id,String name,Vec from,Vec to,Vec up,float wide,float tall,float early,float late,float arch,
                             int rows,int sides,int art,float extra) {
        Vec axis=to.sub(from).unit(),project=up.sub(axis.mul(up.dot(axis)));
        if(project.len()<.00001f)project=p(1,0,0).sub(axis.mul(axis.x));
        Vec v=project.unit(),w=axis.cross(v).unit();
        Vec[][] a=new Vec[rows+1][sides];
        for(int r=0;r<=rows;r++){
            float f=r/(float)rows;
            Vec b=l(from,to,f).add(v.mul(arch*s(f*Math.PI)));
            float factor=(float)Math.pow(Math.max(0,s(f*Math.PI)),l(early,late,f));
            for(int j=0;j<sides;j++){
                if(r==0||r==rows){a[r][j]=(r==0?from:to);continue;}
                double turn=j*2*Math.PI/sides;
                float sp=1+extra*(.47f*c(turn*3+f*2)+.32f*s(turn*2-f*3))*s(Math.PI*f);
                a[r][j]=b.add(v.mul(tall*factor*c(turn)*sp)).add(w.mul(wide*factor*s(turn)*sp));
            }
        }
        List<Quad> out=new ArrayList<>();
        for(int r=0;r<rows;r++)for(int j=0;j<sides;j++){
            int k=(j+1)%sides;
            var u=a[r][j];var e=a[r][k];var b=a[r+1][k];var d=a[r+1][j];
            var tile=tile(art);
            // Shared materials are deliberate; each patch maps a full ring longitudinally.
            int band=(j*7)/sides, line=(r*4)/rows;
            Patch uv=new Patch(tile.u+band*2,tile.v+line*4,2,4);
            // Tangential angular edge crossed with longitudinal axis yields the outward normal.
            if(r==0)out.add(q(u,b,d,d,false,uv,id,art));
            else if(r+1==rows)out.add(q(u,e,b,b,false,uv,id,art));
            else out.add(q(u,e,b,d,false,uv,id,art));
        }
        return new Unit(id,name,from,List.copyOf(out));
    }
    public static final float PERCH_Y=2.33f,PERCH_Z=-6.16f,PERCH_R=2.33f;
    public static final float BONE_Y=-.77f,BONE_Z=-7.37f,BONE_R=.89f,CRACK_X=2.35f;
    public static Vec branchSurface(float x,double angle){
        return p(x,PERCH_Y-PERCH_R*c(angle),PERCH_Z-PERCH_R*s(angle));
    }
    public static Vec boneSurface(float x,double angle){
        return p(x,BONE_Y-BONE_R*c(angle),BONE_Z-BONE_R*s(angle));
    }
    private static Unit feather(int id,String name,Vec root,Vec tip,Vec up,float width,int art,float rise){
        return loft(id,name,root,tip,up,width,.24f,.31f,.48f,rise,6,10,art,.022f);
    }
    // Angled beak silhouette with a distinct saddle then angled stub. This fixed point isn't a combat collision check.
    private static Unit beak(Vec root,Vec tip,Vec skullRoll){
        List<Quad> out=new ArrayList<>();
        Vec axis=tip.sub(root).unit();
        Vec v=skullRoll.sub(axis.mul(skullRoll.dot(axis))).unit(),w=axis.cross(v).unit();
        float[] along={0,.14f,.35f,.56f,.75f,.90f,1f};
        float[] width={0,1.40f,1.32f,1.10f,.79f,.39f,0};
        float[] height={0,1.35f,1.26f,1.12f,.70f,.34f,0};
        Vec[][] r=new Vec[along.length][10];
        for(int j=0;j<along.length;j++)for(int k=0;k<10;k++){
            float f=along[j];
            if(j==0||j==along.length-1){r[j][k]=j==0?root:tip;continue;}
            double a=k*2*Math.PI/10;
            float top=Math.max(0,c(a));
            float h=(.15f*s(Math.PI*f)+.22f*s(f*Math.PI*1.45f))+height[j]*c(a)*(.66f+.44f*top);
            r[j][k]=l(root,tip,f).add(w.mul(s(a)*width[j])).add(v.mul(h));
        }
        for(int j=0;j<along.length-1;j++)for(int k=0;k<10;k++){
            int m=(k+1)%10;
            var a=r[j][k];var b=r[j][m];var c=r[j+1][m];var d=r[j+1][k];
            var k0=tile(3);var uv=new Patch(k0.u+2*(k*7/10),k0.v+4*(j*4/6),2,4);
            if(j==0)out.add(q(a,c,d,d,false,uv,3,3));
            else if(j==along.length-2)out.add(q(a,b,c,c,false,uv,3,3));
            else out.add(q(a,b,c,d,false,uv,3,3));
        }
        return new Unit(3,"short chisel-like hooked beak",root,List.copyOf(out));
    }
    private static void grips(boolean holds,List<Unit> out,List<Digit> digits){
        float mid=holds?1.98f:-2.06f;
        Vec hip=p(mid,-6.03f,-2.03f),ank=p(mid,-2.55f,-5.80f);
        float y=holds?-2.42f:-.85f,z=holds?-6.69f:-5.73f;
        Vec pad=p(mid,y,z);
        int id=holds?70:90;
        out.add(loft(id,"perch tarsus",hip,pad.add(p(0,.30f,0)),p(.94f,-.06f,.15f),.55f,.52f,.31f,.29f,.30f,7,10,5,.04f));
        out.add(loft(id+1,"rounded toe bridge",l(ank,pad,.89f).add(p(-.77f,0,0)),pad.add(p(.80f,0,0)),UP,.51f,.42f,.36f,.41f,.04f,7,10,5,0));
        out.add(loft(id+2,"black feather above heel",p(mid,-6.59f,-2.49f),p(mid,-3.96f,-4.38f),UP,.77f,.64f,.40f,.49f,.02f,6,10,0,.04f));
        for(int i=0;i<4;i++){
            float zdir=i==3?-1:1;
            float x=mid+(i==3?-.22f:(i-1)*.57f);
            float hang=i==3?-.96f:.83f+.17f*i;
            Vec base=p(mid+(i==3?-.17f:(i-1)*.36f),y,z-.075f*zdir);
            Vec bend=holds?boneSurface(x,hang*.34f).add(p(0,-.52f,zdir*.19f))
                :branchSurface(x,hang*.37f).add(p(0,-.64f,-.32f*zdir));
            Vec knuckle=holds?boneSurface(x,hang*.73f).add(p(0,-.14f,-.31f*zdir))
                :branchSurface(x,hang*.73f).add(p(0,-.19f,-.19f*zdir));
            Vec tip=holds?boneSurface(x,hang):branchSurface(x,hang);
            var u=bend.sub(base).unit();var v=knuckle.sub(bend).unit();var w=tip.sub(knuckle).unit();
            int k=id+3+i*3;
            out.add(loft(k,"first gripping phalanx",base,bend.add(u.mul(.22f)),p(1,.04f,0),.24f,.24f,.26f,.38f,.03f,4,8,5,0));
            out.add(loft(k+1,"second gripping phalanx",bend.sub(v.mul(.20f)),knuckle.add(v.mul(.15f)),p(1,.04f,0),.20f,.18f,.22f,.40f,.026f,4,8,5,0));
            out.add(loft(k+2,"still curved nail",knuckle.sub(w.mul(.17f)),tip,p(1,.04f,0),.16f,.13f,.23f,.51f,.035f,5,8,6,0));
            digits.add(new Digit(base,bend,knuckle,tip,holds));
        }
    }
    public static State sample(float age,float lean){
        double q=Float.isFinite(age)?age/(double)CYCLE:0;
        double clock=(q-Math.floor(q))*2*Math.PI;
        float f=smooth(lean);
        var all=new ArrayList<Unit>();var digits=new ArrayList<Digit>();
        // The hips, toes and branch are fixed. The forward mantle only rocks softly above them.
        all.add(loft(0,"faceted black mantle",p(0,l(-9.70f,-8.2f,f),l(-7.0f,-7.08f,f)),p(0,-8.24f,6.84f),
            UP,3.94f,3.78f,.52f,.47f,.26f,13,14,0,.11f));
        Vec center=l(p(0,-13.60f,-8.45f),p(1.16f,-6.03f,-7.97f),f);
        Vec end=l(p(0,-10.09f,-4.42f),p(.66f,-8.07f,-4.63f),f);
        Vec base=l(p(.07f,-13.58f,-10.78f),p(1.40f,-4.94f,-7.69f),f);
        Vec neckTail=p(.22f,-8.33f,-.44f);
        Vec neckFront=center.add(p(0,-.18f,-.67f));
        all.add(loft(1,"strong mobile neck",neckTail,neckFront,UP,2.61f,2.55f,.41f,.59f,.02f,9,12,1,.11f));
        Vec headFront=base.add(p(.02f,-.20f,-.93f+l(0,.19f,f)));
        all.add(loft(2,"flat dark crown", headFront,end,UP,2.64f,2.96f,.35f,.55f,.23f,10,14,1,.08f));
        Vec target=boneSurface(CRACK_X,0);
        Vec tip=l(p(.15f,-11.8f,-15.17f),target,f);
        all.add(beak(base,tip,p(.92f,-.65f,.12f)));
        for(int dir:new int[]{-1,1}){
            int id=dir<0?11:35;
            Vec hint=l(p(dir*2.05f,-14.01f,-9.11f),p(1.10f+dir*1.68f,-6.32f,-7.11f),f);
            all.add(loft(id,"small deep-set eye",hint.add(p(-.39f*dir,0,.17f)),hint.add(p(.22f*dir,.02f,-.24f)),
                UP,.40f,.38f,.39f,.42f,.02f,6,8,4,0));
            var sh=p(dir*2.43f,-9.60f,-4.46f);
            var trailing=p(dir*(3.75f+.25f*f),-9.06f,6.70f);
            all.add(loft(id+1,"folded shoulder wing",sh,trailing,p(.45f*dir,-.88f,.12f),1.71f,.92f,
                .42f,.41f,.19f,11,12,7,.09f));
            for(int k=0;k<6;k++){
                float j=k/5f;
                var from=l(sh,trailing,j*.48f+.2f).add(p(dir*(.32f+.25f*j),j*.19f,-.14f));
                var to=p(dir*(3.64f+.32f*j),-7.7f-.97f*j,4.56f+3.12f*j);
                all.add(feather(id+2+k,"dark slipping wing vane",from,to,UP,.78f+.09f*j,7+k%2,.10f));
            }
            for(int k=0;k<3;k++){
                float a=k/2f;
                Vec k0=center.add(p(dir*(.62f+.59f*a),-1.80f+.37f*a,-.69f+.92f*a));
                Vec k1=k0.add(p(dir*.26f,-.59f-.43f*f+.08f*s(clock+k),1.91f));
                all.add(feather(id+9+k,"low nape mantle",k0,k1,UP,.66f-.08f*a,8,.11f));
            }
        }
        for(int k=0;k<7;k++){
            float a=(k-3)/3f;
            var from=p(a*2.10f,-9.75f,4.22f);
            var to=p(a*(3.29f+.14f*f),-9.95f+1.42f*f,13.72f-Math.abs(a)*2.2f);
            all.add(feather(57+k,"held-up tapered tail vane",from,to,UP,.92f,7+k%2,.29f));
        }
        grips(true,all,digits);grips(false,all,digits);
        return new State(List.copyOf(all),List.copyOf(digits),base,tip,target);
    }
}
