package cn.miststar.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

/** Unregistered client layer. Caller owns the baked root, transform, render and texture. */
public final class ShiftingHoundParts {
    private ShiftingHoundParts(){}
    public static LayerDefinition createLayer(){
        var mesh=new MeshDefinition();
        for(var p:ShiftingHoundGeometry.pose(0,false)){
            var c=CubeListBuilder.create().texOffs(p.u(),p.v())
                .addBox(-p.w()/2f,-p.h()/2f,-p.d()/2f,p.w(),p.h(),p.d());
            mesh.getRoot().addOrReplaceChild(p.id(),c,
                PartPose.offset((float)p.x(),24-(float)p.y(),(float)p.z()));
        }
        return LayerDefinition.create(mesh,ShiftingHoundGeometry.RES,ShiftingHoundGeometry.RES);
    }
    /** Caller passes its own smooth presentation time, in ticks. */
    public static void present(ModelPart root,double ticks,boolean accent){
        for(var p:ShiftingHoundGeometry.pose(ticks/80.0,accent))
            root.getChild(p.id()).setPos((float)p.x(),24-(float)p.y(),(float)p.z());
    }
}
