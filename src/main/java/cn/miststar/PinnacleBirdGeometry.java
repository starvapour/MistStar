package cn.miststar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;

/** Silver-white giant bird; -Z forward, +Y down, perch plane Y=0. Geometry and pose only. */
public final class PinnacleBirdGeometry {
    private PinnacleBirdGeometry() {}
    public static final String ID = "pinnacle_bird";
    public static final String FEATHER_ID = ID + "_feather";
    public static final int ATLAS = 1024, CYCLE = 96;
    public static final float SCALE = 1.08f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes) {
        public String kind() {return side==0?id:id.substring(0,id.length()-2);}
    }
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}

    private static final class Builder {
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] horizon=new int[ATLAS];
        void box(String m,float x,float y,float z,float w,float h,float d) {
            boxes.add(new Box(m,0,0,x*3,y*3,z*3,Math.round(w*3),Math.round(h*3),Math.round(d*3)));
        }
        Box place(Box box) {
            int u=-1,v=ATLAS,du=2*(box.w+box.d),dv=box.h+box.d;
            for(int i=1;i+du<ATLAS;i++){
                int j=1;
                for(int k=i;k<=i+du;k++)j=Math.max(j,horizon[k]);
                if(j<v){u=i;v=j;}
            }
            if(u<0||v+dv>=ATLAS)return null;
            for(int k=u;k<=u+du;k++)horizon[k]=v+dv+1;
            return new Box(box.material,u,v,box.x,box.y,box.z,box.w,box.h,box.d);
        }
        List<Section> atlas(){
            var flat=parts.stream().flatMap(part -> part.boxes.stream()).toList();
            var map=new IdentityHashMap<Box,Box>();
            for(int weight=11;weight>=0;weight--){
                final int f=weight;
                var sorted=flat.stream().sorted(Comparator.comparingInt((Box box) -> -(f*(box.h+box.d)+(11-f)*(box.w+box.d))).thenComparingInt(box -> -(box.w+box.d))).toList();
                Arrays.fill(horizon,0);
                map.clear();
                for(var box:sorted){
                    var laid=place(box);
                    if(laid==null)break;
                    map.put(box,laid);
                }
                if(map.size()==flat.size())
                    return parts.stream().map(part->new Section(part.id,part.parent,part.x,part.y,part.z,part.side,part.boxes.stream().map(map::get).toList())).toList();
            }
            throw new IllegalStateException("UV atlas full");
        }
        void pair(int side,String m,float inner,float y,float z,float w,float h,float d) {
            box(m,side==1?inner:-inner-Math.round(w*3)/3f,y,z,w,h,d);
        }
        void part(String id,String parent,float x,float y,float z,int side){
            parts.add(new Section(id,parent,x,y,z,side,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    // 主羽的羽轴贯穿羽片，末梢有单独收尖的外缘和较短的内缘
    private static void feather(Builder a,int side,String mat,float x,float y,float z,float width,float length,float sweep) {
        float taper=width*.68f,shift=width*sweep;
        float mid=z+Math.round(length*1.74f)/3f,end=mid+Math.round(length*.72f)/3f;
        a.pair(side,mat,x,y,z,width,.58f,length*.58f);
        a.pair(side,mat,x+shift*.42f,y+.06f,mid,width*.90f,.52f,length*.24f);
        a.pair(side,"split",x+shift*.80f+.12f*width,y+.10f,end,taper,.46f,length*.12f);
        a.pair(side,"tip",x+shift+.25f*width,y+.15f,end+Math.round(length*.36f)/3f,width*.39f,.37f,length*.06f);
        a.pair(side,"shaft",x+width*.43f,y-.22f,z,.34f,.96f,length*.73f);
    }

    private static void torso(Builder a) {
        // 背脊至尾根逐级收束，胸骨与腹侧分开塑形
        a.box("mantle",-8,-7,-14,16,13,24);
        a.box("mantle",-7.34f,-8.7f,-12,14.67f,3,22);
        a.box("mantle",-5.67f,-10,-11,11.34f,2,18);
        a.box("mantle",-4,-10.67f,-9,8,1,12);
        a.box("breast",-7.6f,-5.3f,-17.6f,15.2f,12,10);
        a.box("breast",-6.68f,-4.5f,-19.34f,13.36f,10.5f,4);
        a.box("breast",-5.34f,-3.33f,-20.34f,10.68f,8,3);
        a.box("breast",-5.67f,4,-17,11.34f,5,11);
        a.box("belly",-7.33f,5,-13,14.66f,3.33f,22);
        a.box("belly",-6.33f,7.6f,-11,12.66f,3,16);
        a.box("belly",-4.5f,10,-9,9,2.66f,13);
        a.box("belly",-2.67f,12,-7,5.34f,1.34f,9);
        a.box("rump",-7.33f,-6.33f,9,14.66f,12,5);
        a.box("rump",-6.66f,-5.67f,14,13.33f,10,4);
        a.box("rump",-5.67f,-4.66f,18,11.34f,7.67f,4);
        a.box("rump",-4,-4,22,8,5,2);
        a.box("ruff",-6.33f,-8,-18.66f,12.66f,5,9);
        for (int s:new int[]{-1,1}) {
            for (int i=0;i<5;i++) {
                float z=-13+i*4.65f;
                a.pair(s,"covert",7.42f,-3.33f+i*.35f,z,1.02f,6.67f,5);
                a.pair(s,"breast",7.2f,3.33f+i*.35f,z+.3f,.94f,3,4);
                a.pair(s,"belly",6.35f,6.2f+i*.24f,z+1,.96f,2.67f,2.67f);
            }
            for (int i=0;i<4;i++) {
                a.pair(s,"ruff",5.7f+i*.48f,-8.55f+i*1.45f,-18+i*.7f,1.64f,2.64f,9+i*.6f);
                a.pair(s,"covert",6.3f+i*.43f,-8.2f+i*1.45f,-9+i*1.3f,1,1.28f,3.7f);
                a.pair(s,"mantle",.24f+i*1.47f,-10.45f+i*.53f,1+i*.72f,1.68f,1.12f,10.7f);
                a.pair(s,"rump",.66f+i*1.37f,-9.41f+i*.49f,10+i*.67f,1.65f,2.78f,5.33f-i*.63f);
            }
        }
        a.part("body","",0,-22,0,0);
    }

    private static void head(Builder a) {
        a.box("cheek",-5.67f,-4,-6.33f,11.34f,8,11);
        a.box("crown",-5,-5.67f,-5.5f,10,2.33f,10);
        a.box("crown",-3.67f,-6.33f,-4.33f,7.34f,1,8);
        a.box("crown",-4.67f,-3.67f,-7.66f,9.34f,6,3);
        a.box("cheek",-4.67f,1,-8,9.34f,3.67f,8);
        a.box("ruff",-4.34f,3.7f,-6,8.68f,2,8);
        a.box("ruff",-3,5.5f,-5,6,1.34f,7);
        // 喙桥从鼻孔前方逐层变窄，尖端越过下颌向下内钩
        a.box("horn",-3.33f,-2.67f,-10,6.66f,4.33f,4);
        a.box("horn",-2.67f,-2,-12.67f,5.34f,3.33f,3);
        a.box("horn",-1.67f,-1.33f,-14.34f,3.34f,2.67f,2);
        a.box("horn_tip",-1,-.66f,-15.34f,2,2.67f,1.34f);
        a.box("horn_tip",-.66f,.66f,-15.74f,1.32f,2.34f,.67f);
        a.box("horn_tip",-.34f,2.67f,-15.33f,.68f,.96f,1);
        a.box("shadow",-2.1f,1.34f,-13.67f,4.2f,.34f,5.5f);
        a.box("jaw",-2.34f,1.67f,-12,4.68f,1.67f,5);
        a.box("jaw",-1.66f,1.7f,-13.67f,3.32f,1.06f,1.67f);
        a.box("jaw",-.9f,1.64f,-14.45f,1.8f,.67f,.84f);
        for(int s:new int[]{-1,1}) {
            a.pair(s,"nozzle",3.16f,-1.66f,-9.67f,.44f,.69f,1.36f);
            a.pair(s,"shadow",5.34f,-3.1f,-6.45f,.67f,3.33f,4.66f);
            a.pair(s,"brow",5.26f,-4.1f,-6.67f,1.34f,1.34f,5.67f);
            a.pair(s,"brow",5.66f,-3.62f,-7.26f,.68f,1.23f,1.67f);
            a.pair(s,"brow",5.23f,-3.9f,-1.1f,1,1,4);
            a.pair(s,"iris",5.91f,-2.7f,-5.93f,.46f,2.34f,2.67f);
            a.pair(s,"eye",6.29f,-2.33f,-5.66f,.34f,1.66f,1.67f);
            a.pair(s,"glint",6.59f,-2.28f,-5.63f,.35f,.64f,.66f);
            a.pair(s,"cheek",5.36f,-.34f,-6.1f,.74f,1.12f,4.3f);
            for (int i=0;i<3;i++) {
                a.pair(s,"cheek",5.51f-i*.22f,-2.5f+i*1.78f,-1.72f-i*.95f,1,1.62f,8.42f+i);
                a.pair(s,"ruff",5.82f-i*.24f,-2.24f+i*1.78f,6.56f,.7f,1,2.24f-i*.4f);
            }
        }
        a.part("head","body",0,-7.3f,-15.4f,0);
    }
    private static void wing(Builder a,int side,String s) {
        a.pair(side,"arm",-.5f,-2.5f,-5,22,4,15);
        a.pair(side,"arm",1,-1.8f,-6.34f,17,2.66f,2);
        a.pair(side,"scapular",1,-3.5f,-4.3f,15,1.5f,8);
        a.pair(side,"scapular",3,-4.23f,-3,10,1,5);
        // 肱段腹面的褶皮分隔两列气孔，孔缘高于孔内暗面
        a.pair(side,"jet",2,1.38f,-3.5f,16,1.22f,9.34f);
        for(int i=0;i<5;i++) {
            float x=2.35f+3.12f*i;
            a.pair(side,"shadow",x,2.47f,-3.26f,.69f,.68f,8.66f);
            a.pair(side,"jet",x+.48f,2.48f,-3.12f,.66f,.98f,8.34f);
            a.pair(side,"nozzle",x+1.28f,2.54f,-2.36f,1.36f,.33f,2.33f);
            a.pair(side,"nozzle",x+1.1f,2.54f,1.35f,1.66f,.33f,3.31f);
            a.pair(side,"jet",x+1.2f,2.51f,4.58f,1.64f,.61f,.68f);
        }
        for (int i=0;i<6;i++) {
            float x=i*3.31f,y=-.54f+i*.17f;
            feather(a,side,"secondary",x,y,9.64f,3.94f,12.67f+Math.min(i,4-i)*.92f,.14f);
            a.pair(side,"covert",x-1,-2.92f+i*.12f,2.86f,4,1.37f,8.41f);
            a.pair(side,"covert",x-.51f,-2+i*.14f,10.54f,3.36f,1.86f,4.65f-i*.14f);
            a.pair(side,"split",x+.35f,-1.43f+i*.15f,15.05f,1.9f,1,1.35f);
            a.pair(side,"covert",x,1.21f-i*.13f,5.76f,3.72f,1.06f,6.7f);
        }
        a.part("arm"+s,"body",side*7.2f,-4,-9.75f,side);

        a.pair(side,"fore",-4.2f,-2.1f,-4.5f,22,3,12);
        a.pair(side,"fore",-3,-1.64f,-5.55f,17,1.94f,2);
        a.pair(side,"scapular",-.5f,-2.71f,-3.25f,16,1.4f,6);
        for(int i=0;i<6;i++) {
            float x=-1.41f+3.11f*i;
            feather(a,side,"secondary",x,-.5f+i*.15f,7.18f,3.72f,16.63f-i*.54f,.31f);
            a.pair(side,"covert",x-.67f,-2.53f+i*.09f,.48f,3.65f,1.68f,8.94f-i*.12f);
            a.pair(side,"covert",x+.2f,-1.39f+i*.13f,8.31f-i*.1f,3.25f,1.28f,4.6f-i*.27f);
            a.pair(side,"shaft",x+1.34f,-1.67f+i*.13f,8.68f,.34f,.42f,3.66f-i*.28f);
            a.pair(side,"covert",x,.75f+i*.11f,3.46f,3.4f,.72f,6.33f);
        }
        a.part("fore"+s,"arm"+s,side*19.8f,-.4f,-.15f,side);

        // 腕段逐渐前掠，外侧长羽单独沿翼展方向延伸
        a.pair(side,"hand",-3.6f,-1.65f,-3.1f,15,2,8);
        for(int i=0;i<6;i++) {
            float x=i*2.52f-1.2f,z=4.39f-i*1.08f;
            float length=16.6f+Math.min(i,3)*.67f-Math.max(0,i-3)*2.15f;
            feather(a,side,i>=4?"rim":"primary",x,-.37f+i*.17f,z,3.72f,length,.43f+i*.09f);
            a.pair(side,"covert",x-.64f,-1.86f+i*.17f,-2.25f,3.41f,1.36f,z+6.1f);
            a.pair(side,"covert",x+.32f,-1.02f+i*.17f,z+3.45f,2.55f,.9f,2.67f);
        }
        a.pair(side,"rim",11.3f,-.85f,-3.33f,6.66f,1.04f,3.3f);
        a.pair(side,"rim",17.94f,-.68f,-2.66f,3.33f,.71f,2.34f);
        a.pair(side,"tip",21.2f,-.61f,-2,1.13f,.54f,1.33f);
        a.pair(side,"rim",14.9f,-.23f,.12f,5.73f,.86f,3.67f);
        a.pair(side,"tip",20.51f,.08f,.8f,1.68f,.42f,2.03f);
        a.pair(side,"rim",16.14f,.36f,3.78f,3.54f,.57f,4.18f);
        a.pair(side,"tip",19.62f,.49f,4.1f,1.24f,.48f,2.41f);
        a.part("hand"+s,"fore"+s,side*16.15f,-.22f,-2.15f,side);
    }

    private static void foot(Builder a,int side,String s) {
        a.pair(side,"leg",-1.94f,-3.52f,-1.88f,3.88f,5,4);
        a.pair(side,"leg",-1.63f,1.41f,-1.66f,3.26f,1.41f,3.34f);
        a.pair(side,"tarsus",-1.05f,2.1f,-1.3f,2.33f,4,2.4f);
        for(int i=0;i<4;i++) a.pair(side,"scale",-1.22f+i*.06f,2.4f+i*.83f,-1.68f,2.42f,.6f,.64f);
        a.pair(side,"toe",-1.77f,5.17f,-2.37f,3.63f,1.64f,3.64f);
        for(int i=-1;i<=1;i++) {
            float x=i*1.39f-.5f,z=-6.83f+Math.abs(i)*1.37f+i*.28f;
            a.pair(side,"toe",x,5.66f,z,1,1.27f,-z-2);
            a.pair(side,"scale",x,5.23f,z+.47f,1,.58f,1.14f);
            a.pair(side,"talon",x+.11f,5.81f,z-1.02f,.82f,.72f,1.2f);
            a.pair(side,"talon",x+.22f,6.42f,z-1.39f,.56f,.68f,.83f);
        }
        a.pair(side,"toe",-.96f,5.7f,.98f,1.31f,1.26f,1.86f);
        a.pair(side,"talon",-.82f,5.84f,2.76f,.97f,.71f,1.37f);
        a.pair(side,"talon",-.64f,6.44f,3.86f,.62f,.66f,.64f);
        a.part("foot"+s,"body",side*4.9f,14.9f,-.85f,side);
    }

    private static List<Section> build() {
        var a=new Builder();
        torso(a);
        head(a);
        for(int side:new int[]{-1,1}) {
            String suffix=side<0?"_n":"_p";
            wing(a,side,suffix);
            foot(a,side,suffix);
        }
        // 尾羽由中部短羽向两侧长羽过渡，末端露出分叉
        a.box("rump",-7.1f,-1.7f,-3,14,3,11);
        for(int side:new int[]{-1,1}) {
            for(int i=0;i<5;i++) {
                float x=i*1.91f-.27f;
                feather(a,side,"tail",x,-.72f+i*.16f,5.9f,2.74f,13.25f+i*1.48f,.24f+i*.07f);
                a.pair(side,"covert",x-.63f,-1.92f+i*.23f,1.76f,2.31f,1.26f,8.46f-i*.73f);
                a.pair(side,"covert",x-.26f,-1.35f+i*.23f,9.75f-i*.73f,1.93f,.68f,2.41f);
            }
        }
        a.part("tail","body",0,-1.7f,17.7f,0);
        return a.atlas();
    }
    public static final List<Section> SECTIONS=build();
    private static float range(float x,float lower,float upper){
        return Float.isFinite(x)?Math.max(lower,Math.min(upper,x)):0;
    }
    private static float mix(float a,float b,float f){return a+(b-a)*f;}
    /** Glide is a visual phase blend, reach controls the extended width, bank is an authored roll. */
    public static Pose pose(Section s,float ticks,float glide,float reach,float bank){
        float f=range(glide,0,1),r=range(reach,0,1),b=range(bank,-1,1);
        double phase=(Double.isFinite(ticks)?Math.IEEEremainder(ticks,CYCLE):0)*2*Math.PI/CYCLE;
        float wave=(float)Math.sin(phase),slow=(float)Math.cos(phase);
        float stretch=range(r+.07f*wave,0,1),fold=1-stretch;
        float x=s.x,y=s.y,z=s.z,p=0,q=0,l=0,k=s.side;
        switch(s.kind()){
            case "body" -> {p=f*(.03f+.025f*slow);l=f*(.18f*b+.018f*wave);y-=4*f;}
            case "head" -> {p=f*(-.075f-.028f*slow);q=f*(-.07f*b);l=f*(-.13f*b);}
            case "arm" -> {
                y-=2.35f*(1-f);
                p=mix(-1.187f,-.038f-.055f*fold,f);
                q=k*mix(-1.148f,-.14f-.46f*fold,f);
                l=k*mix(-.18f,-.085f+.15f*fold+.022f*wave,f)+f*.045f*b;
            }
            case "fore" -> {
                p=mix(.236f,.045f-.08f*fold,f);
                q=k*mix(-.592f,-.07f-.38f*fold,f);
                l=k*mix(-.544f,-.038f+.093f*fold+.019f*slow,f)+f*.035f*b;
            }
            case "hand" -> {
                p=mix(-.146f,-.03f+.17f*fold,f);
                q=k*mix(-1.26f,-.125f+.42f*fold,f);
                l=k*mix(.25f,.055f+.053f*fold+.025f*wave,f)+f*.035f*b;
            }
            case "foot" -> {
                p=-.89f*f;y-=6.35f*f;z+=f*4.35f;
            }
            case "tail" -> {
                p=mix(.12f,-.055f-.16f*fold-.026f*wave,f);
                q=f*(-.18f*b);l=f*(-.12f*b);
            }
            default -> throw new IllegalStateException(s.id);
        }
        return new Pose(x,y,z,p,q,l,true);
    }
}
