package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;


public final class WoodlandPlatedBeastParts {
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>();map.put("",mesh.getRoot());
        for(var s:WoodlandPlatedBeastGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()) cubes.texOffs(b.u(),b.v()).addBox(
                b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),new CubeDeformation(-b.ix(),-b.iy(),-b.iz()));
            var p=WoodlandPlatedBeastGeometry.pose(s,0f,0f,0f);
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,
                PartPose.offsetAndRotation(p.x(),p.y(),p.z(),p.pitch(),p.yaw(),p.roll()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,WoodlandPlatedBeastGeometry.ATLAS,WoodlandPlatedBeastGeometry.ATLAS);
    }
    final ModelPart root=createLayer().bakeRoot();
    final ModelPart pack,eyes;
    private final ModelPart[] links=new ModelPart[WoodlandPlatedBeastGeometry.SECTIONS.size()];
    WoodlandPlatedBeastParts(){
        root.xScale=root.yScale=root.zScale=WoodlandPlatedBeastGeometry.SCALE;
        var map=new HashMap<String,ModelPart>();map.put("",root);
        int i=0;
        for(var s:WoodlandPlatedBeastGeometry.SECTIONS){
            links[i]=map.get(s.parent()).getChild(s.id());
            map.put(s.id(),links[i++]);
        }
        var mesh=new MeshDefinition();
        var cubes=CubeListBuilder.create();
        for(var b:WoodlandPlatedBeastGeometry.PACK)cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
        mesh.getRoot().addOrReplaceChild("pack",cubes,PartPose.ZERO);
        var front=CubeListBuilder.create();
        for(var b:WoodlandPlatedBeastGeometry.EYES)front.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                new CubeDeformation(-b.ix(),-b.iy(),-b.iz()));
        mesh.getRoot().addOrReplaceChild("eyes",front,PartPose.ZERO);
        var gear=LayerDefinition.create(mesh,64,64).bakeRoot();
        pack=gear.getChild("pack");eyes=gear.getChild("eyes");
    }
    void animate(float age,float crouch,float walk){
        int i=0;
        for(var s:WoodlandPlatedBeastGeometry.SECTIONS){
            var p=WoodlandPlatedBeastGeometry.pose(s,age,crouch,walk);
            var child=links[i++];
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();child.visible=p.visible();
        }
    }
    void positionHead(com.mojang.blaze3d.vertex.PoseStack pose){
        links[1].translateAndRotate(pose);
        links[2].translateAndRotate(pose);
    }
    void positionPack(com.mojang.blaze3d.vertex.PoseStack pose){
        root.translateAndRotate(pose);
        links[0].translateAndRotate(pose);
    }
}
