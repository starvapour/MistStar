package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class IceBurrowerParts {
    private IceBurrowerParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:IceBurrowerGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                var mapped=cubes.texOffs(b.u(),b.v());
                if(b.material().equals("filament")) mapped.addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(-IceBurrowerGeometry.FILAMENT_INSET,-IceBurrowerGeometry.FILAMENT_INSET,0));
                else mapped.addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            }
            if (s.id().equals("head")) {
                var face=s.boxes().get(2);
                cubes.texOffs(face.u(),face.v()).addBox(-1,-1,-12,2,2,4);
                cubes.texOffs(face.u(),face.v()).addBox(-.5f,-.5f,-15,1,1,4);
            }
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        var hair=IceBurrowerGeometry.SECTIONS.get(2).boxes().getFirst();
        for (int i=0;i<6;i++) {
            var row=CubeListBuilder.create();
            for (int side:new int[]{-1,1}) {
                for (int k=0;k<3;k++) {
                    float x=side*(4.38f-k*.7f)-.5f;
                    row.texOffs(hair.u(),hair.v()).addBox(x,-2.2f-k*.92f,-.5f,1,1,2,new CubeDeformation(-.23f,-.23f,0));
                }
            }
            map.get("body").addOrReplaceChild("cilia"+i,row,PartPose.offset(0,0,-5+i*2));
        }
        return LayerDefinition.create(mesh,IceBurrowerGeometry.ATLAS,IceBurrowerGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,0);
        return root;
    }
    /** Local +Y down. Preview-only swimming pose, no fluid, AI, world movement or ice interaction. */
    public static void animate(ModelPart root,float age,float stroke,float effort) {
        root.xScale=root.yScale=root.zScale=IceBurrowerGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:IceBurrowerGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=IceBurrowerGeometry.pose(s,age,stroke,effort);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
