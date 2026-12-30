package cn.miststar;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

// 按世界中的姿态判定，不使用图鉴摆姿、海床探测或客户端纹理。
final class PelagicBody {
    private PelagicBody() {}

    // 两种鱼的局部模型均以像素为单位，Y 向下，吻端朝 -Z。
    private static Matrix4f fish(float height,float yaw,float scale) {
        float s=scale/16;
        return new Matrix4f().translation(0,height*.5f,0).rotateY((float)Math.toRadians(180-yaw)).scale(-s,-s,s);
    }

    static void build(Conetooth mob,BodyBoxes out) {
        float phase=GiantBody.cycle(mob,32)*(Mth.TWO_PI/32);
        float speed=Mth.clamp((float)mob.getDeltaMovement().length()*4,0,1);
        float stroke=1+.4f*speed;
        var root=fish(mob.getBbHeight(),mob.getYRot(),mob.getScale()).rotateY(.018f*stroke*Mth.sin(phase));
        // ConetoothCaveFishGeometry 由客户端 ModelPart 烘焙。按同一组关节坐标分开吻部与下颚。
        out.box(root,-18,-12,-15,18,11,19);
        out.box(root,-14,-14,-12,14,-12,15);
        out.box(root,-16,-10,-39,16,10,-15);
        out.box(root,-13,-8,-56,13,0,-39);
        out.box(root,-10,-6,-62,10,0,-56);
        out.box(root,-11,-.4,-55,11,.6,-39);
        out.box(root,-10,0,-44,10,5,-39);
        for (double x=-9.5;x<7;x+=4) {
            out.box(root,x,-.1,-61,x+3,2.9,-58);
            out.box(root,x+1,2.9,-60,x+2,4.9,-59);
        }
        var part=new Matrix4f(root).translate(0,4,-37).rotateX(.11f+.045f*Mth.sin(phase-.8f)+.08f*speed);
        out.box(part,-12,0,-18,12,5,1);
        out.box(part,-10,0,-23,10,4,-18);
        out.box(part,-11,-.8,-18,11,.2,-2);
        for (int s=-1;s<=1;s+=2) for (int z=-16;z<=-4;z+=6) {
            double x=8*s;
            out.box(part,x-1.5,-2.6,z,x+1.5,.4,z+3);
            out.box(part,x-.5,-3.6,z+1,x+.5,-2.6,z+2);
        }
        part.set(root).translate(0,-12,1).rotateX(.16f);
        out.box(part,-2,-6,0,2,1,18);
        out.box(part,-1,-10,5,1,-6,15);
        for (int s=-1;s<=1;s+=2) {
            // 在右侧局部坐标中构造鳃、侧齿和胸鳍，沿中心面反射到左侧。
            part.set(root).scale(s,1,1);
            out.box(part,14.5,-6,-38,16.5,2,-28);
            out.box(part,14,-8,-38,17,-5,-24);
            out.box(part,15.6,-9,-25,18.6,6,-18);
            for (int i=0;i<3;i++) {
                int z=-16+i*4;
                out.box(part,17,-8+i,z,19,8-i,z+3);
                z=-56+i*6;
                out.box(part,9.5,-.2,z,12.5,2.8,z+3);
                out.box(part,10.5,2.8,z+1,11.5,4.8,z+2);
            }
            part.translate(16,4,-10).rotateZ(.3f+.14f*Mth.cos(phase)).rotateY(-.32f-.08f*Mth.sin(phase)-.18f*speed);
            out.box(part,0,-1,-1,12,2,15);
            out.box(part,11,-.5,4,19,1.5,16);
            out.box(part,18,0,9,21,1,18);
        }
        // 尾柄、尾叉沿父节逐级摆动，上下两片尾鳍之间保持净空。
        part.set(root).translate(0,0,17).rotateY(.10f*stroke*Mth.sin(phase-.65f));
        out.box(part,-13,-10,0,13,9,22);
        out.box(part,-8,-7,22,8,6,37);
        out.box(part,-1,5,25,1,9,34);
        part.translate(0,0,35).rotateY(.14f*stroke*Mth.sin(phase-1.25f));
        out.box(part,-5,-4,0,5,4,16);
        part.translate(0,0,14).rotateY(.2f*stroke*Mth.sin(phase-2.1f));
        out.box(part,-3,-5,0,3,5,9);
        root.set(part).translate(0,-2,3).rotateX(.72f);
        out.box(root,-2,-5,-1,2,5,14);
        out.box(root,-1,-4,14,1,2,21);
        part.translate(0,2,3).rotateX(-.68f);
        out.box(part,-2,-4,-1,2,4,13);
        out.box(part,-1,-2,13,1,2,18);
    }

    // 环鱼的动作以 48 刻为一周，双环的收缩波每半周重复。只存关节姿态和实环的短弧段。
    private static final class RingRig {
        static final int PERIOD=RingfishGeometry.CYCLE;
        static final Matrix4f[][] PARTS=new Matrix4f[PERIOD][RingfishGeometry.SECTIONS.size()];
        static final float[][] RINGS=new float[PERIOD/2+PERIOD/8][];

        static {
            var parents=new java.util.HashMap<String,Matrix4f>();
            parents.put("",new Matrix4f());
            for (int t=0;t<PERIOD;t++) {
                int i=0;
                for (var s:RingfishGeometry.SECTIONS) {
                    var local=RingfishGeometry.pose(s,t,.75f);
                    var frame=new Matrix4f(parents.get(s.parent())).translate(local.x(),local.y(),local.z())
                            .rotateZYX(local.roll(),local.yaw(),local.pitch());
                    parents.put(s.id(),frame);
                    PARTS[t][i++]=frame;
                }
            }
            for (int i=0;i<RINGS.length;i++) {
                boolean active=i>=PERIOD/2;
                float age=active?(i-PERIOD/2)*4:i;
                float[] bounds=new float[RingfishGeometry.RINGS.size()*RingfishGeometry.MAJOR*6];
                for (int k=0;k<bounds.length;k++) bounds[k]=k%6<3?Float.POSITIVE_INFINITY:Float.NEGATIVE_INFINITY;
                for (var q:RingfishGeometry.rings(age,active?1:.2f,false)) {
                    int offset=(q.index()*RingfishGeometry.MAJOR+q.arc())*6;
                    // 每个截面的下一条边会由下一片提供。发光层不增加命中范围。
                    include(bounds,offset,q.a());
                    include(bounds,offset,q.b());
                }
                RINGS[i]=bounds;
            }
        }

        private static void include(float[] v,int i,RingfishGeometry.Vec p) {
            v[i]=Math.min(v[i],p.x());
            v[i+1]=Math.min(v[i+1],p.y());
            v[i+2]=Math.min(v[i+2],p.z());
            v[i+3]=Math.max(v[i+3],p.x());
            v[i+4]=Math.max(v[i+4],p.y());
            v[i+5]=Math.max(v[i+5],p.z());
        }
    }

    static void build(Ringfish mob,BodyBoxes out) {
        int age=GiantBody.cycle(mob,RingRig.PERIOD);
        var world=fish(mob.getBbHeight(),mob.getYRot(),RingfishGeometry.SCALE);
        var part=new Matrix4f();
        for (int i=0;i<RingfishGeometry.SECTIONS.size();i++) {
            world.mul(RingRig.PARTS[age][i],part);
            for (var b:RingfishGeometry.SECTIONS.get(i).boxes())
                out.box(part,b.x(),b.y(),b.z(),b.x()+b.w(),b.y()+b.h(),b.z()+b.d());
        }
        int index=mob.contracting()?RingRig.PERIOD/2+age%(RingRig.PERIOD/8):age%(RingRig.PERIOD/2);
        float[] v=RingRig.RINGS[index];
        for (int i=0;i<v.length;i+=6) out.box(world,v[i],v[i+1],v[i+2],v[i+3],v[i+4],v[i+5]);
    }

    static void build(CavitationEel eel,BodyBoxes out) {
        boolean burst=eel.mode()==CavitationEel.BURST;
        boolean glide=eel.mode()==CavitationEel.GLIDE;
        float tilt=(float)Math.toRadians(-eel.getXRot());
        var body=CavitationEelGeometry.pose(eel.tickCount*.24f,glide?1:burst?0:.22f,burst?1:glide?.65f:0,tilt,false);
        var world=new Matrix4f().translation(0,eel.getBbHeight()*.5f,0)
                .rotateY((float)Math.toRadians(180-eel.getYRot())).scale((float)CavitationEelGeometry.UNIT);
        var axes=new Matrix4f();
        var pose=new Matrix4f();
        // 鳗鱼的头、躯干、冠脊和鳍各自有局部轴。直接取绘制用的轴，保留弯折处的空隙。
        for (var part:body) {
            var x=part.x();
            var y=part.y();
            var z=part.z();
            var c=part.center();
            axes.set((float)x.x(),(float)x.y(),(float)x.z(),0,
                    (float)y.x(),(float)y.y(),(float)y.z(),0,
                    (float)z.x(),(float)z.y(),(float)z.z(),0,
                    (float)c.x(),(float)c.y(),(float)c.z(),1);
            world.mul(axes,pose);
            double w=part.w()*.5,h=part.h()*.5,d=part.d()*.5;
            out.box(pose,-w,-h,-d,w,h,d);
        }
    }

    // 与 StormBellRenderer 的外套膜、伞缘、冠球截面一致，保留伞下两侧的开口。
    private static final float[][] RINGS={
            {1.15f,1.65f,1.22f},{1.65f,2.23f,1.75f},{2.23f,3.92f,2.17f},
            {3.92f,4.97f,1.93f},{4.8f,5.74f,1.36f},
            {4.55f,4.86f,4.19f},{4.86f,5.36f,4.04f},{5.36f,6.01f,3.64f},
            {6.01f,6.6f,3.13f},{6.6f,7.03f,2.47f},{7.03f,7.25f,1.65f},
            {7.2f,7.67f,1.15f},{7.67f,8.08f,1.53f},{8.08f,9.33f,1.81f},
            {9.33f,9.88f,1.57f},{9.88f,10.32f,1.2f},{10.32f,10.58f,.74f}
    };

    static void build(StormBell bell,BodyBoxes out) {
        float phase=(float)(bell.tickCount*Mth.TWO_PI/(BellCrownDrifterGeometry.STUDY_CYCLE*20));
        float up=bell.lift(0);
        // 伞体只上下漂动和左右摇摆，游动朝向不改变腕足的世界方位。
        var pose=new Matrix4f().translation(0,.15f*Mth.sin(phase),0).rotateZ(.026f*Mth.sin(phase+.45f));
        for (var ring:RINGS) {
            float low=ring[0],high=ring[1],radius=ring[2];
            int count=low==8.08f?1:radius>3?7:3;
            float step=2*radius/count;
            for (int j=0;j<count;j++) {
                float z=-radius+step*(j+.5f);
                float x=radius*(float)Math.sqrt(1-z*z/(radius*radius));
                float half=count==1?radius*.84f:step*.5f;
                if (low<5.36f && radius>3 && Math.abs(z)<2.9f) {
                    out.box(pose,-x,low,z-half,-2.4f,high,z+half);
                    out.box(pose,2.4f,low,z-half,x,high,z+half);
                } else out.box(pose,-x,low,z-half,x,high,z+half);
            }
        }
        for (int row=0;row<2;row++) for (int k=0;k<8+row;k++) {
            float a=Mth.TWO_PI*k/(8+row)+.18f+row*.31f;
            eye(out,pose,2.11f*Mth.cos(a),2.68f+.89f*row,2.11f*Mth.sin(a),a);
        }
        // 只跟随七条实体彩腕。十一条向海床延伸的发光细丝不参与受击。
        var joint=new Matrix4f();
        for (int i=0;i<7;i++) {
            float a=Mth.TWO_PI*i/7,cos=Mth.cos(a),sin=Mth.sin(a);
            float x=cos*1.62f,z=sin*1.62f,y=2.74f;
            for (int k=1;k<=9;k++) {
                float f=k/9f;
                float shift=f*Mth.sin(phase+i+k*.5f)*.29f*(1-up);
                float r=1.62f+f*(2.34f+1.24f*up)+up*1.7f*Mth.sin(f*Mth.PI);
                float nx=r*cos-shift*sin,nz=r*sin+shift*cos;
                float ny=Mth.lerp(up,2.74f-f*(1.82f+.31f*Mth.sin(phase+i)),2.74f+f*f*9.7f);
                float dx=nx-x,dy=ny-y,dz=nz-z;
                float h=Mth.sqrt(dx*dx+dz*dz),w=.35f-.23f*f;
                joint.set(pose).translate(x,y,z).rotateY((float)Math.atan2(dx,dz)).rotateX((float)Math.atan2(h,dy));
                out.box(joint,-w*.5f,-w*.22f,-w*.5f,w*.5f,Mth.sqrt(h*h+dy*dy)+w*.22f,w*.5f);
                x=nx;
                y=ny;
                z=nz;
            }
            if (i==0 || i==2 || i==5) eye(out,pose,x,y,z,a);
        }
    }

    private static void eye(BodyBoxes out,Matrix4f pose,float x,float y,float z,float a) {
        float cos=Mth.cos(a),sin=Mth.sin(a);
        out.box(pose,x-.18f,y,z-.18f,x+.18f,y+.32f,z+.18f);
        float u=x+.15f*cos,v=z+.15f*sin;
        out.box(pose,u-.12f,y+.034f,v-.12f,u+.12f,y+.274f,v+.12f);
        u=x+.244f*cos;
        v=z+.244f*sin;
        out.box(pose,u-.07f,y+.09f,v-.07f,u+.07f,y+.23f,v+.07f);
    }
}
