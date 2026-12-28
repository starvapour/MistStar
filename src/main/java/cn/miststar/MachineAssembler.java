package cn.miststar;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.bus.api.IEventBus;

final class MachineAssembler {
    static final int FIRST=5, SIZE=9, STEPS=40;
    private final MachineEntity e;
    // 只将样本和预览同步给查看菜单的玩家，库存、管道与拆机只处理机身的实物
    final SimpleContainer display=new SimpleContainer(SIZE+1);
    private ResourceLocation selected;
    private CraftingRecipe recipe;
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
        if (index<0 || index>=SIZE || e.tier<2 || !(e.getLevel() instanceof ServerLevel level)) return false;
        // 仍待取出的余料不随标记丢失，取净后补入的原料也不能被认作旧余料
        int slot=FIRST+index;
        if (!returned(slot) || matches(sample,e.getItem(slot))) returns&=~(1<<index);
        display.setItem(index,sample.copyWithCount(1));
        // 修改样本只重置工时，不挪动已经投入的物品
        e.progress=0;
        batch=null;
        blocked=false;
        var choice=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,pattern(),level);
        selected=choice.isPresent()?choice.get().id():null;
        recipe=null;
        display.setItem(SIZE,ItemStack.EMPTY);
        refresh();
        e.changed();
        return true;
    }

    // 重载后只复查玩家选定的配方，不能自动切换到其他同原料配方
    private void refresh() {
        if (selected==null || !(e.getLevel() instanceof ServerLevel level)) return;
        var holder=level.getRecipeManager().byKey(selected).orElse(null);
        var current=holder!=null && holder.value() instanceof CraftingRecipe r?r:null;
        if (current==recipe) return;
        if (recipe!=null) {
            e.progress=0;
            batch=null;
            e.changed();
        }
        recipe=current;
        var grid=pattern();
        var result=recipe!=null && !grid.isEmpty() && recipe.matches(grid,level)
                ?recipe.assemble(grid,level.registryAccess()):ItemStack.EMPTY;
        display.setItem(SIZE,result.isItemEnabled(level.enabledFeatures())?result.copy():ItemStack.EMPTY);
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
        int step=Math.min(speed,Math.min(e.energy/16,STEPS-e.progress));
        if (step<=0) return false;
        boolean complete=e.progress+step==STEPS;
        if (!complete && e.progress>0 && unchanged()) {
            advance(step);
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
            advance(step);
            return true;
        }
        // 沿用原版合成器的成品处理，例如地图扩展只在真正完工时执行一次
        job.product.onCraftedBySystem(level);
        if (job.product.isEmpty() || !fits(e.getItem(2),job.product)) {
            blocked=true;
            return false;
        }
        e.energy-=16*step;
        e.progress=0;
        batch=null;
        returns=job.returns;
        for (int i=0;i<SIZE;i++) if (job.next[i]!=null) e.setItem(FIRST+i,job.next[i]);
        e.setItem(4,job.side);
        e.setItem(2,job.product.copyWithCount(e.getItem(2).getCount()+job.product.getCount()));
        return true;
    }

    private void advance(int step) {
        e.energy-=16*step;
        e.progress+=step;
        e.changed();
    }

    void save(CompoundTag tag,HolderLookup.Provider lookup) {
        var pattern=new CompoundTag();
        var samples=NonNullList.withSize(SIZE,ItemStack.EMPTY);
        for (int i=0;i<SIZE;i++) samples.set(i,display.getItem(i));
        ContainerHelper.saveAllItems(pattern,samples,lookup);
        if (selected!=null) pattern.putString("Recipe",selected.toString());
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
        returns=pattern.getInt("Returns");
        recipe=null;
        batch=tag.getInt("Progress")>0 && !pattern.getBoolean("Interrupted")?snapshot(false):null;
        blocked=false;
    }
}
