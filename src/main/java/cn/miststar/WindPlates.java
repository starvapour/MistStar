package cn.miststar;

import java.util.*;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static cn.miststar.WindTubeKnotGeometry.*;

final class WindPlates {
    // 交付的七组平片保留原管号、截面与外环锚点，旋转与管身共用
    record Plate(int duct,int station,int ring,Vec[] points) {}
    static final Plate[] PLATES={
        new Plate(0,10,5,new Vec[]{
            new Vec(-6.0517f,9.0399f,4.5981f),new Vec(-4.9419f,9.5482f,5.0155f),
            new Vec(-6.0517f,9.2699f,4.5981f),new Vec(-4.9419f,9.7782f,5.0155f),
            new Vec(-7.4758f,10.7059f,4.8965f),new Vec(-6.1039f,10.7059f,7.0306f),
            new Vec(-7.4758f,11.0259f,4.8965f),new Vec(-6.1039f,11.0259f,7.0306f),
            new Vec(-10.6803f,12.42f,5.3208f),new Vec(-8.5643f,12.42f,8.6123f),
            new Vec(-10.6803f,12.9f,5.3208f),new Vec(-8.5643f,12.9f,8.6123f),
            new Vec(-12.0218f,12.42f,6.2854f),new Vec(-9.8593f,12.42f,9.6493f),
            new Vec(-12.0218f,12.9f,6.2854f),new Vec(-9.8593f,12.9f,9.6493f),
            new Vec(-12.3266f,12.42f,8.0303f),new Vec(-10.8966f,12.42f,10.2548f),
            new Vec(-12.3266f,12.9f,8.0303f),new Vec(-10.8966f,12.9f,10.2548f),
        }),
        new Plate(2,9,4,new Vec[]{
            new Vec(5.5311f,5.4171f,9.1457f),new Vec(5.2814f,6.062f,8.039f),
            new Vec(5.5311f,5.6471f,9.1457f),new Vec(5.2814f,6.292f,8.039f),
            new Vec(6.3796f,8.6101f,10.3246f),new Vec(7.6695f,8.6101f,8.1059f),
            new Vec(6.3796f,8.9301f,10.3246f),new Vec(7.6695f,8.9301f,8.1059f),
            new Vec(8.2086f,12.42f,12.9982f),new Vec(10.1982f,12.42f,9.5761f),
            new Vec(8.2086f,12.9f,12.9982f),new Vec(10.1982f,12.9f,9.5761f),
            new Vec(9.6788f,12.42f,13.7523f),new Vec(11.7121f,12.42f,10.255f),
            new Vec(9.6788f,12.9f,13.7523f),new Vec(11.7121f,12.9f,10.255f),
            new Vec(11.3787f,12.42f,13.216f),new Vec(12.7233f,12.42f,10.9032f),
            new Vec(11.3787f,12.9f,13.216f),new Vec(12.7233f,12.9f,10.9032f),
        }),
        new Plate(2,14,3,new Vec[]{
            new Vec(-0.9278f,9.4917f,-6.2649f),new Vec(-1.3847f,8.624f,-7.0319f),
            new Vec(-0.9278f,9.7217f,-6.2649f),new Vec(-1.3847f,8.854f,-7.0319f),
            new Vec(-0.5729f,10.553f,-8.4483f),new Vec(-2.9595f,10.553f,-7.9014f),
            new Vec(-0.5729f,10.873f,-8.4483f),new Vec(-2.9595f,10.873f,-7.9014f),
            new Vec(0.1118f,12.42f,-11.406f),new Vec(-3.5693f,12.42f,-10.5624f),
            new Vec(0.1118f,12.9f,-11.406f),new Vec(-3.5693f,12.9f,-10.5624f),
            new Vec(-0.3131f,12.42f,-12.8886f),new Vec(-4.0751f,12.42f,-12.0264f),
            new Vec(-0.3131f,12.9f,-12.8886f),new Vec(-4.0751f,12.9f,-12.0264f),
            new Vec(-1.789f,12.42f,-13.6994f),new Vec(-4.2768f,12.42f,-13.1293f),
            new Vec(-1.789f,12.9f,-13.6994f),new Vec(-4.2768f,12.9f,-13.1293f),
        }),
        new Plate(1,4,6,new Vec[]{
            new Vec(12.501f,-3.9286f,2.9328f),new Vec(12.718f,-4.0726f,1.9311f),
            new Vec(12.501f,-3.7286f,2.9328f),new Vec(12.718f,-3.8726f,1.9311f),
            new Vec(13.4602f,-3.533f,3.397f),new Vec(13.8316f,-3.313f,1.3957f),
            new Vec(13.4602f,-3.233f,3.397f),new Vec(13.8316f,-3.013f,1.3957f),
            new Vec(14.9459f,-3.763f,4.7956f),new Vec(15.5187f,-3.543f,1.7088f),
            new Vec(14.9459f,-3.323f,4.7956f),new Vec(15.5187f,-3.103f,1.7088f),
            new Vec(15.9103f,-4.123f,4.9043f),new Vec(16.4957f,-3.903f,1.7497f),
            new Vec(15.9103f,-3.733f,4.9043f),new Vec(16.4957f,-3.513f,1.7497f),
            new Vec(16.7932f,-4.363f,4.005f),new Vec(17.1803f,-4.363f,1.9188f),
            new Vec(16.7932f,-4.123f,4.005f),new Vec(17.1803f,-4.123f,1.9188f),
        }),
        new Plate(1,14,5,new Vec[]{
            new Vec(-14.2692f,1.5328f,1.5468f),new Vec(-13.9794f,1.5676f,2.6177f),
            new Vec(-14.2692f,1.7328f,1.5468f),new Vec(-13.9794f,1.7676f,2.6177f),
            new Vec(-14.9589f,2.2608f,1.0181f),new Vec(-15.4418f,2.4808f,3.1471f),
            new Vec(-14.9589f,2.5608f,1.0181f),new Vec(-15.4418f,2.7808f,3.1471f),
            new Vec(-16.4466f,2.0308f,-0.5333f),new Vec(-17.1914f,2.2508f,2.7503f),
            new Vec(-16.4466f,2.4708f,-0.5333f),new Vec(-17.1914f,2.6908f,2.7503f),
            new Vec(-17.4499f,1.6708f,-0.685f),new Vec(-18.211f,1.8908f,2.6707f),
            new Vec(-17.4499f,2.0608f,-0.685f),new Vec(-18.211f,2.2808f,2.6707f),
            new Vec(-18.4157f,1.4308f,0.2455f),new Vec(-18.919f,1.4308f,2.4647f),
            new Vec(-18.4157f,1.6708f,0.2455f),new Vec(-18.919f,1.6708f,2.4647f),
        }),
        new Plate(2,5,3,new Vec[]{
            new Vec(1.504f,-6.6927f,12.9491f),new Vec(2.1617f,-5.9471f,13.2866f),
            new Vec(1.504f,-6.4927f,12.9491f),new Vec(2.1617f,-5.7471f,13.2866f),
            new Vec(1.0036f,-5.8975f,14.0038f),new Vec(3.0681f,-5.6775f,14.0451f),
            new Vec(1.0036f,-5.5975f,14.0038f),new Vec(3.0681f,-5.3775f,14.0451f),
            new Vec(-0.1466f,-6.1275f,15.5021f),new Vec(3.0377f,-5.9075f,15.5658f),
            new Vec(-0.1466f,-5.6875f,15.5021f),new Vec(3.0377f,-5.4675f,15.5658f),
            new Vec(-0.0938f,-6.4875f,16.3613f),new Vec(3.1605f,-6.2675f,16.4264f),
            new Vec(-0.0938f,-6.0975f,16.3613f),new Vec(3.1605f,-5.8775f,16.4264f),
            new Vec(0.954f,-6.7275f,17.0064f),new Vec(3.1061f,-6.7275f,17.0495f),
            new Vec(0.954f,-6.4875f,17.0064f),new Vec(3.1061f,-6.4875f,17.0495f),
        }),
        new Plate(0,4,2,new Vec[]{
            new Vec(-5.801f,-10.3564f,-3.9086f),new Vec(-6.7207f,-9.9353f,-3.7774f),
            new Vec(-5.801f,-10.1564f,-3.9086f),new Vec(-6.7207f,-9.7353f,-3.7774f),
            new Vec(-6.1784f,-9.5489f,-5.004f),new Vec(-7.7507f,-9.3289f,-3.7584f),
            new Vec(-6.1784f,-9.2489f,-5.004f),new Vec(-7.7507f,-9.0289f,-3.7584f),
            new Vec(-6.2216f,-9.7789f,-6.8107f),new Vec(-8.6468f,-9.5589f,-4.8894f),
            new Vec(-6.2216f,-9.3389f,-6.8107f),new Vec(-8.6468f,-9.1189f,-4.8894f),
            new Vec(-6.7804f,-10.1389f,-7.4065f),new Vec(-9.2589f,-9.9189f,-5.443f),
            new Vec(-6.7804f,-9.7489f,-7.4065f),new Vec(-9.2589f,-9.5289f,-5.443f),
            new Vec(-7.9555f,-10.3789f,-7.2308f),new Vec(-9.5945f,-10.3789f,-5.9324f),
            new Vec(-7.9555f,-10.1389f,-7.2308f),new Vec(-9.5945f,-10.1389f,-5.9324f),
        }),
    };

    static final List<Quad> FACES=faces();
    private static List<Quad> faces() {
        var result=new ArrayList<Quad>();
        for (var plate:PLATES) {
            var v=plate.points();
            for (int i=0;i<16;i+=4) {
                int k=plate.duct();
                result.add(new Quad(v[i],v[i+1],v[i+5],v[i+4],0,i*8,128,32,k,0));
                result.add(new Quad(v[i+2],v[i+6],v[i+7],v[i+3],0,i*8,128,32,k,1));
                result.add(new Quad(v[i],v[i+4],v[i+6],v[i+2],0,112,128,16,k,2));
                result.add(new Quad(v[i+1],v[i+3],v[i+7],v[i+5],0,112,128,16,k,2));
            }
            result.add(new Quad(v[0],v[2],v[3],v[1],0,112,128,16,plate.duct(),2));
            result.add(new Quad(v[16],v[17],v[19],v[18],0,112,128,16,plate.duct(),2));
        }
        return List.copyOf(result);
    }

    private static final List<Vec[]> OUTLINE=DUCTS.stream().map(g->java.util.stream.Stream.concat(MESH.stream(),FACES.stream())
            .filter(f->f.duct()==g.index()).flatMap(f->java.util.stream.Stream.of(f.a(),f.b(),f.c(),f.d()))
            .distinct().toArray(Vec[]::new)).toList();

    // 将竖直向下的方向转回各管局部坐标，逐点投影时不再创建临时顶点
    static float support(Quaternionf rotation,float age,float sway) {
        var down=rotation.transformInverse(new Vector3f(0,-1,0));
        down.y=-down.y;
        var local=new Vector3f();
        var turn=new Quaternionf();
        float bottom=0;
        for (var duct:DUCTS) {
            var pose=pose(duct.index(),age,sway);
            var p=pose.pivot();
            turn.rotationZYX(pose.roll(),pose.yaw(),pose.pitch()).transformInverse(down,local);
            float offset=(down.x-local.x)*p.x()+(down.y-local.y)*p.y()+(down.z-local.z)*p.z();
            for (var v:OUTLINE.get(duct.index()))
                bottom=Math.max(bottom,offset+local.x*v.x()+local.y*v.y()+local.z*v.z());
        }
        return bottom*SCALE/16;
    }
}
