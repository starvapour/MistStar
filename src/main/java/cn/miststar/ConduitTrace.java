package cn.miststar;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

record ConduitTrace(BlockPos start,byte[] path,ItemStack stack,Fluid fluid,int gasColor,float pulse) implements CustomPacketPayload {
    private static final Type<ConduitTrace> TYPE=MiststarPayloads.type("conduit_trace");
    @Override public Type<ConduitTrace> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("3").playToClient(TYPE,StreamCodec.composite(BlockPos.STREAM_CODEC,ConduitTrace::start,
                ByteBufCodecs.BYTE_ARRAY,ConduitTrace::path,ItemStack.OPTIONAL_STREAM_CODEC,ConduitTrace::stack,
                ByteBufCodecs.registry(Registries.FLUID),ConduitTrace::fluid,ByteBufCodecs.VAR_INT,ConduitTrace::gasColor,
                ByteBufCodecs.FLOAT,ConduitTrace::pulse,ConduitTrace::new),
                (msg,ctx)->ConduitRenderer.receive(msg));
    }

    private static byte direction(Direction d,boolean forward) {
        return (byte)(forward?d:d.getOpposite()).ordinal();
    }

    // 只同步模型所需信息，箱内物品、书页和设备存档不随动画广播
    static ItemStack display(ItemStack item) {
        var stack=new ItemStack(item.getItem());
        if (item.getItem() instanceof BlockItem block && block.getBlock() instanceof Conduits.Pipe pipe
                && pipe.kind==Conduits.Kind.BUNDLE) {
            BundleParts.appearance(stack,BundleParts.mask(item));
        }
        stack.set(DataComponents.CUSTOM_MODEL_DATA,item.get(DataComponents.CUSTOM_MODEL_DATA));
        stack.set(DataComponents.DYED_COLOR,item.get(DataComponents.DYED_COLOR));
        var contents=item.get(DataComponents.POTION_CONTENTS);
        if (contents!=null) stack.set(DataComponents.POTION_CONTENTS,
                new PotionContents(Optional.empty(),Optional.of(contents.getColor()),List.of()));
        stack.set(DataComponents.TRIM,item.get(DataComponents.TRIM));
        stack.set(DataComponents.MAP_COLOR,item.get(DataComponents.MAP_COLOR));
        stack.set(DataComponents.DAMAGE,item.get(DataComponents.DAMAGE));
        if (item.hasFoil()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
        return stack;
    }

    // 独立化学气体只取显示色，岚星蒸气和其他流体只发注册号
    private static final class Chemical {
        static int color(Object sample) {
            return 0xff000000 | ((mekanism.api.chemical.ChemicalStack)sample).getChemicalColorRepresentation();
        }
    }

    // 成功交付才发轨迹，同一入口持续输送时采样，整条折线只发一次介质
    static void send(ConduitEntity root,Direction side,ConduitRoutes.End end,boolean outward,Object sample,int moved) {
        // 采样时读取实时管壁，不把遮挡状态缓存到传输路径
        var visible=end.step();
        while (visible!=null && visible.node().opaque()) visible=visible.previous();
        if (visible==null) return;
        var level=(ServerLevel)root.getLevel();
        int size=end.step().depth();
        // 传递实际交付的 FE；收端用各段额定流量求亮度，整条通路同时点亮。
        float pulse=sample==Conduits.Kind.ENERGY?moved:sample==Conduits.Kind.COMPUTE?-moved:0;
        byte[] path=null;
        ItemStack display=null;
        var fluid=sample instanceof FluidStack stack?stack.getFluid():Fluids.EMPTY;
        int color=0;
        var tip=visible.node().getBlockPos();
        // 管段逐格相邻，剩余折线不超过 depth-1 格。多留一格，仅排除一定看不到任何一段的玩家
        double range=48.0+visible.depth();
        double far=range*range;
        for (var player:level.players()) {
            if (player.connection==null || !player.connection.hasChannel(TYPE)) continue;
            int first=size,last=-1;
            BlockPos entry=null;
            var position=player.position();
            double distance=tip.distToCenterSqr(position);
            if (distance>far) continue;
            if (distance<48.0*48.0) {
                first=last=outward?visible.depth()-1:size-visible.depth();
                entry=tip;
            } else if (visible.depth()>1 && root.getBlockPos().distToCenterSqr(position)>far) continue;
            for (var step=visible.previous();step!=null;step=step.previous()) {
                if (step.node().opaque() || !step.node().getBlockPos().closerToCenterThan(position,48)) continue;
                int i=outward?step.depth()-1:size-step.depth();
                if (i<first) {
                    first=i;
                    entry=step.node().getBlockPos();
                }
                last=Math.max(last,i);
            }
            if (entry!=null) {
                // 首位能看见管线的玩家触发路径编码，每个收件人只计算一次首段之前的坐标
                if (path==null) {
                    path=new byte[size+1];
                    path[outward?0:size]=direction(side.getOpposite(),outward);
                    path[outward?size:0]=direction(end.side(),outward);
                    for (var step=end.step();step.previous()!=null;step=step.previous()) {
                        int index=step.depth()-1;
                        path[outward?index:size-index]=direction(step.via(),outward);
                    }
                    display=sample instanceof ItemStack item?display(item):ItemStack.EMPTY;
                    if (pulse==0 && display.isEmpty() && fluid==Fluids.EMPTY && Conduits.MEK) color=Chemical.color(sample);
                }
                var start=entry.relative(Conduits.SIDES[path[first]].getOpposite());
                PacketDistributor.sendToPlayer(player,
                        new ConduitTrace(start,first==0 && last==size-1?path:Arrays.copyOfRange(path,first,last+2),display,fluid,color,pulse));
            }
        }
    }
}
