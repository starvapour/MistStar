package cn.miststar.client.model.npc;

import net.minecraft.client.model.geom.ModelPart;

public interface NpcMotion {
    ModelPart root();
    ModelPart bone(String name);
    void face(int lids, int lips, int light);
    void pose(float seconds);
}
