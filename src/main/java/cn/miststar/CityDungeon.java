package cn.miststar;

import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** 地下长城的伏击点只在访客附近补充，不更改群系表或物种本身的索敌。 */
final class CityDungeon {
    private static final String DEN="MiststarWallDen";
    private static final int PERIOD=60,REST=1200,LOCAL=5,LIMIT=24;
    private static final int BOTTOM=CityGrid.Kind.WALL.base-19,TOP=CityGrid.Kind.WALL.base+27;

    static void register(){
        NeoForge.EVENT_BUS.addListener(CityDungeon::visit);
        NeoForge.EVENT_BUS.addListener(CityDungeon::leave);
        NeoForge.EVENT_BUS.addListener(CityDungeon::guard);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,CityDungeon::protect);
    }

    // 活着的个体即使随区块卸载也占位。仅结束生命周期或离开维度才开始冷却。
    static final class Dens extends SavedData {
        private final Map<Long,Long> used=new HashMap<>();
        private long prune;
        private static final Factory<Dens> FACTORY=new Factory<>(Dens::new,(tag,lookup)->load(tag),null);
        static Dens get(ServerLevel w){
            return w.getDataStorage().computeIfAbsent(FACTORY,"miststar_wall_dens");
        }
        static Dens load(CompoundTag tag){
            var dens=new Dens();
            long[] slots=tag.getLongArray("Slots");
            for(int i=1;i<slots.length;i+=2)dens.used.put(slots[i-1],slots[i]);
            return dens;
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){
            long[] slots=new long[2*used.size()];
            int i=0;
            for(var entry:used.entrySet()){
                slots[i++]=entry.getKey();
                slots[i++]=entry.getValue();
            }
            tag.putLongArray("Slots",slots);
            return tag;
        }
        boolean free(BlockPos p,long now){return used.getOrDefault(p.asLong(),0L)<=now;}
        void occupy(BlockPos p){
            used.put(p.asLong(),Long.MAX_VALUE);
            setDirty();
        }
        void vacate(long key,long now){
            if(now>=prune){
                used.values().removeIf(deadline->deadline<=now);
                prune=now+REST;
            }
            used.put(key,now+REST);
            setDirty();
        }
    }

    static boolean danger(CityGrid.City c,BlockPos pos){
        if(c==null || c.kind()!=CityGrid.Kind.WALL || c.edge(pos.getX(),pos.getZ())>0
                || pos.getY()<BOTTOM || pos.getY()>TOP)return false;
        int x=Math.abs(c.u(pos.getX(),pos.getZ())),z=c.v(pos.getX(),pos.getZ());
        return Math.max(x,Math.abs(z))>32 && (x>24 || z<128);
    }

    // 仅当脚下确实处在规划过的房间或廊道里才启用，夹层的普通洞穴不触发
    static boolean passage(CityPlan plan,BlockPos pos){
        var state=plan.planned(pos);
        return state!=null && state.isAir();
    }

    static boolean nearby(BlockPos visitor,BlockPos den){
        double d=visitor.distSqr(den);
        return d>24*24 && d<=56*56 && Math.abs(visitor.getY()-den.getY())<=5;
    }

    private static void visit(LevelTickEvent.Post event){
        if(!(event.getLevel() instanceof ServerLevel w) || w.getGameTime()%PERIOD!=21 || w.players().isEmpty()
                || w.getDifficulty()==Difficulty.PEACEFUL || !NaturalRecovery.enabled(w))return;
        var players=w.players();
        int start=Math.floorMod(w.getGameTime()/PERIOD,players.size());
        for(int i=0;i<players.size();i++){
            var player=players.get((start+i)%players.size());
            if(!player.isAlive() || player.isSpectator() || player.isCreative())continue;
            var at=player.blockPosition();
            if(at.getY()>TOP || at.getY()<BOTTOM)continue;
            var c=CityWorld.find(w,at);
            if(!danger(c,at))continue;
            var plan=CityWorld.plan(c);
            if(!passage(plan,at))continue;
            replenish(w,plan,at);
            return;
        }
    }

    private static void replenish(ServerLevel w,CityPlan plan,BlockPos at){
        var used=Dens.get(w);
        var places=new ArrayList<BlockPos>();
        for(var den:plan.dens)
            if(nearby(at,den) && used.free(den,w.getGameTime()))places.add(den);
        if(places.isEmpty())return;
        var c=plan.city;
        var box=new AABB(c.x()-plan.radius,plan.base-20,c.z()-plan.radius,
                c.x()+plan.radius,plan.base+28,c.z()+plan.radius);
        var loaded=new ArrayList<Mob>();
        w.getEntities(EntityTypeTest.forClass(Mob.class),box,CityDungeon::resident,loaded,LIMIT);
        if(loaded.size()>=LIMIT || count(loaded,at,56)>=LOCAL)return;
        for(int i=0;i<6 && !places.isEmpty();i++){
            var den=places.remove(w.random.nextInt(places.size()));
            if(!NaturalRecovery.ready(w,den) || !NaturalRecovery.inRange(w,den)
                    || count(loaded,den,24)>=2 || !intact(w,den))continue;
            int first=w.random.nextInt(3);
            for(int j=0;j<3;j++){
                var type=species((first+j)%3);
                var pos=position(w,den,type);
                if(pos==null || w.getBrightness(LightLayer.BLOCK,pos)>=8 || !hidden(w,pos))continue;
                if(spawn(w,den,pos,type,used)!=null)return;
                break;
            }
        }
    }

    private static int count(List<Mob> mobs,BlockPos at,int r){
        int n=0;
        for(var mob:mobs)if(mob.blockPosition().distSqr(at)<=r*r)n++;
        return n;
    }

    static EntityType<? extends Mob> species(int id){
        return switch(id){
            case 0 -> Wildlife.MIRROR.get();
            case 1 -> Wildlife.REAPER.get();
            case 2 -> Wildlife.SILKFOOT.get();
            default -> throw new IllegalArgumentException("Wall species "+id);
        };
    }

    static boolean intact(ServerLevel w,BlockPos den){
        return w.getBlockState(den.below()).is(Blocks.CHISELED_DEEPSLATE)
                && w.isEmptyBlock(den) && w.isEmptyBlock(den.above()) && w.isEmptyBlock(den.above(2))
                && !w.canSeeSky(den);
    }
    static BlockPos position(ServerLevel w,BlockPos den,EntityType<?> type){
        if(type==Wildlife.MIRROR.get())return den;
        if(type==Wildlife.REAPER.get())return den.above();
        if(type!=Wildlife.SILKFOOT.get())return null;
        for(int i=3;i<=4;i++){
            var roof=den.above(i);
            if(w.isEmptyBlock(roof))continue;
            return w.getBlockState(roof).isFaceSturdy(w,roof,Direction.DOWN)?roof.below():null;
        }
        return null;
    }

    static boolean behindWall(ServerPlayer player,BlockPos at){
        var w=player.serverLevel();
        var start=player.blockPosition();
        if(!w.hasChunksAt(BlockPos.min(start,at).offset(-1,0,-1),BlockPos.max(start,at).offset(1,0,1)))return false;
        for(double y:new double[]{.12,.88}){
            var ray=new ClipContext(player.getEyePosition(),Vec3.atBottomCenterOf(at).add(0,y,0),
                    ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,player);
            if(w.clip(ray).getType()!=HitResult.Type.BLOCK)return false;
        }
        return true;
    }
    private static boolean hidden(ServerLevel w,BlockPos at){
        for(var player:w.players()){
            if(player.isSpectator() || !player.isAlive())continue;
            double d=player.distanceToSqr(Vec3.atCenterOf(at));
            if(d<=24*24 || d<=96*96 && !behindWall(player,at))return false;
        }
        return true;
    }

    static Mob spawn(ServerLevel w,BlockPos den,BlockPos pos,EntityType<? extends Mob> type,Dens used){
        if(w.getDifficulty()==Difficulty.PEACEFUL || !used.free(den,w.getGameTime()) || !intact(w,den)
                || !pos.equals(position(w,den,type)) || !w.getEntitiesOfClass(Mob.class,
                new AABB(den).inflate(6),Entity::isAlive).isEmpty())return null;
        var mob=type.create(w);
        if(mob==null)return null;
        mob.moveTo(Vec3.atBottomCenterOf(pos),w.random.nextFloat()*360,0);
        if(!EventHooks.checkSpawnPosition(mob,w,MobSpawnType.STRUCTURE))return null;
        EventHooks.finalizeMobSpawn(mob,w,w.getCurrentDifficultyAt(pos),MobSpawnType.STRUCTURE,null);
        if(mob.isSpawnCancelled() || !w.noCollision(mob))return null;
        mob.getPersistentData().putLong(DEN,den.asLong());
        if(!w.tryAddFreshEntityWithPassengers(mob) || !mob.isAddedToLevel())return null;
        used.occupy(den);
        return mob;
    }

    private static boolean resident(Mob mob){
        return (mob instanceof MirrorSnake || mob instanceof SkyReaper || mob instanceof Silkfoot)
                && mob.getPersistentData().contains(DEN);
    }
    private static void release(ServerLevel w,Mob mob){
        Dens.get(w).vacate(mob.getPersistentData().getLong(DEN),w.getGameTime());
        mob.getPersistentData().remove(DEN);
    }
    private static void leave(EntityLeaveLevelEvent event){
        if(!(event.getLevel() instanceof ServerLevel w) || !(event.getEntity() instanceof Mob mob) || !resident(mob))return;
        var reason=mob.getRemovalReason();
        if(reason!=null && (reason.shouldDestroy() || reason==Entity.RemovalReason.CHANGED_DIMENSION))release(w,mob);
    }
    private static void guard(EntityTickEvent.Pre event){
        if(!(event.getEntity() instanceof Mob mob) || mob.tickCount%20!=0
                || !(mob.level() instanceof ServerLevel w) || !resident(mob))return;
        if(mob.hasCustomName() || mob.isPersistenceRequired()){
            release(w,mob);
            return;
        }
        var c=CityWorld.find(w,BlockPos.of(mob.getPersistentData().getLong(DEN)));
        if(w.getDifficulty()==Difficulty.PEACEFUL || !danger(c,mob.blockPosition()))mob.discard();
    }
    private static void protect(LivingIncomingDamageEvent event){
        if(!(event.getSource().getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel w) || !resident(mob))return;
        var c=CityWorld.find(w,BlockPos.of(mob.getPersistentData().getLong(DEN)));
        if(!danger(c,event.getEntity().blockPosition()) || event.getEntity() instanceof Changming)event.setCanceled(true);
    }
}
