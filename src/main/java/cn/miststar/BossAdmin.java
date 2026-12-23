package cn.miststar;

import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** 全视者之羽只负责到场和隔离结算。首领本身处理每次攻击、召唤、阶段转换和血条。 */
@EventBusSubscriber(modid="miststar")
final class BossAdmin {
    enum Trial {
        WALL(Changming.ID),COCOON(Xinglan.ID);
        final String id;
        Trial(String id){this.id=id;}
        Component label(){return Component.translatable("entity.miststar."+id);}
    }
    private static final TicketType<UUID> TICKET=TicketType.create("miststar_boss_practice",UUID::compareTo,1200);
    private static final Map<UUID,Request> requests=new HashMap<>();
    private static final Map<Entity,Practice> fights=new IdentityHashMap<>();

    static boolean active(Entity host){return fights.containsKey(host);}
    static boolean copy(Entity host){
        var fight=fights.get(host);
        return fight!=null && fight.copy;
    }
    static Xinglan xinglan(ServerLevel w){
        for(var e:fights.keySet())if(e instanceof Xinglan body && body.level()==w)return body;
        return null;
    }
    static Changming changming(ServerLevel w,BlockPos home){
        for(var e:fights.keySet())if(e instanceof Changming body && body.level()==w && home.equals(body.hall()))return body;
        return null;
    }
    static boolean allowed(Entity host,DamageSource source){
        var fight=fights.get(host);
        if(fight==null)return true;
        var p=fight.player;
        return source.getEntity()==p && !source.is(DamageTypes.THORNS) && !p.isCreative() && !p.isSpectator()
                && fight.present() && !(p.getMainHandItem().getItem() instanceof AdminFeather);
    }
    private static boolean available(ServerPlayer p){
        return p.isAlive() && !p.isRemoved() && !p.isSleeping() && !p.isPassenger() && p.isCreative()
                && p.isHolding(s->s.getItem() instanceof AdminFeather) && !StarReset.queued(p.server) && !Transit.active(p)
                && p.level().dimension()!=Level.NETHER && p.level().dimension()!=Level.END;
    }
    private static void tell(ServerPlayer p,String key,Object... args){
        if(!p.isRemoved())p.sendSystemMessage(Component.translatable("admin.miststar.trial_"+key,args));
    }
    static int select(ServerPlayer player,Trial trial){
        if(!available(player))return 0;
        var pending=requests.remove(player.getUUID());
        if(pending!=null){
            pending.release();
            if(pending.trial==trial){tell(player,"cancel");return 1;}
        }
        for(var fight:List.copyOf(fights.values()))if(fight.player==player){
            fight.end("cancel");
            if(fight.trial==trial)return 1;
        }
        var server=player.server;
        var w=trial==Trial.COCOON?server.getLevel(Cocoon.KEY):Starplate.onStar(player.serverLevel())
                ?player.serverLevel():Transit.home(server.overworld())?server.overworld():server.getLevel(Transit.STAR);
        if(w==null){tell(player,"unavailable");return 0;}
        requests.put(player.getUUID(),new Request(player,trial,w));
        tell(player,"search",trial.label());
        return 1;
    }

    // 分时查找城市。只给战场一张有期限的区块票，传送完成、取消、超时都会立即交还
    private static final class Request {
        final ServerPlayer player;
        final ServerLevel source,world;
        final Trial trial;
        final BiomeCompass.Search search;
        CityGrid.City city;
        ChunkPos ticket;
        BlockPos home;
        int age;
        Request(ServerPlayer p,Trial trial,ServerLevel w){
            this.player=p;
            this.source=p.serverLevel();
            this.world=w;
            this.trial=trial;
            if(trial==Trial.WALL){
                var here=CityWorld.find(w,p.blockPosition());
                if(here!=null && here.kind()==CityGrid.Kind.WALL)city=here;
                search=new BiomeCompass.Search(w,p.blockPosition(),CityGrid.Kind.WALL.id);
            } else search=null;
        }
        void release(){
            if(ticket!=null)world.getChunkSource().removeRegionTicket(TICKET,ticket,2,player.getUUID());
            ticket=null;
        }
        boolean tick(){
            if(!available(player) || player.level()!=source){tell(player,"cancel");return true;}
            if(++age>1200){tell(player,"unavailable");return true;}
            if(search!=null && city==null){
                search.step();
                if(!search.done)return false;
                if(search.best!=null)city=CityWorld.find(world,search.best);
                if(city==null || city.kind()!=CityGrid.Kind.WALL){tell(player,"unavailable");return true;}
            }
            if(ticket==null){
                home=city==null?new BlockPos(0,67,0):city.pos(0,1,15);
                if(!world.getWorldBorder().isWithinBounds(home)){tell(player,"unavailable");return true;}
                ticket=new ChunkPos(home);
                world.getChunkSource().addRegionTicket(TICKET,ticket,2,player.getUUID());
                return false;
            }
            if(!world.isPositionEntityTicking(home) || !world.areEntitiesLoaded(ticket.toLong())
                    || !world.hasChunksAt(home.offset(-9,0,-9),home.offset(9,0,9)))return false;
            arrive();
            return true;
        }
        private void arrive(){
            if(crowded(world,home,player) || (city==null?xinglan(world)!=null:changming(world,home)!=null)){
                tell(player,"busy");
                return;
            }
            var front=city==null?Direction.SOUTH:city.rotation().rotate(Direction.SOUTH);
            var destination=stand(world,home.relative(front,city==null?9:6),3);
            if(destination==null){tell(player,"unavailable");return;}
            Mob body;
            boolean temporary=false;
            if(city==null){
                var natural=XinglanHome.get(world);
                if(natural.current()!=null && !natural.current().isRemoved() && natural.current().inCombat()){
                    tell(player,"busy");
                    return;
                }
                // 沿用原有月间返程记录。先确认空间架中央有安全立足点，避免触发补地
                if(source!=world && (stand(world,home,7)==null || !Transit.visit(player,"to_cocoon"))){
                    tell(player,"unavailable");
                    return;
                }
                natural.advance(world,System.currentTimeMillis());
                var x=natural.current();
                if(x==null || x.isRemoved()){
                    var at=XinglanHome.place(world);
                    if(at==null || (x=Xinglan.TYPE.get().create(world))==null){tell(player,"unavailable");return;}
                    x.appear(at,world.random.nextInt(Xinglan.SKINS));
                    temporary=true;
                }
                body=x;
            } else {
                var candidates=world.getEntitiesOfClass(Changming.class,new AABB(home).inflate(8),a->home.equals(a.hall()));
                var host=candidates.stream().filter(Entity::isAlive).findFirst().orElse(null);
                if(host==null){
                    if(!Transit.safe(world,Vec3.atBottomCenterOf(home)) || !world.isEmptyBlock(home.above(2))
                            || (host=Changming.TYPE.get().create(world))==null){tell(player,"unavailable");return;}
                    host.trialAt(home,front);
                    temporary=true;
                }
                body=host;
            }
            if(!body.isAlive() || busy(body)){tell(player,"busy");return;}
            var face=body.position().subtract(destination);
            float yaw=(float)Math.toDegrees(Math.atan2(-face.x,face.z));
            player.teleportTo(world,destination.x,destination.y,destination.z,yaw,0);
            if(player.level()!=world || player.position().distanceToSqr(destination)>1){
                tell(player,"unavailable");
                return;
            }
            // 同维传送也要在撤去临时区块票前更新玩家视距，不能等下一次客户端移动包
            world.getChunkSource().move(player);
            player.resetFallDistance();
            player.setDeltaMovement(Vec3.ZERO);
            begin(player,trial,body,home,temporary);
        }
    }

    private static Vec3 stand(ServerLevel w,BlockPos center,int radius){
        for(var p:BlockPos.spiralAround(center,radius,Direction.EAST,Direction.SOUTH)){
            var at=Vec3.atBottomCenterOf(p);
            if(w.hasChunkAt(p) && w.isEmptyBlock(p) && w.isEmptyBlock(p.above()) && Transit.safe(w,at))return at;
        }
        return null;
    }
    private static boolean crowded(ServerLevel w,BlockPos home,ServerPlayer owner){
        boolean sky=w.dimension()==Cocoon.KEY;
        for(var p:w.players())if(p!=owner && !p.isRemoved() && p.isAlive() && !p.isSpectator()
                && Math.abs(home.getY()-p.getY())<=(sky?28:12) && home.closerToCenterThan(p.position(),sky?64:48))return true;
        return false;
    }
    private static boolean busy(Mob body){
        return active(body) || (body instanceof Xinglan x?x.inCombat():((Changming)body).inCombat());
    }
    private static void begin(ServerPlayer player,Trial trial,Mob body,BlockPos home,boolean temporary){
        var session=new Practice(player,trial,body,home,temporary);
        fights.put(body,session);
        if(temporary && !player.serverLevel().addFreshEntity(body)){
            fights.remove(body);
            tell(player,"unavailable");
            return;
        }
        tell(player,"ready",trial.label());
    }

    private static final class Practice {
        final ServerPlayer player;
        final Trial trial;
        final Mob body;
        final BlockPos home;
        final boolean copy;
        boolean started;
        int idle;
        Practice(ServerPlayer p,Trial t,Mob actor,BlockPos home,boolean copy){
            player=p;trial=t;body=actor;this.home=home;this.copy=copy;
        }
        boolean present(){
            if(player.isRemoved() || !player.isAlive() || player.isSpectator() || body.level()!=player.level())return false;
            return trial==Trial.WALL?player.distanceToSqr(body)<=36*36 && Math.abs(body.getY()-player.getY())<=9
                    :Math.abs(player.getY()-67)<28 && player.position().subtract(.5,67,.5).horizontalDistanceSqr()<55*55;
        }
        void tick(){
            if(!present() || body.isRemoved() || !body.isAlive() || StarReset.queued(player.server)){
                end("end");
                return;
            }
            if(crowded(player.serverLevel(),home,player)){end("busy");return;}
            if(body instanceof Xinglan x?x.inCombat():((Changming)body).inCombat())started=true;
            else if(started || ++idle>=2400)end("end");
        }
        void end(String reason){
            if(!active(body))return;
            if(!body.isRemoved()){
                if(body instanceof Xinglan x)x.resetTrial();
                else ((Changming)body).resetTrial();
                if(copy)body.discard();
            }
            fights.remove(body);
            tell(player,reason,trial.label());
        }
    }

    // NeoForge 在原版掉落、死亡标识和复生登记之前调用。对战伤害本身沿用原版流程
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void defeated(LivingDeathEvent event){
        var fight=fights.get(event.getEntity());
        if(fight==null)return;
        event.setCanceled(true);
        fight.body.setHealth(fight.body.getMaxHealth());
        fight.end("win");
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        for(var r:List.copyOf(requests.values()))if(r.tick()){
            requests.remove(r.player.getUUID());
            r.release();
        }
        for(var fight:List.copyOf(fights.values()))fight.tick();
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){
        for(var r:requests.values())r.release();
        requests.clear();
        for(var fight:List.copyOf(fights.values()))fight.end("end");
    }
}
