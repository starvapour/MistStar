package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;
import cn.miststar.LongbodyTwistwormGeometry.Pass;

/** Three cosmetic draw passes. Paint CORE, optional node GLOW, then translucent SKIN. No world lighting. */
public final class LongbodyTwistwormParts {
    private LongbodyTwistwormParts() {}
    public enum Glow { OFF, ON }
    public static LayerDefinition createLayer(Pass pass){
        var mesh=new MeshDefinition();
        var parents=new HashMap<String,PartDefinition>();parents.put("",mesh.getRoot());
        for(var s:LongbodyTwistwormGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                if(!LongbodyTwistwormGeometry.inPass(b,pass))continue;
                float inflate=pass==Pass.GLOW?.18f:0;
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(inflate,inflate,inflate));
            }
            parents.put(s.id(),parents.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z())));
        }
        return LayerDefinition.create(mesh,LongbodyTwistwormGeometry.ATLAS,LongbodyTwistwormGeometry.ATLAS);
    }
    public static ModelPart bake(Pass pass){
        var root=createLayer(pass).bakeRoot();animate(root,pass,0,0,0,Glow.OFF);return root;
    }
    /** Set all parts at the same parameters across passes; GLOW is off unless explicitly enabled. */
    public static void animate(ModelPart root,Pass pass,float age,float wriggle,float withdraw,Glow glow){
        root.visible=pass!=Pass.GLOW||glow==Glow.ON;
        root.xScale=root.yScale=root.zScale=LongbodyTwistwormGeometry.SCALE;
        var parents=new HashMap<String,ModelPart>();parents.put("",root);
        for(var s:LongbodyTwistwormGeometry.SECTIONS){
            var child=parents.get(s.parent()).getChild(s.id());
            var p=LongbodyTwistwormGeometry.pose(s,age,wriggle,withdraw);
            child.setPos(p.x(),p.y(),p.z());child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.xScale=p.scaleX();child.yScale=p.scaleY();child.zScale=p.scaleZ();
            parents.put(s.id(),child);
        }
    }
}
