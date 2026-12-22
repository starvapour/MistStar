package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class RadiantSeaScorpionParts {
    public static LayerDefinition createLayer(){return layer(false);}
    public static LayerDefinition createGlowLayer(){return layer(true);}
    private static LayerDefinition layer(boolean emissive) {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:RadiantSeaScorpionGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())if(!emissive||b.material().startsWith("jade")){
                var builder=cubes.texOffs(b.u(),b.v());
                if(emissive)builder.addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),new CubeDeformation(.016f));
                else builder.addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            }
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,RadiantSeaScorpionGeometry.ATLAS,RadiantSeaScorpionGeometry.ATLAS);
    }
    // Both layers use identical pivots. Bind once and update them together.
    final ModelPart shell=createLayer().bakeRoot(), glow=createGlowLayer().bakeRoot();
    private static ModelPart[] bind(ModelPart root) {
        root.xScale=root.yScale=root.zScale=RadiantSeaScorpionGeometry.SCALE;
        var map=new HashMap<String,ModelPart>();
        map.put("",root);
        var nodes=new ModelPart[RadiantSeaScorpionGeometry.SECTIONS.size()];
        int i=0;
        for (var s:RadiantSeaScorpionGeometry.SECTIONS) {
            var child=map.get(s.parent()).getChild(s.id());
            map.put(s.id(),child);
            nodes[i++]=child;
        }
        return nodes;
    }
    private final ModelPart[] base=bind(shell), lights=bind(glow);
    // Cache floor alignment at tick resolution for the 44-tick stride. Limb rotation stays continuous.
    private final float[][] floor=new float[6][RadiantSeaScorpionGeometry.CYCLE];
    RadiantSeaScorpionParts() {
        for (var row:floor) java.util.Arrays.fill(row,Float.NaN);
    }
    void animate(float age,float walk,float shelter) {
        int stride=shelter>0?5:Math.round(4*walk);
        int tick=Math.floorMod(Math.round(age),RadiantSeaScorpionGeometry.CYCLE);
        if (Float.isNaN(floor[stride][tick]))
            floor[stride][tick]=RadiantSeaScorpionGeometry.groundOffset(tick,stride==5?0:stride*.25f,shelter);
        for (int i=0;i<base.length;i++) {
            var s=RadiantSeaScorpionGeometry.SECTIONS.get(i);
            var p=RadiantSeaScorpionGeometry.pose(s,age,walk,shelter);
            var child=base[i];
            child.setPos(p.x(),p.y()+(s.parent().isEmpty()?floor[stride][tick]:0),p.z());
            child.setRotation(p.pitch(),p.yaw(),p.roll());
            lights[i].copyFrom(child);
            lights[i].visible=child.visible=p.visible();
        }
    }
}
