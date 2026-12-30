package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import static cn.miststar.ForestMouseGeometry.*;

// 与当前渲染器的成年模型同寿命。只保存关节引用和本次求解的高度行。
final class ForestMouseRig {
    private final ModelPart[] joints=new ModelPart[SECTIONS.size()+1];
    private final int[] parent=new int[joints.length];
    private final boolean[] paw=new boolean[joints.length],support=new boolean[joints.length];
    private final double[] height=new double[4*joints.length];

    ForestMouseRig(ModelPart root) {
        var indices=new HashMap<String,Integer>();
        indices.put("",0);
        joints[0]=root;
        height[1]=1;
        for (int i=1;i<joints.length;i++) {
            var section=SECTIONS.get(i-1);
            parent[i]=indices.get(section.parent());
            joints[i]=joints[parent[i]].getChild(section.id());
            indices.put(section.id(),i);
            paw[i]=section.id().endsWith("_paw");
            if (paw[i]) for (int p=i;p!=0;p=parent[p]) support[p]=true;
        }
    }

    void animate(float age,float walk,float sprint,boolean carry) {
        var root=joints[0];
        root.xScale=root.yScale=root.zScale=SCALE;
        double bottom=Double.NEGATIVE_INFINITY;
        for (int i=1;i<joints.length;i++) {
            var section=SECTIONS.get(i-1);
            var p=pose(section,age,walk,sprint,carry);
            var child=joints[i];
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();
            child.yRot=p.yaw();
            child.zRot=p.roll();
            child.visible=p.visible();
            if (!support[i]) continue;

            // 脚点只依赖变换矩阵的 Y 行。按原 combine 的乘加顺序沿父链传递。
            var m=matrix(p);
            int a=4*parent[i],b=4*i;
            for (int j=0;j<4;j++)
                height[b+j]=height[a]*m[j]+height[a+1]*m[4+j]+height[a+2]*m[8+j]+(j==3?height[a+3]:0);
            if (!paw[i]) continue;
            var boxes=section.boxes();
            for (int j=0;j<boxes.size();j++) {
                var v=boxes.get(j);
                double y=height[b+3]+height[b]*(v.x()+(height[b]>0?v.w():0))
                        +height[b+1]*(v.y()+(height[b+1]>0?v.h():0))
                        +height[b+2]*(v.z()+(height[b+2]>0?v.d():0));
                bottom=Math.max(bottom,y);
            }
        }
        float ground=(float)-bottom;
        for (int i=1;i<joints.length;i++) joints[i].y+=parent[i]==0?ground:0;
    }
}
