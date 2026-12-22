package cn.miststar;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 固着生命与来客共用一次抽取，收竿后直接入包，不在星茧放置方块。 */
enum RootedCatch {
    SEDGE(DullSedge.ID),
    HIGHFOREST(Highforest.BUD),
    MAGNET(ReactiveFlora.GRASS),
    DUSK(DuskCarpet.ID),
    WATERMOON(WatermoonMat.ID),
    SIPHON(SiphonAlgae.ID);

    private final String plant;

    RootedCatch(String plant) {
        this.plant=plant;
    }

    boolean receive(ServerLevel w,Player p) {
        if (p.level()!=w || w.dimension()!=Cocoon.KEY) return false;
        var prize=new ItemStack(Wildlife.get(plant));
        var name=prize.getHoverName();
        var pack=p.getInventory();
        // 创造模式下 add 会吞掉放不下的物品，先检查主背包是否有空位或同类余量。
        boolean room=pack.items.stream().anyMatch(s->s.isEmpty()
                || ItemStack.isSameItemSameComponents(s,prize) && s.getCount()<s.getMaxStackSize());
        if (!room || !pack.add(prize)) {
            CocoonFish.hint(p,"root_full",name);
            return false;
        }
        if (p instanceof ServerPlayer sp) Survey.inventory(sp);
        CocoonFish.hint(p,"root_catch",name);
        return true;
    }
}
