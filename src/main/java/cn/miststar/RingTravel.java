package cn.miststar;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

final class RingTravel {
    static boolean active(ServerPlayer player) { return Transit.active(player); }

    static boolean start(ServerPlayer player, ResourceKey<Level> anchor) {
        var target=anchor;
        if (anchor==null || anchor==player.level().dimension())
            target=Transit.home(player.server.overworld()) ? Level.OVERWORLD : Transit.STAR;
        return Transit.launchRing(player,target);
    }
}
