package cn.miststar;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;

final class BankAngling {
    // 只引动岸边现有的野生个体，不在浮漂下生成陆生动物。
    static Mob find(ServerPlayer p,FishingHook h,String bait) {
        Class<? extends Mob> type=switch(bait) {
            case "sandworm_bait" -> TidalHorseshoe.class;
            case "reef_bait" -> TridentCrab.class;
            case "spinner_bait" -> HandInsect.class;
            default -> null;
        };
        var w=p.serverLevel();
        if (type==null || !w.getBiome(h.blockPosition()).is(Cocoon.id("star_isles"))
                || !w.mayInteract(p,h.blockPosition()) || !w.hasChunksAt(h.blockPosition().offset(-5,-3,-5),
                    h.blockPosition().offset(5,3,5))) return null;
        var start=h.position().add(0,.25,0);
        for (var m:w.getEntitiesOfClass(type,h.getBoundingBox().inflate(4,1.5,4))) {
            if (m instanceof TridentCrab crab && crab.molting() || m instanceof HandInsect insect && insect.posture()!=0
                    || m.distanceToSqr(h)>16 || !HookFish.wild(m) || !p.hasLineOfSight(m)
                    || !w.mayInteract(p,m.blockPosition()) || !w.getBiome(m.blockPosition()).is(Cocoon.id("star_isles"))) continue;
            if (w.clip(new ClipContext(start,m.getEyePosition(),ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,h)).getType()==HitResult.Type.MISS) return m;
        }
        return null;
    }
}
