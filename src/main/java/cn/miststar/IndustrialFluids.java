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
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

final class IndustrialFluids {
    private final MachineEntity e;
    final boolean inlet,outlet;
    FluidStack input=FluidStack.EMPTY,output=FluidStack.EMPTY;
    boolean busy;

    IndustrialFluids(MachineEntity e) {
        this.e=e;
        inlet=inlet(e.kind,e.tier);
        outlet=outlet(e.kind);
    }

    static boolean inlet(String kind,int tier) {
        return switch (kind) {
            case "mill","sifter" -> tier>=2;
            case "rock_former","caster","filler" -> true;
            default -> false;
        };
    }

    static boolean outlet(String kind) {
        return switch (kind) {
            case "squeezer","pump","melter","filler" -> true;
            default -> false;
        };
    }

    boolean accepts(FluidStack stack) {
        if (!inlet || stack.isEmpty() || !PhaseTank.allowsTemperature(e.tier,stack.getFluidType().getTemperature(stack))) return false;
        return switch (e.kind) {
            case "filler" -> true;
            case "caster" -> e.industry.casts(stack);
            default -> stack.is(Fluids.WATER) && stack.isComponentsPatchEmpty();
        };
    }

    boolean fits(FluidStack added) {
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
    }

    IFluidHandler port(Direction face,int access,boolean internal) {
        return access==1 && inlet || access==2 && outlet?new Port(face,access,internal):null;
    }

    // 每个端口只暴露所属的单个仓，能力被外部缓存时也重新校验朝向
    private final class Port implements IFluidHandler {
        private final Direction face;
        private final int access;
        private final boolean internal;
        Port(Direction face,int access,boolean internal) {
            this.face=face;
            this.access=access;
            this.internal=internal;
        }

        private boolean open() {
            return e.getLevel()!=null && !busy && !e.isRemoved()
                    && (face==null || e.ports.portOpen(e,face,access,internal));
        }
        private FluidStack contents() { return access==2?output:input; }
        private int limit(int amount,FluidAction action) {
            if (amount<=0 || action.execute() && e.getLevel().isClientSide) return 0;
            return face==null?amount:e.ports.flow(e,amount,action.execute());
        }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0 && open()?contents().copy():FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) {
            return tank==0 && open()?Math.max(e.fluidCapacity(),contents().getAmount()):0;
        }
        @Override public boolean isFluidValid(int tank,FluidStack fluid) {
            return tank==0 && access==1 && open() && accepts(fluid);
        }
        @Override public int fill(FluidStack fluid,FluidAction action) {
            if (!isFluidValid(0,fluid) || !input.isEmpty() && !FluidStack.isSameFluidSameComponents(fluid,input)) return 0;
            int n=limit(Math.min(e.fluidCapacity()-input.getAmount(),fluid.getAmount()),action);
            if (n>0 && action.execute()) {
                input=fluid.copyWithAmount(input.getAmount()+n);
                e.changed();
            }
            return n;
        }
        @Override public FluidStack drain(FluidStack fluid,FluidAction action) {
            if (!FluidStack.isSameFluidSameComponents(contents(),fluid)) return FluidStack.EMPTY;
            return drain(fluid.getAmount(),action);
        }
        @Override public FluidStack drain(int amount,FluidAction action) {
            if (!open() || access==1 || amount<=0 || contents().isEmpty()) return FluidStack.EMPTY;
            var held=contents();
            if (access==2 && handPressedOil()) amount-=amount%250;
            int n=limit(Math.min(held.getAmount(),amount),action);
            if (n<=0) return FluidStack.EMPTY;
            if (action.execute()) {
                var rest=held.copyWithAmount(held.getAmount()-n);
                if (access==2) output=rest;
                else input=rest;
                e.changed();
            }
            return held.copyWithAmount(n);
        }
    }

    ItemInteractionResult interact(ItemStack stack,Player player,InteractionHand hand,Direction face) {
        if ((!inlet && !outlet) || face.getAxis()==Direction.Axis.Y || face==e.getBlockState().getValue(Machines.FACING)
                || stack.isEmpty() || stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM)==null)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var level=player.level();
        var pos=e.getBlockPos();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (busy || player.isSpectator() || !player.mayBuild() || !level.mayInteract(player,pos)
                || !player.mayUseItemAt(pos,face,stack) || !e.stillValid(player)) return ItemInteractionResult.CONSUME;
        boolean pour=FluidUtil.getFluidContained(stack).isPresent();
        int access=pour?1:player.isSecondaryUseActive() && inlet || !outlet?3:2;
        if (pour && !inlet) return ItemInteractionResult.CONSUME;
        var storage=new Port(null,access,true);
        if (!pour && stack.getItem() instanceof PhaseTankItem tank && tank.burnFrom(player,stack,storage))
            return ItemInteractionResult.CONSUME;
        if (!pour && stack.is(Items.BUCKET)) {
            var held=storage.contents();
            if (held.isEmpty() || held.getFluidType().isLighterThanAir() || !held.isComponentsPatchEmpty())
                return ItemInteractionResult.CONSUME;
        }
        var result=pour?FluidUtil.tryEmptyContainer(stack,storage,e.fluidCapacity(),player,true)
                :FluidUtil.tryFillContainer(stack,storage,storage.contents().getAmount(),player,true);
        if (result.isSuccess()) {
            if (!pour || !player.hasInfiniteMaterials())
                player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,result.getResult()));
            level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,pos);
        }
        return ItemInteractionResult.CONSUME;
    }

    void inspect(Inspect.Rows lines) {
        if (inlet) {
            lines.fluid(input);
            lines.add(reading("in",input));
        }
        if (outlet) {
            lines.fluid(output);
            lines.add(reading("out",output));
        }
    }
    private Component reading(String key,FluidStack stack) {
        var label=stack.isEmpty()?Component.translatable("hint.miststar.tank_empty"):stack.getHoverName();
        return Component.translatable("machine.miststar.reservoir_"+key,label,stack.getAmount(),e.fluidCapacity());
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
    }
    void load(CompoundTag tag,HolderLookup.Provider lookup) {
        input=read(tag,"Feed",lookup);
        output=read(tag,"Product",lookup);
    }
    private static FluidStack read(CompoundTag tag,String key,HolderLookup.Provider lookup) {
        return tag.contains(key)?FluidStack.parse(lookup,tag.get(key)).orElse(FluidStack.EMPTY):FluidStack.EMPTY;
    }
}
