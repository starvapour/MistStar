package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class MirageBeastParts {
    private MirageBeastParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:MirageBeastGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,MirageBeastGeometry.ATLAS,MirageBeastGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,false);
        return root;
    }
    /** Use a translucency-capable entity render type; do not use alpha-test only.
     * Apply after pose reset. Call once per frame. Jet visibility is opt-in. No movement or light is applied to the world. */
    public static void animate(ModelPart root,float age,float pulse,boolean showJet) {
        root.xScale=root.yScale=root.zScale=MirageBeastGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:MirageBeastGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=MirageBeastGeometry.pose(s,age,pulse,showJet);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }

    /** Optional material split using the caller's same translucent vertex consumer.
     * Only the internal cells receive full-bright packed light. Does not light blocks. */
    public static void renderWithCells(ModelPart root,PoseStack stack,VertexConsumer vertices,int light,int overlay){
        var body=root.getChild("body");
        var cells=body.getChild("cells");
        var skin=body.getChild("skin");
        var jet=body.getChild("jet");
        boolean c=cells.visible,s=skin.visible,j=jet.visible;
        try{
            cells.visible=false;
            root.render(stack,vertices,light,overlay);
            if(c){
                cells.visible=true;
                skin.visible=jet.visible=false;
                root.render(stack,vertices,LightTexture.FULL_BRIGHT,overlay);
            }
        }finally{
            cells.visible=c;
            skin.visible=s;
            jet.visible=j;
        }
    }
}
