package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Client-only visual pieces; no spawn, registry, AI, effect or real environment changes. */
public final class EclipseBeeParts {
    private EclipseBeeParts() {}
    public static LayerDefinition createBodyLayer(){return make(false);}
    public static LayerDefinition createWingLayer(){return make(true);}
    private static LayerDefinition make(boolean wingPass){
        var mesh=new MeshDefinition();
        var nodes=new HashMap<String,PartDefinition>();nodes.put("",mesh.getRoot());
        for(var s:EclipseBeeGeometry.SECTIONS){
            var builder=CubeListBuilder.create();
            if(s.kind().endsWith("wing")==wingPass)
                for(var b:s.boxes())
                    builder.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=nodes.get(s.parent()).addOrReplaceChild(s.id(),builder,PartPose.offset(s.x(),s.y(),s.z()));
            nodes.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,EclipseBeeGeometry.ATLAS,EclipseBeeGeometry.ATLAS);
    }
    public static ModelPart bakeBody(){var r=createBodyLayer().bakeRoot();animate(r,0,0);return r;}
    public static ModelPart bakeWings(){var r=createWingLayer().bakeRoot();animate(r,0,0);return r;}
    /** Call independently on both roots after pose reset. Render body opaque, membranes in a translucent pass. */
    public static void animate(ModelPart root,float age,float hover){
        root.xScale=root.yScale=root.zScale=EclipseBeeGeometry.SCALE;
        var nodes=new HashMap<String,ModelPart>();nodes.put("",root);
        for(var s:EclipseBeeGeometry.SECTIONS){
            var child=nodes.get(s.parent()).getChild(s.id());
            var p=EclipseBeeGeometry.pose(s,age,hover);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            nodes.put(s.id(),child);
        }
    }
}
