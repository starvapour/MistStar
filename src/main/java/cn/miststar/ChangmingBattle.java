package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

// 每个发起攻击的玩家独立锁定和判定，同厅旁观者不承受伤害
final class ChangmingBattle {
    static final int HAIR=6,FLAME=7,CROSS=8;
    private static final DustParticleOptions WHITE=new DustParticleOptions(new Vector3f(.86f,.93f,1),1.24f);
    private static final DustParticleOptions PURPLE=new DustParticleOptions(new Vector3f(.68f,.25f,1),1.38f);
    private static final class Mark {
        Vec3 locked;
        final List<ColdflameMistbird> birds=new ArrayList<>(4);
    }
    private final Changming body;
    // 脱战只清除锁定，历史参战者随本场胜利或重置一并释放。
    final Set<UUID> participants=new HashSet<>();
    private final Map<ServerPlayer,Mark> targets=new LinkedHashMap<>();
    final ServerBossEvent bar=new ServerBossEvent(text("phase1"),BossEvent.BossBarColor.BLUE,BossEvent.BossBarOverlay.PROGRESS);
    private int phase,sequence,clock=7,spell;
    private static Component text(String key) {return Component.translatable("boss.miststar.changming."+key);}
    ChangmingBattle(Changming body) {this.body=body;}

    boolean join(ServerPlayer player) {
        boolean first=!targets.containsKey(player);
        if (first) {
            participants.add(player.getUUID());
            targets.put(player,new Mark());
        }
        update();
        if (first) bar.addPlayer(player);
        return first;
    }
    int spell() {return spell;}
    int phase() {return phase;}
    boolean fighting(ServerPlayer p) {return targets.containsKey(p) && present(p);}
    boolean depart(ServerPlayer p) {
        var mark=targets.remove(p);
        if (mark==null) return false;
        release(p,mark);
        return targets.keySet().stream().noneMatch(this::present);
    }
    private void release(ServerPlayer p,Mark mark) {
        bar.removePlayer(p);
        if (mark.locked!=null && !p.isRemoved()) p.displayClientMessage(Component.empty(),true);
        mark.locked=null;
        for (var bird:mark.birds) if (!bird.isRemoved()) bird.discard();
        mark.birds.clear();
    }
    void clear() {
        targets.forEach(this::release);
        targets.clear();
        phase=sequence=clock=spell=0;
    }

    int capacity(ServerPlayer p,int stage) {
        var own=targets.get(p);
        if (own==null || !present(p)) return 0;
        int remaining=8;
        for (var mark:targets.values()) {
            mark.birds.removeIf(b->!b.isAlive());
            remaining-=mark.birds.size();
        }
        return Math.min(remaining,stage+1-own.birds.size());
    }
    void summoned(ServerPlayer p,ColdflameMistbird bird) {
        var mark=targets.get(p);
        if (mark!=null) mark.birds.add(bird);
        else bird.discard();
    }

    private void update() {
        float ratio=body.getHealth()/body.getMaxHealth();
        bar.setProgress(ratio);
        int next=ratio>2f/3?1:ratio>1f/3?2:3;
        if (phase==next) return;
        phase=next;
        bar.setColor(next==1?BossEvent.BossBarColor.BLUE:next==2?BossEvent.BossBarColor.PURPLE:BossEvent.BossBarColor.RED);
        bar.setName(BossMusic.phase(body,"boss.miststar.changming.phase"+phase));
    }

    private boolean present(ServerPlayer p) {
        return p.isAlive() && !p.isRemoved() && p.level()==body.level() && !p.isCreative() && !p.isSpectator()
                && p.distanceToSqr(body)<=36*36 && Math.abs(p.getY()-body.getY())<=9;
    }

    private boolean visible(ServerPlayer p) {
        var a=body.blockPosition();
        var b=p.blockPosition();
        return body.level().hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b)) && (spell==HAIR || body.hasLineOfSight(p));
    }

    boolean tick() {
        if (body.tickCount%5==0) {
            var it=targets.entrySet().iterator();
            while (it.hasNext()) {
                var entry=it.next();
                var p=entry.getKey();
                if (present(p)) continue;
                it.remove();
                release(p,entry.getValue());
            }
            if (targets.isEmpty()) return false;
            update();
        }
        for (var player:targets.keySet()) if (present(player)) ChangmingSwarm.tick(body,player,phase);
        if (--clock<=0) {
            if (spell==0) warn();
            else {
                // hurt 可在返回前同步发出阵亡事件，移除当前玩家或终止整场战斗。
                for (var player:List.copyOf(targets.keySet())) {
                    var mark=targets.get(player);
                    if (mark==null || mark.locked==null) continue;
                    if (present(player) && visible(player)) strike(player,mark.locked);
                    if (!body.isAlive() || body.battle()!=this) return false;
                    if (mark.locked!=null && !player.isRemoved()) player.displayClientMessage(Component.empty(),true);
                    mark.locked=null;
                }
                spell=0;
                clock=phase==1?24:phase==2?17:11;
            }
        } else if (spell!=0 && clock%6==0) {
            for (var entry:targets.entrySet()) if (entry.getValue().locked!=null && present(entry.getKey()))
                trace(entry.getKey(),entry.getValue().locked);
        }
        return true;
    }

    // 攻击方向只在前摇开始时取样，中途参战者从下一轮才开始计入
    private void warn() {
        spell=HAIR+sequence++%(phase==1?2:3);
        clock=phase==1?26:phase==2?21:16;
        for (var entry:targets.entrySet()) {
            var p=entry.getKey();
            var mark=entry.getValue();
            mark.locked=present(p) && visible(p)?p.position():null;
            if (mark.locked==null) continue;
            p.displayClientMessage(text(spell==HAIR?"hair":spell==FLAME?"flame":"cross"),true);
            p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.HOSTILE,1,.6f+.25f*(spell-HAIR));
            trace(p,mark.locked);
        }
    }

    private void trace(ServerPlayer p,Vec3 at) {
        var w=p.serverLevel();
        double y=at.y+.19;
        if (spell==HAIR) {
            for (int i=1;i<=12;i++) {
                double t=i/11.;
                w.sendParticles(p,WHITE,false,Mth.lerp(t,body.getX(),at.x),y,Mth.lerp(t,body.getZ(),at.z),1,0,0,0,0);
            }
        } else if (spell==FLAME) {
            for (int i=0;i<14;i++) {
                float a=i*Mth.TWO_PI/14;
                w.sendParticles(p,ParticleTypes.SOUL_FIRE_FLAME,false,at.x+2.5*Mth.cos(a),y,at.z+2.5*Mth.sin(a),1,0,.04,0,0);
            }
        } else {
            for (int i=-4;i<=4;i++) {
                w.sendParticles(p,PURPLE,false,at.x+i*1.4,y,at.z,1,0,0,0,0);
                w.sendParticles(p,PURPLE,false,at.x,y,at.z+i*1.4,1,0,0,0,0);
            }
        }
    }

    private void strike(ServerPlayer p,Vec3 at) {
        var w=p.serverLevel();
        double x=p.getX()-at.x,z=p.getZ()-at.z;
        boolean hit;
        if (spell==HAIR) {
            double dx=at.x-body.getX(),dz=at.z-body.getZ();
            double t=Mth.clamp(1+(dx*x+dz*z)/Math.max(.01,dx*dx+dz*dz),0,1.1);
            double ax=x+(1-t)*dx,az=z+(1-t)*dz;
            hit=ax*ax+az*az<1.25*1.25;
        } else if (spell==FLAME) hit=x*x+z*z<6.25;
        else hit=Math.min(Math.abs(x),Math.abs(z))<1.1 && Math.max(Math.abs(x),Math.abs(z))<=6;
        ParticleOptions burst=spell==FLAME?ParticleTypes.SOUL_FIRE_FLAME:spell==CROSS?PURPLE:WHITE;
        w.sendParticles(p,burst,false,at.x,at.y+.8,at.z,26,.7,.55,.7,.05);
        p.playNotifySound(SoundEvents.TRIDENT_RETURN,SoundSource.HOSTILE,.85f,.64f);
        if (!hit || Math.abs(p.getY()-at.y)>2.25) return;
        float power=(spell==HAIR?14:spell==FLAME?17:19)+2*(phase-1);
        if (!p.hurt(body.damageSources().mobAttack(body),power)) return;
        if (!p.isAlive()) {
            if (!BossAdmin.active(body)) Wildlife.award(p,"changming_fallen");
        }
        else if (spell==HAIR) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,24,1),body);
    }
}
