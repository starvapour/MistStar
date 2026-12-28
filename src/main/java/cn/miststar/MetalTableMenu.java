package cn.miststar;

import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.network.PacketDistributor;

// 服务端沿用工作台的菜单类型和槽位编号，配方选择只保存在各自菜单中
final class MetalTableMenu extends CraftingMenu implements ContainerListener {
    private final ServerPlayer owner;
    private final MetalTable.Grid table;
    private final MetalTable.Inputs input;
    private final ResultContainer result;
    private boolean closed;
    private RecipeManager manager;
    private List<Choice> choices=List.of();
    private int index,revision;
    private MetalTableChoices sent;
    private Choice batch;
    private Payment payment;

    private record Choice(RecipeHolder<CraftingRecipe> recipe,ItemStack output) {
        boolean same(Choice other) {
            return other!=null && recipe==other.recipe && ItemStack.matches(output,other.output);
        }
    }
    private record Payment(CraftingInput.Positioned grid,List<ItemStack> returned) {}

    MetalTableMenu(int id,Inventory inventory,ServerPlayer player,MetalTable.Grid table) {
        super(id,inventory,ContainerLevelAccess.create(player.level(),table.getBlockPos()));
        this.owner=player;
        this.table=table;
        input=table.input;
        var output=getSlot(RESULT_SLOT);
        result=(ResultContainer)output.container;
        replace(RESULT_SLOT,new ResultSlot(player,input,result,0,output.x,output.y) {
            @Override public boolean mayPickup(Player player) {
                return player==owner && (payment!=null || batch!=null);
            }

            @Override public void onTake(Player player,ItemStack stack) {
                input.begin();
                try {
                    checkTakeAchievements(stack);
                    pay(payment);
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

    private CraftingInput.Positioned snapshot() {
        return CraftingInput.ofPositioned(3,3,input.getItems().stream().map(ItemStack::copy).toList());
    }

    private Choice current() { return choices.isEmpty()?null:choices.get(index); }

    // 保留配方管理器的优先顺序，相同物品的数量、组件和剩余物都可能不同
    private void refresh(ResourceLocation preferred) {
        var level=owner.serverLevel();
        manager=level.getRecipeManager();
        var grid=snapshot().input();
        if (preferred==null && current()!=null) preferred=current().recipe.id();
        var matches=new ArrayList<Choice>();
        int selected=0;
        if (!grid.isEmpty()) for (var holder:manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!holder.value().matches(grid,level) || !result.setRecipeUsed(level,owner,holder)) continue;
            var output=holder.value().assemble(snapshot().input(),level.registryAccess());
            if (output.isEmpty() || !output.isItemEnabled(level.enabledFeatures())) continue;
            if (holder.id().equals(preferred)) selected=matches.size();
            matches.add(new Choice(holder,output.copy()));
        }
        boolean changed=index!=selected || choices.size()!=matches.size();
        for (int i=0;!changed && i<matches.size();i++) changed=!matches.get(i).same(choices.get(i));
        if (changed) advance();
        choices=matches;
        select(selected);
    }

    private void advance() { revision=(revision+2)&0x7ffffffe; }

    private void select(int selected) {
        index=selected;
        var choice=current();
        result.setRecipeUsed(choice==null?null:choice.recipe);
        result.setItem(0,choice==null?ItemStack.EMPTY:choice.output.copy());
    }

    MetalTableChoices options() {
        return new MetalTableChoices(containerId,revision,index,choices.size(),current()==null?"":current().recipe.id().toString());
    }

    @Override public void broadcastChanges() {
        if (!closed && !input.editing() && payment==null && manager!=owner.level().getRecipeManager()) refresh(null);
        super.broadcastChanges();
        if (closed || owner.containerMenu!=this || input.editing() || payment!=null) return;
        if (choices.size()<2 && (sent==null || sent.count()<2)) return;
        var state=options();
        if (!state.equals(sent)) {
            sent=state;
            PacketDistributor.sendToPlayer(owner,state);
        }
    }

    @Override public boolean clickMenuButton(Player player,int button) {
        if (!stillValid(player) || player.containerMenu!=this || player.isSpectator() || !getCarried().isEmpty()
                || input.editing() || payment!=null || (button&~1)!=revision || choices.size()<2) return false;
        refresh(null);
        if ((button&~1)!=revision) return false;
        select(Math.floorMod(index+((button&1)==0?-1:1),choices.size()));
        advance();
        broadcastChanges();
        return true;
    }

    @Override public void containerChanged(Container container) { refresh(null); }
    @Override public void slotsChanged(Container container) { if (!input.editing()) refresh(null); }

    @Override public boolean stillValid(Player player) {
        return !closed && player==owner && !table.isRemoved() && table.getLevel()==player.level()
                && player.level().hasChunkAt(table.getBlockPos()) && Container.stillValidBlockEntity(table,player);
    }

    // 在原版移交成品前核验本次配方对象和真实输出，提前固定同一配方的余料
    private boolean prepare() {
        var shown=result.getItem(0);
        var selected=current();
        refresh(null);
        if (selected==null || !selected.same(current()) || !ItemStack.matches(shown,selected.output)
                || batch!=null && !batch.same(selected)) return false;
        var grid=snapshot();
        var previous=CommonHooks.getCraftingPlayer();
        try {
            CommonHooks.setCraftingPlayer(owner);
            var rest=selected.recipe.value().getRemainingItems(grid.input());
            if (rest.size()!=grid.input().size()) return false;
            payment=new Payment(grid,rest.stream().map(ItemStack::copy).toList());
            return true;
        } finally {
            CommonHooks.setCraftingPlayer(previous);
        }
    }

    private void pay(Payment step) {
        var grid=step.grid.input();
        for (int i=0;i<grid.size();i++) {
            int slot=step.grid.left()+i%grid.width()+3*(step.grid.top()+i/grid.width());
            if (!input.getItem(slot).isEmpty()) input.removeItem(slot,1);
            var spare=step.returned.get(i);
            if (spare.isEmpty()) continue;
            var remaining=input.getItem(slot);
            if (remaining.isEmpty() || ItemStack.isSameItemSameComponents(remaining,spare)) {
                int add=Math.min(spare.getCount(),input.getMaxStackSize(spare)-remaining.getCount());
                if (add>0) {
                    input.setItem(slot,spare.copyWithCount(remaining.getCount()+add));
                    spare.shrink(add);
                }
            }
            if (!spare.isEmpty()) owner.getInventory().placeItemBackInInventory(spare);
        }
    }

    @Override public void clicked(int slot,int button,ClickType type,Player player) {
        if (!stillValid(player) || input.editing() || payment!=null) return;
        if (slot!=RESULT_SLOT) {
            super.clicked(slot,button,type,player);
            return;
        }
        if (type==ClickType.QUICK_MOVE && current()==null) {
            refresh(null);
            return;
        }
        if (type==ClickType.QUICK_MOVE) batch=current();
        else if (!prepare()) return;
        try {
            super.clicked(slot,button,type,player);
        } finally {
            batch=null;
            payment=null;
        }
    }

    private boolean fits(ItemStack product) {
        int count=product.getCount();
        for (int i=getSize();i<slots.size();i++) {
            var target=getSlot(i);
            var existing=target.getItem();
            if (existing.isEmpty() || ItemStack.isSameItemSameComponents(existing,product))
                count-=target.getMaxStackSize(product)-existing.getCount();
            if (count<=0) return true;
        }
        return false;
    }

    @Override public ItemStack quickMoveStack(Player player,int slot) {
        if (!stillValid(player) || input.editing() || payment!=null) return ItemStack.EMPTY;
        if (slot!=RESULT_SLOT) return super.quickMoveStack(player,slot);
        if (!fits(result.getItem(0)) || !prepare()) return ItemStack.EMPTY;
        try {
            return super.quickMoveStack(player,slot);
        } finally {
            payment=null;
        }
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
