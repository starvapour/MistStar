package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static cn.miststar.Conduits.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

final class ConduitPorts {
    static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,TYPE.get(),
                (e,d)->e.open(Kind.ITEM,d)?new Cargo(e.lane(Kind.ITEM),d):null);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,TYPE.get(),
                (e,d)->e.open(Kind.ENERGY,d)?new Power(e.lane(Kind.ENERGY),d):null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,TYPE.get(),
                ConduitPorts::fluid);
    }

    // 样品保留原组件，数量脱离外部槽位独立结算
    record Parcel(Object sample,int amount) {
        Parcel with(int n) { return new Parcel(sample,n); }
        ItemStack item() { return ((ItemStack)sample).copyWithCount(amount); }
        FluidStack fluid() { return ((FluidStack)sample).copyWithAmount(amount); }

        int grade() {
            if (sample instanceof FluidStack stack) {
                if (stack.getFluid() instanceof ProcessFluids.Cryogen liquid) return liquid.grade;
                return PhaseTank.allowsTemperature(0,stack.getFluidType().getTemperature(stack))?0:1;
            }
            return sample instanceof ItemStack || sample==Kind.ENERGY?0:1;
        }
        boolean cold() { return grade()==0; }

        boolean matches(Kind kind,Object filter) {
            if (kind==Kind.ITEM) return sample instanceof ItemStack;
            if (kind==Kind.ENERGY) return sample==Kind.ENERGY;
            if (!kind.cargo()) return false;
            if (filter instanceof PhaseTank.Port tank)
                return tank.gas()==(kind==Kind.GAS) && sample instanceof FluidStack f && tank.isFluidValid(0,f);
            if (filter!=null && filter!=Kind.LIQUID && !(filter instanceof FluidStack))
                return MEK && ConduitGas.representable(this,filter);
            if (sample instanceof FluidStack f)
                return PhaseTank.accepts(kind==Kind.GAS,f) && (!(filter instanceof FluidStack wanted)
                        || FluidStack.isSameFluidSameComponents(f,wanted));
            return filter==null && kind==Kind.GAS;
        }

        void save(CompoundTag tag,HolderLookup.Provider lookup) {
            if (sample instanceof ItemStack) tag.put("Cargo",item().save(lookup));
            else if (sample instanceof FluidStack) tag.put("Medium",fluid().save(lookup));
            else if (sample==Kind.ENERGY) tag.putInt("Power",amount);
            else if (MEK) ConduitGas.save(this,tag,lookup);
        }

        static Parcel load(Kind kind,CompoundTag tag,HolderLookup.Provider lookup) {
            if (kind==Kind.ITEM && tag.contains("Cargo"))
                return ItemStack.parse(lookup,tag.get("Cargo")).map(s->new Parcel(s,s.getCount())).orElse(null);
            if (kind==Kind.ENERGY) return new Parcel(kind,tag.getInt("Power"));
            if (kind!=Kind.LIQUID && kind!=Kind.GAS) return null;
            if (tag.contains("Medium"))
                return FluidStack.parse(lookup,tag.get("Medium")).map(f->new Parcel(f,f.getAmount())).orElse(null);
            return kind==Kind.GAS && MEK?ConduitGas.load(tag,lookup):null;
        }
    }

    // 原版漏斗按展示物品判断能否堆叠，输入与输出需各用一个虚拟槽
    private record Cargo(ConduitEntity e,Direction side) implements IItemHandler {
        @Override public int getSlots() { return 2; }
        @Override public int getSlotLimit(int slot) { return slot==0 || slot==1?64:0; }
        @Override public ItemStack getStackInSlot(int slot) { return extractItem(slot,64,true); }
        @Override public boolean isItemValid(int slot,ItemStack stack) {
            return slot==0 && !stack.isEmpty() && e.mode(side).input() && !e.isRemoved();
        }

        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            if (!isItemValid(slot,stack)) return stack;
            int n=ConduitRoutes.put(e,side,new Parcel(stack,stack.getCount()),simulate);
            return n==0?stack:stack.copyWithCount(stack.getCount()-n);
        }

        @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
            if (slot!=1) return ItemStack.EMPTY;
            var moved=ConduitRoutes.take(e,side,amount,null,simulate);
            return moved==null?ItemStack.EMPTY:moved.item();
        }
    }

    private record Power(ConduitEntity e,Direction side) implements IEnergyStorage {
        @Override public boolean canExtract() { return !e.isRemoved() && e.mode(side).output(); }
        @Override public boolean canReceive() { return !e.isRemoved() && e.mode(side).input(); }
        @Override public int getEnergyStored() { return extractEnergy(e.rate(),true); }
        @Override public int getMaxEnergyStored() { return e.rate(); }
        @Override public int extractEnergy(int amount,boolean simulate) {
            var p=ConduitRoutes.take(e,side,amount,null,simulate);
            return p==null?0:p.amount;
        }
        @Override public int receiveEnergy(int amount,boolean simulate) {
            return ConduitRoutes.put(e,side,new Parcel(Kind.ENERGY,amount),simulate);
        }
    }

    private static IFluidHandler fluid(ConduitEntity e,Direction side) {
        var liquid=e.open(Kind.LIQUID,side)?new Fluid(e.lane(Kind.LIQUID),side):null;
        var gas=e.open(Kind.GAS,side)?new Fluid(e.lane(Kind.GAS),side):null;
        return liquid==null?gas:gas==null?liquid:new Pair(liquid,gas);
    }

    // 空罐先按自身介质和耐温条件筛选样品，实际抽取仍使用带组件的流体接口
    interface Supply extends IFluidHandler {
        FluidStack offer(PhaseTank.Port tank,int limit);
    }

    // 两种介质共用 NeoForge 流体接口。无指定介质的抽取一次只交付其中一种
    private record Pair(Fluid liquid,Fluid gas) implements Supply {
        @Override public FluidStack offer(PhaseTank.Port tank,int limit) {
            return (tank.gas()?gas:liquid).offer(tank,limit);
        }
        @Override public int getTanks() { return 2; }
        @Override public int getTankCapacity(int tank) {
            return tank==0?liquid.getTankCapacity(0):tank==1?gas.getTankCapacity(0):0;
        }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0?liquid.getFluidInTank(0):tank==1?gas.getFluidInTank(0):FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank,FluidStack stack) {
            return tank==0?liquid.isFluidValid(0,stack):tank==1 && gas.isFluidValid(0,stack);
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            return (PhaseTank.accepts(true,stack)?gas:liquid).fill(stack,action);
        }
        @Override public FluidStack drain(FluidStack stack,FluidAction action) {
            return (PhaseTank.accepts(true,stack)?gas:liquid).drain(stack,action);
        }
        @Override public FluidStack drain(int amount,FluidAction action) {
            var result=liquid.drain(amount,action);
            return result.isEmpty()?gas.drain(amount,action):result;
        }
    }

    private record Fluid(ConduitEntity e,Direction side) implements Supply {
        @Override public FluidStack offer(PhaseTank.Port tank,int limit) {
            if (tank.gas()!=(e.pipe().kind==Kind.GAS)) return FluidStack.EMPTY;
            var p=ConduitRoutes.take(e,side,limit,tank,true);
            return p==null?FluidStack.EMPTY:p.fluid();
        }
        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) { return tank==0?e.rate():0; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0?drain(e.rate(),SIMULATE):FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank,FluidStack stack) {
            return tank==0 && !e.isRemoved() && e.mode(side).input()
                    && PhaseTank.accepts(e.pipe().kind==Kind.GAS,stack)
                    && PhaseTank.allowsTemperature(e.pipe().tier,stack.getFluidType().getTemperature(stack))
                    && ProcessFluids.accepts(stack.getFluid(),e.pipe().tier,e.jacket);
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            return isFluidValid(0,stack)?ConduitRoutes.put(e,side,new Parcel(stack,stack.getAmount()),action.simulate()):0;
        }
        @Override public FluidStack drain(int amount,FluidAction action) {
            var p=ConduitRoutes.take(e,side,amount,Kind.LIQUID,action.simulate());
            return p==null?FluidStack.EMPTY:p.fluid();
        }
        @Override public FluidStack drain(FluidStack stack,FluidAction action) {
            if (stack.isEmpty()) return FluidStack.EMPTY;
            var p=ConduitRoutes.take(e,side,stack.getAmount(),stack,action.simulate());
            return p==null?FluidStack.EMPTY:p.fluid();
        }
    }

    interface Terminal {
        int slots();
        Parcel preview(int index,int limit);
        Parcel withdraw(int index,Parcel quoted);
        int put(Parcel stack,boolean simulate);
    }

    static boolean connected(ConduitEntity e,Direction face) { return terminal(e,face)!=null; }

    // 机头有自己的方块实体，底座只有方块状态。已知其他实体时无需反查机组
    static FactoryPorts.Port factory(Level level,BlockPos pos,Direction face,BlockEntity entity) {
        if (entity instanceof Factories.Anchor anchor) return FactoryPorts.port(anchor,face);
        return entity==null?FactoryPorts.port(level,pos,face):null;
    }

    // 附加口按实际配置判定，不能借用核心同朝向的设置
    static int material(FactoryPorts.Port port) {
        int mode=port.mode();
        if (port.core() instanceof GridPowerEntity grid && grid.generator) {
            return switch (MachinePortState.gridBase(mode)) {
                case 1 -> 1;
                case 3 -> 2;
                default -> 0;
            };
        }
        return MachinePortState.material(mode);
    }

    static boolean energyFace(Level level,BlockPos pos,BlockState state,Direction face) {
        return level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,state,null,face)!=null;
    }

    static Terminal terminal(ConduitEntity e,Direction face) {
        var level=e.getLevel();
        var pos=e.getBlockPos().relative(face);
        var dir=face.getOpposite();
        if (!level.hasChunkAt(pos)) return null;
        var neighbor=level.getBlockEntity(pos);
        if (neighbor instanceof ConduitEntity) return null;
        return switch (e.pipe().kind) {
            case COMPUTE, BUNDLE -> null;
            case ITEM -> {
                var h=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,dir);
                yield h==null?null:new Inventory(h);
            }
            case ENERGY -> {
                if (level.getBlockState(pos).getBlock() instanceof DecorativeWire) yield null;
                var h=level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,dir);
                yield h==null?null:new Battery(h);
            }
            case GAS, LIQUID -> {
                boolean gas=e.pipe().kind==Kind.GAS;
                if (neighbor instanceof StoragePort port) {
                    var core=port.core();
                    if (core==null || core.kind!=(gas?Storage.Kind.GAS:Storage.Kind.LIQUID)) yield null;
                }
                var h=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,dir);
                // 仅判断介质时查看内部类型，读写仍经机组包装器校验装配和端口版本
                var inner=h instanceof FactoryPorts.Fluids proxy?proxy.inner():h;
                if (gas && h instanceof FactoryPorts.Fluids proxy && proxy.port() instanceof RocketPorts.Port) yield null;
                if (inner instanceof PhaseTank.Port tank && tank.gas()!=gas) yield null;
                if (gas?GridPowerWater.liquidOnly(inner):SteamCycle.gasOnly(inner)) yield null;
                if (inner instanceof CreativeReservoir.Unit unit && unit.gas!=gas) yield null;
                if (inner instanceof ComputeServer.Port port && port.inlet()==gas) yield null;
                if ((inner instanceof GridHydrogen || inner instanceof ResearchNode.Hydrogen) && !gas) yield null;
                if (inner instanceof IndustrialFluids.Port port && !port.connects(gas)) yield null;
                Terminal fluid=h==null?null:new Vessel(h);
                yield gas && MEK?ConduitGas.terminal(level,pos,dir,fluid):fluid;
            }
        };
    }

    private record Inventory(IItemHandler handler) implements Terminal {
        @Override public int slots() { return handler.getSlots(); }
        private Parcel wrap(ItemStack stack) {
            return stack.isEmpty()?null:new Parcel(stack,stack.getCount());
        }
        @Override public Parcel preview(int slot,int limit) { return wrap(handler.extractItem(slot,limit,true)); }
        @Override public Parcel withdraw(int slot,Parcel quoted) {
            var sample=handler.extractItem(slot,quoted.amount,true);
            if (!ItemStack.isSameItemSameComponents(sample,(ItemStack)quoted.sample)) return null;
            return wrap(handler.extractItem(slot,quoted.amount,false));
        }
        @Override public int put(Parcel p,boolean simulate) {
            return p.amount-ItemHandlerHelper.insertItem(handler,p.item(),simulate).getCount();
        }
    }

    private record Battery(IEnergyStorage handler) implements Terminal {
        @Override public int slots() { return handler.canExtract()?1:0; }
        private Parcel wrap(int amount) {
            return amount>0?new Parcel(Kind.ENERGY,amount):null;
        }
        @Override public Parcel preview(int slot,int limit) { return wrap(handler.extractEnergy(limit,true)); }
        @Override public Parcel withdraw(int slot,Parcel quoted) { return wrap(handler.extractEnergy(quoted.amount,false)); }
        @Override public int put(Parcel p,boolean simulate) {
            return handler.canReceive()?handler.receiveEnergy(p.amount,simulate):0;
        }
    }

    private record Vessel(IFluidHandler handler) implements Terminal {
        @Override public int slots() { return handler.getTanks(); }
        private Parcel wrap(FluidStack f) {
            return f.isEmpty()?null:new Parcel(f,f.getAmount());
        }
        @Override public Parcel preview(int tank,int limit) {
            var sample=handler.getFluidInTank(tank);
            return wrap(sample.isEmpty()?handler.drain(limit,SIMULATE):handler.drain(sample.copyWithAmount(limit),SIMULATE));
        }
        @Override public Parcel withdraw(int tank,Parcel quoted) {
            // 设备可能在另一端模拟时换料，提交时固定原介质和组件
            return quoted.sample instanceof FluidStack?wrap(handler.drain(quoted.fluid(),EXECUTE)):null;
        }
        @Override public int put(Parcel p,boolean simulate) {
            return p.sample instanceof FluidStack?handler.fill(p.fluid(),simulate?SIMULATE:EXECUTE):0;
        }
    }
}
