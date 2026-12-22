package cn.miststar;

import java.util.*;

/**
 * #165, articulated flight rig. Coordinates in model pixels, down +Y, nose -Z.
 * Build once per layer. Pose parameters are fractions of one free-running cycle.
 */
public final class NightmareDrakeGeometry {
    public static final int W=2048,H=1024;
    public static final double UNIT=.25,LIFT=10,OFFSET=9;
    public record Box(double x, double y, double z, int w, int h, int d,
                      String finish, int u, int v) {}
    public record Bone(String name, String parent, double x, double y, double z,
                       int link, int pair, int side, List<Box> boxes) {}
    public record Rotation(double pitch, double yaw, double roll) {}
    private final List<Bone> bones = new ArrayList<>();
    private final Map<Box,int[]> slots = new IdentityHashMap<>();
    private Bone current;
    private void bone(String name,String parent,double x,double y,double z,int link,int pair,int side) {
        current = new Bone(name,parent,x,y,z,link,pair,side,new ArrayList<>());
        bones.add(current);
    }
    // Centred in X; Y and Z are minimum edges.
    private void plate(double x,double y,double z,int w,int h,int d,String finish) {
        current.boxes.add(new Box(x-w*.5,y,z,w,h,d,finish,0,0));
    }
    private void head() {
        bone("head","neck2",0,0,-5,3,-1,0);
        plate(0,-3,-8,9,6,10,"keel");
        plate(0,-2.5,-12,7,4,6,"shell");
        plate(0,1.32,-11.6,6,1,5,"jaw");
        plate(0,-3.95,-7.75,8,2,8,"pearl");
        plate(0,-4.31,-5.7,4,1,7,"ridge");
        plate(0,-3.18,-10.4,5,1,5,"ridge");
        for(int s:new int[]{-1,1}){
            plate(s*4.16,-1.85,-7.82,2,3,4,"eye");
            plate(s*4.12,-2.94,-8.27,3,2,6,"pearl");
            plate(s*4.31,-1.6,-4.1,2,4,6,"shell");
            plate(s*4.21,-2.65,-2.42,2,3,6,"ridge");
            plate(s*3.13,-.58,-11.83,1,1,2,"nostril");
        }
    }
    private void link(int i, int w, int h, double z){
        plate(0,-h*.5,z,w,h,7,"keel");
        plate(0,-h*.5-.82,z+.37,w+1,2,6,i%3==0?"pearl":"shell");
        plate(0,-h*.5-1.37,z+1.58,Math.max(1,w-2),1,5,"ridge");
        if (w>=4){
            for(int s:new int[]{-1,1}){
                plate(s*w*.49,-h*.5+.57,z+1.33,2,Math.max(2,h-1),5,"side");
                double x = s*(w-2)*.28;
                plate(x,-h*.5-2.04,z+2.03,1,1,1,"nodule");
                plate(x*.73,-h*.5-1.91,z+4.12,1,1,1,"nodule");
            }
        }
    }
    private void wing(int s,int pair){
        boolean front=pair==0;
        String name=(front?"fore":"hind")+(s<0?"L":"R");
        int[] chord=front?new int[]{10,14,17,18,17,14,10,6,3}:new int[]{10,14,16,17,16,13,10,6,3};
        int[] lead=front?new int[]{-6,-10,-13,-15,-16,-16,-15,-14,-13}:new int[]{-5,-5,-4,-2,1,5,10,15,19};
        for(int k=0;k<9;k++){
            int section=k/3;
            int span=front?7:6;
            if(k%3==0) bone(name+section,section==0?(front?"core":"back3"):name+(section-1),
                    s*(section==0?3:3*span),-.43*(section==0?1:0),section==0?2:0,section,pair,s);
            double cx=s*((k%3+.5)*span);
            double y=-.91+(k%2)*.14+.055*k;
            int d=chord[k], z=lead[k]; int width=span+1;
            plate(cx,y,z,width,2,d,k%3==0?"wingDark":"wing");
            plate(cx,y-.71,z-.38,width,1,Math.max(2,d/2),"pearl");
            if (k<=7){
                plate(cx-.07*s,y-.45,z+d/2-.4,width-1,1,d-d/2+1,"fan");
                plate(cx-.36*s,y+.26,z+d-2,width-2,1,4,"fringe");
            }
            if(k<5) plate(cx,y-.98,z+.38,width-2,1,2,"ridge");
        }
    }
    private void pack() {
        var boxes=bones.stream().flatMap(n->n.boxes.stream()).sorted(
                Comparator.comparingInt((Box b)->b.h+b.d).reversed()).toList();
        int x=0,y=0,row=0;
        for(Box b:boxes) {
            int w=2*(b.w+b.d), h=b.h+b.d;
            if(x+w>512){x=0;y+=row;row=0;}
            if(y+h>256)throw new IllegalStateException("atlas overflow");
            slots.put(b,new int[]{x,y});x+=w+1;row=Math.max(row,h+1);
        }
        for(Bone n:bones)n.boxes.replaceAll(b->new Box(b.x,b.y,b.z,b.w,b.h,b.d,b.finish,slots.get(b)[0],slots.get(b)[1]));
        slots.clear();
        // Retain the original packed islands, now at full 16 texels/metre.
        for(Bone n:bones)n.boxes.replaceAll(b->new Box(b.x*4,b.y*4,b.z*4,b.w*4,b.h*4,b.d*4,b.finish,b.u*4,b.v*4));
        for(Bone n:bones) {
            current=n;
            if(n.pair>=0) {
                for(Box b:List.copyOf(n.boxes)) {
                    if (!b.finish.startsWith("wing"))continue;
                    int w=b.w,h=b.h,l=b.d;
                    // Each sclerite has a stepped leading edge and trailing overlap.
                    for(int j=0;j<3;j++) {
                        int d=Math.max(3,(int)(l*(.60+.11*j)));
                        accent(b.x+2+j*(w-4)/3.,b.y-3.25,b.z+1.45+j*1.45,(w-3)/3,2,d,j==1?"ivory":"suture");
                    }
                    accent(b.x+2,b.y+2.75,b.z-.85,w-5,3,3,"suture");
                }
            } else if(n.name.equals("head")) {
                for(int side:new int[]{-1,1}) {
                    accent(side*16-4,-13,-45,8,4,17,"ivory");
                    accent(side*19-2,-5,-39,4,3,11,"obsidian");
                    for(int i=0;i<4;i++)accent(side*(17-i)-2,-.75+i*.46,-32+5*i,4,4,11,"suture");
                }
            } else {
                int size=n.boxes.getFirst().w;
                for(int side:new int[]{-1,1}){
                    if(size>=12){
                        for(int i=0;i<3;i++){
                            accent(side*(size*.38)-2,-size*.5-4.25,n.boxes.getFirst().z+2+i*6,4,3,7,"suture");
                            accent(side*(size*.22)-1,-size*.5-7.9,n.boxes.getFirst().z+3+i*6,2,4,3,"sensor");
                        }
                    }
                    if(n.name.equals("back13"))accent(side*1.75-1,-5,16,2,5,10,"tip");
                }
            }
        }
    }
    private int pu=1,pv=555,row;
    private void accent(double x,double y,double z,int a,int b,int c,String style) {
        if(pu+2*(a+c)>W){pu=1;pv+=row+1;row=0;}
        if(pv+b+c>H)throw new IllegalStateException("Detail UV overflow");
        current.boxes.add(new Box(x,y,z,a,b,c,style,pu,pv));
        pu+=2*(a+c)+1;row=Math.max(row,b+c);
    }
    public NightmareDrakeGeometry(){
        bone("core","",0,0,-10,0,-1,0); link(0,8,7,-.5);
        for(int i=1;i<=2;i++){
            bone("neck"+i,i==1?"core":"neck1",0,0,i==1?0:-5.65,i,-1,0);
            link(-i,6-i,5,-6);
        }
        head();
        int[] widths={8,8,7,6,5,5,4,4,3,3,2,2,1};
        for(int i=1;i<=widths.length;i++){
            bone("back"+i,i==1?"core":"back"+(i-1),0,0,5.72,i,-1,0);
            link(i,widths[i-1],Math.max(2,widths[i-1]-1),-.5);
        }
        for(int s:new int[]{-1,1})for(int p=0;p<2;p++)wing(s,p);
        pack();
        for(int i=0;i<bones.size();i++)indices.put(bones.get(i).name,i);
    }
    public List<Bone> bones(){return Collections.unmodifiableList(bones);}
    public static Rotation pose(Bone n,double cycle,double charge) {
        double t=cycle*2*Math.PI;
        int i=n.link;
        if(n.pair>=0) {
            double p=t-n.pair*.59-i*.51;
            double a=i==0?-.11+.32*Math.sin(p):i==1?.08+.19*Math.sin(p):.064+.135*Math.sin(p);
            return new Rotation(0,0,n.side*a);
        }
        if(n.name.equals("core"))return new Rotation(.035*Math.cos(t),.13*Math.sin(t),.065*Math.sin(t+.8));
        if(n.name.startsWith("back")) {
            if(i<=3) return new Rotation(.012*Math.sin(t),.016*Math.cos(t),0);
            double p=t-i*.52;
            double bend=i<7?.052:i<11?.173:.242;
            return new Rotation(.046*Math.sin(p)+.011+charge*bend,.093*Math.cos(p)+.02*Math.sin(i*.48),.018*Math.cos(p));
        }
        return new Rotation(.048*Math.cos(t-i*.4)-.02,.106*Math.sin(t-i*.36),.026*Math.cos(t));
    }

    public record V(double x,double y,double z) {}
    public V world(int index,V local,Rotation[] poses) {
        for(int i=index;i>=0;) {
            var n=bones.get(i);
            var a=poses[i];
            double x=local.x,y=local.y,z=local.z;
            double y1=y*Math.cos(a.pitch)-z*Math.sin(a.pitch),z1=y*Math.sin(a.pitch)+z*Math.cos(a.pitch);
            double x1=x*Math.cos(a.yaw)+z1*Math.sin(a.yaw),z2=-x*Math.sin(a.yaw)+z1*Math.cos(a.yaw);
            local=new V(n.x+x1*Math.cos(a.roll)-y1*Math.sin(a.roll),n.y+x1*Math.sin(a.roll)+y1*Math.cos(a.roll),n.z+z2);
            i=n.parent.isEmpty()?-1:indices.get(n.parent);
        }
        return new V(local.x*UNIT,LIFT-local.y*UNIT,(local.z-OFFSET)*UNIT);
    }
    private final Map<String,Integer> indices=new HashMap<>();
    public int index(String name){return indices.get(name);}
    public Rotation[] frame(double cycle,double charge) {
        var rotations=new Rotation[bones.size()];
        for(int i=0;i<bones.size();i++) rotations[i]=pose(bones.get(i),cycle,charge);
        return rotations;
    }
}
