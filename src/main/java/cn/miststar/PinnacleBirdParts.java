package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class PinnacleBirdParts {
    private PinnacleBirdParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:PinnacleBirdGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(3*s.x(),3*s.y(),3*s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,PinnacleBirdGeometry.ATLAS,PinnacleBirdGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,0,0);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. glide, reach and bank are visual blends, not movement or audio. */
    public static void animate(ModelPart root,float age,float glide,float reach,float bank) {
        root.xScale=root.yScale=root.zScale=PinnacleBirdGeometry.SCALE/3f;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:PinnacleBirdGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=PinnacleBirdGeometry.pose(s,age,glide,reach,bank);
            child.setPos(3*p.x(),3*p.y(),3*p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
