package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

/** Client adapter for an inert exhibit; no gameplay, movement, or registration. */
public final class AbyssalNeedleSwimmerParts {
    private AbyssalNeedleSwimmerParts() {}

    public static LayerDefinition createLayer() {
        var mesh = new MeshDefinition();
        var body = CubeListBuilder.create();
        for (var b : AbyssalNeedleSwimmerGeometry.BODY) {
            body.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                new CubeDeformation(-b.insetX(),-b.insetY(),-b.insetZ()));
        }
        mesh.getRoot().addOrReplaceChild("body",body, PartPose.ZERO);
        return LayerDefinition.create(mesh,AbyssalNeedleSwimmerGeometry.ATLAS,AbyssalNeedleSwimmerGeometry.ATLAS);
    }

    public static ModelPart bake() {
        var root=createLayer().bakeRoot();
        root.xScale=root.yScale=root.zScale=AbyssalNeedleSwimmerGeometry.SCALE;
        return root;
    }
}
