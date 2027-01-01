package cn.miststar;

import cn.miststar.ComputeServer.Coolant;
import cn.miststar.GridPowerEntity.Access;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

// 冷媒随控制器保存，拆站后仍可手动取回，只有适用的进液口接受新料
final class GridPowerWater {
    private static final Coolant[] PRIORITY={Coolant.HELIUM,Coolant.NITROGEN,Coolant.WATER};
    private final GridPowerEntity machine;
    int amount;
    private int moved;
    private long tick=Long.MIN_VALUE;

    GridPowerWater(GridPowerEntity machine) { this.machine=machine; }

    // 燃机进料面会把此口与燃料口合并，只有单独暴露时才是纯液口
    static boolean liquidOnly(IFluidHandler handler) { return handler instanceof Port; }

    static Coolant medium(FluidStack sample) {
        for (var type:PRIORITY) if (type.matches(sample,true)) return type;
        return null;
    }

    static boolean bucket(ItemStack stack) {
        return stack.is(Items.WATER_BUCKET) && stack.getCount()==1 && stack.getComponentsPatch().isEmpty();
    }

    private boolean room() { return amount<=PowerTuning.waterCapacity()-1000; }

    void emptyBucket() {
        if (machine.steam.coolantIndex()==0 && room() && bucket(machine.getItem(0))) {
            amount+=1000;
            machine.inventory.setItem(0,new ItemStack(Items.BUCKET));
        }
    }

    ItemInteractionResult interact(Player player,InteractionHand hand,Access face) {
        var stack=player.getItemInHand(hand);
        boolean pour=bucket(stack);
        if (face.port()==null && (face.side().getAxis()==Direction.Axis.Y || face.side()==machine.getBlockState().getValue(Machines.FACING))
                || !pour && !stack.is(Items.BUCKET)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var level=player.level();
        var pos=machine.getBlockPos();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!GridPower.canUseContainer(machine,player,stack,face)) return ItemInteractionResult.CONSUME;
        if (machine.steam.coolantIndex()!=0
                || (pour?!room() || !machine.steam.canFillWater(Factories.inspect(machine)):amount<1000))
            return ItemInteractionResult.CONSUME;
        amount+=pour?1000:-1000;
        machine.setChanged();
        if (!pour || !player.hasInfiniteMaterials())
            player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,new ItemStack(pour?Items.BUCKET:Items.WATER_BUCKET)));
        level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,pos);
        return ItemInteractionResult.CONSUME;
    }

    private int allowance() {
        long now=machine.getLevel().getGameTime();
        if (tick!=now) {
            moved=0;
            tick=now;
        }
        return Math.max(0,PowerTuning.waterRate(machine.tier)-moved);
    }

    private int remaining() { return Math.max(0,Math.min(allowance(),PowerTuning.waterCapacity()-amount)); }
    boolean needsWater() { return remaining()>0; }

    // 主动推送和外部抽取共用全站的单刻液体流量
    boolean canSend() { return amount>0 && allowance()>0; }

    boolean send(Access face,IFluidHandler target) {
        if (!machine.condensateOpen(face,true)) return false;
        int offer=Math.min(amount,allowance());
        if (offer<=0) return false;
        int sent=Math.clamp(target.fill(machine.steam.liquidStack(offer),EXECUTE),0,offer);
        if (sent>0) drainWater(sent);
        return sent>0;
    }

    private void drainWater(int n) {
        amount-=n;
        moved+=n;
        machine.setChanged();
    }

    void pull(Direction face,IFluidHandler from) { pull(Access.at(face),from); }

    void pull(Access face,IFluidHandler from) {
        int room=remaining();
        if (room<=0 || !machine.waterOpen(face,true)) return;
        var line=Factories.inspect(machine);
        // 按介质指定抽取，能越过混仓前排不兼容的流体，也不会让管道自选其他工质
        for (var type:PRIORITY) {
            if (!machine.steam.acceptsCoolant(type,line)) continue;
            var offer=from.drain(new FluidStack(type.fluid(true),room),SIMULATE);
            if (!type.matches(offer,true)) continue;
            if (!machine.waterOpen(face,true) || !machine.steam.acceptsCoolant(type,Factories.inspect(machine))) return;
            int ask=Math.min(room,offer.getAmount());
            var moved=from.drain(offer.copyWithAmount(ask),EXECUTE);
            if (moved.isEmpty()) continue;
            // 对端回调拆站时仍按已经交付的量入账，改换介质或超交的部分原样退回
            int n=!machine.isRemoved() && type.matches(moved,true)?Math.min(ask,moved.getAmount()):0;
            if (n>0) receive(type,n);
            if (n<moved.getAmount()) from.fill(moved.copyWithAmount(moved.getAmount()-n),EXECUTE);
            return;
        }
    }

    private void receive(Coolant type,int n) {
        machine.steam.addLiquid(type,n);
        moved+=n;
        machine.setChanged();
    }

    IFluidHandler port(Direction face) { return port(Access.at(face)); }

    IFluidHandler port(Access face) {
        return machine.waterOpen(face,false)?new Port(face,false):null;
    }

    IFluidHandler outlet(Access face) {
        return machine.condensateOpen(face,false)?new Port(face,true):null;
    }

    private final class Port implements IFluidHandler {
        private final Access face;
        private final boolean output;
        Port(Access face,boolean output) { this.face=face; this.output=output; }
        private boolean open() { return output?machine.condensateOpen(face,false):machine.waterOpen(face,false); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0 && open()?machine.steam.liquidStack(amount):FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) {
            return tank==0 && open()?Math.max(amount,PowerTuning.waterCapacity()):0;
        }
        private Coolant accepted(FluidStack stack) {
            var type=medium(stack);
            return !output && type!=null && open() && machine.steam.acceptsCoolant(type,Factories.inspect(machine))?type:null;
        }
        @Override public boolean isFluidValid(int tank,FluidStack fluid) {
            return tank==0 && accepted(fluid)!=null;
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            var type=accepted(stack);
            if (type==null || action.execute() && machine.getLevel().isClientSide) return 0;
            int n=Math.min(remaining(),stack.getAmount());
            if (n>0 && action.execute()) receive(type,n);
            return n;
        }
        @Override public FluidStack drain(int max,FluidAction action) {
            if (!output || max<=0 || !open() || action.execute() && machine.getLevel().isClientSide) return FluidStack.EMPTY;
            int n=Math.min(max,Math.min(allowance(),amount));
            if (n<=0) return FluidStack.EMPTY;
            if (action.execute()) drainWater(n);
            return machine.steam.liquidStack(n);
        }
        @Override public FluidStack drain(FluidStack request,FluidAction action) {
            return Coolant.WATER.matches(request,true)?drain(request.getAmount(),action):FluidStack.EMPTY;
        }
    }
}
