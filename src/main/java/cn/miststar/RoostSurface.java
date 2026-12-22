package cn.miststar;

import java.util.ArrayList;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class RoostSurface {
    static final class Back extends MovingDeck {
        private final RoostSurface[] parts;
        private RoostGeometry.Frame frame;
        Back(Roost roost) {
            super(roost);
            parts=build(roost);
        }
        @Override AABB place(float yaw) {
            double angle=Math.toRadians(yaw), cos=Math.cos(angle), sin=Math.sin(angle);
            for (var part:parts) part.align(angle,cos,sin);
            return owner.getBoundingBox().inflate(10,0,10).expandTowards(0,6,0);
        }
        @Override void intersect(AABB query,Hits hits) {
            for (var part:parts) if (part.bounds.intersects(query)) hits.add(part.bounds);
        }

        @Override public AABB extent() {
            // 触手根部半径 29，三节伸直长 30，另给末端眼球与水面浮动留余量
            return owner.getBoundingBox().inflate(19,0,19).expandTowards(0,7,0).expandTowards(0,-15,0);
        }

        // 只在射线粗筛通过时求逆，把线段送回各段局部空间，避免旋转外包盒填满触手间隙
        @Override public Vec3 clip(Vec3 start,Vec3 end,float padding) {
            var animal=(Roost)owner;
            if (frame==null) frame=new RoostGeometry.Frame();
            frame.update(animal,0);
            double angle=Math.toRadians(animal.yBodyRot);
            double cos=Math.cos(angle),sin=Math.sin(angle);
            var deck=animal.deck().add(0,RoostGeometry.bob(animal,0),0);
            var origin=local(start.subtract(deck),cos,sin);
            var direction=local(end.subtract(start),cos,sin);
            var inverse=new Matrix4f();
            var p=new Vector3f();
            var v=new Vector3f();
            double best=Double.POSITIVE_INFINITY;
            for (int i=0;i<frame.pose.length;i++) {
                if (!frame.visible(i,animal)) continue;
                frame.pose[i].invertAffine(inverse);
                inverse.transformPosition(origin,p);
                inverse.transformDirection(direction,v);
                float px=radius(padding,inverse.m00(),inverse.m10(),inverse.m20());
                float py=radius(padding,inverse.m01(),inverse.m11(),inverse.m21());
                float pz=radius(padding,inverse.m02(),inverse.m12(),inverse.m22());
                for (var box:RoostGeometry.SECTIONS.get(i).boxes()) {
                    best=Math.min(best,entry(box,p,v,px,py,pz));
                    if (best==0) return start;
                }
            }
            // 花朵高出背部，平视剪取时先命中花位
            for (int i=0;i<Roost.BLOOMS.size();i++) {
                if (!animal.blooms(i)) continue;
                var center=Roost.BLOOMS.get(i);
                var box=new RoostGeometry.Box(9,(float)(center.x-.5)/Roost.UNIT,-1/Roost.RISE,
                        (float)(-center.z-.5)/Roost.UNIT,1/Roost.UNIT,1/Roost.RISE,1/Roost.UNIT);
                best=Math.min(best,entry(box,origin,direction,padding/Roost.UNIT,padding/Roost.RISE,padding/Roost.UNIT));
            }
            return best<=1?start.lerp(end,best):null;
        }

        private static Vector3f local(Vec3 delta,double cos,double sin) {
            return new Vector3f((float)((cos*delta.x+sin*delta.z)/Roost.UNIT),
                    (float)(-delta.y/Roost.RISE),(float)((sin*delta.x-cos*delta.z)/Roost.UNIT));
        }

        private static float radius(float pad,float x,float y,float z) {
            if (pad==0) return 0;
            return pad*(float)Math.sqrt((x*x+z*z)/(Roost.UNIT*Roost.UNIT)+y*y/(Roost.RISE*Roost.RISE));
        }

        private static double entry(RoostGeometry.Box box,Vector3f p,Vector3f v,float px,float py,float pz) {
            double enter=0,leave=1;
            for (int axis=0;axis<3;axis++) {
                double at=p.get(axis),step=v.get(axis);
                double low=axis==0?box.x()-px:axis==1?box.y()-py:box.z()-pz;
                double high=axis==0?box.x()+box.w()+px:axis==1?box.y()+box.h()+py:box.z()+box.d()+pz;
                if (Math.abs(step)<1e-8) {
                    if (at<low || at>high) return Double.POSITIVE_INFINITY;
                    continue;
                }
                double t0=(low-at)/step,t1=(high-at)/step;
                enter=Math.max(enter,Math.min(t0,t1));
                leave=Math.min(leave,Math.max(t0,t1));
                if (enter>leave) return Double.POSITIVE_INFINITY;
            }
            return enter;
        }
    }

    private final Roost animal;
    private AABB bounds;

    private final double x,z,w,d,bottom,top,yaw;

    private RoostSurface(Roost animal,RoostGeometry.Section section,RoostGeometry.Box box) {
        this.animal=animal;
        yaw=section.yaw();
        double cx=box.x()+box.w()*.5,cz=box.z()+box.d()*.5;
        x=(section.x()+cx*Math.cos(yaw)+cz*Math.sin(yaw))*Roost.UNIT;
        z=(section.z()+cz*Math.cos(yaw)-cx*Math.sin(yaw))*Roost.UNIT;
        w=box.w()*Roost.UNIT*.5;
        d=box.d()*Roost.UNIT*.5;
        top=-(section.y()+box.y())*Roost.RISE;
        bottom=top-box.h()*Roost.RISE;
    }

    static RoostSurface[] build(Roost animal) {
        var parts=new ArrayList<RoostSurface>();
        for (var section : RoostGeometry.SECTIONS) {
            boolean skin=section.id().equals("body");
            if (!skin && !section.id().startsWith("ridge") && !section.id().startsWith("garden")) continue;
            for (var box : section.boxes()) {
                if (skin && box.y()>3 && box.tile()!=2 && box.tile()!=3) continue;
                if (section.id().startsWith("garden") && box.tile()>=8) continue;
                parts.add(new RoostSurface(animal,section,box));
            }
        }
        return parts.toArray(RoostSurface[]::new);
    }

    void align(double angle,double cos,double sin) {
        double px=animal.getX()+cos*x+sin*z;
        double pz=animal.getZ()+sin*x-cos*z;
        double py=animal.deck().y;
        double c=Math.abs(Math.cos(angle+yaw)),s=Math.abs(Math.sin(angle+yaw));
        double dx=c*w+s*d,dz=c*d+s*w;
        bounds=new AABB(px-dx,py+bottom,pz-dz,px+dx,py+top,pz+dz);
    }
}
