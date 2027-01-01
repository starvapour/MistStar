package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

final class LanderRecovery {
    private static final String FLIGHT="miststar:lander_flight",PILOT="miststar:lander_pilot",
            POSITION="miststar:lander_position",PENDING="miststar:flight_cargo";

    private LanderRecovery() {}

    // 每次着陆只绑定实际放下的舱，相同位置重新放置的登月舱没有这份航次凭证
    static void bind(ServerPlayer player,RocketCore core,CompoundTag origin) {
        var flight=UUID.randomUUID();
        var tag=core.getPersistentData();
        tag.putUUID(FLIGHT,flight);
        tag.putUUID(PILOT,player.getUUID());
        core.setChanged();
        origin.putUUID(FLIGHT,flight);
        origin.putLong(POSITION,core.getBlockPos().asLong());
    }

    // 手动重放的舱不继承创造模式复制的远程回收权。
    static void unbind(RocketCore core) {
        var tag=core.getPersistentData();
        tag.remove(FLIGHT);
        tag.remove(PILOT);
        core.setChanged();
    }

    // 保护检查留在原维度，跨维成功之前不动方块和库存，仅在返航时读取本次着陆的区块
    static RocketCore prepare(ServerPlayer player,CompoundTag origin) {
        var world=player.serverLevel();
        if (!origin.getBoolean("FromPad") || !origin.getBoolean("Pilot") || !origin.hasUUID(FLIGHT)
                || !origin.contains(POSITION,Tag.TAG_LONG) || Transit.MOONS.get(origin.getString("Route"))!=world.dimension()
                || !player.mayBuild() || player.isSpectator()) return null;
        var pos=BlockPos.of(origin.getLong(POSITION));
        if (!world.mayInteract(player,pos) || world.isOutsideBuildHeight(pos)) return null;
        if (!(world.getChunkAt(pos).getBlockEntity(pos) instanceof RocketCore core)
                || !core.lander || core.isRemoved() || !Lander.mayRemove(player,core)) return null;
        var tag=core.getPersistentData();
        if (!tag.hasUUID(FLIGHT) || !origin.getUUID(FLIGHT).equals(tag.getUUID(FLIGHT))
                || !tag.hasUUID(PILOT) || !player.getUUID().equals(tag.getUUID(PILOT))) return null;
        return CommonHooks.fireBlockBreak(world,player.gameMode.getGameModeForPlayer(),player,pos,core.getBlockState())
                .isCanceled()?null:core;
    }

    static void collect(ServerPlayer player,RocketCore core) {
        var pos=core.getBlockPos();
        if (!(core.getLevel() instanceof ServerLevel world) || !core.lander || core.isRemoved() || !world.hasChunkAt(pos)
                || !core.getPersistentData().hasUUID(PILOT) || !player.getUUID().equals(core.getPersistentData().getUUID(PILOT))
                || world.getBlockEntity(pos)!=core || !world.getBlockState(pos).is(Rocket.block(Rocket.LANDER))) return;
        // 方块正常拆除会撒出所有货物，先移出原堆，拆除失败则逐格还原
        var cargo=new ItemStack[core.cargo.getContainerSize()];
        for (int i=0;i<cargo.length;i++) cargo[i]=core.cargo.removeItemNoUpdate(i);
        if (!world.removeBlock(pos,false)) {
            for (int i=0;i<cargo.length;i++) core.cargo.setItem(i,cargo[i]);
            return;
        }
        deliver(player,new ItemStack(Rocket.get(Rocket.LANDER)));
        for (var stack:cargo) deliver(player,stack);
        player.displayClientMessage(Rocket.text("recovered_lander"),false);
    }

    // 只保存塞不进主背包的部分，完整序列化物品组件，不在返程点抛出掉落物
    static void deliver(ServerPlayer player,ItemStack stack) {
        if (stack.isEmpty()) return;
        var rest=player.isAlive() && !player.isRemoved()?insert(player,stack):stack;
        if (rest.isEmpty()) return;
        var root=player.getPersistentData();
        var saved=root.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        var pending=saved.getList(PENDING,Tag.TAG_COMPOUND);
        pending.add(rest.save(player.registryAccess()));
        saved.put(PENDING,pending);
        root.put(ServerPlayer.PERSISTED_NBT_TAG,saved);
    }

    private static ItemStack insert(ServerPlayer player,ItemStack stack) {
        return ItemHandlerHelper.insertItemStacked(new PlayerMainInvWrapper(player.getInventory()),stack,false);
    }

    static void retry(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isRemoved()) return;
        var saved=player.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        if (!saved.contains(PENDING) || player.getInventory().getFreeSlot()<0) return;
        var pending=saved.getList(PENDING,Tag.TAG_COMPOUND);
        for (int i=0;i<pending.size() && player.getInventory().getFreeSlot()>=0;) {
            var stack=ItemStack.parseOptional(player.registryAccess(),pending.getCompound(i));
            if (stack.isEmpty()) {
                i++;
                continue;
            }
            var rest=insert(player,stack);
            if (rest.isEmpty()) pending.remove(i);
            else pending.set(i++,rest.save(player.registryAccess()));
        }
        if (pending.isEmpty()) saved.remove(PENDING);
    }
}
