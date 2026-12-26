package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.EventHooks;

/** One bounded recovery pass per level, independent of player count. No chunk tickets or saved queues. */
final class NaturalRecovery {
    private NaturalRecovery() {}
    private static final ResourceLocation RAINFOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final int PERIOD=80, LIMIT=8;
    private static final MobSpawnType NATURAL=MobSpawnType.NATURAL;
    static final java.util.List<MobCategory> GROUPS=java.util.List.of(MobCategory.CREATURE,
            MobCategory.AMBIENT,MobCategory.WATER_CREATURE,MobCategory.WATER_AMBIENT,MobCategory.UNDERGROUND_WATER_CREATURE);

    static boolean enabled(ServerLevel w) {
        return PlanetEcology.nativeWorld(w) && w.getServer().isSpawningAnimals()
                && w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
    }

    static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || w.getGameTime()%PERIOD!=0
                || w.players().isEmpty() || !enabled(w)) return;
        var players=w.players();
        var player=players.get(Math.floorMod(w.getGameTime()/PERIOD,players.size()));
        if (!player.isAlive() || player.isSpectator()) return;
        for (int attempt=0;attempt<2;attempt++) {
            double angle=w.random.nextDouble()*Math.PI*2;
            int radius=29+w.random.nextInt(36);
            var col=player.blockPosition().offset((int)Math.round(radius*Math.cos(angle)),0,
                    (int)Math.round(radius*Math.sin(angle)));
            if (!ready(w,col)) continue;
            if (attempt==0 && w.random.nextInt(3)==0 && poolInChunk(w,col)) return;
            int roll=w.random.nextInt(12);
            if (attempt==1 && roll>=2) {
                var ledge=ledge(w,col);
                if (ledge!=null && ledge.attempt(w)) return;
            }
            var pos=site(w,col,roll);
            if (pos==null || !inRange(w,pos)) continue;
            boolean water=w.isWaterAt(pos);
            MobCategory group;
            // Wet banks and cave ledges can be shared by animals of different spawn groups.
            if (w.random.nextInt(10)==0) group=GROUPS.get(w.random.nextInt(GROUPS.size()));
            else if (water && w.getBiome(pos).is(DrakeNook.ISLES) && Habitat.tidalSand(w,pos)
                    && w.random.nextBoolean()) group=MobCategory.CREATURE;
            else if (water) {
                group=switch(w.random.nextInt(8)) {
                    case 0,1 -> MobCategory.UNDERGROUND_WATER_CREATURE;
                    case 2,3,4 -> MobCategory.WATER_CREATURE;
                    default -> MobCategory.WATER_AMBIENT;
                };
                // Some deep-cavern species live at the wet floor rather than in the water column.
                if (!w.canSeeSkyFromBelowWater(pos) && w.random.nextInt(4)==0) group=MobCategory.AMBIENT;
            } else group=w.random.nextInt(4)==0?MobCategory.AMBIENT:MobCategory.CREATURE;
            if (recover(w,pos,group,w.random)!=null) return;
        }
    }

    static boolean ready(ServerLevel w,BlockPos p) {
        return w.isInWorldBounds(p) && w.getWorldBorder().isWithinBounds(p)
                && w.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null
                && w.isPositionEntityTicking(p) && w.isNaturalSpawningAllowed(p)
                && w.hasChunksAt(p.offset(-12,0,-12),p.offset(12,0,12));
    }

    static boolean inRange(ServerLevel w,BlockPos p) {
        boolean nearby=false;
        for (var player:w.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            double d=player.distanceToSqr(p.getX()+.5,p.getY(),p.getZ()+.5);
            if (d<=24*24) return false;
            if (d<=96*96) nearby=true;
        }
        return nearby && !p.closerToCenterThan(w.getSharedSpawnPos().getCenter(),24);
    }

    record Ledge(BlockPos pos,EntityType<?> type) {
        // 候选无效时保留原抽柱，发出生成事件后即消耗本次机会，不能绕过事件否决
        boolean attempt(ServerLevel w) {
            if (!enabled(w) || !ready(w,pos) || !inRange(w,pos) || !Habitat.listed(type,w,NATURAL,pos)
                    || !sparse(w,pos,type) || !SpawnPlacements.isSpawnPositionOk(type,w,pos)) return false;
            var group=type.getCategory();
            var table=w.getBiome(pos).value().getMobSettings().getMobs(group);
            var rows=EventHooks.getPotentialSpawns(w,group,pos,table).unwrap();
            if (rows.stream().anyMatch(e->e.type==type && e.maxCount>0 && e.getWeight().asInt()>0)) spawn(w,pos,type);
            return true;
        }
    }

    // 第二次抽柱遇到目标群系时只查本区块的地表高度图，找到一处就交回原有生成与数量检查
    static Ledge ledge(ServerLevel w,BlockPos col) {
        var chunk=w.getChunkSource().getChunkNow(col.getX()>>4,col.getZ()>>4);
        if (chunk==null) return null;
        var surface=Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        if (col.getY()<chunk.getHeight(Heightmap.Types.MOTION_BLOCKING,col.getX(),col.getZ())+1-14) return null;
        var biome=w.getBiome(col.atY(chunk.getHeight(surface,col.getX(),col.getZ())+1));
        boolean snake=biome.is(Habitat.BARRENS),river=biome.is(CliffBubble.RIVER);
        if (!snake && !river && !biome.is(CliffBubble.PEAK)) return null;
        boolean hunt=river && w.random.nextBoolean();
        int start=w.random.nextInt(256);
        for (int i=0;i<256;i++) {
            int index=(start+i*73)&255,x=index&15,z=index>>4;
            var top=chunk.getPos().getBlockAt(x,chunk.getHeight(surface,x,z),z);
            if (snake) {
                var feet=top.above();
                if (GreenVineSnake.face(w,feet)!=null && w.getBiome(feet).is(Habitat.BARRENS))
                    return new Ledge(feet,GreenVineSnake.TYPE.get());
            } else if (hunt) {
                if (!RiffleGrappler.exposed(w,top)) continue;
                for (var side:Direction.Plane.HORIZONTAL) {
                    var p=top.relative(side);
                    if (!w.hasChunkAt(p)) continue;
                    if (w.isEmptyBlock(p)) p=p.below();
                    if (w.isWaterAt(p) && w.canSeeSky(p.above()) && w.getBiome(p).is(CliffBubble.RIVER))
                        return new Ledge(p,RiffleGrappler.TYPE.get());
                }
            } else {
                var water=chunk.getBlockState(top);
                if (!water.is(Blocks.WATER) || water.getFluidState().isSource()) continue;
                // 泉口正前方没有石壁，沿落水柱向下找贴岩的一段
                for (int k=0;k<=4;k++) {
                    var p=top.below(k);
                    if (!w.getBlockState(p).is(Blocks.WATER)) break;
                    if (CliffBubble.waterfall(w,p)) return new Ledge(p,CliffBubble.TYPE.get());
                    if (w.getFluidState(p).isSource()) break;
                }
            }
        }
        return null;
    }

    // Sample a column, never move a failed candidate to a different biome or medium.
    static BlockPos site(ServerLevel w,BlockPos col) {
        return site(w,col,w.random.nextInt(12));
    }

    private static BlockPos site(ServerLevel w,BlockPos col,int roll) {
        var r=w.random;
        var top=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,col);
        if (w.isOutsideBuildHeight(top) || w.isOutsideBuildHeight(top.below())) return null;
        if (roll<2 || col.getY()<top.getY()-14 && roll<8) {
            int y=Math.min(top.getY()-1,col.getY()+r.nextInt(53)-26);
            boolean roof=r.nextBoolean();
            for (int i=0;i<24;i++) {
                var p=col.atY(y+(roof?i:-i));
                if (w.isOutsideBuildHeight(p) || p.getY()>=top.getY()) break;
                if (!w.isEmptyBlock(p) && !w.isWaterAt(p)) continue;
                var adjacent=roof?p.above():p.below();
                if (!w.isEmptyBlock(adjacent) && !w.isWaterAt(adjacent) || w.isWaterAt(p) && r.nextInt(5)==0)
                    return p;
            }
            return null;
        }
        if (roll==2) return top.above(1+r.nextInt(16));
        if (roll==3) return top;
        var surface=top;
        if (!w.isWaterAt(surface.below()) && w.isWaterAt(surface.below(2))) surface=surface.below();
        if (w.isWaterAt(surface.below())) {
            var bottom=w.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR,col);
            int depth=surface.getY()-bottom.getY();
            // The ocean-floor heightmap stops on ice. Probe below it, bounded to one short column.
            if (depth<=0) {
                depth=1;
                while (depth<40 && w.isWaterAt(surface.below(depth+1))) depth++;
            }
            int down=switch(roll) {
                case 4 -> 1;
                case 5 -> Roost.DRAFT;
                case 6 -> depth;
                case 7 -> Math.max(1,depth-1);
                case 8 -> 1+r.nextInt(Math.min(depth,10));
                default -> 1+r.nextInt(depth);
            };
            return surface.below(Math.min(depth,down));
        }
        if (roll==4) {
            for (int i=1;i<=14;i++) {
                var p=top.below(i);
                if (w.isEmptyBlock(p) && !w.isEmptyBlock(p.above())) return p;
            }
        }
        return w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,col);
    }

    static boolean sparse(ServerLevel w,BlockPos p,EntityType<?> type) {
        var near=new ArrayList<Mob>(LIMIT);
        w.getEntities(EntityTypeTest.forClass(Mob.class),new AABB(p).inflate(32,24,32),
                e->e.isAlive() && nativeType(e.getType()),near,LIMIT);
        if (near.size()>=LIMIT) return false;
        int same=0,close=0;
        for (var mob:near) {
            if (mob.getType()==type && ++same>=(type.getWidth()>=3?1:2)) return false;
            if (mob.distanceToSqr(p.getX()+.5,p.getY(),p.getZ()+.5)<12*12 && ++close>=4) return false;
        }
        return true;
    }

    private static boolean nativeType(EntityType<?> type) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals("miststar");
    }

    // 按实际高度查询群系刷怪表，事件否决或空表均结束本轮尝试
    static Mob recover(ServerLevel w,BlockPos p,MobCategory group,RandomSource random) {
        if (!enabled(w) || !ready(w,p) || !GROUPS.contains(group)) return null;
        var table=w.getBiome(p).value().getMobSettings().getMobs(group);
        if (table.isEmpty()) return null;
        var row=EventHooks.getPotentialSpawns(w,group,p,table).getRandom(random).orElse(null);
        if (row==null || row.maxCount<=0 || !nativeType(row.type)
                || table.unwrap().stream().noneMatch(e->e.type==row.type)) return null;
        return spawn(w,p,row.type);
    }

    static Mob spawn(ServerLevel w,BlockPos p,EntityType<?> type) {
        double x=p.getX()+.5,z=p.getZ()+.5;
        var bounds=type.getSpawnAABB(x,p.getY(),z);
        int pad=(int)Math.ceil(type.getWidth()*.5)+3;
        if (!type.canSummon() || bounds.maxY>w.getMaxBuildHeight()
                || !w.getWorldBorder().isWithinBounds(bounds.minX,bounds.minZ)
                || !w.getWorldBorder().isWithinBounds(bounds.maxX,bounds.maxZ)
                || !w.hasChunksAt(p.offset(-pad,0,-pad),p.offset(pad,0,pad))
                || !sparse(w,p,type) || !SpawnPlacements.isSpawnPositionOk(type,w,p)
                || !SpawnPlacements.checkSpawnRules(type,w,NATURAL,p,w.random) || !w.noCollision(bounds)
                || !(type.create(w) instanceof Mob mob)) return null;
        mob.moveTo(x,p.getY(),z,w.random.nextFloat()*360,0);
        if (!EventHooks.checkSpawnPosition(mob,w,NATURAL)) return null;
        EventHooks.finalizeMobSpawn(mob,w,w.getCurrentDifficultyAt(p),NATURAL,null);
        return !mob.isSpawnCancelled() && w.noCollision(mob) && w.tryAddFreshEntityWithPassengers(mob)
                && mob.isAddedToLevel()?mob:null;
    }

    // Only these two resident species originate in a fixed pool instead of the biome spawn table.
    // Section palettes reject unrelated chunks. Inspect at most one matching section each pass.
    private static boolean poolInChunk(ServerLevel w,BlockPos col) {
        var chunk=w.getChunkSource().getChunkNow(col.getX()>>4,col.getZ()>>4);
        if (chunk==null) return false;
        var hub=Shore.block("rain_canopy_hub");
        var edge=GelPool.EDGE.get();
        var sections=chunk.getSections();
        int start=w.random.nextInt(sections.length);
        for (int i=0;i<sections.length;i++) {
            int index=(start+i)%sections.length;
            var section=sections[index];
            if (section.hasOnlyAir() || !section.maybeHas(s->s.is(hub)||s.is(edge))) continue;
            int base=chunk.getSectionYFromSectionIndex(index)<<4;
            int budget=12;
            for (int j=0;j<4096;j++) {
                int x=j&15,y=j>>8,z=(j>>4)&15;
                var state=section.getBlockState(x,y,z);
                if (!state.is(hub) && !state.is(edge)) continue;
                if (--budget<0) break;
                var p=chunk.getPos().getBlockAt(x,base+y,z);
                // The first (north-west) edge of a complete pool precedes its central source.
                p=state.is(hub)?p.above():p.offset(1,0,1);
                if (ready(w,p) && inRange(w,p) && pool(w,p)!=null) return true;
            }
            break;
        }
        return false;
    }

    static Mob pool(ServerLevel w,BlockPos p) {
        if (!enabled(w) || !ready(w,p)) return null;
        boolean canopy=w.getBiome(p).is(RAINFOREST) && w.getBlockState(p.below()).is(Shore.block("rain_canopy_hub"));
        if (canopy) {
            for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1)))
                if (!w.getBlockState(q).is(Shore.block("rain_canopy_pool")) || !w.isWaterAt(q)) return null;
        } else {
            if (!w.getBiome(p).is(GelPool.NORTH) || p.getY()<=w.getSeaLevel()
                    || !w.getBlockState(p).is(Blocks.WATER) || !IceLittoralGel.shallow(w,p)) return null;
            for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1))) {
                if (q.equals(p)) continue;
                var state=w.getBlockState(q);
                if (!state.is(GelPool.EDGE.get()) || !state.getValue(GelPool.WET)) return null;
            }
        }
        EntityType<? extends Mob> type=canopy?Wildlife.GOLD.get():IceLittoralGel.TYPE.get();
        if (!sparse(w,p,type) || !w.getEntitiesOfClass(Mob.class,new AABB(p).inflate(2),
                e->e.isAlive() && e.getType()==type).isEmpty()) return null;
        var mob=type.create(w);
        if (mob==null) return null;
        mob.moveTo(p.getX()+.5,p.getY()+(canopy?.4:0),p.getZ()+.5,0,0);
        if (canopy) mob.setPersistenceRequired();
        if (!w.noCollision(mob) || !w.isUnobstructed(mob)) return null;
        return w.addFreshEntity(mob)?mob:null;
    }
}
