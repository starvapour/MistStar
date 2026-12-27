package cn.miststar;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

final class UnderdeepJournal {
    private static final Map<ServerPlayer,BlockPos> joined=new WeakHashMap<>();

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,UnderdeepJournal::clicked);
        NeoForge.EVENT_BUS.addListener(UnderdeepJournal::opened);
    }

    // 只识别遗址模板中的原箱位，铁砧改出的同名文字没有翻译键
    static String scan(ServerLevel level,BlockPos pos) {
        if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)
                || !chest.getBlockState().is(Blocks.CHEST) || !chest.hasCustomName()) return "";
        String id=Underdeep.chestSite(level,pos);
        return !id.isEmpty() && Component.translatable("atlas.miststar."+id).equals(chest.getCustomName())?id:"";
    }

    // 遗留箱与新箱并排合成大箱时，先记下带名的一半，真正打开后再核对容器
    private static void clicked(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var level=player.serverLevel();
        var pos=event.getPos();
        var state=level.getBlockState(pos);
        if (!state.is(Blocks.CHEST) || state.getValue(ChestBlock.TYPE)==ChestType.SINGLE) return;
        if (scan(level,pos).isEmpty()) pos=pos.relative(ChestBlock.getConnectedDirection(state));
        joined.put(player,pos.immutable());
    }

    private static void opened(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var pos=joined.remove(player);
        if (!player.isAlive() || player.isSpectator() || !(event.getContainer() instanceof ChestMenu menu)) return;
        var level=player.serverLevel();
        var inventory=menu.getContainer();
        if (inventory instanceof ChestBlockEntity chest) {
            pos=chest.getBlockPos();
            if (!level.hasChunkAt(pos) || level.getBlockEntity(pos)!=chest) return;
        } else if (!(inventory instanceof CompoundContainer pair) || pos==null || !level.hasChunkAt(pos)
                || !(level.getBlockEntity(pos) instanceof ChestBlockEntity half) || !pair.contains(half)) return;
        if (!scan(level,pos).isEmpty()) Wildlife.award(player,"underdeep");
    }

    private UnderdeepJournal() {}
}
