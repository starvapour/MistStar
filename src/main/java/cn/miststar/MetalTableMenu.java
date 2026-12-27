package cn.miststar;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerListener;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

// 服务端沿用工作台的菜单类型和槽位编号，客户端直接使用原版界面与配方书
final class MetalTableMenu extends CraftingMenu implements ContainerListener {
    private final ServerPlayer owner;
    private final MetalTable.Grid table;
    private final MetalTable.Inputs input;
    private final ResultContainer result;
    private boolean closed;

    MetalTableMenu(int id,Inventory inventory,ServerPlayer player,MetalTable.Grid table) {
        super(id,inventory,ContainerLevelAccess.create(player.level(),table.getBlockPos()));
        this.owner=player;
        this.table=table;
        input=table.input;
        // 保留原版结果容器和玩家物品栏。父类关窗时清空的是从未装料的临时九格
        var output=getSlot(RESULT_SLOT);
        result=(ResultContainer)output.container;
        replace(RESULT_SLOT,new ResultSlot(player,input,result,0,output.x,output.y) {
            @Override public void onTake(Player player,ItemStack stack) {
                input.begin();
                try {
                    super.onTake(player,stack);
                } finally {
                    input.finish();
                }
            }
        });
        for (int i=1;i<getSize();i++) {
            var slot=getSlot(i);
            replace(i,new Slot(input,i-1,slot.x,slot.y));
        }
        input.addListener(this);
        refresh(null);
    }

    private void replace(int index,Slot slot) {
        slot.index=index;
        slots.set(index,slot);
    }

    // 不跨玩家保存解锁状态。按原版规则核对配方书限制、动态成品和实验特性
    private void refresh(ResourceLocation preferred) {
        var level=owner.serverLevel();
        var grid=input.asCraftInput();
        var recipe=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,grid,level,preferred).orElse(null);
        result.setRecipeUsed(null);
        var stack=ItemStack.EMPTY;
        if (recipe!=null && result.setRecipeUsed(level,owner,recipe)) {
            var made=recipe.value().assemble(grid,level.registryAccess());
            if (made.isItemEnabled(level.enabledFeatures())) stack=made;
        }
        result.setItem(0,stack);
    }

    @Override public void containerChanged(Container container) { refresh(null); }
    @Override public void slotsChanged(Container container) { refresh(null); }

    @Override public boolean stillValid(Player player) {
        return !closed && player==owner && !table.isRemoved() && table.getLevel()==player.level()
                && player.level().hasChunkAt(table.getBlockPos()) && Container.stillValidBlockEntity(table,player);
    }

    // 配方重载或其他玩家取走最后一件后，旧预览不能作为领取依据
    private boolean canTakeResult() {
        var previous=result.getItem(0);
        var recipe=result.getRecipeUsed();
        refresh(recipe==null?null:recipe.id());
        return !previous.isEmpty() && ItemStack.matches(previous,result.getItem(0));
    }

    @Override public void clicked(int index,int button,ClickType type,Player player) {
        if (!stillValid(player) || index==RESULT_SLOT && type!=ClickType.QUICK_MOVE && !canTakeResult()) return;
        super.clicked(index,button,type,player);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index==RESULT_SLOT && !canTakeResult()) return ItemStack.EMPTY;
        return super.quickMoveStack(player,index);
    }

    @Override public void beginPlacingRecipe() { input.begin(); }

    @Override public void finishPlacingRecipe(RecipeHolder<CraftingRecipe> recipe) {
        input.finish();
        refresh(recipe.id());
    }

    @Override public void fillCraftSlotsStackedContents(StackedContents contents) { input.fillStackedContents(contents); }

    @Override public void clearCraftingContent() {
        input.clearContent();
        result.clearContent();
    }

    @Override public boolean recipeMatches(RecipeHolder<CraftingRecipe> recipe) {
        return recipe.value().matches(input.asCraftInput(),owner.level());
    }

    @Override public void removed(Player player) {
        closed=true;
        input.removeListener(this);
        super.removed(player);
    }
}
