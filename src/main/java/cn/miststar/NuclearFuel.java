package cn.miststar;

import cn.miststar.GridPowerEntity.Access;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

// 机组拆走后，待结算批次、原料与产物仍留在原控制器。两路氚分别存放，不能换站直接抵扣。
final class NuclearFuel {
    static final int BATCH=100;
    static final int FISSION=1,FUSION=2;
    private static final int DEUTERIUM=0,TRITIUM=1,HELIUM=2,PRODUCT_TRITIUM=3;
    private final GridPowerEntity machine;
    private final int[] stock=new int[4];
    private int pending,used,coolant,coolantUsed,cooling;
    private long tick=Long.MIN_VALUE;

    NuclearFuel(GridPowerEntity machine) { this.machine=machine; }

    static boolean supports(String kind,int tier) {
        return kind.equals("generator") && (tier==4 || tier==5);
    }

    private static int type(String station) {
        return switch (station) {
            case "fission" -> FISSION;
            case "fusion" -> FUSION;
            default -> 0;
        };
    }

    static int type(Factories.Line line) { return type(line.id()); }

    static Fluid fluid(int index) {
        return switch (index) {
            case DEUTERIUM -> ReactorGases.deuterium();
            case TRITIUM,PRODUCT_TRITIUM -> ReactorGases.tritium();
            case HELIUM -> ReactorGases.helium();
            default -> throw new IndexOutOfBoundsException(index);
        };
    }

    int gas(int index) { return stock[index]; }
    int pending() { return pending; }
    int coolant() { return coolant; }

    boolean discardFeed(GridPowerMenu.Feed feed) {
        if (machine.tier!=5) return false;
        if (feed==GridPowerMenu.Feed.LIQUID_HELIUM) {
            if (coolant<=0) return false;
            coolant=0;
            return true;
        }
        int index=feed.tank;
        if ((index!=DEUTERIUM && index!=TRITIUM) || stock[index]<=0) return false;
        stock[index]=0;
        return true;
    }

    // 单批点火时锁定功率、总热量和氦回收量，不能中途装拆磁体或补液重算。
    int cooling() {
        if (pending==FUSION) return cooling;
        if (machine.tier!=5 || coolant<BATCH || space(HELIUM)<2*BATCH) return 0;
        return machine.getItem(3).is(Machines.item("cryogenic_magnet"))?2:1;
    }
    static int power(int rated,int mode) { return PowerTuning.scale(rated,100+50*mode); }
    static int batchEnergy(int base,int mode) { return PowerTuning.scale(base,100+20*mode); }
    static Fluid liquid() { return ProcessFluids.get("liquid_helium"); }
    static boolean cryogen(FluidStack stack) {
        return !stack.isEmpty() && stack.is(liquid()) && stack.isComponentsPatchEmpty();
    }

    boolean residue() {
        for (int n:stock) if (n>0) return true;
        return pending!=0 || !machine.getItem(2).isEmpty();
    }

    void save(CompoundTag tag) {
        if (residue()) tag.putIntArray("ReactorGas",stock.clone());
        if (pending!=0) tag.putInt("ReactorPending",pending);
        if (coolant>0) tag.putInt("LiquidHelium",coolant);
        if (cooling>0) tag.putInt("FusionCooling",cooling);
    }

    void load(CompoundTag tag) {
        int[] amounts=tag.getIntArray("ReactorGas");
        for (int i=0;i<stock.length;i++) stock[i]=i<amounts.length?Math.max(0,amounts[i]):0;
        int reactor=type(machine.station());
        pending=machine.heat>0 && reactor==tag.getInt("ReactorPending")?reactor:0;
        coolant=machine.tier==5?Math.max(0,tag.getInt("LiquidHelium")):0;
        cooling=pending==FUSION?Math.clamp(tag.getInt("FusionCooling"),0,2):0;
    }

    private int space(int index) { return Math.max(0,PowerTuning.gasCapacity()-stock[index]); }

    // 开始前和继续释放余热前都留足整批空间。运行中下调容量时暂停，旧存量仍可取出。
    boolean ready(int reactor) {
        if (pending!=0 && pending!=reactor) return false;
        if (reactor==FUSION) return space(HELIUM)>=(cooling()>0?2:1)*BATCH;
        var rod=machine.getItem(2);
        return reactor==FISSION && space(PRODUCT_TRITIUM)>=BATCH && (rod.isEmpty()
                || rod.is(Machines.item("spent_fuel_rod")) && rod.getComponentsPatch().isEmpty()
                    && rod.getCount()<machine.inventory.getMaxStackSize(rod));
    }

    int start(Factories.Line line) {
        int reactor=type(line);
        if (pending!=0 || reactor==0) return 0;
        int batch;
        if (reactor==FUSION && stock[DEUTERIUM]>=BATCH && stock[TRITIUM]>=BATCH) {
            batch=PowerStation.gasYield(line);
            if (batch<=0) return 0;
            stock[DEUTERIUM]-=BATCH;
            stock[TRITIUM]-=BATCH;
            machine.fuelVisual=-BuiltInRegistries.FLUID.getId(fluid(DEUTERIUM));
        } else {
            var solid=machine.getItem(0);
            batch=PowerStation.yieldFE(line,machine.kind,machine.tier,solid);
            if (batch<=0) return 0;
            machine.fuelVisual=Item.getId(solid.getItem());
            machine.inventory.removeItem(0,1);
        }
        if (reactor==FUSION) {
            cooling=cooling();
            if (cooling>0) {
                coolant-=BATCH;
                batch=batchEnergy(batch,cooling);
            }
        }
        pending=reactor;
        return batch;
    }

    void complete() {
        int reactor=pending;
        pending=0;
        if (reactor==FISSION) {
            stock[PRODUCT_TRITIUM]+=BATCH;
            machine.inventory.setItem(2,new ItemStack(Machines.item("spent_fuel_rod"),machine.getItem(2).getCount()+1));
        } else if (reactor==FUSION) {
            stock[HELIUM]+=cooling>0?2*BATCH:BATCH;
            cooling=0;
        }
    }

    // 蓝口进氘氚，橙口出氦和副产氚。输入口与输出口共用当刻气体输送额度。
    private int remaining() {
        long now=machine.getLevel().getGameTime();
        if (tick!=now) {
            tick=now;
            used=coolantUsed=0;
        }
        return Math.max(0,PowerTuning.gasRate(machine.tier)-used);
    }

    private static boolean matches(int index,FluidStack sample) {
        return !sample.isEmpty() && sample.isComponentsPatchEmpty() && sample.is(fluid(index));
    }

    private void move(int index,int change) {
        stock[index]+=change;
        used+=Math.abs(change);
        machine.setChanged();
    }

    private boolean inlet() { return type(Factories.inspect(machine))==FUSION; }

    private int coolantRoom() { return Math.max(0,PowerTuning.gasCapacity()-coolant); }
    private int coolantLimit() {
        remaining();
        return Math.min(coolantRoom(),Math.max(0,TankTuning.rate(false,machine.tier)-coolantUsed));
    }
    private void putCoolant(int amount) {
        coolant+=amount;
        coolantUsed+=amount;
        machine.setChanged();
    }

    // 液氦只经液体能力进料，化学品接口仍只公开氘氚两路。
    IFluidHandler coolantPort(Access side) {
        return new IFluidHandler() {
            private boolean open(int tank) {
                return tank==0 && machine.canHandleFluid() && side.live() && side.configured(machine)==1 && inlet();
            }
            @Override public int getTanks() { return 1; }
            @Override public int getTankCapacity(int tank) { return open(tank)?Math.max(coolant,PowerTuning.gasCapacity()):0; }
            @Override public FluidStack getFluidInTank(int tank) {
                return open(tank) && coolant>0?new FluidStack(liquid(),coolant):FluidStack.EMPTY;
            }
            @Override public boolean isFluidValid(int tank,FluidStack stack) { return open(tank) && cryogen(stack); }
            @Override public int fill(FluidStack stack,FluidAction action) {
                if (!isFluidValid(0,stack) || action.execute() && machine.getLevel().isClientSide) return 0;
                int n=Math.min(stack.getAmount(),coolantLimit());
                if (n>0 && action.execute()) putCoolant(n);
                return n;
            }
            @Override public FluidStack drain(int n,FluidAction action) { return FluidStack.EMPTY; }
            @Override public FluidStack drain(FluidStack stack,FluidAction action) { return FluidStack.EMPTY; }
        };
    }

    boolean pullCoolant(Access side,IFluidHandler source) {
        int room=coolantLimit();
        if (room<=0) return false;
        var offer=source.drain(new FluidStack(liquid(),room),SIMULATE);
        if (!cryogen(offer) || !side.live() || side.configured(machine)!=1 || !inlet()) return false;
        var moved=source.drain(offer.copyWithAmount(Math.min(room,offer.getAmount())),EXECUTE);
        if (moved.isEmpty()) return false;
        int n=cryogen(moved) && side.live() && side.configured(machine)==1 && inlet()?Math.min(room,moved.getAmount()):0;
        if (n>0) putCoolant(n);
        if (moved.getAmount()>n) source.fill(moved.copyWithAmount(moved.getAmount()-n),EXECUTE);
        return n>0;
    }

    ItemInteractionResult coolantInteraction(Player player,InteractionHand hand,Access face) {
        var stack=player.getItemInHand(hand);
        var level=player.level();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!GridPower.canUseContainer(machine,player,stack,face) || !PhaseTank.valid(stack)) return ItemInteractionResult.CONSUME;
        var tank=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (tank==null || tank.getTanks()!=1) return ItemInteractionResult.CONSUME;
        var held=tank.getFluidInTank(0);
        boolean pour=!held.isEmpty();
        if (pour) {
            if (!cryogen(held) || !inlet()) return ItemInteractionResult.CONSUME;
            int n=Math.min(held.getAmount(),coolantRoom());
            if (n<=0 || !FluidStack.matches(tank.drain(held.copyWithAmount(n),EXECUTE),held.copyWithAmount(n)))
                return ItemInteractionResult.CONSUME;
            coolant+=n;
        } else {
            int n=tank.fill(new FluidStack(liquid(),coolant),EXECUTE);
            if (n<=0 || n>coolant || tank.getFluidInTank(0).getAmount()!=n) return ItemInteractionResult.CONSUME;
            coolant-=n;
        }
        machine.setChanged();
        if (!pour || !player.hasInfiniteMaterials()) player.setItemInHand(hand,tank.getContainer());
        level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,machine.getBlockPos());
        return ItemInteractionResult.CONSUME;
    }

    IFluidHandler port(Direction side) { return port(Access.at(side)); }

    IFluidHandler port(Access side) {
        int mode=side.mode(machine);
        return mode==1 && inlet() || mode==3 && machine.exhaustPort()?new Port(side,mode==1):null;
    }

    private final class Port implements IFluidHandler {
        private final Access side;
        private final boolean input;
        Port(Access side,boolean input) { this.side=side; this.input=input; }
        private int index(int tank) { return input?tank:tank+2; }
        private boolean open() {
            return machine.canHandleFluid() && side.mode(machine)==(input?1:3)
                    && (input?inlet():machine.exhaustPort());
        }
        private boolean usable(FluidAction action) {
            return open() && (!action.execute() || !machine.getLevel().isClientSide);
        }
        @Override public int getTanks() { return 2; }
        @Override public int getTankCapacity(int tank) {
            return tank>=0 && tank<2 && open()?Math.max(PowerTuning.gasCapacity(),stock[index(tank)]):0;
        }
        @Override public FluidStack getFluidInTank(int tank) {
            if (tank<0 || tank>=2 || !open() || stock[index(tank)]==0) return FluidStack.EMPTY;
            return new FluidStack(fluid(index(tank)),stock[index(tank)]);
        }
        @Override public boolean isFluidValid(int tank,FluidStack sample) {
            return input && tank>=0 && tank<2 && matches(tank,sample) && open();
        }
        @Override public int fill(FluidStack sample,FluidAction action) {
            if (!input || !usable(action)) return 0;
            int index=matches(DEUTERIUM,sample)?DEUTERIUM:matches(TRITIUM,sample)?TRITIUM:-1;
            if (index<0) return 0;
            int n=Math.min(sample.getAmount(),Math.min(space(index),remaining()));
            if (n>0 && action.execute()) move(index,n);
            return n;
        }
        private FluidStack take(int max,FluidStack filter,FluidAction action) {
            if (input || max<=0 || !usable(action)) return FluidStack.EMPTY;
            for (int index=HELIUM;index<=PRODUCT_TRITIUM;index++) {
                if (stock[index]==0 || !filter.isEmpty() && !matches(index,filter)) continue;
                int n=Math.min(max,Math.min(stock[index],remaining()));
                if (n<=0) break;
                if (action.execute()) move(index,-n);
                return new FluidStack(fluid(index),n);
            }
            return FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int max,FluidAction action) { return take(max,FluidStack.EMPTY,action); }
        @Override public FluidStack drain(FluidStack sample,FluidAction action) {
            return take(sample.getAmount(),sample,action);
        }
    }

    boolean needsGas() { return (space(DEUTERIUM)>0 || space(TRITIUM)>0) && remaining()>0; }
    boolean hasGas() { return (stock[HELIUM]>0 || stock[PRODUCT_TRITIUM]>0) && remaining()>0; }

    boolean pull(Direction side,IFluidHandler source) { return pull(Access.at(side),source); }

    boolean pull(Access side,IFluidHandler source) {
        int before=remaining();
        int first=stock[DEUTERIUM]<=stock[TRITIUM]?DEUTERIUM:TRITIUM;
        for (int i=0;i<2;i++) {
            int index=first^i;
            int ask=Math.min(space(index),remaining());
            if (ask<=0) continue;
            var offer=source.drain(new FluidStack(fluid(index),ask),SIMULATE);
            if (!matches(index,offer) || !side.live() || side.mode(machine)!=1 || !inlet()) continue;
            var got=source.drain(offer.copyWithAmount(Math.min(ask,offer.getAmount())),EXECUTE);
            if (got.isEmpty()) continue;
            int n=!machine.isRemoved() && matches(index,got)?Math.min(ask,got.getAmount()):0;
            if (n>0) move(index,n);
            if (n<got.getAmount()) source.fill(got.copyWithAmount(got.getAmount()-n),EXECUTE);
        }
        return remaining()<before;
    }

    boolean send(Direction side,IFluidHandler target) { return send(Access.at(side),target); }

    boolean send(Access side,IFluidHandler target) {
        int before=remaining();
        for (int index=HELIUM;index<=PRODUCT_TRITIUM;index++) {
            int offer=Math.min(stock[index],remaining());
            if (offer<=0 || !side.live() || side.mode(machine)!=3) continue;
            int n=Math.clamp(target.fill(new FluidStack(fluid(index),offer),EXECUTE),0,offer);
            if (n>0) move(index,-n);
        }
        return remaining()<before;
    }

    // 手持空罐先收产物，再收未用原料。拆站后仍能逐罐取空，不经过管路限速。
    ItemInteractionResult interact(Player player,InteractionHand hand,Access face) {
        var stack=player.getItemInHand(hand);
        var level=player.level();
        var pos=machine.getBlockPos();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!GridPower.canUseContainer(machine,player,stack,face) || !PhaseTankItem.isGasTank(stack)
                || !PhaseTank.valid(stack)) return ItemInteractionResult.CONSUME;
        var container=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (container==null || container.getTanks()!=1) return ItemInteractionResult.CONSUME;
        var held=container.getFluidInTank(0);
        boolean pour=!held.isEmpty();
        if (pour) {
            int index=matches(DEUTERIUM,held)?DEUTERIUM:matches(TRITIUM,held)?TRITIUM:-1;
            if (index<0 || !inlet() || space(index)==0) return ItemInteractionResult.CONSUME;
            int n=Math.min(held.getAmount(),space(index));
            var moved=container.drain(held.copyWithAmount(n),EXECUTE);
            if (moved.getAmount()!=n || !matches(index,moved)) return ItemInteractionResult.CONSUME;
            stock[index]+=n;
        } else {
            int index=stock[HELIUM]>0?HELIUM:stock[PRODUCT_TRITIUM]>0?PRODUCT_TRITIUM:
                    stock[DEUTERIUM]>0?DEUTERIUM:TRITIUM;
            if (stock[index]==0) return ItemInteractionResult.CONSUME;
            int n=container.fill(new FluidStack(fluid(index),stock[index]),EXECUTE);
            if (n<=0 || n>stock[index] || container.getFluidInTank(0).getAmount()!=n) return ItemInteractionResult.CONSUME;
            stock[index]-=n;
        }
        machine.setChanged();
        if (!pour || !player.hasInfiniteMaterials()) player.setItemInHand(hand,container.getContainer());
        level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,pos);
        return ItemInteractionResult.CONSUME;
    }
}
