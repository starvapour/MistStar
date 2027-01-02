package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid="miststar")
final class LeviathanFishing {
    private static final String BAIT="leviathan_bait", NEXT="MiststarNextLeviathan";
    private static final Map<FishingHook,Line> lines=new WeakHashMap<>();
    private static final Map<ServerPlayer,Line> struggles=new WeakHashMap<>();

    private static final class Line {
        UUID beast;
        int waiting,age,wound,pull;
        boolean paid,bit,submerged;
    }

    private static boolean giant(Mob m) {
        return m instanceof SighWhale || m instanceof EchoBasinWhale || m instanceof SwellbackWhale
                || m instanceof OceanSquid squid && !squid.lantern()
                || m instanceof CascadeBarMouth || m instanceof Conetooth || m instanceof PrismaticReefShark
                || m instanceof CavitationEel || m instanceof AncientDrillCrab || m instanceof CavernMantisCrab
                || m instanceof AmbushAnimal ambush && ambush.gel();
    }

    private static boolean free(Mob m) {
        return giant(m) && m.isAlive() && !m.isBaby() && !m.isNoAi() && !m.isPersistenceRequired() && !m.isInvulnerable()
                && !(m instanceof CavernMantisCrab crab && crab.domestic()) && !m.hasCustomName() && !m.isLeashed()
                && !m.isPassenger() && !m.isVehicle() && !(m instanceof SighWhale whale && whale.cradling());
    }

    static boolean reserved(Mob m) {
        if (!giant(m)) return false;
        for (var e:lines.entrySet()) if (!e.getKey().isRemoved() && m.getUUID().equals(e.getValue().beast)) return true;
        for (var l:struggles.values()) if (m.getUUID().equals(l.beast)) return true;
        return false;
    }

    // 两端各留一整片深水，防止浅滩、水柱和填水的窄井刷出鲸类
    static boolean pool(ServerLevel w,BlockPos surface) {
        return pool(w,surface,5,9);
    }

    private static boolean pool(ServerLevel w,BlockPos surface,int radius,int depth) {
        var lo=surface.offset(-radius,1-depth,-radius);
        var hi=surface.offset(radius,0,radius);
        return w.hasChunksAt(lo,hi) && w.getWorldBorder().isWithinBounds(lo) && w.getWorldBorder().isWithinBounds(hi)
                && w.canSeeSky(surface.above()) && SwellbackWhale.room(w,null,List.of(AABB.encapsulatingFullBlocks(lo,hi)),true);
    }

    private static boolean clear(Entity from,Vec3 to) {
        var start=from.getBoundingBox().getCenter();
        var a=BlockPos.containing(start);
        var b=BlockPos.containing(to);
        return from.level().hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b))
                && from.level().clip(new ClipContext(start,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,from)).getType()==HitResult.Type.MISS;
    }

    static List<EntityType<? extends Mob>> types() {
        return List.of(
            Wildlife.WHALE.get(),Wildlife.SHATTER.get(),SwellbackWhale.TYPE.get(),EchoBasinWhale.TYPE.get(),
            PrismaticReefShark.TYPE.get(),Conetooth.TYPE.get(),CavitationEel.TYPE.get(),CascadeBarMouth.TYPE.get(),
            AncientDrillCrab.TYPE.get(),CavernMantisCrab.TYPE.get(),Wildlife.GEL.get());
    }

    static int depth(EntityType<?> type) {
        if (type==CascadeBarMouth.TYPE.get()) return 3;
        if (type==PrismaticReefShark.TYPE.get() || type==Wildlife.SHATTER.get()) return 6;
        if (type==CavitationEel.TYPE.get()) return 4;
        if (type==Conetooth.TYPE.get()) return 11;
        if (type==AncientDrillCrab.TYPE.get() || type==CavernMantisCrab.TYPE.get()) return 12;
        return 9;
    }

    static boolean basin(ServerLevel w,BlockPos top,EntityType<?> type) {
        int radius=5;
        if (type==CascadeBarMouth.TYPE.get()) radius=1;
        else if (type==PrismaticReefShark.TYPE.get() || type==Wildlife.SHATTER.get() || type==Wildlife.GEL.get()) radius=2;
        else if (type==CavitationEel.TYPE.get() || type==Conetooth.TYPE.get() || type==AncientDrillCrab.TYPE.get()) radius=3;
        else if (type==CavernMantisCrab.TYPE.get()) radius=6;
        return pool(w,top,radius,depth(type));
    }

    // 珊瑚浅滩和瀑潭按浅水生物的活动深度放饵，穴虫和巨蟹则须在海床附近找到支撑
    static BlockPos berth(ServerLevel w,BlockPos top,EntityType<?> type) {
        if (!Habitat.listed(type,w,MobSpawnType.NATURAL,top) || !basin(w,top,type)) return null;
        int depth=7;
        if (type==CascadeBarMouth.TYPE.get()) depth=2;
        else if (type==CavitationEel.TYPE.get()) depth=3;
        else if (type==PrismaticReefShark.TYPE.get() || type==Wildlife.SHATTER.get()) depth=4;
        else if (type==Conetooth.TYPE.get()) depth=10;
        else if (type==Wildlife.GEL.get()) depth=9;
        else if (type==AncientDrillCrab.TYPE.get() || type==CavernMantisCrab.TYPE.get()) {
            depth=12;
            while (depth<23 && w.isWaterAt(top.below(depth))) depth++;
        }
        var pos=top.below(depth-1);
        if (!w.hasChunksAt(pos.offset(-8,0,-8),pos.offset(8,0,8))
                || !Habitat.listed(type,w,MobSpawnType.NATURAL,pos)
                || !SpawnPlacements.isSpawnPositionOk(type,w,pos)
                || !SpawnPlacements.checkSpawnRules(type,w,MobSpawnType.NATURAL,pos,w.random)) return null;
        return pos;
    }

    private static boolean connected(ServerLevel w,BlockPos top,Mob fish) {
        var end=top.getCenter();
        // 露背鲸的体心可能高于水面，只沿浸水部分判断水路连通
        var start=fish.getBoundingBox().getCenter();
        if (start.y>end.y) start=new Vec3(start.x,end.y,start.z);
        int steps=(int)Math.ceil(start.distanceTo(end)*4);
        for (int i=0;i<steps;i++) {
            var cell=BlockPos.containing(start.lerp(end,(double)i/steps));
            if (!w.hasChunkAt(cell) || !w.isWaterAt(cell)) return false;
        }
        return true;
    }

    static int chance(ServerPlayer p) { return 20+10*SeaFishing.large(p); }

    private static Mob visitor(ServerPlayer p,FishingHook hook,BlockPos top) {
        var w=p.serverLevel();
        if (!SeaFishing.rod(p.getMainHandItem()) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || w.getGameTime()<p.getPersistentData().getLong(NEXT)) return null;
        var nearby=w.getEntitiesOfClass(Mob.class,new AABB(top).inflate(64),LeviathanFishing::giant);
        if (nearby.size()>=6) return null;
        var types=types().stream().filter(t->Habitat.listed(t,w,MobSpawnType.NATURAL,top)
                && nearby.stream().noneMatch(m->m.getType()==t) && basin(w,top,t)).toList();
        if (types.isEmpty()) return null;
        p.getPersistentData().putLong(NEXT,w.getGameTime()+400);
        if (w.random.nextInt(100)>=chance(p)) return null;
        int offset=w.random.nextInt(types.size());
        var side=Direction.Plane.HORIZONTAL.getRandomDirection(w.random);
        for (int i=0;i<types.size();i++) {
            var type=types.get((i+offset)%types.size());
            for (int j=0;j<4;j++,side=side.getClockWise()) {
                var surface=top.relative(side,type==CascadeBarMouth.TYPE.get()?3:12);
                if (!w.hasChunkAt(surface) || !w.mayInteract(p,surface)) continue;
                var pos=berth(w,surface,type);
                if (pos==null || !w.mayInteract(p,pos)) continue;
                var mob=type.create(w);
                if (mob==null) continue;
                mob.moveTo(Vec3.atBottomCenterOf(pos),side.getOpposite().toYRot(),0);
                if (!EventHooks.checkSpawnPosition(mob,w,MobSpawnType.NATURAL)) continue;
                EventHooks.finalizeMobSpawn(mob,w,w.getCurrentDifficultyAt(pos),MobSpawnType.EVENT,null);
                var hull=mob.getBoundingBox();
                if (mob.isSpawnCancelled() || !free(mob) || !SwellbackWhale.room(w,mob,List.of(hull),true)
                        || !w.getEntitiesOfClass(LivingEntity.class,hull).isEmpty() || !clear(mob,hook.position())
                        || !connected(w,top,mob) || !w.addFreshEntity(mob)) continue;
                if (!SeaFishing.spend(p,BAIT)) {
                    mob.discard();
                    return null;
                }
                p.getPersistentData().putLong(NEXT,w.getGameTime()+2400);
                return mob;
            }
        }
        return null;
    }

    static boolean tick(ServerPlayer p,FishingHook h) {
        var w=p.serverLevel();
        if (struggles.containsKey(p)) return lines.get(h)==struggles.get(p);
        if (p.isSpectator() || w.getDifficulty()==Difficulty.PEACEFUL) return false;
        var line=lines.computeIfAbsent(h,k->new Line());
        if (line.beast==null) {
            if (++line.waiting!=60) return false;
            var top=h.blockPosition();
            if (!w.isWaterAt(top)) top=top.below();
            if (!w.hasChunkAt(top) || !w.mayInteract(p,top) || !clear(h,p.getEyePosition())) return false;
            Mob fish=null;
            double nearest=24*24;
            for (var m:w.getEntitiesOfClass(Mob.class,h.getBoundingBox().inflate(24),LeviathanFishing::free)) {
                double d=m.distanceToSqr(h);
                if (d<nearest && m.isInWater() && !reserved(m) && w.mayInteract(p,m.blockPosition())
                        && Habitat.listed(m.getType(),w,MobSpawnType.NATURAL,top)
                        && Habitat.listed(m.getType(),w,MobSpawnType.NATURAL,m.blockPosition())
                        && basin(w,top,m.getType()) && connected(w,top,m) && clear(m,h.position())) {
                    nearest=d;
                    fish=m;
                }
            }
            if (fish==null) {
                fish=visitor(p,h,top);
                if (fish==null) return false;
                line.paid=true;
            }
            line.beast=fish.getUUID();
        }
        if (!(w.getEntity(line.beast) instanceof Mob m) || !free(m) || !clear(m,h.position())
                || !clear(h,p.getEyePosition()) || ++line.age>320 || m.distanceToSqr(h)>32*32
                || !line.paid && !p.getOffhandItem().is(Wildlife.get(BAIT))) {
            h.discard();
            return true;
        }
        var delta=h.position().subtract(m.getBoundingBox().getCenter());
        if (delta.length()>m.getBbWidth()*.5+1.7) {
            if (approach(m,delta)) splash(w,m.position(),2);
            if (!line.bit) return true;
        }
        if (!line.bit) {
            if (!line.paid && !SeaFishing.spend(p,BAIT)) {
                h.discard();
                return true;
            }
            line.paid=line.bit=true;
            CatchCertificate.mark(p,m,BAIT,h.blockPosition());
            h.setDeltaMovement(0,-.25,0);
            splash(w,h.position(),24);
            p.displayClientMessage(Component.translatable("message.miststar.giant.bite",m.getName()),true);
        }
        if (SeaFishing.reeling(p)) line.wound++;
        if (SeaFishing.rod(p.getMainHandItem())) SpinningPackets.send(p,45+line.wound*3,
                Math.max(1,(int)p.distanceTo(h)-line.wound/4),100,0);
        if (line.wound>=18) {
            struggles.put(p,line);
            SpinningPackets.plunge(p);
        }
        return true;
    }

    private static boolean approach(Mob m,Vec3 delta) {
        var step=delta.normalize().scale(.39);
        if (!m.level().isWaterAt(BlockPos.containing(m.position().add(step)))) return false;
        if (m instanceof SwellbackWhale && !SwellbackWhale.room(m.level(),m,
                SwellbackWhale.space(m.position().add(step),m.yBodyRot,m.getScale(),false),false)) return false;
        m.move(MoverType.SELF,step);
        return m.tickCount%5==0;
    }

    private static void splash(ServerLevel w,Vec3 at,int n) {
        w.sendParticles(ParticleTypes.SPLASH,at.x,at.y,at.z,n,.4,.2,.4,.2);
        if (n>=20) w.playSound(null,BlockPos.containing(at),SoundEvents.FISHING_BOBBER_SPLASH,SoundSource.PLAYERS,1,.65f);
    }

    @SubscribeEvent
    public static void afterBite(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        var l=struggles.get(p);
        if (l!=null && !fight(p,l)) {
            struggles.remove(p);
            if (p.serverLevel().getEntity(l.beast) instanceof Mob m && m.getTarget()==p) m.setTarget(null);
        }
    }

    private static boolean fight(ServerPlayer p,Line l) {
        var w=p.serverLevel();
        if (!p.isAlive() || p.isSpectator() || w.getDifficulty()==Difficulty.PEACEFUL
                || !(w.getEntity(l.beast) instanceof Mob m) || !free(m) || m.distanceToSqr(p)>32*32 || ++l.pull>224) return false;
        var delta=m.getBoundingBox().getCenter().subtract(p.position());
        if (l.pull<=24) {
            if (p.fishing==null || lines.get(p.fishing)!=l || !clear(p,m.getBoundingBox().getCenter())) return false;
            var toward=new Vec3(delta.x,0,delta.z).normalize();
            if (l.pull<=10 && p.getVehicle() instanceof Boat boat) {
                if (boat.getControllingPassenger()==p && boat.getPassengers().size()==1) {
                    boat.setDeltaMovement(toward.scale(.38));
                    p.connection.send(new ClientboundSetEntityMotionPacket(boat));
                }
            } else {
                if (p.isPassenger()) p.stopRiding();
                p.setDeltaMovement(toward.scale(Math.min(.86,delta.horizontalDistance()*.26)).add(0,p.isInWater()?-.16:-.32,0));
                p.hurtMarked=true;
            }
            if (l.pull%3==0) splash(w,p.position(),10);
            if (p.isInWater() && !l.submerged && !p.isPassenger()) {
                l.submerged=true;
                Wildlife.award(p,"fished_by_fish");
                splash(w,p.position(),28);
            }
            if (l.pull<24) return true;
            p.fishing.discard();
            p.getMainHandItem().hurtAndBreak(4,p,EquipmentSlot.MAINHAND);
            w.playSound(null,p.blockPosition(),SoundEvents.ITEM_BREAK,SoundSource.PLAYERS,.8f,1.2f);
            if (!l.submerged || p.isCreative()) return false;
            m.setLastHurtByMob(p);
            m.setTarget(p);
        }
        // 断线后只对引发挣扎的垂钓者进行短暂反击，离水即可摆脱
        if (!p.isInWater() || p.isCreative() || delta.lengthSqr()>20*20 || !clear(m,p.getEyePosition())) return false;
        if (delta.length()>m.getBbWidth()*.5+1.2) approach(m,delta.reverse());
        else if (l.pull%30==0 && !ShellCombat.stunned(m) && !DiveCombat.stunned(m)) p.hurt(m.damageSources().mobAttack(m),6);
        return true;
    }
}
