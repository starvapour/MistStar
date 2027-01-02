package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.projectile.FishingHook;

final class BaitAdvice {
    private BaitAdvice() {}

    private static void hint(ServerPlayer p,String reason) {
        if (!reason.isEmpty()) p.displayClientMessage(Component.translatable("message.miststar.reel."+reason),true);
    }

    static void sky(ServerPlayer p,FishingHook h,String bait) {
        if (bait.isEmpty()) hint(p,"sky_bait");
        else if (!SkyAngling.suitable(p,h,bait)) hint(p,"unsuitable");
    }

    static void water(ServerPlayer p,FishingHook h,String bait) {
        hint(p,waterReason(p,h,bait));
    }

    // 只问落点是否支持这种饵，不掷生成概率、不结算冷却，也不预抽渔获
    static String waterReason(ServerPlayer p,FishingHook h,String bait) {
        var w=p.serverLevel();
        var pos=h.blockPosition();
        var top=w.isWaterAt(pos)?pos:pos.below();
        if (!w.isWaterAt(top)) return "";
        boolean giant=bait.equals("leviathan_bait");
        boolean cave=w.getBiome(pos).is(Cocoon.id("deep_caverns"));
        if (!giant && w.getBlockState(top).is(Shore.block("rain_canopy_pool")))
            return bait.isEmpty() || HookFish.takes(Wildlife.GOLD.get(),bait) || SeaFishing.baitCatch(p,h,bait)!=null
                    ? "" : "unsuitable";
        if (!giant && BankAngling.find(p,h,bait)!=null) return "";

        int minimum=giant || cave?3:2;
        for (int layer=0;layer<minimum;layer++) {
            for (var cell:BlockPos.betweenClosed(top.offset(-1,-layer,-1),top.offset(1,-layer,1))) {
                if (!(giant?w.hasChunkAt(cell) && w.isWaterAt(cell):HookFish.water(w,cell)))
                    return layer==0?"small_water":"shallow";
            }
        }
        if (bait.isEmpty()) return "";
        int depth=minimum;
        while (depth<27 && (giant?w.isWaterAt(top.below(depth)):HookFish.water(w,top.below(depth)))) depth++;
        if (giant) {
            if (!w.canSeeSky(top.above())) return "open_sky";
            if (w.getDifficulty()==Difficulty.PEACEFUL) return "unsuitable";
        } else {
            if (SeaFishing.baitCatch(p,h,bait)!=null || BotanicalCatch.boosted(w,top,bait,depth)) return "";
            if (cave) return CaveAngling.dark(w,top) && !CaveAngling.targets(bait).isEmpty()?"":"unsuitable";
            if (HookFish.find(p,h,bait,false)!=null) return "";
        }

        String reason="unsuitable";
        for (var type:giant?LeviathanFishing.types():HookFish.TYPES) {
            if (!giant && !HookFish.takes(type,bait) || !Habitat.listed(type,w,MobSpawnType.NATURAL,top)) continue;
            if (depth<(giant?LeviathanFishing.depth(type):HookFish.depth(w,type))) {
                if (reason.equals("unsuitable")) reason="shallow";
            } else if (giant?LeviathanFishing.basin(w,top,type):HookFish.room(w,top,type)) return "";
            else reason="small_water";
        }
        return reason;
    }
}
