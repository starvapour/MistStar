package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@EventBusSubscriber(modid="miststar")
final class StorageMedia {
    private StorageMedia() {}
    private static final boolean MEK=ModList.get().isLoaded("mekanism");

    static boolean allowed(Storage.Kind kind,FluidStack stack) {
        return (kind==Storage.Kind.LIQUID || kind==Storage.Kind.GAS)
                && stack!=null && PhaseTank.accepts(kind==Storage.Kind.GAS,stack);
    }

    static void register(RegisterCapabilitiesEvent event) {
        if (MEK) StorageMekMedia.register(event);
    }

    static IFluidHandler neighbor(Level level,BlockPos pos,Direction side) {
        if (side==null || !VaporCloud.loaded(level,pos)) return null;
        var nativePort=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,side);
        return MEK?StorageMekMedia.neighbor(level,pos,side,nativePort):nativePort;
    }

    private static IFluidHandlerItem container(Storage.Kind kind,ItemStack one) {
        if (one.isEmpty()) return null;
        var nativePort=one.getCapability(Capabilities.FluidHandler.ITEM);
        if (nativePort!=null || !MEK || kind!=Storage.Kind.GAS) return nativePort;
        return StorageMekMedia.container(one);
    }

    static boolean container(ItemStack stack) {
        return !stack.isEmpty() && container(Storage.Kind.GAS,stack.copyWithCount(1))!=null;
    }

    // 客户端只看壳体状态，服务端还要从实际点中的墙面查找所属储罐
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void topUp(PlayerInteractEvent.RightClickBlock event) {
        var player=event.getEntity();
        if (!player.isSecondaryUseActive() || player.isSpectator() || !player.mayBuild()
                || event.getUseBlock()!=TriState.DEFAULT || event.getUseItem()==TriState.FALSE
                || event.getItemStack().isEmpty() || !VaporCloud.loaded(event.getLevel(),event.getPos())) return;
        var level=event.getLevel();
        var state=level.getBlockState(event.getPos());
        if (!(state.getBlock() instanceof Storage.Unit unit) || unit.part!=Storage.Part.SHELL
                || !state.getValue(Storage.FORMED) || !container(event.getItemStack())) return;
        if (!level.isClientSide) {
            var core=StorageStructure.find(level,event.getPos());
            if (core==null || core.kind!=Storage.Kind.LIQUID && core.kind!=Storage.Kind.GAS) return;
        }
        event.setUseBlock(TriState.TRUE);
    }

    private static FluidStack first(IFluidHandler item) {
        for (int i=0;i<item.getTanks();i++) {
            var sample=item.getFluidInTank(i);
            if (!sample.isEmpty()) return sample.copy();
        }
        return FluidStack.EMPTY;
    }

    private static long amount(IFluidHandler item,FluidStack sample) {
        long sum=0;
        if (item!=null) for (int i=0;i<item.getTanks();i++) {
            var contents=item.getFluidInTank(i);
            if (FluidStack.isSameFluidSameComponents(sample,contents)) sum+=contents.getAmount();
        }
        return sum;
    }

    static InteractionResult use(StorageCore core,Player player,InteractionHand hand,BlockPos hit) {
        if (core.kind!=Storage.Kind.LIQUID && core.kind!=Storage.Kind.GAS) return InteractionResult.PASS;
        var held=player.getItemInHand(hand);
        if (held.isEmpty()) return InteractionResult.PASS;
        if (player.level().isClientSide) return container(held)?InteractionResult.SUCCESS:InteractionResult.PASS;
        if (!core.transfer.begin()) return InteractionResult.CONSUME;
        try {
            var saved=held.copy();
            var one=held.copyWithCount(1);
            var item=container(core.kind,one);
            if (item==null) return InteractionResult.PASS;
            // 即使介质不符也要截住本次操作，避免手中的液桶倒到槽壁外或储罐意外落地
            if (!permitted(core,player,held,hand,hit)) return InteractionResult.CONSUME;
            var contained=first(item);
            boolean pour=!player.isSecondaryUseActive() && !contained.isEmpty();
            var wanted=contained.isEmpty()?core.marked():contained;
            if (!pour && wanted.isEmpty() && core.stock.size()>1) {
                player.displayClientMessage(StorageMenu.label("choose"),true);
                return InteractionResult.CONSUME;
            }
            var moved=transfer(core,player,held,saved,one,item,pour,hand,hit,wanted);
            if (moved!=null) {
                if (moved.item.isEmpty()) held.shrink(1);
                else if (!pour || !player.hasInfiniteMaterials())
                    player.setItemInHand(hand,ItemUtils.createFilledResult(held,player,moved.item));
                if (moved.amount>0)
                    player.level().gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,hit);
            }
            return InteractionResult.CONSUME;
        } finally {
            core.transfer.end();
        }
    }

    record Result(ItemStack item,int amount) {}

    private static boolean permitted(StorageCore core,Player player,ItemStack stack,InteractionHand hand,BlockPos hit) {
        if (!(core.getLevel() instanceof ServerLevel level) || level!=player.level() || !level.getServer().isSameThread()
                || stack.isEmpty() || player.isSpectator() || !player.isAlive() || !player.mayBuild()
                || (hand==null?player.containerMenu.getCarried():player.getItemInHand(hand))!=stack
                || player.getCooldowns().isOnCooldown(stack.getItem())) return false;
        return !core.isRemoved() && hit!=null && player.canInteractWithBlock(hit,0) && VaporCloud.loaded(level,hit)
                && level.mayInteract(player,hit) && player.mayUseItemAt(hit,core.front(),stack)
                && StorageStructure.find(level,hit)==core && core.operational();
    }

    // 动作只发生在单件副本，复读容器验证实际变化量和组件。阵列一次扣账，调用方再替换手持或光标
    static Result move(StorageCore core,Player player,ItemStack stack,boolean pour,BlockPos hit,FluidStack wanted) {
        if (core.kind!=Storage.Kind.LIQUID && core.kind!=Storage.Kind.GAS || !permitted(core,player,stack,null,hit)
                || !core.transfer.begin()) return null;
        try {
            var saved=stack.copy();
            var one=stack.copyWithCount(1);
            var item=container(core.kind,one);
            return item==null?null:transfer(core,player,stack,saved,one,item,pour,null,hit,wanted);
        } finally {
            core.transfer.end();
        }
    }

    private static Result transfer(StorageCore core,Player player,ItemStack stack,ItemStack saved,
                                   ItemStack one,IFluidHandlerItem item,boolean pour,InteractionHand hand,BlockPos hit,FluidStack wanted) {
        var stock=core.stock;
        var sample=pour?first(item):stock.drain(wanted,Integer.MAX_VALUE,true);
        if (!allowed(core.kind,sample)) return null;
        long before=amount(item,sample);
        int moved;
        if (pour) {
            int room=stock.fill(sample,true);
            if (room<=0) return null;
            var quoted=item.drain(sample.copyWithAmount(room),SIMULATE);
            if (quoted.isEmpty() || quoted.getAmount()>room || !FluidStack.isSameFluidSameComponents(sample,quoted))
                return null;
            var sent=item.drain(quoted.copy(),EXECUTE);
            if (!FluidStack.matches(sent,quoted)) return null;
            moved=sent.getAmount();
        } else {
            if (one.getItem() instanceof PhaseTankItem tank && tank.burnFrom(player,one,new Sample(sample)))
                return new Result(ItemStack.EMPTY,0);
            int accepted=item.fill(sample.copy(),SIMULATE);
            if (accepted<=0 || accepted>sample.getAmount()) return null;
            moved=item.fill(sample.copyWithAmount(accepted),EXECUTE);
            if (moved!=accepted) return null;
        }
        var result=item.getContainer().copy();
        if (result.getCount()>1 || amount(container(core.kind,result.copy()),sample)!=before+(pour?-moved:moved))
            return null;
        if (!ItemStack.matches(saved,stack) || !permitted(core,player,stack,hand,hit)) return null;
        var delta=sample.copyWithAmount(moved);
        if (pour) {
            if (stock.fill(delta,true)!=moved) return null;
            stock.fill(delta,false);
        } else {
            if (!FluidStack.matches(stock.drain(sample,moved,true),delta)) return null;
            stock.drain(sample,moved,false);
        }
        return new Result(result,moved);
    }

    // 木罐的判热入口只需模拟抽取。过热消耗一只容器，不扣储存单元存量
    private record Sample(FluidStack sample) implements IFluidHandler {
        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) { return tank==0?sample.getAmount():0; }
        @Override public FluidStack getFluidInTank(int tank) { return tank==0?sample.copy():FluidStack.EMPTY; }
        @Override public boolean isFluidValid(int tank,FluidStack fluid) { return false; }
        @Override public int fill(FluidStack fluid,FluidAction action) { return 0; }
        @Override public FluidStack drain(FluidStack fluid,FluidAction action) {
            return FluidStack.isSameFluidSameComponents(sample,fluid)?drain(fluid.getAmount(),action):FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int max,FluidAction action) {
            return action.simulate() && max>0?sample.copyWithAmount(Math.min(max,sample.getAmount())):FluidStack.EMPTY;
        }
    }
}
