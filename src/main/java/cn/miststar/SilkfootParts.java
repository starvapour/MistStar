package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.SilkfootGeometry.*;

/** Client-only skeletal detail. A weak alpha mask is an overlay, not a dynamic/world light source. */
public final class SilkfootParts {
    private SilkfootParts(){}
    public static LayerDefinition createLayer(){
        var mesh=new MeshDefinition();
        var parents=new HashMap<String,PartDefinition>();parents.put("",mesh.getRoot());
        for(var s:SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                var d=inset(b.material());
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation((float)-d[0],(float)-d[1],(float)-d[2]));
            }
            var part=parents.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            parents.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,ATLAS,ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();return root;
    }
    public static RenderType weakGlowType(ResourceLocation weakMaskTexture){return RenderType.entityTranslucent(weakMaskTexture);}
    /** Caller supplies a consumer for the low-alpha emissive mask PNG. No extra world-light or particle calls. */
    public static void drawWeakGlow(ModelPart root,PoseStack pose,VertexConsumer masked,int overlay,boolean showGlow){
        if(showGlow)root.render(pose,masked,LightTexture.FULL_BRIGHT,overlay);
    }
    public static void animate(ModelPart root,ModelPart[] joints,float age,float extrude){
        root.xScale=root.yScale=root.zScale=SCALE;
        int index=0;
        for(var s:SECTIONS){
            var child=joints[index++];
            Pose p=pose(s,age,extrude);
            child.setPos(p.x(),p.y(),p.z());child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.xScale=p.sx();child.yScale=p.sy();child.zScale=p.sz();child.visible=p.visible();
        }
    }
}
