package cn.miststar;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

record ConduitTrace(BlockPos start,byte[] path,ItemStack stack) implements CustomPacketPayload {
    private static final Type<ConduitTrace> TYPE=MiststarPayloads.type("conduit_trace");
    @Override public Type<ConduitTrace> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,StreamCodec.composite(BlockPos.STREAM_CODEC,ConduitTrace::start,
                ByteBufCodecs.BYTE_ARRAY,ConduitTrace::path,ItemStack.STREAM_CODEC,ConduitTrace::stack,ConduitTrace::new),
                (msg,ctx)->ConduitRenderer.receive(msg));
    }

    private static byte direction(Direction d,boolean forward) {
        return (byte)(forward?d:d.getOpposite()).ordinal();
    }

    // 只同步模型所需信息，箱内物品、书页和设备存档不随动画广播
    static ItemStack display(ItemStack item) {
        var stack=new ItemStack(item.getItem());
        stack.set(DataComponents.CUSTOM_MODEL_DATA,item.get(DataComponents.CUSTOM_MODEL_DATA));
        stack.set(DataComponents.DYED_COLOR,item.get(DataComponents.DYED_COLOR));
        stack.set(DataComponents.POTION_CONTENTS,item.get(DataComponents.POTION_CONTENTS));
        stack.set(DataComponents.TRIM,item.get(DataComponents.TRIM));
        stack.set(DataComponents.MAP_COLOR,item.get(DataComponents.MAP_COLOR));
        stack.set(DataComponents.DAMAGE,item.get(DataComponents.DAMAGE));
        if (item.hasFoil()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
        return stack;
    }

    // 成功交付才发轨迹，同一入口持续输送时采样，整条折线只发一次物品栈
    static void send(ConduitEntity root,Direction side,ConduitRoutes.End end,boolean outward,ItemStack stack) {
        var level=(ServerLevel)root.getLevel();
        long now=level.getGameTime();
        if (level.players().isEmpty() || root.lastTrace>now-5) return;
        root.lastTrace=now;
        int size=end.step().depth();
        byte[] path=new byte[size+1];
        path[outward?0:size]=direction(side.getOpposite(),outward);
        path[outward?size:0]=direction(end.side(),outward);
        for (var step=end.step();step.previous()!=null;step=step.previous()) {
            int index=step.depth()-1;
            path[outward?index:size-index]=direction(step.via(),outward);
        }
        ItemStack display=null;
        for (var player:level.players()) {
            if (player.connection==null || !player.connection.hasChannel(TYPE)) continue;
            int first=size,last=-1;
            BlockPos start=null;
            for (var step=end.step();step!=null;step=step.previous()) {
                if (!step.node().getBlockPos().closerToCenterThan(player.position(),48)) continue;
                int i=outward?step.depth()-1:size-step.depth();
                if (i<first) {
                    first=i;
                    start=step.node().getBlockPos().relative(Conduits.SIDES[path[i]].getOpposite());
                }
                last=Math.max(last,i);
            }
            if (start!=null) {
                if (display==null) display=display(stack);
                PacketDistributor.sendToPlayer(player,
                        new ConduitTrace(start,first==0 && last==size-1?path:Arrays.copyOfRange(path,first,last+2),display));
            }
        }
    }
}
