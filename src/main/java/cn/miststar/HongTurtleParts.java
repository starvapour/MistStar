package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

/** Client-only model parts. No registry, effects, items, behavior or entity state. */
public final class HongTurtleParts {
    private HongTurtleParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        for(var s:HongTurtleGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()) cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            mesh.getRoot().addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
        }
        return LayerDefinition.create(mesh,HongTurtleGeometry.ATLAS,HongTurtleGeometry.ATLAS);
    }
    public static ModelPart bake() {
        var root=createLayer().bakeRoot();
        animate(root,0,0,0,0);
        return root;
    }
    /** Call after the owner's pose reset. Idle foot plane is local y=24. */
    public static void animate(ModelPart root,float ageInTicks,float swim,float stride,float speed) {
        root.xScale=HongTurtleGeometry.SIDE_SCALE;
        root.yScale=root.zScale=HongTurtleGeometry.SCALE;
        root.y=24-11*HongTurtleGeometry.SCALE;
        for(var s:HongTurtleGeometry.SECTIONS){
            var p=HongTurtleGeometry.pose(s,ageInTicks,swim,stride,speed);
            var child=root.getChild(s.id());
            child.xRot=p.pitch(); child.yRot=p.yaw(); child.zRot=p.roll();
        }
    }
}
