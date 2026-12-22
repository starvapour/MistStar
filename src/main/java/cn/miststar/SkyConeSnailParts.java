package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.SkyConeSnailGeometry.*;

/** Two baked layers with identical transforms, so translucent crystals never obstruct the opaque eyes. */
public final class SkyConeSnailParts {
    private SkyConeSnailParts(){}
    public static LayerDefinition createLayer(boolean crystalOnly){
        var mesh=new MeshDefinition();
        var parents=new HashMap<String,PartDefinition>();parents.put("",mesh.getRoot());
        for(var s:SECTIONS){
            var cubes=CubeListBuilder.create();
            // 气囊按高度分层，俯冲时从锥壳接口向尾孔逐层收束
            if (!crystalOnly && s.id().equals("sac")) {
                var sac=parents.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.ZERO);
                var bands=new CubeListBuilder[28];
                for(int i=0;i<bands.length;i++) bands[i]=CubeListBuilder.create();
                for(var b:s.boxes()) for(int i=0;i<b.h();i++){
                    int index=14+(int)Math.floor(b.y()+i);
                    bands[index].texOffs(b.u(),b.v()+i).addBox(b.x(),b.y()+i,b.z(),b.w(),1,b.d());
                }
                for(int i=0;i<bands.length;i++) sac.addOrReplaceChild("band_"+i,bands[i],PartPose.ZERO);
                continue;
            }
            for(var b:s.boxes())if(b.material().equals("crystal")==crystalOnly){
                var d=inset(b.material());
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation((float)-d[0],(float)-d[1],(float)-d[2]));
            }
            var part=parents.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            parents.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,ATLAS,ATLAS);
    }
    public static ModelPart bakeOpaque(){return createLayer(false).bakeRoot();}
    public static ModelPart bakeCrystal(){return createLayer(true).bakeRoot();}
    public static RenderType crystalType(ResourceLocation entityTexture){
        return RenderType.entityTranslucent(entityTexture);
    }
    /** Apply the same pose to both roots, then render opaque before the crystal consumer. */
    public static void animate(ModelPart root,float age,float contraction,float floatAmount){
        root.xScale=root.yScale=root.zScale=SCALE;
        var parents=new HashMap<String,ModelPart>();parents.put("",root);
        for(var s:SECTIONS){
            var child=parents.get(s.parent()).getChild(s.id());
            Pose p=pose(s,age,contraction,floatAmount);
            child.setPos(p.x(),p.y(),p.z());child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.xScale=p.sx();child.yScale=p.sy();child.zScale=p.sz();child.visible=p.visible();
            parents.put(s.id(),child);
        }
    }
}
