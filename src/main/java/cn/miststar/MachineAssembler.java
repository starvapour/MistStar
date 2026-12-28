package cn.miststar;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.bus.api.IEventBus;

final class MachineAssembler {
    static final int FIRST=5, SIZE=9, STEPS=40, LABEL=SIZE+1;
    private final MachineEntity e;
    // 只将样本和预览同步给查看菜单的玩家，库存、管道与拆机只处理机身的实物
    final SimpleContainer display=new SimpleContainer(LABEL+1);
    private Collection<RecipeHolder<?>> source;
    private List<RecipeHolder<CraftingRecipe>> choices=List.of();
    private ResourceLocation selected;
    private CraftingRecipe recipe;
    private int choice=-1;
    private boolean locked;
    private record Batch(ItemStack[] materials,ItemStack product,ItemStack side,boolean verified) {}
    private Batch batch;
    private int returns;
    boolean blocked;

    MachineAssembler(MachineEntity machine) { e=machine; }
    static void register(IEventBus bus) { AssemblerMenu.register(bus); }
    AssemblerMenu menu(int window,Inventory inv) {
        refresh();
        return new AssemblerMenu(window,inv,e);
    }

    private CraftingInput pattern() {
        return CraftingInput.of(3,3,display.getItems().subList(0,SIZE).stream().map(ItemStack::copy).toList());
    }

    boolean mark(int index,ItemStack sample) {
        if (locked || index<0 || index>=SIZE || e.tier<2 || e.isRemoved()
                || !(e.getLevel() instanceof ServerLevel level)) return false;
        if (available() && ItemStack.isSameItemSameComponents(sample,display.getItem(index))) return true;
        // 仍待取出的余料不随标记丢失，取净后补入的原料也不能被认作旧余料
        int slot=FIRST+index;
        if (!returned(slot) || matches(sample,e.getItem(slot))) returns&=~(1<<index);
        display.setItem(index,sample.copyWithCount(1));
        reset();
        resolve(level,true);
        return true;
    }

    int choice() { return choice+1; }
    int count() { return choices.size(); }
    boolean locked() { return locked; }

    boolean lock(boolean value) {
        if (value==locked || e.tier<2 || e.isRemoved() || !(e.getLevel() instanceof ServerLevel)) return false;
        refresh();
        // 配方被数据包移除后也必须能解锁，但不能锁定无效样本。
        if (value && !available()) return false;
        locked=value;
        e.changed();
        return true;
    }

    boolean cycle(int direction) {
        if (locked || direction!=1 && direction!=-1 || e.tier<2 || e.isRemoved()
                || !(e.getLevel() instanceof ServerLevel level)) return false;
        refresh();
        if (choices.isEmpty() || choice>=0 && choices.size()==1) return false;
        int next=choice<0?(direction>0?0:choices.size()-1):Math.floorMod(choice+direction,choices.size());
        var holder=choices.get(next);
        var preview=preview(level,holder.value());
        if (preview.isEmpty()) return false;
        reset();
        selected=holder.id();
        show(next,preview);
        return true;
    }

    // 修改样本或切换候选只作废本轮工时。已投入的原料、回桶和上一批成品原地保留。
    private void reset() {
        e.progress=0;
        e.duration=0;
        batch=null;
        blocked=false;
        e.changed();
    }

    // 配方表更换时重新找候选，但按原 ID 复查选择。缺失时等玩家解锁后明确重选。
    private void refresh() {
        if (!(e.getLevel() instanceof ServerLevel level) || source==level.getRecipeManager().getRecipes()) return;
        if (source!=null) reset();
        resolve(level,false);
    }

    private ItemStack preview(ServerLevel level,CraftingRecipe candidate) {
        // 部分特殊配方会改写传入的栈。每个候选只拿到一份新的样本副本。
        var grid=pattern();
        if (grid.isEmpty() || !candidate.matches(grid,level)) return ItemStack.EMPTY;
        var result=candidate.assemble(grid,level.registryAccess());
        return !result.isEmpty() && result.isItemEnabled(level.enabledFeatures())?result.copy():ItemStack.EMPTY;
    }

    private void resolve(ServerLevel level,boolean bind) {
        var manager=level.getRecipeManager();
        source=manager.getRecipes();
        var grid=pattern();
        if (grid.isEmpty()) {
            if (bind) selected=null;
            choices=List.of();
            show(-1,ItemStack.EMPTY);
            return;
        }
        // 首次选中原版工作台优先的配方。候选按 ID 稳定排列，动态成品只试算一次。
        var preferred=bind?manager.getRecipeFor(RecipeType.CRAFTING,grid,level).map(RecipeHolder::id).orElse(null):selected;
        var matches=new ArrayList<>(manager.getRecipesFor(RecipeType.CRAFTING,grid,level));
        matches.sort(Comparator.comparing(holder->holder.id().toString()));
        var valid=new ArrayList<RecipeHolder<CraftingRecipe>>();
        int index=-1;
        var result=ItemStack.EMPTY;
        for (var holder:matches) {
            var output=preview(level,holder.value());
            if (output.isEmpty()) continue;
            if (holder.id().equals(preferred) || bind && index<0) {
                index=valid.size();
                result=output;
            }
            valid.add(holder);
        }
        choices=List.copyOf(valid);
        if (bind) selected=index<0?null:choices.get(index).id();
        show(index,result);
    }

    private void show(int index,ItemStack preview) {
        choice=index;
        recipe=index<0?null:choices.get(index).value();
        display.setItem(SIZE,preview);
        // 标识单独随只读菜单槽同步，不改预览的组件，也不写入机身库存。
        var label=ItemStack.EMPTY;
        if (selected!=null) {
            label=new ItemStack(Items.PAPER);
            label.set(DataComponents.CUSTOM_NAME,Component.literal(selected.toString()));
        }
        display.setItem(LABEL,label);
    }

    // 磨损后的工具仍能继续参与合成，其他组件和物品种类必须与指定的样本一致
    private static boolean matches(ItemStack sample,ItemStack stack) {
        if (ItemStack.isSameItemSameComponents(sample,stack)) return true;
        if (!stack.is(sample.getItem()) || !stack.isDamageableItem()) return false;
        var copy=stack.copy();
        copy.setDamageValue(sample.getDamageValue());
        return ItemStack.isSameItemSameComponents(sample,copy);
    }

    boolean accepts(int slot,ItemStack stack) {
        if (slot<FIRST || slot>=FIRST+SIZE || stack.isEmpty() || e.tier<2) return false;
        return matches(display.getItem(slot-FIRST),stack) && available();
    }

    // 模拟投料和外部探测不更新工时或预览，换过配方表时等待机器刻重新确认
    private boolean available() {
        if (display.getItem(SIZE).isEmpty()) return false;
        if (!(e.getLevel() instanceof ServerLevel level)) return true;
        if (selected==null || recipe==null || source!=level.getRecipeManager().getRecipes()) return false;
        var holder=level.getRecipeManager().byKey(selected).orElse(null);
        return holder!=null && holder.value()==recipe;
    }

    boolean returned(int slot) {
        int i=slot-FIRST;
        return (returns&(1<<i))!=0 && !e.getItem(slot).isEmpty() && !matches(display.getItem(i),e.getItem(slot));
    }

    // 同种原料先填最少的一格，齐平后轮流补货，模拟与实际插入按相同差额计算
    int limit(int slot,ItemStack stack,int n) {
        int count=e.getItem(slot).getCount();
        n=Math.min(n,Math.max(0,e.getMaxStackSize(stack)-count));
        for (int i=FIRST;i<FIRST+SIZE;i++) {
            if (i==slot || !matches(display.getItem(i-FIRST),stack)) continue;
            var other=e.getItem(i);
            if (!other.isEmpty() && !ItemStack.isSameItemSameComponents(other,stack)) continue;
            int difference=other.getCount()-count;
            if (difference<0) return 0;
            n=Math.min(n,Math.max(1,difference));
        }
        return n;
    }

    private boolean fits(ItemStack slot,ItemStack addition) {
        return (slot.isEmpty() || ItemStack.isSameItemSameComponents(slot,addition))
                && slot.getCount()+addition.getCount()<=e.getMaxStackSize(addition);
    }

    private boolean supplied() {
        if (display.getItem(SIZE).isEmpty()) return false;
        for (int i=0;i<SIZE;i++) if (!matches(display.getItem(i),e.getItem(FIRST+i))) return false;
        return true;
    }

    private CraftingInput.Positioned inputs() {
        var grid=NonNullList.withSize(SIZE,ItemStack.EMPTY);
        for (int i=0;i<SIZE;i++) grid.set(i,e.getItem(FIRST+i).copyWithCount(1));
        return CraftingInput.ofPositioned(3,3,grid);
    }

    private Batch snapshot(boolean verified) {
        var materials=new ItemStack[SIZE];
        for (int i=0;i<SIZE;i++) materials[i]=e.getItem(FIRST+i).copy();
        return new Batch(materials,e.getItem(2).copy(),e.getItem(4).copy(),verified);
    }

    private boolean sameMaterials() {
        if (batch==null) return false;
        for (int i=0;i<SIZE;i++)
            if (!ItemStack.isSameItemSameComponents(batch.materials[i],e.getItem(FIRST+i))) return false;
        return true;
    }

    // 只有原版普通配方在原料组件、数量和两处出料都没变时可略过中间步骤的试算
    private boolean unchanged() {
        if (!batch.verified) return false;
        for (int i=0;i<SIZE;i++) if (batch.materials[i].getCount()!=e.getItem(FIRST+i).getCount()) return false;
        return ItemStack.matches(batch.product,e.getItem(2)) && ItemStack.matches(batch.side,e.getItem(4));
    }

    private record Job(ItemStack product,ItemStack side,ItemStack[] next,int returns) {}

    // 每个非空格只提供一份独立实物副本，动态成品和余料都由同一条配方计算
    private Job plan(CraftingInput.Positioned position) {
        var level=e.getLevel();
        var grid=position.input();
        if (!recipe.matches(grid,level)) return null;
        var result=recipe.assemble(grid,level.registryAccess()).copy();
        if (result.isEmpty() || !result.isItemEnabled(level.enabledFeatures()) || !fits(e.getItem(2),result)) return null;
        var rest=recipe.getRemainingItems(inputs().input());
        if (rest.size()!=grid.size()) return null;
        var next=new ItemStack[SIZE];
        var side=e.getItem(4).copy();
        int mask=0;
        // 原版裁去四周空行空列，余料必须依偏移量放回实物格，保留中间的空位
        for (int i=0;i<grid.size();i++) {
            int cell=(position.top()+i/grid.width())*3+position.left()+i%grid.width();
            var left=e.getItem(FIRST+cell).copy();
            if (!left.isEmpty()) left.shrink(1);
            var back=rest.get(i);
            if (!back.isEmpty()) {
                if (fits(left,back)) {
                    left=back.copyWithCount(left.getCount()+back.getCount());
                    if (!matches(display.getItem(cell),left)) mask|=1<<cell;
                } else if (fits(side,back)) side=back.copyWithCount(side.getCount()+back.getCount());
                else return null;
            }
            next[cell]=left;
        }
        return new Job(result,side,next,mask);
    }

    int inspectionState() {
        if (!available() || !supplied()) return 0;
        return blocked || !fits(e.getItem(2),display.getItem(SIZE))?-1:STEPS;
    }

    boolean work(int speed) {
        if (e.tier<2 || !(e.getLevel() instanceof ServerLevel level) || e.isRemoved()) return false;
        refresh();
        blocked=false;
        boolean ready=recipe!=null && supplied();
        if (e.progress>0 && (!ready || !sameMaterials())) {
            e.progress=0;
            batch=null;
            e.changed();
        }
        if (!ready) return false;
        e.duration=STEPS;
        int cost=e.energyPerStep();
        int step=Math.min(speed,Math.min(e.energy/cost,STEPS-e.progress));
        if (step<=0) return false;
        boolean complete=e.progress+step==STEPS;
        if (!complete && e.progress>0 && unchanged()) {
            advance(step,cost);
            return true;
        }
        var job=plan(inputs());
        if (job==null) {
            blocked=true;
            return false;
        }
        if (!complete) {
            boolean ordinary=recipe.getClass()==ShapedRecipe.class || recipe.getClass()==ShapelessRecipe.class;
            if (batch==null || ordinary) batch=snapshot(ordinary);
            advance(step,cost);
            return true;
        }
        // 沿用原版合成器的成品处理，例如地图扩展只在真正完工时执行一次
        job.product.onCraftedBySystem(level);
        if (job.product.isEmpty() || !fits(e.getItem(2),job.product)) {
            blocked=true;
            return false;
        }
        e.energy-=cost*step;
        e.progress=0;
        batch=null;
        returns=job.returns;
        for (int i=0;i<SIZE;i++) if (job.next[i]!=null) e.setItem(FIRST+i,job.next[i]);
        e.setItem(4,job.side);
        e.setItem(2,job.product.copyWithCount(e.getItem(2).getCount()+job.product.getCount()));
        return true;
    }

    private void advance(int step,int cost) {
        e.energy-=cost*step;
        e.progress+=step;
        e.changed();
    }

    void save(CompoundTag tag,HolderLookup.Provider lookup) {
        var pattern=new CompoundTag();
        var samples=NonNullList.withSize(SIZE,ItemStack.EMPTY);
        for (int i=0;i<SIZE;i++) samples.set(i,display.getItem(i));
        ContainerHelper.saveAllItems(pattern,samples,lookup);
        if (selected!=null) pattern.putString("Recipe",selected.toString());
        if (locked) pattern.putBoolean("Locked",true);
        // 换料和下一次机器刻之间恰好卸载时，旧工时不能套到另一组工具上
        if (e.progress>0 && !sameMaterials()) pattern.putBoolean("Interrupted",true);
        int pending=0;
        for (int i=0;i<SIZE;i++) if (returned(FIRST+i)) pending|=1<<i;
        pattern.putInt("Returns",pending);
        tag.put("Pattern",pattern);
    }

    void load(CompoundTag tag,HolderLookup.Provider lookup) {
        var pattern=tag.getCompound("Pattern");
        display.clearContent();
        var samples=NonNullList.withSize(SIZE,ItemStack.EMPTY);
        ContainerHelper.loadAllItems(pattern,samples,lookup);
        for (int i=0;i<SIZE;i++) display.setItem(i,samples.get(i));
        selected=pattern.contains("Recipe")?ResourceLocation.tryParse(pattern.getString("Recipe")):null;
        locked=selected!=null && pattern.getBoolean("Locked");
        source=null;
        choices=List.of();
        choice=-1;
        returns=pattern.getInt("Returns");
        recipe=null;
        batch=tag.getInt("Progress")>0 && !pattern.getBoolean("Interrupted")?snapshot(false):null;
        blocked=false;
    }
}
