package cn.miststar;

import java.util.ArrayList;
import java.util.List;

public final class AncientDrillCrabGeometry {
    private AncientDrillCrabGeometry() {}
    static final int ATLAS=256, HEIGHT=128, CYCLE=64;
    public static final float SCALE=1, WORLD_SCALE=1;
    static final float GROUND=14;
    static final String TEXTURE="miststar:textures/entity/ancient_drill_crab.png";

    public record Vec(float x,float y,float z) {
        Vec add(Vec b) {return new Vec(x+b.x,y+b.y,z+b.z);}
        Vec sub(Vec b) {return new Vec(x-b.x,y-b.y,z-b.z);}
        Vec mul(float k) {return new Vec(x*k,y*k,z*k);}
        Vec cross(Vec b) {return new Vec(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        Vec unit() {return mul((float)(1/Math.sqrt(x*x+y*y+z*z)));}
    }
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h) {
        Vec normal() {return b.sub(a).cross(c.sub(a)).unit();}
    }
    public record Unit(int id,List<Quad> mesh) {}
    public record State(List<Unit> skin) {
        List<Quad> faces() {return skin.stream().flatMap(u->u.mesh.stream()).toList();}
    }

    private static final Vec RIGHT=new Vec(1,0,0), DOWN=new Vec(0,1,0), BACK=new Vec(0,0,1);
    private static final Unit SHELL=armor();

    // 每一面沿相邻边展开，运动时局部坐标系随整节足旋转
    private static void box(List<Quad> out,Vec center,Vec xx,Vec yy,Vec zz,int u,int v,int w,int h,int d) {
        var a=center.sub(xx).sub(yy).sub(zz);
        var x=xx.mul(2);
        var y=yy.mul(2);
        var z=zz.mul(2);
        var b=a.add(x);
        var c=a.add(y);
        var e=b.add(y);
        var f=a.add(z);
        var g=b.add(z);
        var j=c.add(z);
        var k=e.add(z);
        out.add(new Quad(a,b,g,f,u+d,v,w,d));
        out.add(new Quad(j,k,e,c,u+d+w,v,w,d));
        out.add(new Quad(a,f,j,c,u,v+d,d,h));
        out.add(new Quad(b,a,c,e,u+d,v+d,w,h));
        out.add(new Quad(g,b,e,k,u+d+w,v+d,d,h));
        out.add(new Quad(f,g,k,j,u+d+w+d,v+d,w,h));
    }

    private static void plate(List<Quad> out,int u,int v,float x,float y,float z,int w,int h,int d) {
        box(out,new Vec(x,y,z),RIGHT.mul(w*.5f),DOWN.mul(h*.5f),BACK.mul(d*.5f),u,v,w,h,d);
    }

    // 甲宽四十八纹素，背上的长刺沿脊部高低错开，两侧较短
    private static Unit armor() {
        var shell=new ArrayList<Quad>();
        plate(shell,0,0,0,0,0,48,7,29);
        plate(shell,0,38,0,-5.25f,.5f,38,5,24);
        plate(shell,0,70,0,4,0,34,4,22);
        plate(shell,0,99,0,.5f,-15,16,5,7);
        for(int s:new int[]{-1,1}){
            plate(shell,50,99,s*3.1f,2.3f,-18,5,4,5);
            plate(shell,76,99,s*5.5f,-3,-15.5f,3,4,3);
        }
        for(int row=0;row<4;row++)for(int col=-3;col<=3;col++) {
            if(Math.abs(col)==3 && (row==0 || row==3))continue;
            float x=col*5.2f+(row%2==0?.7f:-.7f);
            float z=-8.5f+row*6.1f+((col+4)%3)*.43f;
            float y=-9.35f+Math.abs(col)*.28f;
            plate(shell,90,99,x,y,z,4,4,4);
            float offset=(col%2==0?.35f:0)+((row+col)%3==0?.86f:0);
            plate(shell,108,99,x+.46f*Math.signum(col),y-3.55f+offset,z+.42f,2,4,2);
        }
        return new Unit(0,List.copyOf(shell));
    }

    private static void limb(List<Quad> out,int uv,Vec from,Vec to,int w,int h) {
        var x=to.sub(from);
        var z=x.cross(DOWN).unit();
        var y=z.cross(x).unit();
        box(out,from.add(to).mul(.5f),x.mul(.5f),y.mul(h*.5f),z.mul(h*.5f),160,uv,w,h,h);
    }

    private static final int[] HIP={15,20,20,15}, REACH={45,51,50,44};
    private static Unit leg(int side,int i,float cycle,float pace) {
        // 支撑相脚尖贴底，换步时抬膝并探出螺旋足，左右相邻步错开半个周期
        float t=cycle+(i%2)*.5f+(side<0?.5f:0)+.05f*(i/2);
        t-=(float)Math.floor(t);
        boolean planted=t<.58f;
        float u=planted?t/.58f:(t-.58f)/.42f;
        float lift=planted?0:pace*5*(float)Math.sin(Math.PI*u);
        float stride=(u-.5f)*5*(planted?1:-1)*pace;
        float z=-10.5f+i*7;
        float reach=REACH[i];
        var hip=new Vec(HIP[i]*side,1,z);
        var knee=new Vec((reach*.49f+6)*side,-5+i*.55f-lift*.32f,z*1.58f+stride*.46f);
        var ankle=new Vec((reach-5+lift*.11f)*side,6.25f-lift,z*2+stride);
        var toe=new Vec((reach+lift*.28f)*side,GROUND-.572f-lift,z*2+stride);
        var foot=toe.sub(ankle);
        var list=new ArrayList<Quad>(36);
        limb(list,0,hip,knee,12,4);
        plate(list,160,10,knee.x,knee.y,knee.z,5,5,5);
        limb(list,22,knee,ankle,19,3);
        plate(list,160,30,ankle.x,ankle.y,ankle.z,4,4,4);
        limb(list,40,ankle,ankle.add(foot.mul(.7f)),6,3);
        limb(list,50,ankle.add(foot.mul(.6f)),toe,4,2);
        return new Unit(i+(side<0?1:5),list);
    }

    public static State sample(float age,float pace) {
        var parts=new ArrayList<Unit>(9);
        parts.add(SHELL);
        for(int s=-1;s<=1;s+=2)for(int i=0;i<4;i++)parts.add(leg(s,i,age/CYCLE,pace));
        return new State(parts);
    }
}
