package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

/** Client-only model adapter, for the NeoForge 1.21.1 project. Does not register any game content. */
public final class DrumwingParts {
    private DrumwingParts() {}
    public static LayerDefinition createLayer() {
        var mesh = new MeshDefinition();
        for (var s : DrumwingGeometry.SECTIONS) {
            var cubes = CubeListBuilder.create();
            for (var box : s.boxes()) {
                cubes.texOffs(box.u(), box.v()).addBox(box.x(), box.y(), box.z(), box.w(), box.h(), box.d());
            }
            mesh.getRoot().addOrReplaceChild(s.id(), cubes, PartPose.offset(s.x(), s.y(), s.z()));
        }
        return LayerDefinition.create(mesh, DrumwingGeometry.ATLAS, DrumwingGeometry.ATLAS);
    }

    /** Wrap returned root with the owning EntityModel. Set vertical position in that model. */
    public static ModelPart bake() {
        var root = createLayer().bakeRoot();
        root.xScale = root.yScale = root.zScale = DrumwingGeometry.SCALE;
        animate(root, 0);
        return root;
    }

    /** Call after resetting the pose; never accumulate rotations, including across entities. */
    public static void animate(ModelPart root, float ageInTicks) {
        for (var s : DrumwingGeometry.SECTIONS) {
            if (s.side()==0) continue;
            var m = DrumwingGeometry.motion(s.side(), ageInTicks);
            var wing = root.getChild(s.id());
            wing.xRot = m.xRot();
            wing.yRot = m.yRot();
            wing.zRot = m.zRot();
        }
    }
}
