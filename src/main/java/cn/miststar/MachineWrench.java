package cn.miststar;

import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

final class MachineWrench extends Item {
    // 只抑制当前被收回的方块实体的散落，邻居更新或别的玩家拆机不受影响。
    private static final ThreadLocal<BlockEntity> REMOVING=new ThreadLocal<>();
    private static final int ICE=-1;
    private final int tier;

    private MachineWrench(int tier) {
        super(new Properties().stacksTo(1));
        this.tier=tier;
    }

    static void register() {
        for (String id:MachineGuide.WRENCHES) {
            int tier=id.startsWith("ice_")?ICE:MachineGuide.WRENCHES.indexOf(id);
            Wildlife.item(id,()->new MachineWrench(tier));
        }
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event)->{
            var stack=event.getItemStack();
            if (stack.has(DataComponents.BLOCK_ENTITY_DATA) && stack.getItem() instanceof BlockItem item
                    && (item.getBlock() instanceof Machines.Housing || item.getBlock() instanceof MetalTable))
                event.getToolTip().add(Component.translatable("machine.miststar.packed").withColor(0x94d9dc));
        });
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        if (tier==ICE) return;
        lines.add(Component.translatable("wrench.miststar.current",WrenchMenu.label(mode(stack))).withColor(0x8ce2fa));
        lines.add(Component.translatable("machine.miststar.wrench_hint").withColor(0x94d9dc));
        if (mode(stack)==1) {
            lines.add(Component.translatable("wrench.miststar.pipe").withColor(0xadbec9));
            if (network(stack)) lines.add(Component.translatable("wrench.miststar.network").withColor(0xffc76d));
        }
    }

    static boolean adjustable(ItemStack stack) {
        return stack.getItem() instanceof MachineWrench tool && tool.tier!=ICE;
    }

    private static boolean flag(ItemStack stack,String key) {
        return adjustable(stack) && stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).contains(key);
    }

    static int mode(ItemStack stack) { return flag(stack,"ConfigurePorts")?1:0; }
    static boolean network(ItemStack stack) { return flag(stack,"NetworkWalls"); }

    static void setMode(ItemStack stack,int mode,boolean network) {
        if (!adjustable(stack) || mode<0 || mode>1) return;
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{
            if (mode==1) tag.putBoolean("ConfigurePorts",true);
            else tag.remove("ConfigurePorts");
            if (network) tag.putBoolean("NetworkWalls",true);
            else tag.remove("NetworkWalls");
        });
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (tier==ICE || !stack.is(this) || player.isSpectator()
                || player.pick(player.blockInteractionRange(),1,false).getType()!=HitResult.Type.MISS)
            return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer sp) WrenchMenu.open(sp,hand);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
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
            EquipmentEnergy.restore(result,power.energy);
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
                || !stack.is(this) || !player.getItemInHand(ctx.getHand()).is(this)) return InteractionResult.FAIL;
        if (tier!=ICE && grade>tier) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("machine.miststar.wrench_tier"),true);
            return InteractionResult.FAIL;
        }
        if (mode(stack)==1) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (!(player instanceof ServerPlayer sp) || !player.mayUseItemAt(pos,ctx.getClickedFace(),stack))
                return InteractionResult.FAIL;
            boolean changed=state.getBlock() instanceof Conduits.Pipe
                    ?WrenchPipes.configure(sp,ctx,tier,network(stack))
                    :WrenchPorts.cycle(sp,pos,ctx.getClickedFace(),player.isShiftKeyDown());
            if (changed) level.playSound(null,pos,SoundEvents.LEVER_CLICK,SoundSource.BLOCKS,.45f,1.25f);
            else sp.displayClientMessage(Component.translatable("wrench.miststar.unavailable"),true);
            return InteractionResult.CONSUME;
        }
        boolean pickup=player.isShiftKeyDown();
        if (!pickup && !state.hasProperty(Machines.FACING)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || REMOVING.get()!=null) return InteractionResult.FAIL;
        if (tier==ICE) {
            sp.displayClientMessage(Component.translatable("machine.miststar.ice_wrench"),true);
            return InteractionResult.CONSUME;
        }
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
        // 同位素机从数控起步，第一台沿用铁制火力机的发电部件。
        if (first.getPath().equals("iron_generator") && next.getPath().equals("cnc_isotope_generator")) return true;
        return (models.size()>=MachineGuide.TIERS.size() || MachineGuide.source(first.getPath()).equals("machine_"+MachineGuide.ISOTOPE))
                && index>=0 && index+1<models.size()-1 && models.get(index+1).equals(next.getPath());
    }

    static boolean upgrade(ItemStack source,ItemStack result,HolderLookup.Provider access) {
        if (source.getCount()!=1 || result.getCount()!=1 || !isNext(source.getItem(),result.getItem())) return false;
        if (source.has(DataComponents.CUSTOM_NAME)) result.set(DataComponents.CUSTOM_NAME,source.get(DataComponents.CUSTOM_NAME));
        if (source.getItem() instanceof MachineWrench) {
            setMode(result,mode(source),network(source));
            return true;
        }
        if (PhaseTank.tier(source)>=0) return PhaseTank.upgrade(source,result);
        if (Block.byItem(source.getItem()) instanceof Conduits.Pipe) return Conduits.upgrade(source,result,access);
        var block=Block.byItem(source.getItem());
        if (!(block instanceof Machines.Housing)) return false;
        if (EquipmentEnergy.storesEnergy(source)) EquipmentEnergy.restore(result,EquipmentEnergy.get(source));
        var data=source.get(DataComponents.BLOCK_ENTITY_DATA);
        if (data==null) return true;
        var tag=data.copyTag();
        if (block instanceof Machines.Processor) {
            if (!"miststar:processor".equals(tag.getString("id"))) return false;
            for (String key:List.of("Wear","Progress","Duration","Recipe","FractionalStep","HeatCredit")) tag.remove(key);
        } else if (block instanceof GridPower.Unit unit) {
            if (!"miststar:grid_power".equals(tag.getString("id"))) return false;
            if (!unit.generator) tag.remove("Energy");
            // 铁制机没有独立的推送开关，只有开过输出面的机身才继承自动送电
            if (unit.tier==2 && java.util.Arrays.stream(tag.getIntArray("Sides")).noneMatch(side->side==2))
                tag.remove("Push");
        } else return false;
        result.set(DataComponents.BLOCK_ENTITY_DATA,CustomData.of(tag));
        result.set(DataComponents.MAX_STACK_SIZE,1);
        return true;
    }
}
