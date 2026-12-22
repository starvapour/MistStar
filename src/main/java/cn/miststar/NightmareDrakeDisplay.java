package cn.miststar;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Client model with the same hierarchical joint transforms used by the server. */
public final class NightmareDrakeDisplay {
    private static final NightmareDrakeGeometry GEO = new NightmareDrakeGeometry();
    public static LayerDefinition layer(){
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        parts.put("",mesh.getRoot());
        for(var n:GEO.bones()){
            CubeListBuilder builder=CubeListBuilder.create();
            for(var b:n.boxes())builder.texOffs(b.u(),b.v()).addBox(
                    (float)b.x(),(float)b.y(),(float)b.z(),b.w(),b.h(),b.d());
            parts.put(n.name(),parts.get(n.parent()).addOrReplaceChild(n.name(),builder,
                    PartPose.offset((float)(n.x()*4),(float)(n.y()*4),(float)(n.z()*4))));
        }
        return LayerDefinition.create(mesh,NightmareDrakeGeometry.W,NightmareDrakeGeometry.H);
    }
    private final Map<String, ModelPart> parts = new HashMap<>();
    public NightmareDrakeDisplay(ModelPart bakedRoot){
        parts.put("",bakedRoot);
        for(var n:GEO.bones())parts.put(n.name(),parts.get(n.parent()).getChild(n.name()));
    }
    public void pose(double cycle,double charge){
        for(var n:GEO.bones()){
            var a=NightmareDrakeGeometry.pose(n,cycle,charge);
            parts.get(n.name()).setRotation((float)a.pitch(),(float)a.yaw(),(float)a.roll());
        }
    }
}
