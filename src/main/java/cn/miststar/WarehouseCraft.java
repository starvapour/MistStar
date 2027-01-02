package cn.miststar;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerListener;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.common.CommonHooks;

// 原料归主单元，成品仅是每位查看者按自身配方权限得到的预览。
final class WarehouseCraft implements ContainerListener {
    private final Player owner;
    private final StorageCore core;
    private final MetalTable.Inputs grid;
    private final ResultContainer result=new ResultContainer();
    private RecipeHolder<CraftingRecipe> selected;
    private RecipeManager manager;

    WarehouseCraft(Player owner,StorageCore core) {
        this.owner=owner;
        this.core=core;
        grid=core==null?new MetalTable.Inputs():core.grid;
        if (core!=null) {
            grid.addListener(this);
            refresh();
        }
    }

    Slot slot(int i,int left,int top) {
        if (i<9) return new Slot(grid,i,left+176+i%3*18,top+19+i/3*18) {
            @Override public boolean mayPlace(ItemStack stack) { return StorageStock.allowed(stack); }
        };
        return new ResultSlot(owner,grid,result,0,left+248,top+37) {
            @Override public void onTake(Player player,ItemStack stack) { checkTakeAchievements(stack); }
        };
    }

    void close() { if (core!=null) grid.removeListener(this); }

    @Override public void containerChanged(Container ignored) { refresh(); }

    void checkRecipes() {
        if (core!=null && !grid.editing() && manager!=owner.level().getRecipeManager()) refresh();
    }

    private List<ItemStack> copyGrid() {
        return grid.getItems().stream().map(ItemStack::copy).toList();
    }

    private void refresh() {
        var level=owner.level();
        manager=level.getRecipeManager();
        var input=CraftingInput.of(3,3,copyGrid());
        selected=manager.getRecipeFor(RecipeType.CRAFTING,input,level,core.craftRecipe).orElse(null);
        result.setRecipeUsed(null);
        var output=ItemStack.EMPTY;
        if (selected!=null && result.setRecipeUsed(level,(ServerPlayer)owner,selected)) {
            var product=selected.value().assemble(input,level.registryAccess());
            if (!product.isEmpty() && product.isItemEnabled(level.enabledFeatures())
                    && product.getCount()<=product.getMaxStackSize()) output=product.copy();
        }
        result.setItem(0,output);
    }

    boolean fill(ItemStack target) {
        if (!core.transfer.begin()) return false;
        grid.begin();
        try {
            var recipe=WarehouseRecipe.fill(core,(ServerPlayer)owner,target);
            if (recipe==null) return false;
            core.craftRecipe=recipe.id();
            return true;
        } finally {
            grid.finish();
            core.transfer.end();
        }
    }

    private boolean fits(StorageMenu menu,ItemStack product,boolean quick) {
        if (!quick) {
            var held=menu.getCarried();
            return held.isEmpty() || ItemStack.isSameItemSameComponents(held,product)
                    && held.getCount()+product.getCount()<=product.getMaxStackSize();
        }
        int remaining=product.getCount();
        for (int i=0;i<StorageMenu.CRAFT;i++) {
            var slot=menu.getSlot(i);
            var stack=slot.getItem();
            if (stack.isEmpty() || ItemStack.isSameItemSameComponents(stack,product))
                remaining-=slot.getMaxStackSize(product)-stack.getCount();
            if (remaining<=0) return true;
        }
        return false;
    }

    ItemStack take(StorageMenu menu,boolean quick) {
        var shown=result.getItem(0).copy();
        var recipe=selected;
        if (shown.isEmpty() || recipe==null || !core.transfer.begin()) return ItemStack.EMPTY;
        try {
            // 长按快捷合成也只取一组，防止大型仓库一次请求耗尽全部原料。
            int cap=quick?shown.getMaxStackSize()/shown.getCount():1;
            int made=0;
            while (made<cap) {
                refresh();
                if (selected!=recipe || !ItemStack.matches(shown,result.getItem(0)) || !fits(menu,shown,quick)) break;
                var before=copyGrid();
                var input=CraftingInput.ofPositioned(3,3,copyGrid());
                var previous=CommonHooks.getCraftingPlayer();
                List<ItemStack> rest;
                try {
                    CommonHooks.setCraftingPlayer(owner);
                    rest=recipe.value().getRemainingItems(input.input()).stream().map(ItemStack::copy).toList();
                } finally {
                    CommonHooks.setCraftingPlayer(previous);
                }
                if (rest.size()!=input.input().size()) break;
                grid.begin();
                try {
                    var slot=menu.getSlot(StorageMenu.RESULT);
                    var output=slot.remove(shown.getCount());
                    slot.onTake(owner,output);
                    pay(input,rest,before);
                    if (quick) owner.getInventory().placeItemBackInInventory(output);
                    else menu.setCarried(output.copyWithCount(menu.getCarried().getCount()+output.getCount()));
                    WarehouseRecipe.refill(core,(ServerPlayer)owner,recipe,before,shown);
                    made++;
                } finally {
                    grid.finish();
                }
            }
            return made>0?shown:ItemStack.EMPTY;
        } finally {
            core.transfer.end();
        }
    }

    private void pay(CraftingInput.Positioned input,List<ItemStack> rest,List<ItemStack> before) {
        int width=input.input().width();
        for (int i=0;i<rest.size();i++) {
            int index=input.left()+i%width+3*(input.top()+i/width);
            var old=before.get(index);
            if (!old.isEmpty()) grid.removeItem(index,1);
            var spare=rest.get(i);
            if (spare.isEmpty()) continue;
            // 可继续使用的工具留在格中，空桶等异种余料退仓，为下一轮腾位置。
            var left=grid.getItem(index);
            if (old.is(spare.getItem()) && StorageStock.allowed(spare)
                    && (left.isEmpty() || ItemStack.isSameItemSameComponents(left,spare))) {
                int n=Math.min(spare.getCount(),grid.getMaxStackSize(spare)-left.getCount());
                if (n>0) {
                    grid.setItem(index,spare.copyWithCount(left.getCount()+n));
                    spare.shrink(n);
                }
            }
            if (!spare.isEmpty()) {
                var extra=core.stock.insert(spare,false);
                if (!extra.isEmpty()) owner.getInventory().placeItemBackInInventory(extra);
            }
        }
    }
}
