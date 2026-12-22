package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Visual-only low, oval mineral-dark carapace. No fixed anatomical inference from modern species. */
public final class TidalHorseshoeGeometry {
    private TidalHorseshoeGeometry(){}
    public static final String ID="tidal_horseshoe";
    public static final int ATLAS=256;
    public static final float SCALE=.018f,CYCLE=6.4f;
    public record V(double x,double y,double z) {
        public V add(V v){return new V(x+v.x,y+v.y,z+v.z);}
        public V sub(V v){return new V(x-v.x,y-v.y,z-v.z);}
        public V scale(double f){return new V(x*f,y*f,z*f);}
        public double dot(V v){return x*v.x+y*v.y+z*v.z;}
        public double len(){return Math.sqrt(dot(this));}
        public V unit(){return scale(1/len());}
    }
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,int set,String type,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,float sx,float sy,float sz,boolean visible){}
    public record Leg(V root,V knee,V ankle,V tip,boolean planted){}
    public record Indent(int x,int z,int originalDepth,int compressedDepth){}
    private static final int[] LEFT={-3,-5,-7,-9,-10,-11,-11,-12,-12,-13,-13,-13,-13,-13,-13,-13,-12,-12,-12,-12,-12,-11,-11,-11,-10,-10,-9,-8,-8,-7,-6,-4,-3};
    private static final int[] RIGHT={3,5,7,9,10,11,12,12,12,13,13,13,13,13,13,13,13,12,12,12,11,11,11,11,10,10,9,9,8,7,6,4,3};
    private static final class Atlas {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final List<Indent> dents=new ArrayList<>();
        void cube(String m,float x,float y,float z,int w,int h,int d){
            for(int k=0;k<d;k+=12)boxes.add(new Box(m,-1,-1,x,y,z+k,w,h,Math.min(d-k,12)));
        }
        private record Ref(int section,int index,Box box){}
        void pack(){
            var all=new ArrayList<Ref>();
            var rep=new ArrayList<ArrayList<Box>>();
            for(int i=0;i<sections.size();i++){
                List<Box> b=sections.get(i).boxes();
                for(int k=0;k<b.size();k++)all.add(new Ref(i,k,b.get(k)));
                rep.add(new ArrayList<>(b));
            }
            all.sort((p,q)->Integer.compare((q.box().h()+q.box().d()+1)*2*(q.box().w()+q.box().d()),(p.box().h()+p.box().d()+1)*2*(p.box().w()+p.box().d())));
            boolean[][] used=new boolean[ATLAS][ATLAS];
            for(var k:all){
                Box b=k.box();
                int du=2*(b.w()+b.d()),dv=b.h()+b.d(),u=-1,v=-1;
                first:for(int i=1;i+dv<ATLAS;i++)for(int j=1;j+du<ATLAS;j++){
                    boolean valid=true;
                    check:for(int x=j;x<=j+du;x++)for(int y=i;y<=i+dv;y++)
                        if(used[y][x]){valid=false;break check;}
                    if(valid){u=j;v=i;break first;}
                }
                if(u<0)throw new IllegalStateException("Atlas overflow area="+all.stream().mapToInt(q->(2*(q.box().w()+q.box().d())+1)*(q.box().h()+q.box().d()+1)).sum()+" count="+all.size()+" boxes; failing tile "+du+"x"+dv);
                for(int x=u;x<=u+du;x++)for(int y=v;y<=v+dv;y++)used[y][x]=true;
                rep.get(k.section()).set(k.index(),new Box(b.material(),u,v,b.x(),b.y(),b.z(),b.w(),b.h(),b.d()));
            }
            for(int i=0;i<sections.size();i++){
                Section s=sections.get(i);
                sections.set(i,new Section(s.id(),s.parent(),s.x(),s.y(),s.z(),s.side(),s.set(),s.type(),List.copyOf(rep.get(i))));
            }
        }
        void finish(String id,String parent,float x,float y,float z,int side,int k,String type){
            sections.add(new Section(id,parent,x,y,z,side,k,type,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static void shell(Atlas a){
        // Store per-voxel shell and then merge volumes. Fine paired concavities spare the
        // interior silhouette; they are localized impressions, not cracks or open holes.
        final int W=28,H=9,D=33,X0=-14,Y0=-7,Z0=-17;
        boolean[][][] filled=new boolean[W][H][D];
        for(int z=0;z<D;z++){
            for(int x=LEFT[z];x<RIGHT[z];x++){
                double w=(RIGHT[z]-LEFT[z])*.5;
                double u=(x+.5-(LEFT[z]+RIGHT[z])*.5)/w;
                double span=(z-15.1)/18.0;
                int top=Math.max(1,(int)Math.round(1+5.22*(1-.46*span*span)*(1-u*u)));
                double X=x+.5,Z=z+Z0+.5;
                double p=Math.pow((X-3.42-.17*(Z+2.93))/3.84,2)+Math.pow((Z+2.93)/3.38,2);
                double q=Math.pow((X+4.40)/2.71,2)+Math.pow((Z-5.72)/3.02,2);
                int dip=(p<.48?2:p<1.06?1:0)+(q<.72?1:0);
                int cap=Math.max(1,top-dip);
                if(cap!=top)a.dents.add(new Indent(x,z+Z0,top,cap));
                // The skirts lift slightly near actual ends.
                int bottom=(z<2||z>=D-2)?1:2;
                for(int y=-cap;y<bottom;y++)filled[x-X0][y-Y0][z]=true;
            }
        }
        for(int z=0;z<D;z++)for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            if(!filled[x][y][z])continue;
            int w=1,h=1,d=1;
            while(x+w<W&&filled[x+w][y][z])w++;
            A:while(y+h<H){
                for(int i=0;i<w;i++)if(!filled[x+i][y+h][z])break A;
                h++;
            }
            B:while(z+d<D){
                for(int i=0;i<w;i++)for(int j=0;j<h;j++)if(!filled[x+i][y+j][z+d])break B;
                d++;
            }
            for(int i=0;i<w;i++)for(int j=0;j<h;j++)for(int k=0;k<d;k++)filled[x+i][y+j][z+k]=false;
            a.cube("carapace",x+X0,y+Y0,z+Z0,w,h,d);
        }
        a.finish("shell","carriage",0,0,0,0,0,"fixed");
    }
    private static Atlas build(){
        var a=new Atlas();
        a.cube("lower",-9.51f,.69f,-12.78f,19,3,23);
        a.cube("lower",-7.61f,.92f,8.27f,15,3,5);
        a.cube("lower",-6.13f,1.19f,-14.07f,12,2,4);
        a.cube("soft",-6.53f,2.65f,-8.34f,13,2,16);
        a.cube("seam",-3.14f,3.81f,-10.26f,6,1,4);
        a.cube("soft",-3.54f,2.64f,7.22f,7,2,5);
        a.finish("carriage","",0,-6.75f,0,0,0,"root");
        shell(a);
        for(int s:new int[]{-1,1})for(int k=0;k<4;k++){
            String suffix=(s>0?"_p":"_n")+k;
            a.cube("socket",-1.18f,-.36f,-1.20f,2,2,2);
            a.cube("leg",-1.05f,.79f,-.88f,2,3,2);
            a.cube("joint",-.57f,2.81f,-.66f,1,2,1);
            a.finish("upper"+suffix,"",0,0,0,s,k,"upper");
            a.cube("joint",-.72f,-.29f,-.78f,1,2,2);
            a.cube("leg",-.49f,.86f,-.63f,1,2,1);
            a.cube("leg",-.43f,2.57f,-.53f,1,2,1);
            a.finish("lower"+suffix,"",0,0,0,s,k,"lower");
            a.cube("toe",-.51f,-.17f,-.49f,1,2,1);
            a.cube("toe",-.43f,1.43f,-.36f,1,1,1);
            a.finish("toe"+suffix,"",0,0,0,s,k,"toe");
        }
        a.pack();
        addAnteriorDetails(a);
        return a;
    }

    /** Compact closed extra volumes; append in the previously unused lower atlas band. */
    private static final class AnteriorAtlas {
        final Atlas base;
        int u=2,v=216,height=0;
        AnteriorAtlas(Atlas base){this.base=base;}
        void lump(String material,int side,float x,float y,float z,int w,int h,int d){
            int tw=2*(w+d),th=h+d;
            if(u+tw+2>=ATLAS){u=2;v+=height+2;height=0;}
            if(v+th+2>=ATLAS)throw new IllegalStateException("anterior atlas exhausted");
            base.boxes.add(new Box(material,u,v,side>0?x:-x-w,y,z,w,h,d));
            u+=tw+2;height=Math.max(height,th);
        }
        void part(String label,int side){
            base.finish(label+(side>0?"_p":"_n"),"carriage",0,0,0,side,0,"fixed");
        }
    }
    private static void addAnteriorDetails(Atlas a) {
        var f=new AnteriorAtlas(a);
        for(int side:new int[]{-1,1}){
            // A small raised eye in an organic shell shoulder, not a modern horseshoe crab template.
            f.lump("eye_mount",side,4.14f,-4.38f,-14.13f,3,2,3);
            f.lump("eye_boss",side,4.55f,-5.07f,-14.62f,2,2,3);
            f.lump("eye_surface",side,4.78f,-5.33f,-14.88f,2,1,2);
            f.part("anterior_eye",side);
            // The gap between the two capped lobes is actual empty volume. Pose is fixed to the body.
            f.lump("claw_root",side,4.13f,1.54f,-16.38f,2,2,4);
            f.lump("claw_palm",side,4.26f,1.93f,-18.62f,4,2,4);
            f.lump("claw_inner",side,4.15f,1.87f,-20.70f,1,2,3);
            f.lump("claw_inner_end",side,4.45f,2.05f,-21.41f,1,1,2);
            f.lump("claw_outer",side,7.02f,1.78f,-20.99f,1,2,3);
            f.lump("claw_outer_end",side,6.78f,1.98f,-21.81f,1,1,2);
            f.part("anterior_claw",side);
        }
    }

    private static final Atlas BUILT=build();
    public static final List<Section> SECTIONS=List.copyOf(BUILT.sections);
    public static final List<Indent> INDENTS=List.copyOf(BUILT.dents);
    private static final double[] X={11.86,13.23,13.06,11.65};
    private static final double[] Z={-12.26,-5.02,2.37,10.56};
    private static final double[] HIP={-9.68,-4.30,2.27,8.09};

    private static double cyc(float age){
        return Float.isFinite(age)?(age%CYCLE)*2*Math.PI/CYCLE:0;
    }
    private static float clip(float v){return Float.isFinite(v)?Math.clamp(v,0f,1f):0;}
    private static V body(float age,float step){
        double a=cyc(age),t=clip(step);
        return new V(.18*t*Math.sin(a),-6.75+.10*t*Math.sin(2*a),.24*t*Math.cos(2*a));
    }
    public static Leg leg(int s,int k,float age,float step){
        if((s!=1&&s!=-1)||k<0||k>3)throw new IllegalArgumentException("leg index");
        var b=body(age,step);
        double a=cyc(age)+((k+(s>0?1:0))%2)*Math.PI;
        double q=Math.max(0,Math.sin(a))*clip(step);
        V tip=new V(s*(X[k]+.31*q),-.09-1.23*q,Z[k]+1.41*q*Math.cos(a+.26));
        V ankle=tip.add(new V(-s*.36,-.62,.28));
        V root=b.add(new V(s*(k==0?8.16:k==3?8.02:9.24),1.76,HIP[k]));
        V span=ankle.sub(root);
        double distance=span.len(),l1=3.83,l2=3.86;
        V d=span.unit();
        double link=(l1*l1-l2*l2+distance*distance)/(2*distance);
        double rise=Math.sqrt(Math.max(0,l1*l1-link*link));
        V kneeDir=new V(s*.89,-.31,k==0?-.42:k==3?.27:.09);
        kneeDir=kneeDir.sub(d.scale(d.dot(kneeDir))).unit();
        return new Leg(root,root.add(d.scale(link)).add(kneeDir.scale(rise)),ankle,tip,q<1e-5);
    }
    private static Pose aligned(V a,V b,float len,float width){
        V d=b.sub(a);
        return new Pose((float)a.x(),(float)a.y(),(float)a.z(),
          (float)Math.atan2(d.z(),Math.hypot(d.x(),d.y())),0,(float)Math.atan2(-d.x(),d.y()),width,(float)(d.len()/len),width,true);
    }
    /** No movement or AI. Caller supplies the visual rapid-stepping phase and amount. */
    public static Pose pose(Section s,float age,float step){
        if(s.type().equals("root")){
            var b=body(age,step);
            return new Pose((float)b.x(),(float)b.y(),(float)b.z(),0,0,0,1,1,1,true);
        }
        if(s.type().equals("fixed"))return new Pose(s.x(),s.y(),s.z(),0,0,0,1,1,1,true);
        Leg g=leg(s.side(),s.set(),age,step);
        return switch(s.type()){
            case "upper" -> aligned(g.root(),g.knee(),4,1);
            case "lower" -> aligned(g.knee(),g.ankle(),4,.86f);
            default -> aligned(g.ankle(),g.tip(),2.43f,.68f);
        };
    }
}
