package cn.miststar;

import java.util.*;
import static cn.miststar.GildedCliffBirdGeometry.*;
import static cn.miststar.GildedCliffBirdGeometry.Surface.*;

/** Optional flat-normal cuboids fitted onto the original authored rig. Built at cache creation only. */
final class GildedBlockPlumage {
    static final String SKIN="miststar:textures/entity/gilded_cliff_bird_block.png";
    private static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private static final int[][] SIDES={{0,2,3,1},{1,3,7,5},{5,7,6,4},{4,6,2,0},{4,0,1,5},{2,6,7,3}};
    private final List<V> pos=new ArrayList<>(),norm=new ArrayList<>();
    private final List<Face> faces=new ArrayList<>();
    private final Frame base;
    private double extent;
    private GildedBlockPlumage(Frame base){this.base=base;}
    static Frame fit(Frame base) {return new GildedBlockPlumage(base).build();}
    private static UV tex(double x,double y){return new UV((float)(x/256),(float)(y/256));}
    private void solid(Surface s,int mat,V a,V b,V c,V d) {
        V[] points={a,a.add(b),a.add(c),a.add(b).add(c),a.add(d),a.add(d).add(b),a.add(d).add(c),a.add(d).add(b).add(c)};
        for(int[] side:SIDES) {
            V p=points[side[0]],up=points[side[1]].sub(p),right=points[side[3]].sub(p);
            V n=up.cross(right).unit();
            if(n.dot(p.sub(a.add(b.add(c).add(d).mul(.5))))<0)n=n.mul(-1);
            int start=pos.size();
            for(int i:side){pos.add(points[i]);norm.add(n);}
            // Allocate full texels, preserving the central shaft and bands on each flying feather.
            int w=Math.clamp(Math.round(right.len()*1.65),1,15),h=Math.clamp(Math.round(up.len()*1.65),1,15);
            double u=16*(mat%16)+(16-w)/2,v=16*(mat/16)+(16-h)/2;
            faces.add(new Face(s,start,start+1,start+2,start+3,tex(u+.02,v+.02),tex(u+.02,v+h-.02),
                    tex(u+w-.02,v+h-.02),tex(u+w-.02,v+.02)));
        }
    }
    private void box(Surface s,int m,double x,double y,double z,double w,double h,double d){
        solid(s,m,new V(x-w/2,y,z),X.mul(w),Y.mul(h),Z.mul(d));
    }
    private void bar(Surface s,int m,V a,V b,double width,double height){
        V axis=b.sub(a).unit(),side=Y.cross(axis);
        if(side.len()<.25)side=Z.cross(axis);
        side=side.unit();
        V top=axis.cross(side).unit();
        solid(s,m,a.sub(side.mul(width*.5)).sub(top.mul(height*.5)),side.mul(width),top.mul(height),b.sub(a));
    }
    private void trunk(){
        box(BODY,0,0,4.53,-4.6,7.78,5.63,8.19);
        box(BODY,1,0,5.06,-6.45,6.26,4.92,2.87);
        box(BODY,2,0,5.72,-7.88,4.35,4.02,2.05);
        box(BODY,3,0,6.79,-10.65,2.96,2.96,3.34);
        box(BODY,4,0,5.33,3.02,5.89,4.54,3.48);
        box(BODY,1,0,6.14,6.12,3.88,3.12,2.99);
        box(BODY,0,0,9.46,-3.41,5.64,1.25,6.76);
        box(BODY,2,0,9.31,-5.59,2.88,1.03,2.32);
        box(BODY,5,0,4.39,-3.91,4.77,1.09,6.02);
        box(HEAD,6,0,7.91,-13.94,3.36,3.04,3.91);
        box(HEAD,7,0,10.79,-13.28,2.71,.48,3.34);
        box(HEAD,2,0,8.04,-10.54,2.57,2.42,1.18);
        box(BEAK,8,0,9.07,-15.36,1.53,.72,1.62);
        box(BEAK,9,0,8.68,-15.02,1.22,.37,1.29);
        box(BEAK,10,0,8.63,-15.67,.91,.77,.37);
        for(int sign:new int[]{-1,1}){
            box(EYE,11,sign*1.686,9.24,-13.71,.17,1.08,1.07);
            box(EYE,12,sign*1.782,9.41,-13.53,.094,.74,.68);
            box(EYE,13,sign*1.836,9.91,-13.54,.048,.23,.24);
            box(HEAD,7,sign*1.665,10.32,-13.86,.31,.29,1.88);
            box(HEAD,3,sign*1.659,8.52,-12.72,.27,.54,2.33);
            box(BODY,5,sign*1.51,7.04,-9.84,.46,.75,2.09);
            box(BODY,7,sign*2.74,5.39,-6.62,.53,2.94,1.72);
        }
        for(V root:base.saddleRoots())
            box(BODY,0,root.x(),root.y()-.64,root.z()-.37,.67,.69,.82);
    }
    private void original(Face f){
        int i=pos.size();
        for(int j=0;j<4;j++){pos.add(base.positions().get(f.vertex(j)));norm.add(base.normals().get(f.vertex(j)));}
        faces.add(new Face(f.surface(),i,i+1,i+2,i+3,f.uv(0),f.uv(1),f.uv(2),f.uv(3)));
    }
    private V point(Face f,int i){return base.positions().get(f.vertex(i));}
    private V center(Face f){
        return point(f,0).add(point(f,3)).mul(.91).add(point(f,1)).add(point(f,2)).mul(.5/1.91);
    }
    private void vane(int k,int variant){
        Face head=base.quads().get(k+16),tip=base.quads().get(k+17);
        V a=center(head),b=point(tip,0).add(point(tip,3)).mul(.91).add(point(tip,1)).add(point(tip,2)).mul(.5/1.91);
        V axis=b.sub(a),side=point(head,0).add(point(head,3)).sub(point(head,1)).sub(point(head,2)).unit();
        V top=axis.unit().cross(side).unit();
        double width=point(head,0).sub(point(head,1)).len()/(.29*1.91);
        double[] steps={0,.28,.78,1},bands={.78,.98,.59};
        for(int i=0;i<3;i++){
            double half=width*bands[i],height=.33-.064*i;
            V p=a.add(axis.mul(steps[i])).add(top.mul(i==1?.085:0));
            V delta=axis.mul(steps[i+1]-steps[i]);
            if(i!=2)delta=delta.add(axis.unit().mul(.04));
            if(head.surface()!=TAIL && Math.abs(side.x())>1e-8) {
                double edge=Math.max(Math.abs(p.x()),Math.abs(p.x()+delta.x()));
                double limit=(extent-edge-height*.5*Math.abs(top.x()))/(.955*Math.abs(side.x()));
                half=Math.min(half,Math.max(.015,limit));
            }
            int mat=(head.surface()==PRIMARY?16:head.surface()==COVERT?32:48)+variant%4*3+i;
            solid(head.surface(),mat,p.sub(side.mul(half*.955)).sub(top.mul(height*.5)),
                    side.mul(half*1.91),top.mul(height),delta);
        }
    }
    private V ring(int k,int count){
        V p=new V(0,0,0);
        for(int j=0;j<count;j++)p=p.add(point(base.quads().get(k+j),0));
        return p.mul(1./count);
    }
    private void foot(int k,int leg){
        V a=ring(k,9),joint=ring(k+9,9);
        V heel=base.feet().get(leg);
        V ankle=new V(0,0,0);
        for(int j=0;j<9;j++)ankle=ankle.add(point(base.quads().get(k+9+j),3));
        ankle=ankle.mul(1./9);
        bar(FOOT,60,a,joint,.82,.84);
        bar(FOOT,61,joint,ankle,.49,.49);
        box(FOOT,61,ankle.x(),ankle.y()-.22,ankle.z()-.31,.74,.49,.63);
        for(int t=0;t<4;t++){
            int start=k+36+18*t;
            V root=ring(start,6),end=new V(0,0,0);
            for(int j=0;j<6;j++)end=end.add(point(base.quads().get(start+j),3));
            end=end.mul(1./6);
            bar(FOOT,62,root,end,.24,.206);
            V tip=t==1?heel:point(base.quads().get(start+12),2);
            box(FOOT,63,tip.x(),Math.max(0,tip.y()),tip.z()-.13,.24,.205,.26);
        }
    }
    private Frame build(){
        extent=base.positions().stream().mapToDouble(v->Math.abs(v.x())).max().orElseThrow();
        trunk();
        int wing=0,foot=0,j=0;
        for(int k=0;k<base.quads().size();k++){
            Face face=base.quads().get(k);
            switch(face.surface()){
                case SADDLE -> original(face);
                case COVERT,PRIMARY,TAIL -> {vane(k,j++);k+=17;}
                case FOOT -> {foot(k,foot++);k+=107;}
                case WING -> {
                    int slot=wing++*4;
                    for(int i=0;i<3;i++){
                        V a=base.wingBones().get(slot+i),b=base.wingBones().get(slot+i+1);
                        double w=2.24-i*.51;
                        bar(WING,14+i%2,a,b,w,w*.91);
                    }
                    k+=59;
                }
                default -> {}
            }
        }
        // Preserve the exact stock sweep envelope. Only outermost cuboid corners can cross it.
        double left=base.positions().stream().mapToDouble(V::x).min().orElseThrow();
        double right=base.positions().stream().mapToDouble(V::x).max().orElseThrow();
        double floor=base.positions().stream().mapToDouble(V::y).min().orElseThrow();
        for(int i=0;i<pos.size();i++){
            V v=pos.get(i);
            if(v.x()<left || v.x()>right || v.y()<floor) pos.set(i,new V(Math.clamp(v.x(),left,right),Math.max(v.y(),floor),v.z()));
        }
        return new Frame(List.copyOf(pos),List.copyOf(norm),List.copyOf(faces),
                base.saddleRoots(),base.saddleTips(),base.wingBones(),base.primaryTips(),base.feet());
    }
}
