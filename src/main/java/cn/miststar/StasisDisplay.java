package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class StasisDisplay extends BlockEntity {
    private DataComponentMap cached;
    private BlockState cachedState;
    private ItemStack view=ItemStack.EMPTY;

    StasisDisplay(BlockPos pos,BlockState state) {
        super(StasisJar.DISPLAY.get(),pos,state);
    }

    // 原版 BlockItem 将票据、快照和名字写到方块实体组件，区块存档沿用这一份
    // 渲染只读缓存，收回或掉落时另取物品副本
    ItemStack jar() {
        var current=components();
        var state=getBlockState();
        if (cached!=current || cachedState!=state) {
            cached=current;
            cachedState=state;
            var metal=StasisJar.metal(state.getBlock());
            var data=current.get(DataComponents.CUSTOM_DATA);
            view=switch (state.getValue(StasisDisplayBlock.CONTENTS)) {
                case READY -> new ItemStack(metal.ready.get());
                case SPENT -> new ItemStack(metal.spent.get());
                case FILLED -> data!=null && data.contains("StasisToken")?new ItemStack(metal.filled.get()):ItemStack.EMPTY;
            };
            if (!view.isEmpty()) view.applyComponents(current);
        }
        return view;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        // 无自定义组件的空罐也要发出非空更新包，让客户端清掉原来的快照
        return saveWithId(registries);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
