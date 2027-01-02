package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid="miststar")
final class SeaAnglerSpawn {
    static final String OWNER = "miststar:sea_angler";
    private static final NpcRole[] ROLES = {NpcRole.QIYUE_PRIEST, NpcRole.XINYU_VOYAGER, NpcRole.HENGGUANG_TRAVELER};

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || w.getGameTime()%200 != 0
                || w.players().isEmpty() || !NaturalRecovery.enabled(w)) return;
        int y = w.getSeaLevel();
        for (var player : w.players()) {
            if (!player.isAlive() || player.isSpectator() || Math.abs(player.getY()-y)>24
                    || Math.floorMod(w.getGameTime()/200 + player.getId(),6) != 0 || w.random.nextInt(5) != 0) continue;
            var role = ROLES[w.random.nextInt(ROLES.length)];
            boolean cloud = role==NpcRole.HENGGUANG_TRAVELER && w.random.nextInt(10)==0;
            for (int i=0; i<8; i++) {
                double yaw = w.random.nextDouble()*Math.PI*2;
                int range = 37+w.random.nextInt(23);
                var p = BlockPos.containing(player.getX()+Math.cos(yaw)*range,y,player.getZ()+Math.sin(yaw)*range);
                if (NaturalRecovery.ready(w,p) && NaturalRecovery.inRange(w,p) && spawn(w,p,role,cloud)) break;
            }
        }
    }

    static boolean spawn(ServerLevel w, BlockPos p, NpcRole role) {
        return spawn(w,p,role,false);
    }

    static boolean spawn(ServerLevel w, BlockPos p, NpcRole role, boolean cloud) {
        if (cloud && role!=NpcRole.HENGGUANG_TRAVELER) return false;
        var water = p.below();
        if (!w.getBiome(water).is(Habitat.IS_OCEAN) || !w.canSeeSky(p)) return false;
        // 海面需能容纳船身、乘员和两格吃水，排除浮冰、浅滩和海面建筑
        for (var q : BlockPos.betweenClosed(p.offset(-1,-2,-1),p.offset(1,2,1))) {
            if (q.getY() >= p.getY()) {
                if (!w.isEmptyBlock(q)) return false;
            } else if (!w.getBlockState(q).is(Blocks.WATER) || !w.getFluidState(q).isSource()) return false;
        }
        var clearance = new AABB(p).inflate(1,1,1);
        if (!w.getWorldBorder().isWithinBounds(clearance) || !w.getEntities(null,clearance).isEmpty()) return false;
        var npc = role.type.get().create(w);
        Entity carrier = cloud ? AscendingCloud.TYPE.get().create(w) : Timber.SEA.boats.get("boat").get().create(w);
        float yaw = w.random.nextFloat()*360;
        carrier.moveTo(p.getX()+.5,p.getY()+(cloud?.55:0),p.getZ()+.5,yaw,0);
        if (cloud) {
            var room = carrier.getBoundingBox().expandTowards(0,1,0);
            if (!AscendingCloud.clear(w,room,carrier) || !w.getEntities(null,room).isEmpty()
                    || !w.getEntitiesOfClass(AscendingCloud.class,room.inflate(140)).isEmpty()) return false;
        }
        npc.moveTo(carrier.getX(),carrier.getY()+(cloud?2.69:.4),carrier.getZ(),yaw,0);
        if (!NpcTravel.capacity(w,npc,null) || !w.addFreshEntity(carrier)) return false;
        if (npc.startRiding(carrier,true)) {
            npc.beginEncounter();
            SeaAngler.bind(npc);
            carrier.getPersistentData().putUUID(OWNER,npc.getUUID());
            if (w.addFreshEntity(npc)) {
                carrier.positionRider(npc);
                return true;
            }
            npc.stopRiding();
        }
        carrier.discard();
        return false;
    }

    // 仅在巡旅自然结束时带走原船，保留同乘玩家、已命名的船和后来换乘的船
    static void depart(LanxingNpc npc) {
        var carrier = npc.getVehicle();
        if (!(carrier instanceof Boat || carrier instanceof AscendingCloud)
                || carrier.hasCustomName() || carrier.getPassengers().size()!=1) return;
        var tag = carrier.getPersistentData();
        if (tag.hasUUID(OWNER) && tag.getUUID(OWNER).equals(npc.getUUID())) carrier.discard();
    }
}
