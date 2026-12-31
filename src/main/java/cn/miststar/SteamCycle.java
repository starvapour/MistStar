package cn.miststar;

import cn.miststar.GridPowerEntity.Access;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

// 两个阶段只交换蒸汽，不带出燃料或插件收益。汽轮机按实际吞吐发电，不再给蒸汽乘燃料倍率。
final class SteamCycle {
    static final int HEAT=4,YIELD=1;
    private final GridPowerEntity machine;
    final GridPowerWater feed;
    static final int RECOVERY=8;
    private int amount,mode,credit,output,recoveryCredit;
    private int moved;
    private long tick=Long.MIN_VALUE;

    SteamCycle(GridPowerEntity machine) {
        this.machine=machine;
        feed=machine.tank!=null?machine.tank:new GridPowerWater(machine);
    }

    static boolean supports(String kind,int tier) {
        return tier>=3 && tier<=5 && (kind.equals("generator") || kind.equals("solar_generator")
                || kind.equals("geothermal_generator"));
    }

    static boolean accepts(String line) { return line.equals("turbine") || line.equals("combined_cycle"); }

    static boolean produces(String line) {
        return line.equals("solar") || line.equals("fission") || line.equals("geothermal");
    }

    int amount() { return amount; }
    int water() { return feed.amount; }
    int capacity() { return PowerTuning.steamCapacity(); }
    int mode() { return mode; }
    int output() { return output; }
    boolean boiling(Factories.Line line) { return mode==1 && produces(line.id()); }
    boolean canFillWater(Factories.Line line) { return line.id().equals("solar") || line.id().equals(GridHydrogen.STATION) || boiling(line); }

    // 不把汽轮机的进汽仓当成另一个泵。拆站和换站后，余汽随时可以从橙口或手持气罐取回。
    boolean exhaust(Factories.Line line) { return boiling(line) || line.id().equals(GridHydrogen.STATION) || amount>0 && !accepts(line.id()); }
    int ports(Factories.Line line) {
        return (accepts(line.id())?1:0)|(exhaust(line)?2:0)|(canFillWater(line)?4:0);
    }

    void toggle() { mode^=1; }

    // 给水与反应堆外部冷却水源互不相关，拆站后的余汽按产物处理
    boolean discardWater() {
        if (feed.amount<=0) return false;
        feed.amount=0;
        return true;
    }

    boolean discardSteam(Factories.Line line) {
        if (amount<=0 || !accepts(line.id())) return false;
        amount=0;
        return true;
    }

    void save(CompoundTag tag) {
        if (amount>0) tag.putInt("Steam",amount);
        if (mode!=0) tag.putInt("SteamMode",mode);
        if (credit!=0) tag.putInt("SteamCredit",credit);
        if (recoveryCredit!=0) tag.putInt("ExhaustCredit",recoveryCredit);
        if (water()>0) tag.putInt("Water",water());
    }

    void load(CompoundTag tag) {
        amount=Math.max(0,tag.getInt("Steam"));
        mode=tag.getInt("SteamMode")==1?1:0;
        credit=Math.clamp(tag.getInt("SteamCredit"),0,HEAT-1);
        recoveryCredit=Math.clamp(tag.getInt("ExhaustCredit"),0,RECOVERY-1);
        feed.amount=Math.max(0,tag.getInt("Water"));
    }

    private int space() { return Math.max(0,capacity()-amount); }
    void begin() { output=0; }

    // 先按水和空仓预留，再让原有燃料流程释放这一部分。未满 1 mB 的热量仅在下一次制汽时抵扣。
    int budget(int rated) {
        return Math.clamp((long)Math.min(water(),space())*HEAT-credit,0,rated);
    }

    void boil(int heat) {
        if (heat<=0) return;
        credit+=heat;
        output=credit/HEAT;
        credit%=HEAT;
        feed.amount-=output;
        amount+=output;
        machine.setChanged();
    }

    int consume(int limit) {
        int n=Math.min(limit/YIELD,amount);
        amount-=n;
        return n*YIELD;
    }

    // 仅以燃气机组本次实际发电量计尾气余热，停水或汽仓已满就散热，不补记过去的电量。
    void recover(int generated) {
        int room=Math.min(water(),space());
        if (generated<=0 || room<=0) return;
        long available=(long)generated+recoveryCredit;
        output=(int)Math.min(room,available/RECOVERY);
        recoveryCredit=output==room?0:(int)(available%RECOVERY);
        feed.amount-=output;
        amount+=output;
        machine.setChanged();
    }

    private int remaining() {
        long now=machine.getLevel().getGameTime();
        if (tick!=now) {
            tick=now;
            moved=0;
        }
        return Math.max(0,PowerTuning.gasRate(machine.tier)-moved);
    }

    private void transfer(int delta) {
        moved+=Math.abs(delta);
        amount+=delta;
        machine.setChanged();
    }

    private boolean open(Access side,boolean input) {
        if (side.configured(machine)!=(input?1:3)) return false;
        var line=Factories.inspect(machine);
        return input?accepts(line.id()):exhaust(line);
    }

    IFluidHandler port(Direction side) { return port(Access.at(side)); }

    IFluidHandler port(Access side) {
        boolean input=side.configured(machine)==1;
        return open(side,input)?new Port(side,input):null;
    }

    private final class Port implements IFluidHandler {
        private final Access side;
        private final boolean input;
        Port(Access side,boolean input) { this.side=side; this.input=input; }
        private boolean available() { return machine.canHandleFluid() && open(side,input); }

        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) {
            return tank==0 && available()?Math.max(amount,capacity()):0;
        }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0 && available() && amount>0?new FluidStack(ReactorGases.steam(),amount):FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank,FluidStack stack) {
            return tank==0 && input && available() && ReactorGases.isSteam(stack);
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            if (!isFluidValid(0,stack) || action.execute() && machine.getLevel().isClientSide) return 0;
            int n=Math.min(stack.getAmount(),Math.min(space(),remaining()));
            if (n>0 && action.execute()) transfer(n);
            return n;
        }
        @Override public FluidStack drain(int max,FluidAction action) {
            if (max<=0 || input || !available() || action.execute() && machine.getLevel().isClientSide)
                return FluidStack.EMPTY;
            int n=Math.min(max,Math.min(remaining(),amount));
            if (n<=0) return FluidStack.EMPTY;
            if (action.execute()) transfer(-n);
            return new FluidStack(ReactorGases.steam(),n);
        }
        @Override public FluidStack drain(FluidStack stack,FluidAction action) {
            return ReactorGases.isSteam(stack)?drain(stack.getAmount(),action):FluidStack.EMPTY;
        }
    }

    boolean needsSteam() { return space()>0 && remaining()>0; }
    boolean canSend() { return amount>0 && remaining()>0; }

    boolean send(Direction side,IFluidHandler target) { return send(Access.at(side),target); }

    boolean send(Access side,IFluidHandler target) {
        int offer=Math.min(amount,remaining());
        if (offer<=0 || !side.live() || !open(side,false)) return false;
        int sent=Math.clamp(target.fill(new FluidStack(ReactorGases.steam(),offer),EXECUTE),0,offer);
        if (sent>0) transfer(-sent);
        return sent>0;
    }

    boolean pull(Direction side,IFluidHandler source) { return pull(Access.at(side),source); }

    boolean pull(Access side,IFluidHandler source) {
        int ask=Math.min(space(),remaining());
        if (ask<=0) return false;
        var offer=source.drain(new FluidStack(ReactorGases.steam(),ask),SIMULATE);
        if (offer.isEmpty()) {
            for (int i=0;i<source.getTanks();i++) {
                var sample=source.getFluidInTank(i);
                if (!ReactorGases.isSteam(sample)) continue;
                offer=source.drain(sample.copyWithAmount(ask),SIMULATE);
                if (!offer.isEmpty()) break;
            }
        }
        if (!ReactorGases.isSteam(offer) || !side.live() || !open(side,true)) return false;
        var got=source.drain(offer.copyWithAmount(Math.min(offer.getAmount(),ask)),EXECUTE);
        if (got.isEmpty()) return false;
        int n=!machine.isRemoved() && ReactorGases.isSteam(got)?Math.min(ask,got.getAmount()):0;
        if (n>0) transfer(n);
        if (got.getAmount()>n) source.fill(got.copyWithAmount(got.getAmount()-n),EXECUTE);
        return n>0;
    }

    // 只处理蒸汽与给水，其他介质留给原核燃料或热液接口。手持罐能带走不足一桶的余水。
    ItemInteractionResult interact(Player player,InteractionHand hand,Access face) {
        var stack=player.getItemInHand(hand);
        boolean gas=PhaseTankItem.isGasTank(stack);
        var held=PhaseTank.contents(stack);
        boolean pour=!held.isEmpty();
        if (pour && !(gas?ReactorGases.isSteam(held):held.is(Fluids.WATER) && held.isComponentsPatchEmpty()))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var level=player.level();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        var line=Factories.inspect(machine);
        if (!(pour?(gas?accepts(line.id()):canFillWater(line)):(gas?amount:water())>0))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var pos=machine.getBlockPos();
        if (!GridPower.canUseContainer(machine,player,stack,face) || !PhaseTank.valid(stack))
            return ItemInteractionResult.CONSUME;
        var container=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (container==null || container.getTanks()!=1) return ItemInteractionResult.CONSUME;
        int delta;
        if (pour) {
            delta=Math.min(held.getAmount(),gas?space():PowerTuning.waterCapacity()-water());
            if (delta<=0) return ItemInteractionResult.CONSUME;
            var moved=container.drain(held.copyWithAmount(delta),EXECUTE);
            if (moved.getAmount()!=delta || !FluidStack.isSameFluidSameComponents(moved,held))
                return ItemInteractionResult.CONSUME;
        } else {
            var offer=new FluidStack(gas?ReactorGases.steam():Fluids.WATER,gas?amount:water());
            int n=container.fill(offer,EXECUTE);
            if (n<=0 || n>offer.getAmount() || container.getFluidInTank(0).getAmount()!=n)
                return ItemInteractionResult.CONSUME;
            delta=-n;
        }
        if (gas) amount+=delta;
        else feed.amount+=delta;
        machine.setChanged();
        if (!pour || !player.hasInfiniteMaterials()) player.setItemInHand(hand,container.getContainer());
        level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,pos);
        return ItemInteractionResult.CONSUME;
    }

    // 共用一个面时，各仓仍独立校验方向和介质。单次请求只交给一个仓，不能让另一种气体顶替。
    static IFluidHandler join(IFluidHandler first,IFluidHandler second) {
        return first==null?second:second==null?first:new Joined(first,second);
    }

    private record Joined(IFluidHandler first,IFluidHandler second) implements IFluidHandler {
        @Override public int getTanks() { return first.getTanks()+second.getTanks(); }
        @Override public FluidStack getFluidInTank(int tank) {
            int n=first.getTanks();
            return tank<n?first.getFluidInTank(tank):second.getFluidInTank(tank-n);
        }
        @Override public int getTankCapacity(int tank) {
            int n=first.getTanks();
            return tank<n?first.getTankCapacity(tank):second.getTankCapacity(tank-n);
        }
        @Override public boolean isFluidValid(int tank,FluidStack stack) {
            int n=first.getTanks();
            return tank<n?first.isFluidValid(tank,stack):second.isFluidValid(tank-n,stack);
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            int n=first.fill(stack,action);
            return n!=0?n:second.fill(stack,action);
        }
        @Override public FluidStack drain(int max,FluidAction action) {
            var result=first.drain(max,action);
            return result.isEmpty()?second.drain(max,action):result;
        }
        @Override public FluidStack drain(FluidStack stack,FluidAction action) {
            var result=first.drain(stack,action);
            return result.isEmpty()?second.drain(stack,action):result;
        }
    }
}
