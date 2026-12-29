package cn.miststar;

import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;

// 原版按住使用键每四刻发出一次交互。每位玩家只能带动一台，连点不能叠加手摇时间。
final class GridPowerCrank {
    private static final WeakHashMap<ServerPlayer,Stroke> PLAYERS=new WeakHashMap<>();
    private static final class Stroke {
        Object handle;
        long produced=Long.MIN_VALUE;
        boolean awarded;
    }

    private final Object handle=new Object();
    private ServerPlayer operator;
    private long until;
    private int turns;
    private long generated=Long.MIN_VALUE;

    static boolean canTurn(BlockEntity machine,ServerPlayer player) {
        var pos=machine.getBlockPos();
        return !machine.isRemoved() && !(player instanceof FakePlayer) && player.isAlive() && !player.isSpectator()
                && !player.isShiftKeyDown() && !player.hasDisconnected() && !player.isRemoved()
                && player.level()==machine.getLevel() && player.containerMenu==player.inventoryMenu
                && player.canInteractWithBlock(pos,0) && player.level().mayInteract(player,pos);
    }

    void start(GridPowerEntity machine,ServerPlayer player) {
        if (!canTurn(machine,player) || !machine.redstoneAllowed()) return;
        operator=player;
        until=player.level().getGameTime()+4;
        turns=4;
        PLAYERS.computeIfAbsent(player,key->new Stroke()).handle=handle;
    }

    void release(ServerPlayer player) {
        if (operator==player) stop();
    }

    void stop() { operator=null; }

    int generate(GridPowerEntity machine) {
        if (operator==null) return 0;
        var stroke=PLAYERS.get(operator);
        long now=machine.getLevel().getGameTime();
        if (stroke==null || stroke.handle!=handle || now>until || turns==0 || !canTurn(machine,operator)) {
            operator=null;
            return 0;
        }
        if (generated==now || stroke.produced==now || machine.energy>=machine.capacity()) return 0;
        int amount=Math.min(GridPower.production(machine.kind,machine.tier),machine.capacity()-machine.energy);
        if (amount<=0) return 0;
        turns--;
        generated=stroke.produced=now;
        machine.energy+=amount;
        machine.setChanged();
        if (machine.tier==5 && !stroke.awarded) {
            Wildlife.award(operator,"hand_generator");
            stroke.awarded=true;
        }
        return amount;
    }
}
