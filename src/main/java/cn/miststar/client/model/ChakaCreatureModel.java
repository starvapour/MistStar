package cn.miststar.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

/** Visual adapter only. Bake createBodyLayer(), pass its root to this class, render root normally. */
public final class ChakaCreatureModel {
    private final ModelPart display;
    public ChakaCreatureModel(ModelPart root){
        display=root.getChild("chaka_creature");
        display.xScale=display.yScale=display.zScale=ChakaCreatureGeometry.MODEL_SCALE;
    }
    private static PartPose transform(ChakaCreatureGeometry.Box b){
        return PartPose.offsetAndRotation((float)b.x(),(float)-b.y(),(float)b.z(),
                (float)-b.pitch(),(float)b.yaw(),(float)-b.roll());
    }
    public static LayerDefinition createBodyLayer(){
        MeshDefinition mesh=new MeshDefinition();
        PartDefinition base=mesh.getRoot().addOrReplaceChild("chaka_creature",
                CubeListBuilder.create(),PartPose.offset(0,24,0));
        for(var b:ChakaCreatureGeometry.pose(0,0,0,0)){
            base.addOrReplaceChild(b.id(),CubeListBuilder.create().texOffs(b.u(),b.v())
                .addBox(-b.w()*.5f,-b.h()*.5f,-b.d()*.5f,b.w(),b.h(),b.d()),transform(b));
        }
        return LayerDefinition.create(mesh,ChakaCreatureGeometry.ATLAS,ChakaCreatureGeometry.ATLAS);
    }
    public void update(double phase,double listen,double bloom,double cooling){
        update(phase,listen,bloom,cooling,2,0);
    }
    public void update(double phase,double listen,double bloom,double cooling,int count,double glide){
        for(var b:ChakaCreatureGeometry.pose(phase,listen,bloom,cooling,count,glide)){
            var part=display.getChild(b.id());
            part.loadPose(transform(b));
            part.xScale=b.span();
            part.visible=b.visible();
        }
    }
}
