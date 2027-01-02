package cn.miststar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;

// 只在仓库和合成格均锁定时调用。先分配实物并试算成品，成功后才从仓库取货。
final class WarehouseRecipe {
    private final StorageCore core;
    private final ServerPlayer player;
    private final ItemStack target;
    private final List<Source> sources=new ArrayList<>();
    private final List<Need> needs=new ArrayList<>();
    private final ItemStack[] proposed=new ItemStack[9];
    private final Source[] selected=new Source[9];
    private int attempts;

    private static final class Source {
        final ItemStack sample;
        final int slot;
        int remaining;

        Source(ItemStack stack,int slot,long count) {
            sample=stack.copyWithCount(1);
            this.slot=slot;
            remaining=(int)Math.min(9,count);
        }
    }

    private record Need(int slot,List<Source> options) {}

    private WarehouseRecipe(StorageCore core,ServerPlayer player,ItemStack target,boolean reuse) {
        this.core=core;
        this.player=player;
        this.target=target;
        Arrays.fill(proposed,ItemStack.EMPTY);
        for (int i=0;i<9;i++) {
            var stack=core.grid.getItem(i);
            if (!reuse) proposed[i]=stack.copy();
            else if (!stack.isEmpty()) sources.add(new Source(stack,i,stack.getCount()));
        }
        for (int i=0;i<core.stock.size();i++)
            sources.add(new Source(core.stock.sample(i),-1,core.stock.count(i)));
    }

    static RecipeHolder<CraftingRecipe> fill(StorageCore core,ServerPlayer player,ItemStack target) {
        if (target.isEmpty()) return null;
        var level=player.serverLevel();
        var result=new ResultContainer();
        WarehouseRecipe plan=null;
        for (var holder:level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            var recipe=holder.value();
            if (!recipe.getResultItem(level.registryAccess()).is(target.getItem())
                    || !recipe.canCraftInDimensions(3,3) || !result.setRecipeUsed(level,player,holder)) continue;
            var ingredients=recipe.getIngredients();
            if (ingredients.isEmpty() || ingredients.size()>9) continue;
            if (plan==null) plan=new WarehouseRecipe(core,player,target,true);
            plan.needs.clear();
            int width=recipe instanceof ShapedRecipe shaped?shaped.getWidth():3;
            if (width<1 || width>3 || ingredients.size()>3*width) continue;
            for (int i=0;i<ingredients.size();i++) {
                var ingredient=ingredients.get(i);
                if (ingredient.isEmpty()) continue;
                var options=plan.sources.stream().filter(s->ingredient.test(s.sample)).toList();
                plan.needs.add(new Need(i/width*3+i%width,options));
                if (options.isEmpty()) break;
            }
            if (plan.apply(recipe,true)) return holder;
        }
        return null;
    }

    // 未移动的工具、余桶和手动叠放的原料不参与调换。优先按原组件直接定位，缺料才查标签替代。
    static void refill(StorageCore core,ServerPlayer player,RecipeHolder<CraftingRecipe> holder,
                       List<ItemStack> before,ItemStack product) {
        var missing=new ArrayList<Integer>();
        for (int i=0;i<9;i++)
            if (!before.get(i).isEmpty() && core.grid.getItem(i).isEmpty()) missing.add(i);
        if (missing.isEmpty()) return;
        for (int i:missing) {
            var old=before.get(i);
            long needed=missing.stream().filter(j->ItemStack.isSameItemSameComponents(old,before.get(j))).count();
            if (core.stock.count(core.stock.slot(old))>=needed) continue;
            if (core.stock.size()==0) return;
            var plan=new WarehouseRecipe(core,player,product,false);
            for (int j:missing) {
                var previous=before.get(j);
                var alternatives=holder.value().getIngredients().stream().filter(g->g.test(previous)).toList();
                var options=plan.sources.stream()
                        .filter(s->alternatives.stream().anyMatch(g->g.test(s.sample)))
                        .sorted(Comparator.comparing(s->!ItemStack.isSameItemSameComponents(s.sample,previous))).toList();
                plan.needs.add(new Need(j,options));
                if (options.isEmpty()) break;
            }
            if (plan.apply(holder.value(),false)) return;
            break;
        }
        // 下一轮尚缺其他原料时，仍补上能取得的同种实物。
        for (int i:missing) {
            int slot=core.stock.slot(before.get(i));
            if (slot>=0) core.grid.setItem(i,core.stock.take(slot,1,false));
        }
    }

    private boolean apply(CraftingRecipe recipe,boolean reuse) {
        if (needs.isEmpty()) return false;
        // 先分配要求最严的槽，例如只收橡木的一格优先于接受任意木板的一格。
        needs.sort(Comparator.comparingInt(n->n.options.size()));
        attempts=4096;
        if (!choose(recipe,0)) return false;
        var moved=new ItemStack[9];
        for (var need:needs) {
            if (selected[need.slot].slot>=0) continue;
            var item=proposed[need.slot];
            var stack=core.stock.take(core.stock.slot(item),1,false);
            if (stack.isEmpty()) {
                for (var previous:moved) if (previous!=null) store(previous);
                return false;
            }
            moved[need.slot]=stack;
        }
        if (reuse) {
            for (var need:needs) {
                int old=selected[need.slot].slot;
                if (old>=0) moved[need.slot]=core.grid.removeItem(old,1);
            }
            for (int i=0;i<9;i++) store(core.grid.removeItemNoUpdate(i));
        }
        for (var need:needs) core.grid.setItem(need.slot,moved[need.slot]);
        return true;
    }

    private void store(ItemStack stack) {
        if (stack.isEmpty()) return;
        var rest=core.stock.insert(stack,false);
        if (!rest.isEmpty()) player.getInventory().placeItemBackInInventory(rest);
    }

    private boolean choose(CraftingRecipe recipe,int depth) {
        if (depth==needs.size()) {
            var level=player.serverLevel();
            var input=CraftingInput.of(3,3,Arrays.stream(proposed).map(ItemStack::copy).toList());
            if (!recipe.matches(input,level)) return false;
            var output=recipe.assemble(input,level.registryAccess());
            return !output.isEmpty() && output.isItemEnabled(level.enabledFeatures())
                    && ItemStack.isSameItemSameComponents(output,target);
        }
        var need=needs.get(depth);
        for (var source:need.options) {
            if (source.remaining==0) continue;
            if (--attempts<0) break;
            proposed[need.slot]=source.sample;
            selected[need.slot]=source;
            source.remaining--;
            boolean ok=choose(recipe,depth+1);
            source.remaining++;
            if (ok) return true;
        }
        proposed[need.slot]=ItemStack.EMPTY;
        return false;
    }
}
