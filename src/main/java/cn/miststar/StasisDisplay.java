package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class StasisDisplay extends BlockEntity {
    private DataComponentMap cached;
    private Block cachedBlock;
    private ItemStack view=ItemStack.EMPTY;

    StasisDisplay(BlockPos pos,BlockState state) {
        super(StasisJar.DISPLAY.get(),pos,state);
    }

    // 原版 BlockItem 将票据、快照和名字写到方块实体组件，区块存档沿用这一份
    // 渲染只读缓存，收回或掉落时另取物品副本
    ItemStack jar() {
        var current=components();
        var block=getBlockState().getBlock();
        if (cached!=current || cachedBlock!=block) {
            cached=current;
            cachedBlock=block;
            var data=current.get(DataComponents.CUSTOM_DATA);
            if (data==null || !data.contains("StasisToken")) view=ItemStack.EMPTY;
            else {
                view=new ItemStack(StasisJar.metal(block).filled.get());
                view.applyComponents(current);
            }
        }
        return view;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
