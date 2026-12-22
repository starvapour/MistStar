package cn.miststar;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class ChimeCalm {
    static final int RADIUS=10;
    // 仅记住上次听见的管簇坐标，每次仍检查距离、支撑和树冠
    private static final Map<Mob,BlockPos> heard=new WeakHashMap<>();

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void target(LivingChangeTargetEvent event) {
        var next=event.getNewAboutToBeSetTarget();
        if (next==null || next!=event.getOriginalAboutToBeSetTarget() || !(event.getEntity() instanceof Mob mob)
                || !(mob.level() instanceof ServerLevel w) || !PlanetEcology.nativeWorld(w)) return;
        // 第494章的平静感只抑制主动发起的冲突，保留既有战斗、反击、护主和特殊战斗机制
        if (mob.getTarget()!=null || mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                || mob.getLastHurtByMob()==next || next instanceof Mob enemy && enemy.getTarget()==mob
                || mob instanceof NeutralMob neutral && neutral.isAngry()
                || mob instanceof OwnableEntity pet && pet.getOwnerUUID()!=null
                || mob instanceof TamableAnimal tame && tame.isTame()
                || mob instanceof AbstractHorse mount && mount.isTamed()
                || mob instanceof PlainsHunter hunter && hunter.tame() || mob.hasControllingPassenger()
                || mob instanceof AbstractGolem || mob instanceof AbstractVillager || mob instanceof Raider
                || mob.getType()==EntityType.WARDEN || mob.getType()==EntityType.WITHER
                || mob.getType()==EntityType.ENDER_DRAGON || mob.getType().is(Tags.EntityTypes.BOSSES)) return;
        var p=mob.blockPosition();
        var known=heard.get(mob);
        if (known==null || p.distSqr(known)>RADIUS*RADIUS || !live(w,known)) {
            var pipe=find(w,p);
            if (pipe==null) {
                if (known!=null) heard.remove(mob);
                return;
            }
            heard.put(mob,pipe);
        }
        event.setCanceled(true);
    }

    private static boolean natural(BlockState state) {
        return state.getBlock() instanceof Chimepipe && state.getValue(Chimepipe.NATURAL);
    }
    private static boolean live(ServerLevel w,BlockPos p) {
        return w.hasChunksAt(p.offset(-1,0,-1),p.offset(1,0,1)) && natural(w.getBlockState(p)) && Chimepipe.live(w,p);
    }
    private static BlockPos find(ServerLevel w,BlockPos p) {
        int x=p.getX(),y=p.getY(),z=p.getZ(),r=RADIUS;
        var q=new BlockPos.MutableBlockPos();
        for (int cx=(x-r)>>4;cx<=(x+r)>>4;cx++) for (int cz=(z-r)>>4;cz<=(z+r)>>4;cz++) {
            var chunk=w.getChunkSource().getChunkNow(cx,cz);
            if (chunk==null) continue;
            for (int cy=(y-r)>>4;cy<=(y+r)>>4;cy++) {
                if (w.isOutsideBuildHeight(cy<<4)) continue;
                var section=chunk.getSection(w.getSectionIndexFromSectionY(cy));
                if (!section.maybeHas(ChimeCalm::natural)) continue;
                for (int i=Math.max(cx<<4,x-r);i<=Math.min((cx<<4)+15,x+r);i++)
                    for (int k=Math.max(cz<<4,z-r);k<=Math.min((cz<<4)+15,z+r);k++) {
                        int horizontal=(i-x)*(i-x)+(k-z)*(k-z);
                        if (horizontal>r*r) continue;
                        for (int j=Math.max(cy<<4,y-r);j<=Math.min((cy<<4)+15,y+r);j++) {
                            if (horizontal+(j-y)*(j-y)>r*r || !natural(section.getBlockState(i&15,j&15,k&15))) continue;
                            if (live(w,q.set(i,j,k))) return q.immutable();
                        }
                    }
            }
        }
        return null;
    }
}
