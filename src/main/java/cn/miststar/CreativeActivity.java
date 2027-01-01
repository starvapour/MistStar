package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

// 工作光只用方块事件传递，不进入存档、物品或区块同步标签
abstract class CreativeActivity extends BlockEntity {
    private static final int OUTPUT=1, INTERVAL=20, RISE=6, HOLD=24, END=36;
    private static long clientTicks;
    private long start,last=Long.MIN_VALUE,sent=Long.MIN_VALUE;
    private float initial;
    private boolean pending;

    CreativeActivity(BlockEntityType<?> type,BlockPos pos,BlockState state) {
        super(type,pos,state);
    }

    // 随客户端世界推进，暂停和冻结时停下，避免服务端校时令余辉突然熄灭
    static void tickClock(LevelTickEvent.Post event) {
        var world=event.getLevel();
        if (world.isClientSide && world.tickRateManager().runsNormally()) clientTicks++;
    }

    final float activity(float partialTick) {
        return level==null || isRemoved()?0:at(level.isClientSide?clientTicks:level.getGameTime(),partialTick);
    }

    private float at(long now,float partial) {
        if (last==Long.MIN_VALUE || now<last || now-last>=END) return 0;
        float age=(now-last)+partial;
        if (age>HOLD) return (float)Mth.smoothstep(Math.clamp((END-age)/(END-HOLD),0f,1f));
        float rise=(now-start)+partial;
        return rise>=RISE?1:Mth.lerp((float)Mth.smoothstep(Math.clamp(rise/RISE,0f,1f)),initial,1f);
    }

    private void touch(long now) {
        // 连续输出时不反复从暗处起步，退光中恢复时接续当下亮度
        if (last==Long.MIN_VALUE || now<last || now-last>HOLD) {
            initial=at(now,0);
            start=now;
        }
        last=now;
    }

    static boolean receive(Level world,BlockPos pos,int event,int age) {
        if (event!=OUTPUT || age<0 || age>=INTERVAL || !(world.getBlockEntity(pos) instanceof CreativeActivity unit)) return false;
        // 网络积压后可能同刻收到两次通知，尾包不能把上次交付时间往前拨
        if (world.isClientSide) unit.touch(Math.max(unit.last,clientTicks-age));
        return true;
    }

    final void delivered() {
        if (!(level instanceof ServerLevel world) || isRemoved()) return;
        long now=world.getGameTime();
        if (last==now) return;
        touch(now);
        if (sent==Long.MIN_VALUE || now-sent>=INTERVAL) {
            send(world,now);
        } else if (!pending) {
            pending=true;
            // 储罐在已有供料刻结算，独立电源和算力源只在有尚未通知的交付时补一个定时刻
            if (this instanceof CreativeSources.Unit)
                world.scheduleTick(worldPosition,getBlockState().getBlock(),(int)(sent+INTERVAL-now));
        }
    }

    final void flushActivity(ServerLevel world) {
        if (pending && !isRemoved() && world.getGameTime()-sent>=INTERVAL) send(world,world.getGameTime());
    }

    private void send(ServerLevel world,long now) {
        pending=false;
        long age=now-last;
        if (age<0 || age>=INTERVAL) return;
        // 尾包携带最后一次真实交付距今的刻数，短脉冲不会因节流而延长发光时间
        sent=now;
        world.blockEvent(worldPosition,getBlockState().getBlock(),OUTPUT,(int)age);
    }
}
