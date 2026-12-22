package cn.miststar.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import static cn.miststar.client.model.SnowfieldFurballGeometry.*;

/** Client proposal only; no side effects, renderer, tick handler or entity. */
public final class SnowfieldFurballLayer {
    private SnowfieldFurballLayer() {}
    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        for (Bone b : Bone.values()) {
            CubeListBuilder cubes = CubeListBuilder.create();
            for (Box c : BOXES) if (c.bone()==b) {
                cubes.texOffs(c.u(),c.v()).addBox(c.x(),c.y(),c.z(),c.w(),c.h(),c.d());
            }
            mesh.getRoot().addOrReplaceChild(b.name(),cubes,PartPose.ZERO);
        }
        return LayerDefinition.create(mesh,ATLAS,ATLAS);
    }
    public static void animate(ModelPart root,float cycle,float breath,float drive,float alert,float blink) {
        for (Bone b : Bone.values()) {
            Shift d=sample(b,cycle,breath,drive,alert,blink);
            root.getChild(b.name()).setPos(d.x(),d.y(),d.z());
        }
    }
}
