package cn.miststar;

import cn.miststar.GridPowerEntity.Access;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

// 喷口只接收白名单中的纯净燃料。进料当刻直接点火，沿用余热结算，不另存第二份燃料。
record GridHydrogen(GridPowerEntity machine,Access side,boolean gas,boolean turbine) implements IFluidHandler {
    static final int YIELD=3;
    static final String STATION="gas_turbine";

    enum Fuel {
        HYDROGEN("hydrogen",YIELD), NATURAL("natural_gas",24), METHANE("methane",30), MIXED("mixed_hydrocarbons",36),
        COAL("coal",24), LIGNITE("lignite_coal",12), BITUMEN("bitumen",32), AMBER("amber",16), OIL("crude_oil",40),
        NAPHTHA("naphtha",48), FUEL_OIL("fuel_oil",64);

        final String id;
        final int base;
        Fuel(String id,int base) { this.id=id; this.base=base; }

        Fluid fluid() {
            return switch (this) {
                case HYDROGEN -> ReactorGases.hydrogen();
                case COAL,LIGNITE,BITUMEN,AMBER,OIL -> MaterialPhases.vapor(id);
                default -> ProcessFluids.get(id);
            };
        }

        boolean gas() { return this!=NAPHTHA && this!=FUEL_OIL; }

        int energy(Factories.Line line) {
            // 即使接上汽轮机，电解 200 mB 氢的 700 FE 下限仍高于 600 FE 加 75 mB 回收汽。
            if (this==HYDROGEN || !line.id().equals(STATION)) return base;
            return PowerTuning.scale(base*4,100+line.saving()+line.recovery());
        }
    }

    private static final Fuel[] FUELS=Fuel.values();
    static Fuel fuel(FluidStack stack) {
        if (!stack.isEmpty() && stack.isComponentsPatchEmpty())
            for (var fuel:FUELS) if (stack.is(fuel.fluid())) return fuel;
        return null;
    }

    static boolean accepts(GridPowerEntity machine,Factories.Line line) {
        return machine.kind.equals("generator") && machine.tier>=2 && machine.tier<=5
                && (line.id().equals(STATION) || line.id().isEmpty() && !Factories.displayOnly(machine));
    }

    private boolean open(Factories.Line line) {
        return side.live() && side.configured(machine)==1 && turbine==line.id().equals(STATION) && accepts(machine,line);
    }

    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int tank) { return FluidStack.EMPTY; }
    @Override public int getTankCapacity(int tank) {
        return tank==0 && machine.canHandleFluid() && open(Factories.inspect(machine))?TankTuning.rate(gas,machine.tier):0;
    }
    @Override public boolean isFluidValid(int tank,FluidStack stack) {
        var f=fuel(stack);
        return f!=null && f.gas()==gas && getTankCapacity(tank)>0;
    }
    @Override public int fill(FluidStack stack,FluidAction action) {
        var f=fuel(stack);
        if (f==null || f.gas()!=gas || !machine.canHandleFluid() || action.execute() && machine.getLevel().isClientSide) return 0;
        var line=Factories.inspect(machine);
        return open(line)?machine.burnFluid(line,f,stack.getAmount(),action.execute()):0;
    }
    @Override public FluidStack drain(int amount,FluidAction action) { return FluidStack.EMPTY; }
    @Override public FluidStack drain(FluidStack stack,FluidAction action) { return FluidStack.EMPTY; }

    // 先模拟获取燃料，实际取料后再核对结构和端口，未能点燃的部分返还。
    boolean pull(IFluidHandler source,Factories.Line line) {
        for (var f:FUELS) {
            if (f.gas()!=gas) continue;
            int ask=machine.burnFluid(line,f,Integer.MAX_VALUE,false);
            if (ask<=0) return false;
            var offer=source.drain(new FluidStack(f.fluid(),ask),FluidAction.SIMULATE);
            if (fuel(offer)!=f) continue;
            if (!open(Factories.inspect(machine))) return false;
            var moved=source.drain(offer.copyWithAmount(Math.min(ask,offer.getAmount())),FluidAction.EXECUTE);
            if (moved.isEmpty()) return false;
            var current=Factories.inspect(machine);
            int n=fuel(moved)==f && open(current)?machine.burnFluid(current,f,Math.min(ask,moved.getAmount()),true):0;
            if (moved.getAmount()>n) source.fill(moved.copyWithAmount(moved.getAmount()-n),FluidAction.EXECUTE);
            return n>0;
        }
        return false;
    }

    ItemInteractionResult interact(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        var level=player.level();
        var pos=machine.getBlockPos();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!GridPower.canUseContainer(machine,player,stack,side) || !PhaseTank.valid(stack))
            return ItemInteractionResult.CONSUME;
        var tank=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        var sample=PhaseTank.contents(stack);
        int n=fill(sample,FluidAction.SIMULATE);
        if (tank==null || n<=0) return ItemInteractionResult.CONSUME;
        var moved=tank.drain(sample.copyWithAmount(n),FluidAction.EXECUTE);
        if (FluidStack.matches(moved,sample.copyWithAmount(n)) && fill(moved,FluidAction.EXECUTE)==n) {
            if (!player.hasInfiniteMaterials()) player.setItemInHand(hand,tank.getContainer());
            level.gameEvent(player,GameEvent.FLUID_PLACE,pos);
        }
        return ItemInteractionResult.CONSUME;
    }
}
