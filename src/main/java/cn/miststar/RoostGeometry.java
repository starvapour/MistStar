package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;

// 水平和垂直比例分别由 Roost.UNIT 和 Roost.RISE 决定，局部 y=0 为背面
final class RoostGeometry {
    static final int ARMS=14;
    record Box(int tile,float x,float y,float z,float w,float h,float d) {
        float min(int axis) { return axis==0?x:axis==1?y:z; }
        float max(int axis) { return min(axis)+(axis==0?w:axis==1?h:d); }
    }
    record Section(String id,float x,float y,float z,float yaw,List<Box> boxes) {}
    static final List<Section> SECTIONS = build();

    // 触手的三段关节共享世界时钟，客户端即使中途开始追踪也能与服务端射线吻合
    static final class Frame {
        final Matrix4f[] pose=new Matrix4f[SECTIONS.size()];
        private final int[] joints=new int[ARMS],ring=new int[24];
        private int tube,mouth;
        Frame() {
            for (int i=0;i<pose.length;i++) {
                var p=SECTIONS.get(i);
                pose[i]=new Matrix4f().translate(p.x,p.y,p.z).rotateY(p.yaw);
                if (p.id.startsWith("arm")) joints[Integer.parseInt(p.id.substring(3))]=i;
                if (p.id.startsWith("ridge")) ring[Integer.parseInt(p.id.substring(5))]=i;
                if (p.id.equals("tube")) tube=i;
                if (p.id.equals("mouth")) mouth=i;
            }
        }

        boolean visible(int i,Roost animal) { return i!=tube || animal.supplying(); }

        private Matrix4f part(int index,Matrix4f parent) {
            var p=SECTIONS.get(index);
            var local=pose[index];
            if (parent==null) local.identity();
            else local.set(parent);
            return local.translate(p.x,p.y,p.z).rotateY(p.yaw);
        }

        void update(Roost animal,float partial) {
            double age=animal.level().getGameTime()+animal.getId()*17.0+partial;
            double beat=age*(animal.resting()?.018:.047);
            for (int i=0;i<ARMS;i++) {
                int j=joints[i];
                double phase=beat+i*1.77;
                var arm=part(j,null).rotateX((float)(.46+.17*Math.sin(phase)));
                var bend=part(j+1,arm).rotateX((float)(.21+.38*Math.sin(phase-.77)));
                part(j+2,bend).rotateZ((float)(.3*Math.cos(phase*.65))).rotateX((float)(-.42+.46*Math.sin(phase-1.56)));
            }
            for (int i=0;i<ring.length;i++)
                part(ring[i],null).scale(1,animal.calling()?1+.065f*(float)Math.sin(age*.73+i*.35):1,1);
            part(tube,null).scale(1,.58f+.1f*(float)Math.sin(age*.37),1);
            part(mouth,null).scale(1,animal.feeding()?1.35f:.27f,1);
        }
    }

    static double bob(Roost animal,float partial) {
        if (!animal.resting()) return 0;
        double t=animal.level().getGameTime()+partial+animal.getId()*17.0;
        return .047*Math.sin(t*.054)+.015*Math.sin(t*.083);
    }

    private static void strip(List<Box> boxes,int tile,int half,float y,int z,int height,int depth) {
        for (int left=-half;left<half;left+=20)
            boxes.add(new Box(tile,left,y,z,Math.min(20,half-left),height,depth));
    }

    private static void egg(List<Box> boxes,float x,float y,float z) {
        boxes.add(new Box(10,x+.25f,y,z+.25f,.5f,.1875f,.5f));
        boxes.add(new Box(10,x+.125f,y+.1875f,z+.125f,.75f,.25f,.75f));
        boxes.add(new Box(10,x+.0625f,y+.4375f,z+.0625f,.875f,.5625f,.875f));
    }

    // 背缘由肌束向外分层收尖，中央平坦处保留白海雀的补气台
    private static void mantle(List<Box> body) {
        int[] widths={9,17,24,29,33,35,36,36,36,34,31,27,21,14,6};
        for (int i=0;i<42;i++) {
            int z=-42+2*i;
            int j=i/3;
            float half=Math.round((widths[j]+(widths[j+1]-widths[j])*(i%3+.5f)/3)*2)*.5f;
            float rim=half-2.5f;
            // 浅池位置切开背皮，池底低于周围土面
            if (z==2 || z==4 || z==6) {
                float left=z==4?3.5f:4,right=z==4?8:7.5f;
                top(body,-rim,left,z);
                top(body,right,rim,z);
                body.add(new Box(0,left,.625f,z,right-left,2.375f,2));
                for (float u:new float[]{left-.5f,right})
                    body.add(new Box(1,u,-.25f,z,.5f,.5f,2));
                if (z!=4) body.add(new Box(1,left-.125f,-.125f,z==2?1.5f:8,right-left+.25f,.375f,.5f));
            } else top(body,-rim,rim,z);
            strip(body,1,Math.round(half),3,z,2,2);
            strip(body,2,Math.round(half)-1,5,z,5,2);
            strip(body,3,Math.round(half)-3,10,z,4,2);
            if (i>1 && i<40) strip(body,4,Math.round(half)-6,14,z,3,2);
            for (int sign:new int[]{-1,1}) {
                float fold=(float)Math.sin(i*.8+sign*.9);
                float slope=.5f+Math.round((fold+1)*2)*.125f;
                flank(body,0,sign,rim,slope,z,1.5f,3-slope);
                flank(body,1,sign,rim+1.5f,slope+1,z,1.125f,2.25f);
                flank(body,7,sign,half+.125f,3.5f,z,.5f,.875f);
                flank(body,2,sign,half-1,4.5f,z,1.375f,2.75f);
                flank(body,i%4==0?4:5,sign,half+.375f,5+fold*.45f,z,.375f,.625f);
                flank(body,3,sign,half-1.75f,7.25f,z,1.375f,2.75f);
                flank(body,2,sign,half-3,10,z,1.25f,1.625f);
                flank(body,4,sign,half-6.5f,14,z,1.875f,1.625f);
            }
        }
    }

    private static void top(List<Box> body,float left,float right,int z) {
        for (float x=left;x<right;x+=20)
            body.add(new Box(0,x,0,z,Math.min(20,right-x),3,2));
    }

    private static void flank(List<Box> body,int tile,int sign,float x,float y,int z,float width,float height) {
        body.add(new Box(tile,sign>0?x:-x-width,y,z,width,height,2));
    }

    // 从低矮土丘长出高低错开的蕨叶，细茎上成对分出小叶，叶尖向外舒展
    private static ArrayList<Box> garden(int cluster,java.util.Random rng) {
        var leaves=new ArrayList<Box>();
        // 断续的薄土和匍匐小叶围着根部，露出底下连续的背皮
        for (int band=0;band<4;band++) {
            float start=-1.875f+((band+cluster)%3)*.375f;
            float span=3+((band*3+cluster)%5)*.25f;
            float depth=.125f+((cluster+band)%2)*.125f;
            leaves.add(new Box(1,start,-depth,-1.5f+band*.75f,span,depth+.125f,.75f));
            float root=start+.375f+((band+cluster)%3);
            leaves.add(new Box(8,root,-depth-.1875f,-1.375f+band*.75f,.75f,.1875f,.375f));
            leaves.add(new Box(9,root+.375f,-depth-.375f,-1.375f+band*.75f,.25f,.1875f,.25f));
        }
        int shoots=3+rng.nextInt(3);
        for (int k=0;k<shoots;k++) {
            float x=-1.625f+(k*3.25f)/(shoots-1),z=((k+cluster)%3-1)*.875f;
            float height=1.5f+rng.nextInt(5)*.625f;
            leaves.add(new Box(8,x-.125f,-height,z-.125f,.25f,height,.25f));
            for (int tier=0;tier<3;tier++) {
                float y=-height+tier*.5f;
                int dir=((k+tier+cluster)%2==0)?1:-1;
                if (y>=-.5f) continue;
                for (int side:new int[]{-1,1}) {
                    float len=tier==0?.5f:1;
                    float a=side<0?-len:0;
                    float b=side<0?-len-.25f:len-.25f;
                    float start=y+(side>0?.125f:0);
                    int tile=tier==0?9:8;
                    if (dir==1) {
                        leaves.add(new Box(tile,x+a,start,z-.1875f,len,.1875f,.375f));
                        leaves.add(new Box(9,x+b,start-.25f,z-.125f,.5f,.25f,.25f));
                    } else {
                        leaves.add(new Box(tile,x-.1875f,start,z+a,.375f,.1875f,len));
                        leaves.add(new Box(9,x-.125f,start-.25f,z+b,.25f,.25f,.5f));
                    }
                }
            }
            leaves.add(new Box(9,x-.125f,-height-.625f,z-.125f,.25f,.625f,.25f));
        }
        return leaves;
    }

    private static List<Section> build() {
        var result=new ArrayList<Section>();
        var body=new ArrayList<Box>();
        mantle(body);
        for (int side : new int[]{-1,1}) {
            body.add(new Box(3,side*5-4,6,39,8,5,5));
            body.add(new Box(4,side*5-3,8,43.2F,6,1,1));
            for (int row : new int[]{7,9})
                body.add(new Box(2,side*5-4,row,43.6F,8,1,1));
        }
        // 共鸣环内的浅巢与斑卵
        for (int n=0;n<5;n++) {
            double theta=n*2*Math.PI/5;
            float x=(float)Math.cos(theta)*10,z=(float)Math.sin(theta)*10;
            body.add(new Box(7,x-2,-.18F,z-2,4,1,4));
            body.add(new Box(1,x-2,-.55F,z-2,4,1,1));
            body.add(new Box(1,x-2,-.55F,z+1,4,1,1));
            body.add(new Box(1,x-2,-.55F,z-1,1,1,2));
            body.add(new Box(1,x+1,-.55F,z-1,1,1,2));
            egg(body,x-1,-1,z-.65F);
            if (n%2==0) egg(body,x,-.91F,z-.1F);
        }
        body.add(new Box(6,-3,-.1F,-3,6,1,6));
        body.add(new Box(7,-1.5F,-.16F,-1.5F,3,1,3));
        result.add(new Section("body",0,0,0,0,body));
        result.add(new Section("tube",0,0,0,0,List.of(new Box(13,-.5F,-2,-.5F,1,2,1))));
        result.add(new Section("mouth",-35,7,-1,0,List.of(
                new Box(14,-2.2F,-1,-8,2,5,16),new Box(3,-2.3F,4,-8,3,1,16))));
        var rng = new java.util.Random(4591);
        for (int i=0;i<24;i++) {
            float yaw=(float)(2*Math.PI*i/24);
            float x=(float)Math.sin(yaw),z=(float)Math.cos(yaw);
            var ridge=new ArrayList<Box>();
            int h=6+rng.nextInt(4);
            float stagger=(i%3)*.045F;
            ridge.add(new Box(6,-3,-3,-4,6,3,9));
            ridge.add(new Box(7,-2.75F,-h,-3,5,h-2,6));
            ridge.add(new Box(6,-2.7F,-h-1,-2,5,2,4));
            ridge.add(new Box(1,-1.8F,-h-1.3F,-1,3,1,2));
            ridge.add(new Box(7,-1,-4,2,2,3,3));
            // 硬化皮层的竖褶往山壁底部逐渐展宽
            float rib=(i%3)*.35f-1.8f;
            ridge.add(new Box(6,rib,-h+.25f,-3.375f,.75f,h-3.25f,.375f));
            ridge.add(new Box(7,rib-.25f,-h*.65f,-3.75f,1.25f,h*.65f-3,.375f));
            ridge.add(new Box(1,.75f,-h+.5f,3,.5f,h-3.5f,.25f));
            if (i%3==0) {
                ridge.add(new Box(8,-.125f,-h-2.5f,-.125f,.25f,1.25f,.25f));
                ridge.add(new Box(9,-.875f,-h-2,-.25f,.75f,.25f,.5f));
                ridge.add(new Box(8,.125f,-h-2.25f,-.25f,.625f,.25f,.5f));
                ridge.add(new Box(9,-.25f,-h-2.875f,-.25f,.5f,.375f,.5f));
            }
            // 向内收成陡壁，向外展开有起伏的坡脚
            float pleat=(i%5)*.375f-1.5f;
            ridge.add(new Box(6,pleat,-h-.25f,-3.75f,.875f,h-2.75f,1.25f));
            ridge.add(new Box(1,pleat-.5f,-3.25f,-4.5f,1.75f,2,1.25f));
            ridge.add(new Box(6,pleat-1,-1.5f,-5.5f,2.75f,1.625f,2));
            ridge.add(new Box(6,-2.5f,-h*.67f,3,4.5f,h*.67f,1.375f));
            ridge.add(new Box(7,-2.25f,-2.25f,4.375f,4.875f,2.5f,1.5f));
            ridge.add(new Box(1,-1.625f,-1,5.875f,3.75f,1.25f,1.5f));
            if (i%3!=0) ridge.add(new Box(6,.25f,-h-1.75f,-1.5f,1.5f,1.25f,2));
            result.add(new Section("ridge"+i,18*x,-stagger,18*z,yaw,ridge));
            if (i%5==1 || i==8 || i==17) continue;
            var garden=garden(i,rng);
            float spread=24+rng.nextFloat()*6;
            result.add(new Section("garden"+i,spread*x,0,(spread+3)*z,yaw+.4F*rng.nextFloat(),garden));
        }
        for (int i=0;i<ARMS;i++) {
            float a=(float)(i*2*Math.PI/ARMS);
            int length=7+i%4;
            float x=25*(float)Math.sin(a),z=29*(float)Math.cos(a);
            result.add(new Section("arm"+i,x,11,z,a,List.of(
                    new Box(2,-3,0,-3,6,length,6),new Box(3,-2,length-2,1.4F,4,2,2))));
            result.add(new Section("bend"+i,0,length,0,0,List.of(
                    new Box(3,-2,-1,-2,4,10,4),new Box(5,-1,2,1.2F,2,3,1))));
            result.add(new Section("tip"+i,0,8,0,0,List.of(
                    new Box(3,-1.5F,0,-1.5F,3,length,3),
                    new Box(5,-1.55F,length-2,-1.55F,3,2,3),
                    new Box(11,-.75f,length,-.75f,1.5f,.375f,1.5f),
                    new Box(11,-1,length+.375f,-1,2,1.25f,2),
                    new Box(11,-.75f,length+1.625f,-.75f,1.5f,.375f,1.5f),
                    new Box(12,-.65f,length+.5f,1,.375f,.375f,.08f),
                    new Box(12,-.23f,length+.93f,1,.16f,.16f,.08f))));
        }
        return List.copyOf(result);
    }
}
