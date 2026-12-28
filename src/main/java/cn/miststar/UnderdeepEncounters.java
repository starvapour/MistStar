package cn.miststar;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** 遗址互不重叠，各维度以候选的绝对脚格记一次性机会。 */
final class UnderdeepEncounters extends SavedData {
    private static final String MARK="miststar:underdeep";
    private static final Factory<UnderdeepEncounters> FACTORY=new Factory<>(UnderdeepEncounters::new,
            (tag,lookup)->load(tag),null);
    private static final int PERIOD=20;
    private final LongOpenHashSet spent=new LongOpenHashSet();
    private final Set<UUID> residents=new HashSet<>();

    static void register() {
        NeoForge.EVENT_BUS.addListener(UnderdeepEncounters::tick);
        NeoForge.EVENT_BUS.addListener(UnderdeepEncounters::enter);
        NeoForge.EVENT_BUS.addListener(UnderdeepEncounters::leave);
        NeoForge.EVENT_BUS.addListener(UnderdeepHazards::step);
    }

    static UnderdeepEncounters get(ServerLevel w) {
        return w.getDataStorage().computeIfAbsent(FACTORY,"miststar_underdeep_encounters");
    }

    static UnderdeepEncounters load(CompoundTag tag) {
        var data=new UnderdeepEncounters();
        for (long key:tag.getLongArray("Spent")) data.spent.add(key);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        tag.putLongArray("Spent",spent.toLongArray());
        return tag;
    }

    boolean claim(BlockPos pos) {
        if (!spent.add(pos.asLong())) return false;
        setDirty();
        return true;
    }

    // 居民只影响当前维度的活动数量。卸载和死亡都不退还点位。
    private static void enter(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel w && event.getEntity() instanceof Mob mob
                && mob.getTags().contains(MARK) && Starplate.onStar(w))
            get(w).residents.add(mob.getUUID());
    }

    private static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel w && event.getEntity() instanceof Mob mob
                && mob.getTags().contains(MARK) && Starplate.onStar(w))
            get(w).residents.remove(mob.getUUID());
    }

    static boolean visitor(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative();
    }

    private static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || w.getGameTime()%PERIOD!=13 || w.players().isEmpty()
                || !Starplate.onStar(w)) return;
        var players=w.players();
        int first=Math.floorMod(w.getGameTime()/PERIOD,players.size());
        for (int i=0;i<players.size();i++) {
            var p=players.get((first+i)%players.size());
            var at=p.blockPosition();
            if (!visitor(p) || at.getY()>64 || !w.hasChunkAt(at) || w.canSeeSkyFromBelowWater(at)) continue;
            var candidates=Underdeep.nearby(w,at);
            if (!candidates.isEmpty()) get(w).approach(p,candidates);
            return;
        }
    }

    private record Kind(EntityType<? extends Mob> type,int radius,int limit) {}

    private static Kind kind(String id) {
        return switch (id) {
            case MirrorSnake.ID -> new Kind(Wildlife.MIRROR.get(),22,1);
            case Darkeye.ID -> new Kind(Darkeye.TYPE.get(),24,2);
            case Silkfoot.ID -> new Kind(Wildlife.SILKFOOT.get(),12,2);
            case SiltMimic.ID -> new Kind(SiltMimic.TYPE.get(),16,2);
            case CavernMantisCrab.ID -> new Kind(CavernMantisCrab.TYPE.get(),48,1);
            case SkyReaper.ID -> new Kind(Wildlife.REAPER.get(),32,4);
            default -> null;
        };
    }

    static boolean enabled(ServerLevel w) {
        return w.getDifficulty()!=Difficulty.PEACEFUL && w.getServer().isSpawningMonsters() && NaturalRecovery.enabled(w);
    }

    private static AABB bounds(BlockPos pos,Kind kind) {
        // 穴虫的 getSpawnAABB 供育幼判断使用，这里必须留出完整成体的空间。
        var type=kind.type;
        double r=type.getWidth()*.5;
        // 按 Silkfoot.anchor 使用双精度，单精度负高度相减会让预检体积穿入挂顶
        double y=type==Wildlife.SILKFOOT.get() ? pos.getY()+1.0-type.getHeight() : pos.getY();
        return new AABB(pos.getX()+.5-r,y,pos.getZ()+.5-r,pos.getX()+.5+r,y+type.getHeight(),pos.getZ()+.5+r);
    }

    private static boolean close(ServerLevel w,AABB box) {
        for (var p:w.players()) if (p.isAlive() && !p.isSpectator()
                && Math.min(box.distanceToSqr(p.position()),box.distanceToSqr(p.getEyePosition()))<=24*24) return true;
        return false;
    }

    private static boolean visible(ServerPlayer p,Vec3 target) {
        var ray=new ClipContext(p.getEyePosition(),target,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,p);
        return p.level().clip(ray).getType()==HitResult.Type.MISS;
    }

    private static boolean hidden(ServerLevel w,AABB box) {
        var center=box.getCenter();
        for (var p:w.players()) {
            if (!p.isAlive() || p.isSpectator() || box.distanceToSqr(p.position())>96*96) continue;
            var path=box.minmax(new AABB(p.getEyePosition(),p.getEyePosition())).inflate(1);
            if (!w.hasChunksAt(BlockPos.containing(path.minX,path.minY,path.minZ),
                    BlockPos.containing(path.maxX,path.maxY,path.maxZ)) || visible(p,center)) return false;
            if (box.getXsize()<=1) {
                double dy=box.getYsize()*.4;
                if (visible(p,center.add(0,dy,0)) || visible(p,center.add(0,-dy,0))) return false;
            } else {
                for (double x:new double[]{box.minX+.1,box.maxX-.1})
                    for (double y:new double[]{box.minY+.1,box.maxY-.1})
                        for (double z:new double[]{box.minZ+.1,box.maxZ-.1})
                            if (visible(p,new Vec3(x,y,z))) return false;
            }
        }
        return true;
    }

    Mob approach(ServerPlayer p,List<Underdeep.Spawn> candidates) {
        var w=p.serverLevel();
        if (!visitor(p) || !Starplate.onStar(w)) return null;
        boolean enabled=enabled(w);
        var choices=new ArrayList<Underdeep.Spawn>();
        for (var slot:candidates) {
            var pos=slot.pos();
            if (spent.contains(slot.key().asLong()) || Math.abs(pos.getY()-p.getY())>16
                    || p.distanceToSqr(Vec3.atBottomCenterOf(pos))>56*56) continue;
            var kind=kind(slot.species());
            if (kind==null) continue;
            if (!enabled || close(w,bounds(pos,kind))) claim(slot.key());
            else choices.add(slot);
        }
        choices.sort(Comparator.comparingDouble(slot->p.distanceToSqr(Vec3.atBottomCenterOf(slot.pos()))));
        for (int i=0;i<Math.min(6,choices.size());i++) {
            var slot=choices.get(i);
            var pos=slot.pos();
            var kind=kind(slot.species());
            var box=bounds(pos,kind);
            if (!NaturalRecovery.ready(w,pos) || !NaturalRecovery.inRange(w,pos) || !hidden(w,box)) continue;
            // 事件可能被其他模组否决或重入，在创建实体之前先结清该点。
            if (!claim(slot.key()) || !room(w,pos,slot.species()) || !sparse(w,pos,kind)) continue;
            var mob=spawn(w,slot,kind);
            if (mob!=null) return mob;
        }
        return null;
    }

    private boolean sparse(ServerLevel w,BlockPos pos,Kind kind) {
        residents.removeIf(id->!(w.getEntity(id) instanceof Mob mob) || !mob.isAlive());
        if (residents.size()>=24) return false;
        int close=0,near=0;
        for (var id:residents) {
            var mob=w.getEntity(id);
            double d=mob.distanceToSqr(Vec3.atBottomCenterOf(pos));
            if (d<=24*24 && ++close>=2) return false;
            if (d<=56*56 && ++near>=5) return false;
        }
        var area=new AABB(pos);
        if (w.getEntitiesOfClass(Mob.class,area.inflate(kind.radius),mob->mob.isAlive() && mob.getType()==kind.type)
                .size()>=kind.limit) return false;
        var category=kind.type.getCategory();
        return w.getEntitiesOfClass(Mob.class,area.inflate(24),m->m.isAlive() && m.getType().getCategory()==category)
                .size()<category.getMaxInstancesPerChunk();
    }

    private static boolean dry(ServerLevel w,BlockPos pos) {
        return w.getFluidState(pos).isEmpty() && w.getBlockState(pos).getCollisionShape(w,pos).isEmpty();
    }

    // 额外物种只在对应的真实地表列下方出现，跨群系的长廊逐个脚格核对
    static boolean regional(ServerLevel w,BlockPos pos,String species) {
        if (!w.hasChunksAt(pos.offset(-4,0,-4),pos.offset(4,0,4))
                || !w.getBiome(pos).is(GlowEyeVulture.CAVE)) return false;
        var top=w.getBiome(pos.atY(species.equals(SiltMimic.ID)?w.getSeaLevel():192));
        return switch (species) {
            case SiltMimic.ID -> top.is(DrapeWorm.ABYSS);
            case MirrorSnake.ID -> top.is(Cocoon.id("qiumo_desert"));
            case SkyReaper.ID -> top.is(Cocoon.id("polar_ice")) || top.is(Cocoon.id("snow_grove"));
            default -> false;
        };
    }

    // 生成时保留下来的天然矿层同样构成岩面，仍需核对朝向和可支撑的完整表面
    private static boolean rock(ServerLevel w,BlockPos pos,Direction face) {
        var state=w.getBlockState(pos);
        return Darkeye.rock(w,pos) || UnderdeepPiece.vein(state) && state.isFaceSturdy(w,pos,face);
    }

    private static boolean shelter(ServerLevel w,BlockPos pos) {
        if (w.getMaxLocalRawBrightness(pos)>6 || !rock(w,pos.below(),Direction.UP)) return false;
        for (int i=1;i<=7;i++) if (rock(w,pos.above(i),Direction.DOWN)) return true;
        return false;
    }

    // 地表生态列由遗址选址锁定，落点另查实地介质、光照和支撑
    static boolean room(ServerLevel w,BlockPos pos,String species) {
        if (!w.hasChunkAt(pos)) return false;
        var floor=pos.below();
        if (species.equals(CavernMantisCrab.ID)) {
            if (pos.getY()>w.getSeaLevel()-12 || CavernMantisCrab.nursery(w,pos)) return false;
            for (int i=1;i<=5;i++) {
                var anchor=pos.below(i);
                if (w.getBlockState(anchor).isFaceSturdy(w,anchor,Direction.UP)) return CavernMantisCrab.clear(w,pos);
            }
            return false;
        }
        if (species.equals(SiltMimic.ID)) return pos.getY()<=w.getSeaLevel()-15 && SiltMimic.wet(w,pos)
                && SiltMimic.wet(w,floor) && SiltMimic.wet(w,pos.above()) && SiltMimic.wall(w,pos)!=null;
        if (!dry(w,pos) || w.canSeeSky(pos)) return false;
        if (species.equals(Silkfoot.ID)) {
            var roof=w.getBlockState(pos.above());
            return w.getBrightness(LightLayer.SKY,pos)<6 && w.getBrightness(LightLayer.BLOCK,pos)<8
                    && w.isEmptyBlock(pos) && w.isEmptyBlock(floor) && dry(w,pos.below(2))
                    && roof.isFaceSturdy(w,pos.above(),Direction.DOWN)
                    && (UnderdeepPiece.vein(roof) || roof.is(BlockTags.BASE_STONE_OVERWORLD)
                    || roof.is(Blocks.DRIPSTONE_BLOCK) || roof.is(Blocks.TUFF)
                    || roof.is(Blocks.STONE_BRICKS) || roof.is(Blocks.BASALT) || roof.is(Blocks.BLACKSTONE) || roof.is(Blocks.SMOOTH_BASALT)
                    // 井巷内衬与原岩都能附着，仍排除木梁和没有完整底面的构件。
                    || roof.is(Blocks.POLISHED_TUFF) || roof.is(Blocks.POLISHED_DEEPSLATE)
                    || roof.is(Blocks.SMOOTH_STONE) || roof.is(Blocks.POLISHED_ANDESITE));
        }
        if (!w.getBlockState(floor).isFaceSturdy(w,floor,Direction.UP)) return false;
        return switch (species) {
            case MirrorSnake.ID -> w.isEmptyBlock(pos) && w.isEmptyBlock(pos.above()) && w.getRawBrightness(pos,0)>0;
            case Darkeye.ID -> shelter(w,pos);
            case SkyReaper.ID -> dry(w,pos.above()) && dry(w,pos.above(2)) && w.getBrightness(LightLayer.BLOCK,pos)<8;
            default -> false;
        };
    }

    private static Mob spawn(ServerLevel w,Underdeep.Spawn slot,Kind kind) {
        var pos=slot.pos();
        var box=bounds(pos,kind);
        if (!w.getWorldBorder().isWithinBounds(box.minX,box.minZ) || !w.getWorldBorder().isWithinBounds(box.maxX,box.maxZ)
                || !w.noCollision(box) || !w.getEntitiesOfClass(Mob.class,box,Entity::isAlive).isEmpty()) return null;
        var mob=kind.type.create(w);
        if (mob==null) return null;
        mob.moveTo(Vec3.atBottomCenterOf(pos),w.random.nextFloat()*360,0);
        if (!EventHooks.checkSpawnPosition(mob,w,MobSpawnType.STRUCTURE)) return null;
        EventHooks.finalizeMobSpawn(mob,w,w.getCurrentDifficultyAt(pos),MobSpawnType.STRUCTURE,null);
        if (mob.isSpawnCancelled() || !enabled(w) || !mob.blockPosition().equals(pos)
                || !NaturalRecovery.ready(w,pos) || !room(w,pos,slot.species())) return null;
        if (mob instanceof CavernMantisCrab crab && (crab.isBaby() || crab.domestic()
                || crab.getBbWidth()!=CavernMantisCrab.WIDTH || crab.getBbHeight()!=CavernMantisCrab.HEIGHT)) return null;
        if (mob instanceof Silkfoot silk && silk.attached()!=Direction.UP) return null;
        if (!w.noCollision(mob) || !w.isUnobstructed(mob) || close(w,mob.getBoundingBox())
                || !hidden(w,mob.getBoundingBox()) || !mob.addTag(MARK)) return null;
        return w.tryAddFreshEntityWithPassengers(mob) && mob.isAddedToLevel() ? mob : null;
    }
}
