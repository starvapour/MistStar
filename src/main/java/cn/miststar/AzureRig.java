package cn.miststar;

import java.util.*;
import static cn.miststar.AzureCrownRunnerGeometry.*;

/** Art review 20261218 / 309, dynamic form of boxes.py. Y up, nose -Z. */
final class AzureRig {
    private AzureRig(){}
    static final float UNIT=.024f;
    record V(float x,float y,float z) {
        V plus(V v){return new V(x+v.x,y+v.y,z+v.z);}
        V times(float a,float b,float c){return new V(x*a,y*b,z*c);}
    }
    record Basis(V origin,V right,V down,V back) {
        V rotate(float x,float y,float z) {
            return new V(x*right.x+y*down.x+z*back.x,x*right.y+y*down.y+z*back.y,x*right.z+y*down.z+z*back.z);
        }
        Basis attach(float x,float y,float z,float ax,float ay,float az) {
            float a=(float)Math.cos(ax), b=(float)Math.cos(ay),c=(float)Math.cos(az);
            float i=(float)Math.sin(ax), j=(float)Math.sin(ay),k=(float)Math.sin(az);
            return new Basis(origin.plus(rotate(x,y,z)),rotate(c*b,k*b,-j),
                    rotate(c*j*i-k*a,k*j*i+c*a,b*i),rotate(c*j*a+k*i,k*j*a-c*i,b*a));
        }
    }
    private static final int[][] FACES={{0,2,3,1},{1,3,7,5},{5,7,6,4},{4,6,2,0},{4,0,1,5},{2,6,7,3}};
    interface Sink {void face(V a,V b,V c,V d,int u,int v,int w,int h,float floor);}
    private record Cuboid(V[] corners,Box b){}
    static void draw(Scene scene,float time,boolean young,Sink sink){
        var rig=new HashMap<String,Basis>();
        var cubes=new ArrayList<Cuboid>(65);
        rig.put("",new Basis(new V(0,0,0),new V(1,0,0),new V(0,1,0),new V(0,0,1)));
        float floor=Float.MAX_VALUE;
        for(var node:NODES) {
            String id=node.name();
            var p=pose(node,scene,time);
            float x=p.x(),ax=p.pitch(),az=p.roll();
            boolean paw=id.startsWith("paw");
            boolean head=id.startsWith("ear") || id.startsWith("plate") || id.equals("head");
            if (young) {
                if (id.equals("neck")) ax+=.16f;
                if (id.equals("head")) ax-=.11f;
                if (id.startsWith("ear")) az*=.61f;
                if (id.startsWith("upper")) x*=1.12f;
                if (id.startsWith("upper") || id.startsWith("lower") || paw) ax*=1.14f;
            }
            var m=rig.get(node.parent()).attach(x,p.y(),p.z(),ax,p.yaw(),az);
            rig.put(id,m);
            for(var b:node.boxes()) {
                V[] vertices=new V[8];
                for(int i=0;i<8;i++) {
                    float j=b.x()+((i&1)==0?b.ix():b.w()-b.ix());
                    float k=b.y()+((i&2)==0?b.iy():b.h()-b.iy());
                    float l=b.z()+((i&4)==0?b.iz():b.d()-b.iz());
                    if (young && paw){j*=1.23f;k*=1.03f;l*=1.22f;}
                    if (young && (b.mat().equals("crystal") || b.mat().equals("facet"))) k*=1.23f;
                    var v=m.origin.plus(m.rotate(j,k,l));
                    if (young) {
                        if (head) {
                            var o=rig.get("head").origin;
                            v=v.plus(o.times(-1,-1,-1)).times(1.22f,1.22f,1.14f).plus(o);
                        }
                        v=v.times(.68f,.60f,.55f);
                        if (id.startsWith("tail")) v=new V(v.x,v.y,3+(v.z-3)*.78f);
                    }
                    float unit=young?.028f:UNIT;
                    vertices[i]=v.times(unit,-unit,unit);
                    floor=Math.min(floor,vertices[i].y);
                }
                cubes.add(new Cuboid(vertices,b));
            }
        }
        for(var cube:cubes) {
            var b=cube.b; var q=cube.corners;
            int w=b.w(),d=b.d();
            for(int i=0;i<6;i++) {
                int[] f=FACES[i];
                int u=b.u()+switch(i){case 0,4->d;case 1,5->d+w;case 2->2*d+w;default->0;};
                sink.face(q[f[0]],q[f[1]],q[f[2]],q[f[3]],u,b.v()+(i<4?d:0),i==1||i==3?d:w,i<4?b.h():d,floor);
            }
        }
    }
}
