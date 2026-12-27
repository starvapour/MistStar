package cn.miststar;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.entity.player.Player;

final class TritubeNozzleView {
    static void register() {
        ItemProperties.register(Wildlife.get(TritubeNozzle.ID),Cocoon.id(TritubeNozzle.ID+"_stage"),
                (stack,level,holder,seed)->{
                    if (!(holder instanceof Player p) || p.getMainHandItem()!=stack) return 0;
                    if (p.isUsingItem() && p.getUseItem()==stack) return 2;
                    return TritubeNozzle.waterBucket(p.getOffhandItem()) ? 1 : 0;
                });
    }
}
