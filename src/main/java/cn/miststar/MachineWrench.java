package cn.miststar;

import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

final class MachineWrench extends Item {
    // 只抑制当前被收回的方块实体的散落，邻居更新或别的玩家拆机不受影响。
    private static final ThreadLocal<BlockEntity> REMOVING=new ThreadLocal<>();
    private final int tier;

    private MachineWrench(int tier) {
        super(new Properties().stacksTo(1));
        this.tier=tier;
    }

    static void register() {
        for (String grade:MachineGuide.TIERS)
            Wildlife.item(grade+"_machine_wrench",()->new MachineWrench(MachineGuide.TIERS.indexOf(grade)));
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event)->{
            var stack=event.getItemStack();
            if (stack.has(DataComponents.BLOCK_ENTITY_DATA) && stack.getItem() instanceof BlockItem item
                    && (item.getBlock() instanceof Machines.Housing || item.getBlock() instanceof MetalTable))
                event.getToolTip().add(Component.translatable("machine.miststar.packed").withColor(0x94d9dc));
        });
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("machine.miststar.wrench_hint").withColor(0x94d9dc));
    }

    static boolean packing(BlockEntity entity) { return entity!=null && REMOVING.get()==entity; }

    private static int required(BlockState state) {
        if (state.getBlock() instanceof Factories.Module module) return module.toolTier();
        if (state.getBlock() instanceof Machines.Housing housing) return housing.tier==6?2:housing.tier;
        if (state.getBlock() instanceof MetalTable) return 2;
        if (state.getBlock() instanceof Conduits.Pipe pipe) return pipe.tier==6?2:pipe.tier;
        return PhaseTank.toolTier(state);
    }

    private static ItemStack pack(BlockState state,BlockEntity entity,HolderLookup.Provider access) {
        if (Conduits.toolTier(state)>=0) return Conduits.pack(state,entity);
        if (PhaseTank.toolTier(state)>=0) return PhaseTank.pack(state,entity);
        var result=new ItemStack(state.getBlock());
        if (state.getBlock() instanceof Factories.Module || !state.hasBlockEntity()) return result;
        if (entity==null || entity.isRemoved() || entity.getBlockState()!=state) return ItemStack.EMPTY;
        if (!(entity instanceof MachineEntity || entity instanceof GridPowerEntity || entity instanceof MetalTable.Grid))
            return ItemStack.EMPTY;
        entity.saveToItem(result,access);
        result.set(DataComponents.MAX_STACK_SIZE,1);
        if (entity instanceof MachineEntity machine && machine.wear>0)
            CustomData.update(DataComponents.CUSTOM_DATA,result,data->data.putInt("miststar_wear",machine.wear));
        if (entity instanceof GridPowerEntity power && !power.generator) {
            // 手持电池可继续充放电，放置时只采用物品上的实际剩余电量。
            EquipmentEnergy.set(result,power.energy);
            CustomData.update(DataComponents.BLOCK_ENTITY_DATA,result,data->data.remove("Energy"));
        }
        return result;
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack,UseOnContext ctx) {
        var level=ctx.getLevel();
        var pos=ctx.getClickedPos();
        var state=level.getBlockState(pos);
        int grade=required(state);
        if (grade<0) return InteractionResult.PASS;
        var player=ctx.getPlayer();
        if (player==null || !player.mayBuild() || player.isSpectator() || !player.isAlive()
                || !player.canInteractWithBlock(pos,0) || !level.mayInteract(player,pos)
                || player.getItemInHand(ctx.getHand()).getItem()!=this) return InteractionResult.FAIL;
        if (grade>tier) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("machine.miststar.wrench_tier"),true);
            return InteractionResult.FAIL;
        }
        boolean pickup=player.isShiftKeyDown();
        if (!pickup && !state.hasProperty(Machines.FACING)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || REMOVING.get()!=null) return InteractionResult.FAIL;
        var entity=level.getBlockEntity(pos);
        if (CommonHooks.fireBlockBreak(level,sp.gameMode.getGameModeForPlayer(),sp,pos,state).isCanceled()
                || state!=level.getBlockState(pos) || entity!=level.getBlockEntity(pos)) return InteractionResult.FAIL;
        if (!pickup) {
            if (!level.setBlock(pos,state.setValue(Machines.FACING,state.getValue(Machines.FACING).getClockWise()),
                    Block.UPDATE_ALL)) return InteractionResult.FAIL;
            level.invalidateCapabilities(pos);
        } else {
            var item=pack(state,entity,level.registryAccess());
            if (item.isEmpty()) {
                sp.displayClientMessage(Component.translatable("machine.miststar.wrench_busy"),true);
                return InteractionResult.FAIL;
            }
            try {
                REMOVING.set(entity);
                if (!level.removeBlock(pos,false)) return InteractionResult.FAIL;
            } finally {
                REMOVING.remove();
            }
            var inventory=sp.getInventory();
            if (inventory.getFreeSlot()<0 && inventory.getSlotWithRemainingSpace(item)<0)
                Block.popResource(level,pos,item);
            else inventory.placeItemBackInInventory(item);
        }
        level.playSound(null,pos,SoundEvents.IRON_TRAPDOOR_CLOSE,SoundSource.BLOCKS,.55f,pickup?.85f:1.3f);
        return InteractionResult.CONSUME;
    }

    // 只认同系列的下一级，目录末尾的冰雕没有升级配方。
    static boolean isNext(Item from,Item to) {
        var first=BuiltInRegistries.ITEM.getKey(from);
        var next=BuiltInRegistries.ITEM.getKey(to);
        if (!first.getNamespace().equals("miststar") || !next.getNamespace().equals("miststar")) return false;
        var models=MachineGuide.models(MachineGuide.source(first.getPath()));
        int index=models.indexOf(first.getPath());
        return models.size()>=MachineGuide.TIERS.size() && index>=0 && index+1<MachineGuide.TIERS.size()
                && models.get(index+1).equals(next.getPath());
    }

    static boolean upgrade(ItemStack source,ItemStack result,HolderLookup.Provider access) {
        if (source.getCount()!=1 || result.getCount()!=1 || !isNext(source.getItem(),result.getItem())) return false;
        if (source.has(DataComponents.CUSTOM_NAME)) result.set(DataComponents.CUSTOM_NAME,source.get(DataComponents.CUSTOM_NAME));
        if (source.getItem() instanceof MachineWrench) return true;
        if (PhaseTank.tier(source)>=0) return PhaseTank.upgrade(source,result);
        if (Block.byItem(source.getItem()) instanceof Conduits.Pipe) return Conduits.upgrade(source,result,access);
        var block=Block.byItem(source.getItem());
        if (!(block instanceof Machines.Housing)) return false;
        if (EquipmentEnergy.storesEnergy(source)) EquipmentEnergy.set(result,EquipmentEnergy.get(source));
        var data=source.get(DataComponents.BLOCK_ENTITY_DATA);
        if (data==null) return true;
        var tag=data.copyTag();
        if (block instanceof Machines.Processor) {
            if (!"miststar:processor".equals(tag.getString("id"))) return false;
            for (String key:List.of("Wear","Progress","Duration","Recipe","FractionalStep","HeatCredit")) tag.remove(key);
        } else if (block instanceof GridPower.Unit unit) {
            if (!"miststar:grid_power".equals(tag.getString("id"))) return false;
            if (!unit.generator) tag.remove("Energy");
        } else return false;
        result.set(DataComponents.BLOCK_ENTITY_DATA,CustomData.of(tag));
        result.set(DataComponents.MAX_STACK_SIZE,1);
        return true;
    }
}
