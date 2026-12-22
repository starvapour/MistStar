package cn.miststar;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;

final class IronbarkFurnace extends FurnaceBlock {
    static final String ID="ironbark_furnace";
    static final DeferredHolder<Block, IronbarkFurnace> BLOCK=Miststar.BLOCKS.register(ID,()->
            new IronbarkFurnace(Properties.ofFullCopy(Blocks.FURNACE)));
    static final DeferredHolder<Item, BlockItem> ITEM=Miststar.ITEMS.register(ID,()->new BlockItem(BLOCK.get(),new Item.Properties()));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Kiln>> TYPE=Miststar.ANCHORS.register(ID,()->
            BlockEntityType.Builder.of(Kiln::new,BLOCK.get()).build(null));
    private static final MapCodec<FurnaceBlock> IRONBARK_CODEC=simpleCodec(IronbarkFurnace::new);

    static void register(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent event)->
                event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,TYPE.get(),SidedInvWrapper::new));
    }

    private IronbarkFurnace(Properties properties) { super(properties); }
    @Override public MapCodec<FurnaceBlock> codec() { return IRONBARK_CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Kiln(pos,state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        return createFurnaceTicker(level,type,TYPE.get());
    }

    @Override protected void openContainer(Level level,BlockPos pos,Player player) {
        if (level.getBlockEntity(pos) instanceof Kiln kiln) {
            player.openMenu(kiln);
            player.awardStat(Stats.INTERACT_WITH_FURNACE);
        }
    }

    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar.ironbark_furnace.speed").withStyle(ChatFormatting.GREEN));
        lines.add(Component.translatable("tooltip.miststar.ironbark_furnace.efficiency").withStyle(ChatFormatting.GREEN));
    }

    static final class Kiln extends AbstractFurnaceBlockEntity {
        private int fuelDuration;

        Kiln(BlockPos pos,BlockState state) { super(TYPE.get(),pos,state,RecipeType.SMELTING); }
        @Override protected Component getDefaultName() { return BLOCK.get().getName(); }
        @Override protected FurnaceMenu createMenu(int id,Inventory inventory) {
            return new FurnaceMenu(id,inventory,this,dataAccess);
        }

        // 原版在更换原料和烧成一件时重取配方时长，同种原料追加与读档都沿用已折算的时长
        @Override public void setItem(int slot,ItemStack stack) {
            boolean changed=slot==SLOT_INPUT && !stack.isEmpty() && !ItemStack.isSameItemSameComponents(getItem(slot),stack);
            super.setItem(slot,stack);
            if (changed) halveCookTime();
        }

        @Override public void setRecipeUsed(RecipeHolder<?> recipe) {
            super.setRecipeUsed(recipe);
            if (recipe!=null) halveCookTime();
        }

        private void halveCookTime() {
            int ticks=dataAccess.get(DATA_COOKING_TOTAL_TIME);
            dataAccess.set(DATA_COOKING_TOTAL_TIME,Math.max(1,Math.ceilDiv(ticks,2)));
        }

        @Override protected int getBurnDuration(ItemStack fuel) {
            int ticks=super.getBurnDuration(fuel);
            fuelDuration=ticks<=0?0:Math.max(1,(int)(ticks*3L/4));
            return fuelDuration;
        }

        // 燃料槽可能已空或换了另一种燃料，单独保存这轮点火的总时长供火焰条使用
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.saveAdditional(tag,registries);
            tag.putInt("BurnDuration",fuelDuration);
        }

        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.loadAdditional(tag,registries);
            if (tag.contains("BurnDuration")) {
                fuelDuration=tag.getInt("BurnDuration");
                dataAccess.set(DATA_LIT_DURATION,fuelDuration);
            }
        }
    }
}
