package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

final class IndustrialFluids {
    private final MachineEntity e;
    final boolean inlet,outlet,electrolyzer;
    FluidStack input=FluidStack.EMPTY,output=FluidStack.EMPTY,oxygen=FluidStack.EMPTY;
    boolean busy;

    IndustrialFluids(MachineEntity e) {
        this.e=e;
        electrolyzer=e.kind.equals("electrolyzer");
        inlet=inlet(e.kind,e.tier);
        outlet=outlet(e.kind);
    }

    static boolean inlet(String kind,int tier) {
        return switch (kind) {
            case "mill","sifter","melter" -> tier>=2;
            case "squeezer" -> tier>=3;
            case "rock_former","caster","filler","electrolyzer" -> true;
            default -> false;
        };
    }

    static boolean outlet(String kind) {
        return switch (kind) {
            case "squeezer","pump","melter","filler","electrolyzer" -> true;
            default -> false;
        };
    }

    boolean accepts(FluidStack stack) {
        if (!inlet || stack.isEmpty() || !PhaseTank.allowsTemperature(e.tier,stack.getFluidType().getTemperature(stack))) return false;
        return switch (e.kind) {
            case "filler" -> true;
            case "caster" -> e.industry.casts(stack);
            case "squeezer" -> ReactorGases.isSteam(stack) || e.industry.lineFluid(stack);
            case "melter" -> stack.isComponentsPatchEmpty() && (stack.is(Fluids.WATER) || e.tier>=3 && e.industry.lineFluid(stack));
            case "sifter" -> stack.isComponentsPatchEmpty() && (stack.is(Fluids.WATER)
                    || e.tier>=4 && stack.is(MineralFluids.OIL.source.get()) && e.industry.casts(stack));
            default -> stack.is(Fluids.WATER) && stack.isComponentsPatchEmpty();
        };
    }

    // 两种纯蒸汽合仓，带组件的介质既不改写也不当成工艺蒸汽。
    private FluidStack feed(FluidStack fluid) {
        return e.kind.equals("squeezer") && ReactorGases.isSteam(fluid) && !fluid.is(ReactorGases.steam())
                ?new FluidStack(ReactorGases.steam(),fluid.getAmount()):fluid;
    }

    boolean fits(FluidStack added) {
        if (electrolyzer && Electrolysis.OXYGEN>e.fluidCapacity()-oxygen.getAmount()) return false;
        return added.isEmpty() || (output.isEmpty() || FluidStack.isSameFluidSameComponents(output,added))
                && added.getAmount()<=e.fluidCapacity()-output.getAmount();
    }

    // 木榨机没有管口。按四份沥青一桶的既有换算保留整份，以便机身损坏时带走余油
    private boolean handPressedOil() {
        return e.tier==0 && e.kind.equals("squeezer") && output.is(MineralFluids.OIL.source.get())
                && output.isComponentsPatchEmpty();
    }

    void releaseOil() {
        if (!handPressedOil() || e.getLevel()==null) return;
        int count=output.getAmount()/250;
        output=FluidStack.EMPTY;
        var drop=new ItemStack(Minerals.item("bitumen"));
        while (count>0) {
            int n=Math.min(drop.getMaxStackSize(),count);
            net.minecraft.world.level.block.Block.popResource(e.getLevel(),e.getBlockPos(),drop.copyWithCount(n));
            count-=n;
        }
    }

    void finish(FluidStack consumed,FluidStack produced) {
        if (!consumed.isEmpty()) input=input.copyWithAmount(input.getAmount()-consumed.getAmount());
        if (!produced.isEmpty()) output=produced.copyWithAmount(output.getAmount()+produced.getAmount());
        if (electrolyzer) oxygen=new FluidStack(ReactorGases.oxygen(),oxygen.getAmount()+Electrolysis.OXYGEN);
    }

    IFluidHandler port(Direction face,int access,boolean internal) {
        return port(face,access,internal,null);
    }

    IFluidHandler port(Direction face,int access,boolean internal,FactoryPorts.Port factory) {
        return access==1 && inlet || access==2 && outlet?new Port(face,access,internal,oxygenFirst(face),factory):null;
    }

    // 面对机身时左侧优先取氢气
    // 右侧优先取氧气
    // 指定气体的管道可以从任意橙口访问两个独立气仓
    private boolean oxygenFirst(Direction face) {
        return electrolyzer && (face==Direction.DOWN || face==e.getBlockState().getValue(Machines.FACING).getCounterClockWise());
    }

    final class Port implements IFluidHandler {
        private final Direction face;
        private final int access,oxygenSlot;
        private final boolean internal;
        private final FactoryPorts.Port factory;
        private final MachinePorts.Intake intake;
        private Port(Direction face,int access,boolean internal,boolean firstOxygen,FactoryPorts.Port factory) {
            this.face=face;
            this.access=access;
            this.internal=internal;
            this.factory=factory;
            intake=internal && face!=null && access==1?new MachinePorts.Intake():null;
            oxygenSlot=firstOxygen?0:1;
        }

        boolean connects(boolean gas) { return !electrolyzer || gas==(access==2); }

        private boolean open() { return open(false); }
        private boolean open(boolean confirmed) {
            return e.getLevel()!=null && !busy && !e.isRemoved()
                    && (confirmed || face==null || e.ports.portOpen(e,face,access,internal,factory));
        }
        private FluidStack contents(int tank) {
            if (access!=2) return input;
            return tank==oxygenSlot?oxygen:output;
        }
        private int limit(int amount,FluidAction action) {
            if (amount<=0 || action.execute() && e.getLevel().isClientSide) return 0;
            return face==null?amount:e.ports.flow(e,amount,action.execute());
        }
        @Override public int getTanks() { return access==2 && electrolyzer?2:1; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank>=0 && tank<getTanks() && open()?contents(tank).copy():FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) {
            return tank>=0 && tank<getTanks() && open()?Math.max(e.fluidCapacity(),contents(tank).getAmount()):0;
        }
        @Override public boolean isFluidValid(int tank,FluidStack fluid) {
            return tank==0 && access==1 && open() && accepts(fluid);
        }
        @Override public int fill(FluidStack fluid,FluidAction action) {
            boolean confirmed=intake!=null && intake.confirm(fluid,action);
            if (access!=1 || !open(confirmed) || !accepts(fluid)) return 0;
            var offered=fluid;
            fluid=feed(fluid);
            if (!input.isEmpty() && !FluidStack.isSameFluidSameComponents(fluid,input)) return 0;
            int n=limit(Math.min(e.fluidCapacity()-input.getAmount(),fluid.getAmount()),action);
            if (n>0 && action.execute()) {
                input=fluid.copyWithAmount(input.getAmount()+n);
                e.changed();
            } else if (n>0 && intake!=null) intake.reserve(offered,n);
            return n;
        }
        @Override public FluidStack drain(FluidStack fluid,FluidAction action) {
            for (int i=0;i<getTanks();i++) {
                if (FluidStack.isSameFluidSameComponents(contents(i),fluid)) return take(i,fluid.getAmount(),action);
            }
            return FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int amount,FluidAction action) {
            return take(getTanks()==2 && contents(0).isEmpty()?1:0,amount,action);
        }
        private FluidStack take(int tank,int amount,FluidAction action) {
            var held=contents(tank);
            if (!open() || access==1 || amount<=0 || held.isEmpty()) return FluidStack.EMPTY;
            if (access==2 && handPressedOil()) amount-=amount%250;
            int n=limit(Math.min(held.getAmount(),amount),action);
            if (n<=0) return FluidStack.EMPTY;
            if (action.execute()) {
                var rest=held.copyWithAmount(held.getAmount()-n);
                if (access!=2) input=rest;
                else if (tank==oxygenSlot) oxygen=rest;
                else output=rest;
                e.changed();
            }
            return held.copyWithAmount(n);
        }
    }

    ItemInteractionResult interact(ItemStack stack,Player player,InteractionHand hand,Direction face) {
        return interact(stack,player,hand,face,null);
    }

    ItemInteractionResult interact(ItemStack stack,Player player,InteractionHand hand,Direction face,FactoryPorts.Port port) {
        if ((!inlet && !outlet) || port==null && (face.getAxis()==Direction.Axis.Y || face==e.getBlockState().getValue(Machines.FACING))
                || stack.isEmpty() || Factories.auxiliary(e))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var container=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (container==null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var level=player.level();
        var pos=e.getBlockPos();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (busy || level!=e.getLevel() || player.isSpectator() || !player.mayBuild() || !level.mayInteract(player,pos)
                || !player.mayUseItemAt(pos,face,stack)) return ItemInteractionResult.CONSUME;
        if (port==null?!e.stillValid(player):port.core()!=e || !port.open()) return ItemInteractionResult.CONSUME;
        var contained=FluidUtil.getFluidContained(stack);
        boolean pour=contained.isPresent() && (!electrolyzer || contained.get().is(Fluids.WATER));
        int access=pour?1:player.isSecondaryUseActive() && inlet || !outlet?3:2;
        if (pour && !inlet) return ItemInteractionResult.CONSUME;
        boolean preferOxygen=oxygenFirst(face);
        if (electrolyzer && access==2) {
            var first=preferOxygen?oxygen:output;
            if (first.isEmpty() || container.fill(first.copy(),IFluidHandler.FluidAction.SIMULATE)==0)
                preferOxygen=!preferOxygen;
        }
        var storage=new Port(null,access,true,preferOxygen,null);
        if (!pour && stack.getItem() instanceof PhaseTankItem tank && tank.burnFrom(player,stack,storage))
            return ItemInteractionResult.CONSUME;
        if (!pour && stack.is(Items.BUCKET)) {
            var held=storage.contents(0);
            if (held.isEmpty() || held.getFluidType().isLighterThanAir() || !held.isComponentsPatchEmpty())
                return ItemInteractionResult.CONSUME;
        }
        var result=pour?FluidUtil.tryEmptyContainer(stack,storage,e.fluidCapacity(),player,true)
                :FluidUtil.tryFillContainer(stack,storage,storage.contents(0).getAmount(),player,true);
        if (result.isSuccess()) {
            if (!pour || !player.hasInfiniteMaterials())
                player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,result.getResult()));
            level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,pos);
        }
        return ItemInteractionResult.CONSUME;
    }

    void inspect(Inspect.Rows lines) {
        if (inlet) reading(lines,"in",input,electrolyzer?Fluids.WATER:null);
        if (outlet) reading(lines,"out",output,electrolyzer?ReactorGases.hydrogen():null);
        if (electrolyzer) reading(lines,"out",oxygen,ReactorGases.oxygen());
    }
    private void reading(Inspect.Rows lines,String key,FluidStack stack,Fluid expected) {
        lines.fluid(stack);
        var label=!stack.isEmpty()?stack.getHoverName():expected==null?Component.translatable("hint.miststar.tank_empty")
                :new FluidStack(expected,1).getHoverName();
        lines.add(Component.translatable("machine.miststar.reservoir_"+key,label,stack.getAmount(),e.fluidCapacity()));
    }
    int data(int index) {
        if (index==MachineMenu.INPUT_HIGH) return input.getAmount()>>>16;
        if (index==MachineMenu.OUTPUT_HIGH) return output.getAmount()>>>16;
        var stack=index<19?input:output;
        return index%2==0?stack.getAmount()&65535:BuiltInRegistries.FLUID.getId(stack.getFluid());
    }
    void set(int index,int value) {
        // 客户端菜单先同步类型再同步数量，数量为零时仍保留类型以便下一次增量同步
        if (index<19 || index==MachineMenu.INPUT_HIGH) {
            if (index==17) inputId=value;
            else if (index==18) inputAmount=MachineMenu.join(value,inputAmount>>>16);
            else inputAmount=MachineMenu.join(inputAmount,value);
            input=new FluidStack(BuiltInRegistries.FLUID.byId(inputId),inputAmount);
        } else {
            if (index==19) outputId=value;
            else if (index==20) outputAmount=MachineMenu.join(value,outputAmount>>>16);
            else outputAmount=MachineMenu.join(outputAmount,value);
            output=new FluidStack(BuiltInRegistries.FLUID.byId(outputId),outputAmount);
        }
    }
    private int inputId,outputId,inputAmount,outputAmount;

    void save(CompoundTag tag,HolderLookup.Provider lookup) {
        if (!input.isEmpty()) tag.put("Feed",input.save(lookup));
        if (!output.isEmpty()) tag.put("Product",output.save(lookup));
        if (!oxygen.isEmpty()) tag.putInt("Oxygen",oxygen.getAmount());
    }
    void load(CompoundTag tag,HolderLookup.Provider lookup) {
        input=feed(read(tag,"Feed",lookup));
        output=read(tag,"Product",lookup);
        oxygen=electrolyzer && tag.getInt("Oxygen")>0?new FluidStack(ReactorGases.oxygen(),tag.getInt("Oxygen")):FluidStack.EMPTY;
    }
    private static FluidStack read(CompoundTag tag,String key,HolderLookup.Provider lookup) {
        return tag.contains(key)?FluidStack.parse(lookup,tag.get(key)).orElse(FluidStack.EMPTY):FluidStack.EMPTY;
    }
}
