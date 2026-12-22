package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// 模型坐标的 Y 向下，喙朝 -Z，关节和方体共用同一像素单位
abstract class RaptorRig {
    record Box(int u,int v,float x,float y,float z,int w,int h,int d) {}
    interface Part { Box[] boxes(); }

    final Part[] parts;
    final Matrix4f[] transforms;
    final float scale;

    RaptorRig(Part[] parts,float scale) {
        this.parts=parts;
        this.scale=scale;
        transforms=new Matrix4f[parts.length];
        for (int i=0;i<parts.length;i++) transforms[i]=new Matrix4f();
    }

    final Matrix4f at(Enum<?> joint) { return transforms[joint.ordinal()]; }

    // 专服可直接核对每个关节变换后的外廓，无需加载客户端 ModelPart
    record Snapshot(List<Vector3f> positions) {}

    final Snapshot snapshot() {
        var points=new ArrayList<Vector3f>();
        for (int i=0;i<parts.length;i++) {
            for (Box box:parts[i].boxes()) {
                for (int corner=0;corner<8;corner++) {
                    var p=new Vector3f(box.x+(corner&1)*box.w,box.y+((corner>>1)&1)*box.h,box.z+(corner>>2)*box.d);
                    points.add(transforms[i].transformPosition(p).mul(-1,-1,1));
                }
            }
        }
        return new Snapshot(points);
    }
}
