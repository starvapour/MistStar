package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Client visual layer only. No entity registration, gameplay or gameplay effects. */
public final class SandSpongeParts {
    private SandSpongeParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var parts=new HashMap<String,PartDefinition>();
        parts.put("",mesh.getRoot());
        for (var s:SandSpongeGeometry.SECTIONS) {
            var cubes=CubeListBuilder.create();
            for (var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            // The top ring follows the moving folds. Each cup sits on its local highest box.
            for (int[] eye:new int[][]{{-4,-6},{3,-6},{7,-3},{7,2},{3,6},{-4,6},{-8,2},{-8,-3}}) {
                int x=eye[0],z=eye[1];
                if (Math.floorDiv(z+17,5)!=s.side()) continue;
                float localZ=z-s.z();
                float top=0;
                for (var b:s.boxes()) if (x+.5f>=b.x() && x+.5f<b.x()+b.w()
                        && localZ>=b.z() && localZ<b.z()+b.d()) top=Math.min(top,b.y());
                cubes.texOffs(0,96).addBox(x-.5f,top-.9f,localZ-.5f,2,2,2);
                cubes.texOffs(10,96).addBox(x,top-1.1f,localZ,1,1,1);
            }
            var part=parts.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            parts.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,SandSpongeGeometry.ATLAS,SandSpongeGeometry.ATLAS);
    }
    public static ModelPart bake() {
        var root=createLayer().bakeRoot();
        animate(root,0f,0f);
        return root;
    }
    /** Map local -Y up. Invoke after resetPose from the caller's visual render pass. */
    public static void animate(ModelPart root,float age,float creep) {
        root.xScale=root.yScale=root.zScale=SandSpongeGeometry.SCALE;
        var parts=new HashMap<String,ModelPart>();
        parts.put("",root);
        for (var s:SandSpongeGeometry.SECTIONS) {
            var part=parts.get(s.parent()).getChild(s.id());
            var p=SandSpongeGeometry.pose(s,age,creep);
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch(); part.yRot=p.yaw(); part.zRot=p.roll();
            part.xScale=p.sx(); part.yScale=p.sy(); part.zScale=p.sz(); part.visible=p.visible();
            parts.put(s.id(),part);
        }
    }
}
