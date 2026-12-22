package cn.miststar;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;

final class StarEnchantMenu extends AbstractContainerMenu {
    private static final Set<String> EXCLUDED=Set.of("smite","bane_of_arthropods","soul_speed","impaling","channeling");
    private final ContainerLevelAccess access;
    private final SimpleContainer input=new SimpleContainer(2);
    private final Player owner;
    final int[] cost=new int[3],clue={-1,-1,-1},rank=new int[3];

    StarEnchantMenu(int id,Inventory inv) { this(id,inv,ContainerLevelAccess.NULL); }
    StarEnchantMenu(int id,Inventory inv,ContainerLevelAccess access) {
        super(StarEnchanting.MENU.get(),id);
        this.access=access;
        owner=inv.player;
        addSlot(new Slot(input,0,15,47) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean mayPlace(ItemStack stack) {
                // 容器先检查整叠再分出一本，书本的可附魔性按实际入槽数量判断
                return eligible(stack.is(Items.BOOK)?stack.copyWithCount(1):stack);
            }
        });
        addSlot(new Slot(input,1,35,47) {
            @Override public boolean mayPlace(ItemStack stack) { return catalyst(stack); }
        });
        for (int row=0;row<4;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inv,(row==3?0:(row+1)*9)+col,8+18*col,row==3?142:84+18*row));
        for (var data:List.of(cost,clue,rank)) for (int i=0;i<3;i++) addDataSlot(DataSlot.shared(data,i));
        input.addListener(c->refresh());
    }

    static boolean catalyst(ItemStack stack) {
        return stack.is(Items.LAPIS_LAZULI) || stack.is(Wildlife.get("flowing_crystal_reclaimed_shell"));
    }
    private static boolean eligible(ItemStack stack) {
        return !stack.isEmpty() && stack.isEnchantable() && (stack.getEnchantmentValue()>0
                || stack.getItem() instanceof RangedGear || stack.getItem() instanceof ElytraItem);
    }
    private static Stream<Holder<Enchantment>> weighted(Holder<Enchantment> holder) {
        var id=holder.unwrapKey().orElseThrow().location();
        if (id.getNamespace().equals("minecraft") && EXCLUDED.contains(id.getPath())) return Stream.empty();
        // 重复候选只改变原版抽签权重，同一附魔被选中后其所有副本会一同被兼容性筛选剔除
        return id.getNamespace().equals("miststar")?Stream.of(holder,holder,holder):Stream.of(holder);
    }

    static List<EnchantmentInstance> roll(RegistryAccess registry,ItemStack stack,int seed,int row,int cost) {
        var random=RandomSource.create(seed+row);
        var pool=registry.registryOrThrow(Registries.ENCHANTMENT).getTag(EnchantmentTags.IN_ENCHANTING_TABLE).orElseThrow()
                .stream().flatMap(StarEnchantMenu::weighted);
        // 原版鞘翅和部分器物附魔能力为零，按实物先筛选适用条目，再借书本的一点附魔能力抽取
        boolean fallback=stack.getEnchantmentValue()<=0;
        if (fallback) pool=pool.filter(h->stack.isPrimaryItemFor(h));
        var result=EnchantmentHelper.selectEnchantment(random,fallback?new ItemStack(Items.BOOK):stack,cost,pool);
        if (stack.is(Items.BOOK) && result.size()>1) result.remove(random.nextInt(result.size()));
        return result;
    }

    private void refresh() {
        access.execute((level,pos)->{
            var stack=input.getItem(0);
            int seed=owner.getEnchantmentSeed();
            var random=RandomSource.create(seed);
            int shelves=StarEnchanting.shelves(level,pos);
            var ids=level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).asHolderIdMap();
            var basis=stack.getEnchantmentValue()>0?stack:new ItemStack(Items.BOOK);
            for (int row=0;row<3;row++) {
                cost[row]=rank[row]=0;
                clue[row]=-1;
                if (!eligible(stack)) continue;
                int levelCost=EnchantmentHelper.getEnchantmentCost(random,row,shelves,basis);
                if (levelCost<row+1) continue;
                var result=roll(level.registryAccess(),stack,seed,row,levelCost);
                if (result.isEmpty()) continue;
                var first=result.getFirst();
                cost[row]=levelCost;
                clue[row]=ids.getId(first.enchantment);
                rank[row]=first.level;
            }
            broadcastChanges();
        });
    }

    boolean affordable(Player player,int row) {
        var fuel=input.getItem(1);
        return cost[row]>0 && (player.hasInfiniteMaterials() ||
                catalyst(fuel) && fuel.getCount()>row && player.experienceLevel>=cost[row]);
    }

    @Override public boolean clickMenuButton(Player player,int row) {
        if (player!=owner || row<0 || row>=3 || !stillValid(player)) return false;
        if (player.level().isClientSide) return affordable(player,row);
        // 重新核对书架、种子和输入，预览变化时仅刷新，不消耗触媒
        int oldCost=cost[row],oldClue=clue[row],oldRank=rank[row];
        refresh();
        if (!affordable(player,row) || oldCost!=cost[row] || oldClue!=clue[row] || oldRank!=rank[row]) return false;
        var stack=input.getItem(0);
        var list=roll(player.registryAccess(),stack,player.getEnchantmentSeed(),row,cost[row]);
        if (list.isEmpty()) return false;
        int spent=row+1;
        player.onEnchantmentPerformed(stack,spent);
        var result=stack.is(Items.BOOK)?stack.transmuteCopy(Items.ENCHANTED_BOOK):stack;
        for (var e:list) result.enchant(e.enchantment,e.level);
        input.getItem(1).consume(spent,player);
        input.setItem(0,result);
        player.awardStat(Stats.ENCHANT_ITEM);
        if (player instanceof ServerPlayer server) {
            CriteriaTriggers.ENCHANTED_ITEM.trigger(server,result,spent);
            Survey.inscribed(server,result);
        }
        access.execute((level,pos)->level.playSound(null,pos,SoundEvents.ENCHANTMENT_TABLE_USE,SoundSource.BLOCKS,1,.95f));
        return true;
    }

    @Override public boolean stillValid(Player player) { return stillValid(access,player,StarEnchanting.BLOCK.get()); }
    @Override public void removed(Player player) {
        super.removed(player);
        access.execute((level,pos)->clearContainer(player,input));
    }
    @Override public ItemStack quickMoveStack(Player player,int index) {
        var slot=slots.get(index);
        var stack=slot.getItem();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        var copy=stack.copy();
        int target=catalyst(stack)?1:0;
        if (index<2) {
            if (!moveItemStackTo(stack,2,slots.size(),true)) return ItemStack.EMPTY;
        } else if (!slots.get(target).mayPlace(stack) || !moveItemStackTo(stack,target,target+1,false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return copy;
    }
}
