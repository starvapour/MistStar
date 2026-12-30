package cn.miststar;

import cn.miststar.client.model.StellarMigrantAvianDisplay;
import cn.miststar.client.model.StellarMigrantAvianGeometry;
import cn.miststar.client.model.StellarMigrantAvianGeometry.Form;
import java.util.*;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

final class AvianBody {
    private AvianBody() {}

    static void build(CryogenicBeast mob,BodyBoxes out) {
        var pose=new Matrix4f().rotationY((180-mob.getYRot())*Mth.DEG_TO_RAD).scale(mob.getScale());
        for (var b:CryogenicBeastGeometry.pose(mob.phase(0)))
            out.box(pose,b.x0(),b.y0(),b.z0(),b.x1(),b.y1(),b.z1());
    }

    static StellarMigrantAvianDisplay motion(StellarMigrant mob,float partial) {
        return new StellarMigrantAvianDisplay(mob.juvenile(),mob.poseTime(partial),mob.beat(partial),
                mob.drive(partial),mob.sleepBlend(partial),mob.bank(partial),mob.stride(partial),mob.walking(partial));
    }

    private record Box(double x,double y,double z,double X,double Y,double Z) {
        double volume() { return (X-x)*(Y-y)*(Z-z); }

        // 只在同一关节内收拢相接的羽纹、羽轴等小块，分开的飞羽不跨空隙合并。
        Box merge(Box b) {
            double w=Math.min(X,b.X)-Math.max(x,b.x),h=Math.min(Y,b.Y)-Math.max(y,b.y);
            double d=Math.min(Z,b.Z)-Math.max(z,b.z);
            if (w<0 || h<0 || d<0) return null;
            var union=new Box(Math.min(x,b.x),Math.min(y,b.y),Math.min(z,b.z),
                    Math.max(X,b.X),Math.max(Y,b.Y),Math.max(Z,b.Z));
            return union.volume()<=(volume()+b.volume()-w*h*d)*1.18?union:null;
        }
    }

    private record Joint(int id,Box[] boxes) {}
    private static final class Shapes {
        static final Joint[] ADULT=bake(Form.ADULT),REST=bake(Form.ADULT_REST),YOUNG=bake(Form.JUVENILE);

        static Joint[] bake(Form form) {
            var groups=new TreeMap<Integer,List<Box>>();
            StellarMigrantAvianGeometry.boxes(form,(id,x,y,z,w,h,d)->{
                var group=groups.computeIfAbsent(id,key->new ArrayList<>());
                var b=new Box(x,y,z,x+w,y+h,z+d);
                if (id<30) for (int i=group.size()-1;i>=0;i--) {
                    var merged=b.merge(group.get(i));
                    if (merged==null) continue;
                    b=merged;
                    group.remove(i);
                }
                group.add(b);
            });
            return groups.entrySet().stream().map(e->new Joint(e.getKey(),e.getValue().toArray(Box[]::new)))
                    .toArray(Joint[]::new);
        }
    }

    static void build(StellarMigrant mob,BodyBoxes out) {
        boolean young=mob.juvenile();
        var motion=motion(mob,1);
        var root=new Matrix4f().translation(0,young?.294f:2.8f,0)
                .rotateY((180-mob.getYRot())*Mth.DEG_TO_RAD).scale(young?.069f:.131f);
        motion.body(root);
        var pose=new Matrix4f();
        var joints=young?Shapes.YOUNG:mob.resting()?Shapes.REST:Shapes.ADULT;
        for (var joint:joints) {
            motion.animate(pose.set(root),joint.id);
            float skew=0;
            if (joint.id>=100 && !young) {
                // 竖帆先转后沿体轴缩短。移去 X 向在 Y 轴上的投影，将其计入各窄条的高度。
                float a=pose.m10(),b=pose.m11(),c=pose.m12();
                skew=(a*pose.m00()+b*pose.m01()+c*pose.m02())/(a*a+b*b+c*c);
                pose.m00(pose.m00()-a*skew).m01(pose.m01()-b*skew).m02(pose.m02()-c*skew);
            }
            for (var box:joint.boxes)
                out.box(pose,box.x,box.y+Math.min(skew*box.x,skew*box.X),box.z,
                        box.X,box.Y+Math.max(skew*box.x,skew*box.X),box.Z);
        }
    }
}
