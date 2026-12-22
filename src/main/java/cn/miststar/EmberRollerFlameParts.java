package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;

import java.util.HashMap;
import static cn.miststar.EmberRollerFlameGeometry.*;

/** Client-only, optional. No renderer, layer, key, entity or game behavior is registered. */
public final class EmberRollerFlameParts {
    private EmberRollerFlameParts(){}
    public static final String TAIL_TEXTURE="miststar:textures/entity/ember_roller_tail_flame.png";
    public static final String MANTLE_TEXTURE="miststar:textures/entity/ember_roller_mantle_flame.png";

    public static LayerDefinition createLayer(Mode mode){
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>();
        map.put("",mesh.getRoot());
        for(var s:EmberRollerGeometry.SECTIONS)
            map.put(s.id(),map.get(s.parent()).addOrReplaceChild(s.id(),CubeListBuilder.create(),PartPose.offset(s.x(),s.y(),s.z())));
        for(var s:EFFECTS)if(s.mode()==mode){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            map.put(s.id(),map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z())));
        }
        return LayerDefinition.create(mesh,ATLAS,ATLAS);
    }
    private static void apply(ModelPart part,Pose p,float ground){
        part.setPos(p.x(),p.y()+ground,p.z());
        part.xRot=p.pitch();part.yRot=p.yaw();part.zRot=p.roll();
        part.xScale=p.sx();part.yScale=p.sy();part.zScale=p.sz();
        part.visible=p.visible();
    }
    /** Normal body must be rendered separately with its incoming game light. */
    public static void pose(ModelPart base,ModelPart tail,ModelPart mantle,
                            float age,float curl,Mode mode,float amount,float fan){
        float g=groundOffset(age,curl,mode,amount,fan);
        applySkeleton(base,age,curl,mode,amount,fan,g);
        if(tail!=null)poseOverlay(tail,Mode.TAIL,age,curl,mode,amount,fan,g);
        if(mantle!=null)poseOverlay(mantle,Mode.MANTLE,age,curl,mode,amount,fan,g);
    }
    private static HashMap<String,ModelPart> applySkeleton(ModelPart root,float age,float curl,Mode mode,float amount,float fan,float ground){
        root.xScale=root.yScale=root.zScale=EmberRollerGeometry.SCALE;
        var map=new HashMap<String,ModelPart>();
        map.put("",root);
        for(var s:EmberRollerGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            apply(child,bodyPose(s,age,curl,mode,amount,fan),s.parent().isEmpty()?ground:0);
            map.put(s.id(),child);
        }
        return map;
    }
    private static void poseOverlay(ModelPart root,Mode material,float age,float curl,Mode mode,float amount,float fan,float g){
        var map=applySkeleton(root,age,curl,mode,amount,fan,g);
        for(var s:EFFECTS)if(s.mode()==material){
            var part=map.get(s.parent()).getChild(s.id());
            apply(part,effectPose(s,age,mode,amount),0);
            map.put(s.id(),part);
        }
    }
    /** Pass an alpha-capable vertex consumer for the matching effect texture. */
    public static void renderOverlay(ModelPart overlay,PoseStack stack,VertexConsumer consumer,int packedOverlay){
        overlay.render(stack,consumer,LightTexture.FULL_BRIGHT,packedOverlay);
    }
}
