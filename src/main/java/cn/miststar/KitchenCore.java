package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

final class KitchenCore extends BlockEntity implements WorldlyContainer,MenuProvider {
    static final int INPUTS=5, BOWL=5, FUEL=6, RESULT=7, BUCKET=8;
    static final int CAPACITY=2000, WATER_COST=250;
    private static final int[] TOP={0,1,2,3,4,BOWL}, SIDE={FUEL}, WET_SIDE={BUCKET,FUEL},
            BOTTOM={RESULT,FUEL,0,1,2,3,4}, WET_BOTTOM={RESULT,BUCKET,FUEL,0,1,2,3,4},
            ALL={0,1,2,3,4,BOWL,FUEL,RESULT}, WET_ALL={0,1,2,3,4,BOWL,FUEL,RESULT,BUCKET};
    enum Phase { EMPTY, WRONG, RETURN, BOWL, WATER, BLOCKED, FUEL, COOKING, DONE }

    final String station;
    final boolean wet;
    final IFluidHandler waterPort;
    private final NonNullList<ItemStack> items;
    private boolean dirty=true;
    private String cooking="";
    KitchenBook.Recipe recipe;
    Phase phase=Phase.EMPTY;
    int water,progress,heat,total;

    KitchenCore(BlockPos pos,BlockState state) {
        super(Kitchen.TYPE.get(),pos,state);
        station=((Kitchen.Stove)state.getBlock()).station;
        wet=!station.equals("skillet");
        items=NonNullList.withSize(wet?9:8,ItemStack.EMPTY);
        waterPort=wet?new WaterPort():null;
    }

    boolean pour() {
        if (!wet || water>CAPACITY-1000 || isRemoved()) return false;
        water+=1000;
        setChanged();
        if (level!=null) level.playSound(null,worldPosition,SoundEvents.BUCKET_EMPTY,SoundSource.BLOCKS,1f,1f);
        return true;
    }

    private final class WaterPort implements IFluidHandler {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0 && water>0?new FluidStack(Fluids.WATER,water):FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) { return tank==0?CAPACITY:0; }
        @Override public boolean isFluidValid(int tank,FluidStack stack) {
            return tank==0 && stack.getFluid()==Fluids.WATER;
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            if (isRemoved() || stack.isEmpty() || !isFluidValid(0,stack)) return 0;
            int n=Math.min(CAPACITY-water,stack.getAmount());
            if (action.execute() && n>0) {
                water+=n;
                setChanged();
            }
            return n;
        }
        @Override public FluidStack drain(FluidStack stack,FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int amount,FluidAction action) { return FluidStack.EMPTY; }
    }

    private static int fuel(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount()>1 && stack.hasCraftingRemainingItem()) return 0;
        return Math.max(0,stack.getBurnTime(RecipeType.SMELTING));
    }

    static boolean accepts(String station,Container inv,int slot,ItemStack stack) {
        if (stack.isEmpty() || slot<0 || slot>=inv.getContainerSize()) return false;
        if (slot==BOWL) return stack.is(Items.BOWL);
        if (slot==BUCKET) return stack.is(Items.WATER_BUCKET);
        if (slot==FUEL) return fuel(stack)>0;
        if (slot>=INPUTS || !KitchenBook.of(station).accepts(stack.getItem())) return false;
        for (int i=0;i<INPUTS;i++)
            if (i!=slot && inv.getItem(i).is(stack.getItem())) return false;
        return true;
    }

    @Override public int[] getSlotsForFace(Direction side) {
        if (side==null) return wet?WET_ALL:ALL;
        if (side==Direction.UP) return TOP;
        if (side==Direction.DOWN) return wet?WET_BOTTOM:BOTTOM;
        return wet?WET_SIDE:SIDE;
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack) { return accepts(station,this,slot,stack); }
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction side) {
        return (side==null || (side==Direction.UP ? slot<=BOWL : side!=Direction.DOWN && (slot==BUCKET || slot==FUEL)))
                && canPlaceItem(slot,stack);
    }
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction side) {
        return (side==Direction.DOWN || side==null) && (slot==RESULT
                || stack.is(Items.BUCKET) && (slot==BUCKET || slot==FUEL || slot<INPUTS));
    }
    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public AbstractContainerMenu createMenu(int id,Inventory inv,Player player) { return new KitchenMenu(id,inv,this); }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this,player); }
    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() {
        for (var stack:items) if (!stack.isEmpty()) return false;
        return true;
    }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public void setItem(int slot,ItemStack stack) {
        stack.limitSize(getMaxStackSize(stack));
        items.set(slot,stack);
        setChanged();
    }
    @Override public ItemStack removeItem(int slot,int amount) {
        var stack=ContainerHelper.removeItem(items,slot,amount);
        if (!stack.isEmpty()) setChanged();
        return stack;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) {
        dirty=true;
        return ContainerHelper.takeItem(items,slot);
    }
    @Override public void clearContent() {
        items.clear();
        setChanged();
    }
    @Override public void setChanged() {
        dirty=true;
        super.setChanged();
    }

    // 只有物料或条件变动才查菜谱。出锅前再次核验，整锅食材、碗和水在同一次操作中扣除。
    private void refresh() {
        dirty=false;
        if (wet && water<=CAPACITY-1000 && items.get(BUCKET).is(Items.WATER_BUCKET)) {
            items.set(BUCKET,new ItemStack(Items.BUCKET));
            water+=1000;
            super.setChanged();
        }
        recipe=KitchenBook.of(station).match(this);
        if (recipe==null || !recipe.dish().id().equals(cooking)) progress=0;
        cooking=recipe==null?"":recipe.dish().id();
        phase=check();
    }

    private Phase check() {
        if (recipe==null) {
            boolean empty=true;
            for (int i=0;i<INPUTS;i++) {
                if (items.get(i).is(Items.BUCKET)) return Phase.RETURN;
                if (!items.get(i).isEmpty()) empty=false;
            }
            if (!empty) return Phase.WRONG;
            return items.get(RESULT).isEmpty()?Phase.EMPTY:Phase.DONE;
        }
        if (!items.get(BOWL).is(Items.BOWL)) return Phase.BOWL;
        if (wet && water<WATER_COST) return Phase.WATER;
        var result=items.get(RESULT);
        if (!result.isEmpty() && (!ItemStack.isSameItemSameComponents(result,recipe.plate().getDefaultInstance())
                || result.getCount()>=getMaxStackSize(result))) return Phase.BLOCKED;
        if (heat<=0 && fuel(items.get(FUEL))==0) return Phase.FUEL;
        return Phase.COOKING;
    }

    private void consume(int slot) {
        var stack=items.get(slot);
        var returned=stack.getCraftingRemainingItem();
        if (returned.isEmpty()) stack.shrink(1);
        else items.set(slot,returned);
    }

    private void finish() {
        var result=items.get(RESULT);
        for (int i=0;i<INPUTS;i++) if (!items.get(i).isEmpty()) consume(i);
        items.get(BOWL).shrink(1);
        if (wet) water-=WATER_COST;
        if (result.isEmpty()) items.set(RESULT,recipe.plate().getDefaultInstance());
        else result.grow(1);
        progress=0;
        setChanged();
        refresh();
    }

    void tick() {
        if (isRemoved() || level==null) return;
        if (dirty) refresh();
        else if (phase!=Phase.COOKING) return;
        if (phase==Phase.COOKING) {
            if (heat==0) {
                total=heat=fuel(items.get(FUEL));
                if (heat>0) {
                    consume(FUEL);
                    super.setChanged();
                } else phase=Phase.FUEL;
            }
            if (heat>0) {
                // 在本刻热量尚未结算时复核，最后一刻耗尽的燃料也能完成出锅。
                if (++progress>=recipe.dish().ticks()) {
                    refresh();
                    if (phase==Phase.COOKING && progress>=recipe.dish().ticks()) finish();
                }
                heat--;
                if (heat==0 && phase==Phase.COOKING && fuel(items.get(FUEL))==0) phase=Phase.FUEL;
                level.blockEntityChanged(worldPosition);
            }
        }
        boolean lit=phase==Phase.COOKING;
        var state=getBlockState();
        if (state.getValue(BlockStateProperties.LIT)!=lit)
            level.setBlock(worldPosition,state.setValue(BlockStateProperties.LIT,lit),Block.UPDATE_CLIENTS);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);
        ContainerHelper.saveAllItems(tag,items,registries);
        tag.putInt("Water",water);
        tag.putInt("Heat",heat);
        tag.putInt("Total",total);
        tag.putInt("Progress",progress);
        tag.putString("Dish",cooking);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries);
        items.clear();
        ContainerHelper.loadAllItems(tag,items,registries);
        water=wet?Math.clamp(tag.getInt("Water"),0,CAPACITY):0;
        total=Math.max(0,tag.getInt("Total"));
        heat=Math.clamp(tag.getInt("Heat"),0,total);
        progress=Math.clamp(tag.getInt("Progress"),0,Short.MAX_VALUE);
        cooking=tag.getString("Dish");
        dirty=true;
    }
}
