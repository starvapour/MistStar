package cn.miststar;

import java.util.*;
import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class XinglanBattle {
    static final int PALM=2,RING=3,CHAIN=4,EDGE=5;
    private static final String[] NAMES={"","","palm","ring","chain","edge"};
    private static final DustParticleOptions BLUE=new DustParticleOptions(new Vector3f(.18f,.81f,1),1.4f);
    private static final DustParticleOptions RED=new DustParticleOptions(new Vector3f(1,.18f,.29f),1.55f);
    private static final class Mark {
        Vec3 locked,axis;
        int pushed=-100;
    }
    private final Xinglan body;
    final ServerBossEvent bar=new ServerBossEvent(text("phase1"),BossEvent.BossBarColor.BLUE,BossEvent.BossBarOverlay.PROGRESS);
    // 脱战只清除锁定，历史参战者随本场胜利或重置一并释放。
    final Set<UUID> participants=new HashSet<>();
    private final Map<ServerPlayer,Mark> targets=new LinkedHashMap<>();
    private int phase,spell,sequence,clock=6;
    private int skyPhase=1;
    private Vec3 origin;
    XinglanBattle(Xinglan host) {body=host;}
    private static Component text(String key) {return Component.translatable("boss.miststar.xinglan."+key);}
    static boolean present(Xinglan host,ServerPlayer p) {
        return p.isAlive() && !p.isRemoved() && p.level()==host.level() && !p.isCreative() && !p.isSpectator()
                && Math.abs(p.getY()-host.center().y)<28 && p.position().subtract(host.center()).horizontalDistanceSqr()<55*55;
    }
    int phase() {return phase;}
    int spell() {return spell;}
    ServerPlayer focus() {return targets.keySet().iterator().next();}
    boolean join(ServerPlayer p) {
        boolean fresh=!targets.containsKey(p);
        if (fresh) {
            participants.add(p.getUUID());
            targets.put(p,new Mark());
        }
        update();
        if (fresh) bar.addPlayer(p);
        return fresh;
    }
    private void update() {
        float ratio=body.getHealth()/body.getMaxHealth();
        bar.setProgress(ratio);
        int next=ratio>.75?1:ratio>.5?2:ratio>.25?3:4;
        if (next==phase) return;
        phase=next;
        // 只在本场首次推进至更高阶段时排入一幕，回血或后来者加入不会重复触发
        if (phase>skyPhase) {
            skyPhase=phase;
            advanceSky(body);
        }
        bar.setName(BossMusic.phase(body,"boss.miststar.xinglan.phase"+phase));
        bar.setColor(phase==1?BossEvent.BossBarColor.BLUE:phase==2?BossEvent.BossBarColor.WHITE:
                phase==3?BossEvent.BossBarColor.PURPLE:BossEvent.BossBarColor.RED);
    }

    static void advanceSky(Xinglan body) {
        var w=(ServerLevel)body.level();
        if (w.dimension()==Cocoon.KEY && !BossDebug.active(body) && body.formal())
            CocoonTide.surge(w);
    }

    boolean depart(ServerPlayer p,DamageSource cause) {
        var mark=targets.remove(p);
        if (mark==null) return false;
        bar.removePlayer(p);
        if (mark.locked!=null && !p.isRemoved()) p.displayClientMessage(Component.empty(),true);
        if (!BossDebug.active(body) && cause!=null && (cause.getEntity()==body || cause.is(Cocoon.DISSOCIATION) && body.tickCount-mark.pushed<=40)) {
            Wildlife.award(p,"xinglan_fallen");
            StarMail.xinglanBattle(p,false);
        }
        return targets.isEmpty();
    }
    void clear() {
        for (var p:List.copyOf(targets.keySet())) depart(p,null);
        spell=sequence=phase=clock=0;
        origin=null;
    }
    boolean tick() {
        for (var p:List.copyOf(targets.keySet()))
            if (!present(body,p)) depart(p,p.isDeadOrDying()?p.getLastDamageSource():null);
        if (targets.isEmpty()) return false;
        update();
        if (--clock>0) return true;
        if (spell==0) {
            spell=PALM+sequence++%phase;
            clock=22-phase*3;
            origin=spell==EDGE?body.center():body.position();
            targets.forEach(this::warn);
        } else {
            // hurt 可以同步导致阵亡、移除锁定甚至结束本场，遍历独立快照。
            for (var p:List.copyOf(targets.keySet())) {
                var mark=targets.get(p);
                if (mark!=null && mark.locked!=null && present(body,p)) strike(p,mark);
            }
            if (targets.isEmpty()) return false;
            spell=0;
            clock=24-4*phase;
        }
        return true;
    }
    private static Vec3 horizontal(Vec3 delta) {
        var d=delta.multiply(1,0,1);
        return d.lengthSqr()<1e-6?new Vec3(0,0,1):d.normalize();
    }
    private void warn(ServerPlayer p,Mark mark) {
        mark.locked=p.position();
        mark.axis=horizontal(mark.locked.subtract(origin));
        p.displayClientMessage(text(NAMES[spell]),true);
        p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.HOSTILE,1,1.65f-.2f*phase);
        var w=p.serverLevel();
        double radius=mark.locked.subtract(origin).horizontalDistance();
        double y=mark.locked.y+.16;
        if (spell==RING || spell==EDGE) {
            if (spell==EDGE) radius=12;
            for (int i=0;i<32;i++) {
                double a=i*Math.PI/16;
                w.sendParticles(p,RED,false,origin.x+Math.cos(a)*radius,y,origin.z+Math.sin(a)*radius,2,.06,.12,.06,0);
            }
        } else {
            int lanes=spell==CHAIN?1:0;
            for (int k=-lanes;k<=lanes;k++) for (int i=0;i<=10;i++) {
                double distance=(radius+4)*i/10;
                double x=origin.x+distance*mark.axis.x-4*k*mark.axis.z;
                double z=origin.z+distance*mark.axis.z+4*k*mark.axis.x;
                w.sendParticles(p,k==0?BLUE:RED,false,x,y,z,2,.06,.1,.06,0);
            }
        }
    }
    private void strike(ServerPlayer p,Mark mark) {
        var delta=p.position().subtract(origin);
        double across=Math.abs(delta.x*mark.axis.z-delta.z*mark.axis.x);
        double along=delta.dot(mark.axis);
        double aim=mark.locked.subtract(origin).horizontalDistance();
        boolean hit=switch (spell) {
            case PALM -> across<1.65 && along>=-1 && along<=aim+4;
            case RING -> Math.abs(delta.horizontalDistance()-aim)<2.7;
            case CHAIN -> Math.min(across,Math.abs(across-4))<1.32 && along>=-1 && along<=aim+4;
            case EDGE -> delta.horizontalDistance()>=12;
            default -> false;
        };
        if (spell!=EDGE && Math.abs(delta.y+origin.y-mark.locked.y)>3) hit=false;
        var impact=hit?p.position():mark.locked;
        mark.locked=null;
        p.displayClientMessage(Component.empty(),true);
        p.serverLevel().sendParticles(p,ParticleTypes.ELECTRIC_SPARK,false,impact.x,impact.y+1,impact.z,30,.5,.6,.5,.25);
        p.playNotifySound(SoundEvents.TRIDENT_RETURN,SoundSource.HOSTILE,1,.68f);
        if (!hit || !p.hurt(body.damageSources().mobAttack(body),19+phase*3+(spell==EDGE?9:0)) || !p.isAlive()) return;
        var away=horizontal(p.position().subtract(body.center()));
        double force=(spell==EDGE?3.7:2.1)+phase*.34;
        p.setDeltaMovement(away.scale(force).add(0,spell==RING?.84:.56,0));
        p.hurtMarked=true;
        mark.pushed=body.tickCount;
    }
}
