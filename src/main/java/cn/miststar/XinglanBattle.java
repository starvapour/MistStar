package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

// 星岚首领战（初光 / 塑星 / 天辰 / 织梦）：8 大硬核科幻技能体系
// 1.掏枪射击 2.动子晶格 3.微机械云 4.负向子炸弹 5.星云闪电 6.全视者之羽(聚位子护盾读条) 7.虫洞 8.幻象
final class XinglanBattle {
    static final int PISTOL=2, LATTICE=3, NANOCLOUD=4, BOMB=5, LIGHTNING=6, FEATHER_ULT=7, WORMHOLE=8, ILLUSION=9;
    private static final DustParticleOptions CYAN=new DustParticleOptions(new Vector3f(.20f,.84f,1),1.2f);
    private static final DustParticleOptions RED=new DustParticleOptions(new Vector3f(1,.18f,.30f),1.3f);

    private static final class Mark {
        int pushed=-100;
        int wormholeCd=-40;
    }

    // 掏枪锁定光束 / 单次落雷 / 幻象波的延迟结算槽
    private static final class Pending {
        final ServerPlayer target;
        final int kind;
        Vec3 origin,locked,axis;
        final float radius;
        final int total;
        int left;
        Pending(ServerPlayer target,int kind,Vec3 origin,Vec3 locked,Vec3 axis,float radius,int ticks) {
            this.target=target; this.kind=kind; this.origin=origin; this.locked=locked;
            this.axis=axis; this.radius=radius; this.total=ticks; this.left=ticks;
        }
    }

    // 动子晶格高速投掷物
    private static final class KineticBolt {
        final ServerPlayer target;
        Vec3 pos,vel;
        int age;
        KineticBolt(ServerPlayer target,Vec3 pos,Vec3 vel) { this.target=target; this.pos=pos; this.vel=vel; }
    }

    // 飘散并弥漫场上的微机械纳米云团（持续伤害 + 失明 + 辐射）
    private static final class NanoCloud {
        final Vec3 pos;
        final float radius;
        int driftLeft,activeLeft;
        NanoCloud(Vec3 pos,float radius,int drift,int active) {
            this.pos=pos; this.radius=radius; this.driftLeft=drift; this.activeLeft=active;
        }
    }

    // 负向子红光炸弹（落地 5 秒 = 100 刻后爆炸）
    private static final class NegatonBomb {
        final Vec3 pos;
        final float radius;
        int arcLeft,fuseLeft;
        NegatonBomb(Vec3 pos,float radius,int arc,int fuse) {
            this.pos=pos; this.radius=radius; this.arcLeft=arc; this.fuseLeft=fuse;
        }
    }

    // 星际穿越风格随机传送虫洞
    private static final class Wormhole {
        final Vec3 pos;
        final float radius;
        int left;
        Wormhole(Vec3 pos,float radius,int left) { this.pos=pos; this.radius=radius; this.left=left; }
    }

    private final Xinglan body;
    final ServerBossEvent bar=new ServerBossEvent(text("phase1"),BossEvent.BossBarColor.BLUE,BossEvent.BossBarOverlay.PROGRESS);
    final Set<UUID> participants=new HashSet<>();
    private final Map<ServerPlayer,Mark> targets=new LinkedHashMap<>();
    private final List<Pending> pending=new ArrayList<>();
    private final List<KineticBolt> bolts=new ArrayList<>();
    private final List<NanoCloud> clouds=new ArrayList<>();
    private final List<NegatonBomb> bombs=new ArrayList<>();
    private final List<Wormhole> wormholes=new ArrayList<>();

    private int phase,lastSkill=-1,castClock=18,castAnim,animLeft,skyPhase=1;
    private int lightningStormLeft,lightningClock;
    private int ultLeft,ultTotal;
    private float shieldHp,shieldMax;
    private int overloadTicks,lastLineTick=-200;
    private int lastWarnSfx=-40,lastStrikeSfx=-40;
    // 各技能独立冷却截止刻，避免幻象失神、烟雾/云雾、虫洞、落雷与大招高频连发
    private final int[] skillReady=new int[10];

    private static final Set<XinglanBattle> ACTIVE=new LinkedHashSet<>();

    XinglanBattle(Xinglan host) {
        body=host;
        ACTIVE.add(this);
    }

    // 独立于区块模拟距离的活跃战斗巡检：玩家传送出战场、跨维或下线时立即撤去血条并在最后一人离开时重置首领
    static void auditActive() {
        if (ACTIVE.isEmpty()) return;
        for (var fight:List.copyOf(ACTIVE)) {
            if (!fight.body.isAlive() || fight.body.isRemoved() || fight.body.battle()!=fight) {
                fight.clear();
                continue;
            }
            for (var p:List.copyOf(fight.targets.keySet()))
                if (!present(fight.body,p)) fight.depart(p,p.isDeadOrDying()?p.getLastDamageSource():null);
            if (fight.targets.isEmpty()) fight.body.finish(true);
        }
    }

    static void onPlayerLeft(ServerPlayer p) {
        if (ACTIVE.isEmpty()) return;
        for (var fight:List.copyOf(ACTIVE)) {
            if (!fight.targets.containsKey(p)) continue;
            if (fight.depart(p,null)) fight.body.finish(true);
        }
    }

    static void clearAll() {
        for (var fight:List.copyOf(ACTIVE)) fight.clear();
        ACTIVE.clear();
    }
    private static Component text(String key,Object... args) { return Component.translatable("boss.miststar.xinglan."+key,args); }

    static boolean present(Xinglan host,ServerPlayer p) {
        return p.isAlive() && !p.isRemoved() && p.level()==host.level() && !p.isCreative() && !p.isSpectator()
                && Math.abs(p.getY()-host.center().y)<28 && p.position().subtract(host.center()).horizontalDistanceSqr()<55*55;
    }

    int phase() { return phase; }
    int spell() { return ultLeft>0?5:animLeft>0?castAnim:0; }
    boolean overloaded() { return overloadTicks>0; }
    boolean chargingUlt() { return ultLeft>0; }
    // 聚位子护盾存在时本体承受 0.45 倍穿透伤，护盾破碎进入过载后承受 1.35 倍易伤
    float damageMultiplier() { return overloadTicks>0?1.35f:ultLeft>0?.45f:1f; }

    ServerPlayer focus() {
        for (var p:targets.keySet()) if (present(body,p)) return p;
        return null;
    }

    void announce(String key) {
        var line=Component.translatable("npc.miststar.xinglan."+key);
        for (var p:targets.keySet()) if (present(body,p)) p.sendSystemMessage(line);
        lastLineTick=body.tickCount;
    }

    void chatter(String key) {
        if (body.tickCount-lastLineTick<460 || body.getRandom().nextInt(3)!=0) return;
        announce(key);
    }

    // 玩家在全视者之羽读条期间攻击星岚：按护甲前原始伤害削减聚位子护盾，击破则中断大招并触发过载
    void onBossDamaged(float raw) {
        if (ultLeft<=0) return;
        shieldHp=Math.max(0f,shieldHp-raw);
        if (shieldHp<=0f) {
            ultLeft=0;
            overloadTicks=55;
            castClock=56;
            BossBattleFx.sendArena(body,BossBattleFx.XL_OVERLOAD,body.position(),body.position(),12f,28,phase);
            body.level().playSound(null,body.getX(),body.getY(),body.getZ(),
                    SoundEvents.BEACON_DEACTIVATE,SoundSource.HOSTILE,.62f,1.2f);
            announce("overload");
            for (var p:targets.keySet()) if (present(body,p)) p.displayClientMessage(text("overloaded"),true);
        } else {
            updateUltBar();
            if (body.level() instanceof ServerLevel w) {
                w.sendParticles(ParticleTypes.ELECTRIC_SPARK,body.getX(),body.getY()+1.1,body.getZ(),8,.45,.45,.45,.12);
                w.playSound(null,body.getX(),body.getY(),body.getZ(),SoundEvents.AMETHYST_BLOCK_HIT,
                        SoundSource.HOSTILE,.48f,1.35f);
            }
        }
    }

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
        boolean escalate=phase>0 && next>phase;
        phase=next;
        if (phase>skyPhase) {
            skyPhase=phase;
            advanceSky(body);
        }
        bar.setName(BossMusic.phase(body,"boss.miststar.xinglan.phase"+phase));
        bar.setColor(phase==1?BossEvent.BossBarColor.BLUE:phase==2?BossEvent.BossBarColor.WHITE:
                phase==3?BossEvent.BossBarColor.PURPLE:BossEvent.BossBarColor.RED);
        if (escalate) {
            BossBattleFx.sendArena(body,BossBattleFx.XL_PHASE,body.position(),body.position(),18f,34,phase);
            body.level().playSound(null,body.getX(),body.getY(),body.getZ(),
                    SoundEvents.BEACON_ACTIVATE,SoundSource.HOSTILE,.52f,1.1f+.08f*phase);
            announce("phase"+phase);
        }
    }

    static void advanceSky(Xinglan body) {
        var w=(ServerLevel)body.level();
        if (w.dimension()==Cocoon.KEY && !BossAdmin.active(body) && body.formal())
            CocoonTide.surge(w);
    }

    boolean depart(ServerPlayer p,DamageSource cause) {
        var mark=targets.remove(p);
        if (mark==null) return false;
        bar.removePlayer(p);
        pending.removeIf(a->a.target==p);
        bolts.removeIf(b->b.target==p);
        if (!p.isRemoved()) p.displayClientMessage(Component.empty(),true);
        if (!BossAdmin.active(body) && cause!=null && (cause.getEntity()==body || cause.is(Cocoon.DISSOCIATION) && body.tickCount-mark.pushed<=45)) {
            Wildlife.award(p,"xinglan_fallen");
            StarMail.xinglanBattle(p,false);
        }
        return targets.isEmpty();
    }

    void clear() {
        ACTIVE.remove(this);
        for (var p:List.copyOf(targets.keySet())) depart(p,null);
        pending.clear();
        bolts.clear();
        clouds.clear();
        bombs.clear();
        wormholes.clear();
        BossBattleFx.clearBoss(body);
        phase=castAnim=animLeft=overloadTicks=ultLeft=ultTotal=lightningStormLeft=lightningClock=0;
        Arrays.fill(skillReady,0);
        shieldHp=shieldMax=0;
        castClock=18;
    }

    boolean tick() {
        for (var p:List.copyOf(targets.keySet()))
            if (!present(body,p)) depart(p,p.isDeadOrDying()?p.getLastDamageSource():null);
        if (targets.isEmpty()) return false;
        update();
        if (animLeft>0) animLeft--;
        if (overloadTicks>0) {
            overloadTicks--;
            return true;
        }

        // 1. 推进全视者之羽 · 聚位子护盾读条
        if (ultLeft>0) {
            tickFeatherUlt();
            if (targets.isEmpty() || !body.isAlive() || body.battle()!=this) return false;
        }

        // 2. 推进星云闪电持续随机落雷
        if (lightningStormLeft>0) {
            lightningStormLeft--;
            if (--lightningClock<=0) {
                spawnRandomLightning();
                lightningClock=phase==2?18:phase==3?15:13;
            }
        }

        // 3. 推进挂起技能（掏枪锁定、单发落雷、幻象波）
        tickPending();
        if (targets.isEmpty() || !body.isAlive() || body.battle()!=this) return false;

        // 4. 推进动子晶格高速投掷物、微机械云、负向子炸弹、虫洞
        tickBolts();
        tickNanoClouds();
        tickBombs();
        tickWormholes();
        if (targets.isEmpty() || !body.isAlive() || body.battle()!=this) return false;

        // 5. 并发技能调度（初光 1 / 塑星至织梦 2，给足玩家走位、躲避与近战反打空间）
        int maxConcurrent=phase==1?1:2;
        if (ultLeft==0 && --castClock<=0 && activeSkills()<maxConcurrent) {
            launchSkill();
            castClock=phase==1?76:phase==2?62:phase==3?52:44;
        }
        return true;
    }

    private int activeSkills() {
        Set<Integer> kinds=new HashSet<>();
        for (var a:pending) kinds.add(a.kind);
        if (!bolts.isEmpty()) kinds.add(LATTICE);
        if (!clouds.isEmpty()) kinds.add(NANOCLOUD);
        if (!bombs.isEmpty()) kinds.add(BOMB);
        if (lightningStormLeft>0) kinds.add(LIGHTNING);
        if (!wormholes.isEmpty()) kinds.add(WORMHOLE);
        if (ultLeft>0) kinds.add(FEATHER_ULT);
        return kinds.size();
    }

    private void launchSkill() {
        var focus=focus();
        if (focus==null) return;
        List<Integer> pool=new ArrayList<>();
        // P1 初光：掏枪射击、动子晶格、幻象
        pool.add(PISTOL);
        pool.add(LATTICE);
        pool.add(ILLUSION);
        // P2 塑星：解锁微机械云、负向子炸弹、星云闪电、虫洞
        if (phase>=2) {
            pool.add(NANOCLOUD);
            pool.add(BOMB);
            pool.add(LIGHTNING);
            if (wormholes.isEmpty()) pool.add(WORMHOLE);
        }
        // P3 天辰 & P4 织梦：解锁全视者之羽（聚位子护盾读条）
        if (phase>=3 && activeSkills()<=1) {
            pool.add(FEATHER_ULT);
            if (phase==4) pool.add(FEATHER_ULT);
        }

        Set<Integer> busy=new HashSet<>();
        for (var a:pending) busy.add(a.kind);
        if (!bolts.isEmpty()) busy.add(LATTICE);
        if (!clouds.isEmpty()) busy.add(NANOCLOUD);
        if (!bombs.isEmpty()) busy.add(BOMB);
        if (lightningStormLeft>0) busy.add(LIGHTNING);
        if (!wormholes.isEmpty()) busy.add(WORMHOLE);
        pool.removeIf(k->busy.contains(k) || body.tickCount<skillReady[k]);
        if (pool.size()>1) pool.remove(Integer.valueOf(lastSkill));
        if (pool.isEmpty()) pool.add(PISTOL);
        int chosen=pool.get(body.getRandom().nextInt(pool.size()));
        lastSkill=chosen;
        int cd=switch (chosen) {
            case PISTOL -> 85;
            case LATTICE -> 140;
            case BOMB -> 220;
            case LIGHTNING -> 280;
            case NANOCLOUD -> 320;
            case ILLUSION -> 360;
            case WORMHOLE -> 360;
            case FEATHER_ULT -> 420;
            default -> 140;
        };
        skillReady[chosen]=body.tickCount+cd;

        castAnim=switch (chosen) {
            case PISTOL -> 2;
            case LATTICE -> 3;
            case FEATHER_ULT -> 5;
            default -> 4;
        };
        animLeft=chosen==PISTOL?26:chosen==FEATHER_ULT?182:24;

        String line=switch (chosen) {
            case PISTOL -> "cast_pistol";
            case LATTICE -> "cast_lattice";
            case NANOCLOUD -> "cast_nanocloud";
            case BOMB -> "cast_bomb";
            case LIGHTNING -> "cast_lightning";
            case FEATHER_ULT -> "cast_feather";
            case WORMHOLE -> "cast_wormhole";
            default -> "cast_illusion";
        };
        chatter(line);

        switch (chosen) {
            case PISTOL -> startPistol();
            case LATTICE -> startLattice();
            case NANOCLOUD -> startNanoCloud();
            case BOMB -> startBombs();
            case LIGHTNING -> startLightningStorm();
            case FEATHER_ULT -> startFeatherUlt();
            case WORMHOLE -> startWormholes();
            case ILLUSION -> startIllusion();
        }
    }

    // ==================== 1. 掏枪射击 ====================
    private void startPistol() {
        int ticks=phase==1?20:phase==2?19:phase==3?18:17;
        for (var p:List.copyOf(targets.keySet())) {
            if (!present(body,p)) continue;
            Vec3 orig=body.position();
            Vec3 lock=p.position();
            Vec3 axis=horizontal(lock.subtract(orig));
            pending.add(new Pending(p,PISTOL,orig,lock,axis,28f,ticks));
            p.displayClientMessage(text("pistol"),true);
            playWarnSfx(p,1.25f);
            BossBattleFx.sendArena(body,BossBattleFx.XL_PISTOL_AIM,orig,lock,28f,ticks,phase);
        }
    }

    // ==================== 2. 动子晶格（极速移动 + 投出高速投掷物） ====================
    private void startLattice() {
        var target=focus();
        if (target==null) return;
        Vec3 from=body.position();
        body.latticeDash(target,this);
        Vec3 to=body.position();
        BossBattleFx.sendArena(body,BossBattleFx.XL_LATTICE_DASH,from,to,2.2f,18,phase);
        body.level().playSound(null,to.x,to.y,to.z,SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                SoundSource.HOSTILE,.32f,1.55f);

        int count=4+phase;
        for (var p:List.copyOf(targets.keySet())) {
            if (!present(body,p)) continue;
            p.displayClientMessage(text("lattice"),true);
            Vec3 origin=to.add(0,1.15,0);
            Vec3 flat=p.position().add(0,1.0,0).subtract(origin).multiply(1,0,1);
            double base=Math.atan2(flat.z,flat.x);
            for (int i=0;i<count;i++) {
                double ang=base+(i-(count-1)/2.0)*.19;
                double speed=.54+(i%2)*.07;
                Vec3 vel=new Vec3(Math.cos(ang)*speed,0,Math.sin(ang)*speed);
                bolts.add(new KineticBolt(p,origin.add(Math.cos(ang)*.8,0,Math.sin(ang)*.8),vel));
            }
        }
    }

    private void tickBolts() {
        var w=(ServerLevel)body.level();
        var it=bolts.iterator();
        while (it.hasNext()) {
            var b=it.next();
            if (++b.age>56 || !present(body,b.target)) { it.remove(); continue; }
            Vec3 prev=b.pos;
            b.pos=b.pos.add(b.vel);
            if (b.age%2==0) BossBattleFx.sendArena(body,BossBattleFx.XL_LATTICE_BOLT,prev,b.pos.add(b.vel.scale(2)),.5f,4,phase);
            if (b.pos.distanceToSqr(b.target.position().add(0,1.0,0))<1.15*1.15) {
                var mark=targets.get(b.target);
                if (b.target.hurt(body.damageSources().mobAttack(body),11+phase*2) && b.target.isAlive() && mark!=null) {
                    Vec3 push=horizontal(b.vel).scale(.65);
                    b.target.setDeltaMovement(b.target.getDeltaMovement().add(push.x,.22,push.z));
                    b.target.hurtMarked=true;
                    mark.pushed=body.tickCount;
                }
                w.sendParticles(ParticleTypes.ELECTRIC_SPARK,b.pos.x,b.pos.y,b.pos.z,8,.2,.2,.2,.12);
                it.remove();
            }
        }
    }

    // ==================== 3. 微机械云（持续伤害 + 失明 + 辐射） ====================
    private void startNanoCloud() {
        int count=phase==2?3:phase==3?4:5;
        Vec3 from=body.position();
        for (var p:targets.keySet()) if (present(body,p)) {
            p.displayClientMessage(text("nanocloud"),true);
            playWarnSfx(p,.85f);
        }
        var spots=pickArenaSpots(count,6.0);
        for (var spot:spots) {
            clouds.add(new NanoCloud(spot,3.6f,24,150));
            BossBattleFx.sendArena(body,BossBattleFx.XL_NANO_DRIFT,from,spot,3.6f,24,phase);
        }
    }

    private void tickNanoClouds() {
        var it=clouds.iterator();
        while (it.hasNext()) {
            var c=it.next();
            if (c.driftLeft>0) {
                if (--c.driftLeft==0) {
                    BossBattleFx.sendArena(body,BossBattleFx.XL_NANO_CLOUD,c.pos,c.pos,c.radius,c.activeLeft,phase);
                }
                continue;
            }
            if (--c.activeLeft<=0) { it.remove(); continue; }
            if (c.activeLeft%10==0) {
                for (var p:List.copyOf(targets.keySet())) {
                    if (!present(body,p)) continue;
                    if (p.position().subtract(c.pos).horizontalDistance()<c.radius && Math.abs(p.getY()-c.pos.y)<3.2) {
                        p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,50,0,false,true,true),body);
                        Radiation.strike(p,body);
                        if (c.activeLeft%20==0) {
                            p.hurt(body.damageSources().mobAttack(body),3+phase);
                        }
                    }
                }
            }
        }
    }

    // ==================== 4. 负向子炸弹（5 秒 = 100 刻后爆炸） ====================
    private void startBombs() {
        int count=phase==2?3:phase==3?4:5;
        Vec3 from=body.position();
        for (var p:targets.keySet()) if (present(body,p)) {
            p.displayClientMessage(text("bomb"),true);
            playWarnSfx(p,.95f);
        }
        var spots=pickArenaSpots(count,5.5);
        for (var spot:spots) {
            bombs.add(new NegatonBomb(spot,4.2f,16,100));
            BossBattleFx.sendArena(body,BossBattleFx.XL_BOMB_ARC,from,spot,4.2f,16,phase);
        }
    }

    private void tickBombs() {
        var w=(ServerLevel)body.level();
        var it=bombs.iterator();
        while (it.hasNext()) {
            var b=it.next();
            if (b.arcLeft>0) {
                if (--b.arcLeft==0) {
                    BossBattleFx.sendArena(body,BossBattleFx.XL_BOMB_TICK,b.pos,b.pos,b.radius,b.fuseLeft,phase);
                    w.playSound(null,b.pos.x,b.pos.y,b.pos.z,SoundEvents.NOTE_BLOCK_BIT.value(),
                            SoundSource.HOSTILE,.26f,1.2f);
                }
                continue;
            }
            // 倒计时最后 2 秒给出柔和滴答警示音
            if (b.fuseLeft==40 || b.fuseLeft==20 || b.fuseLeft==10) {
                w.playSound(null,b.pos.x,b.pos.y,b.pos.z,SoundEvents.NOTE_BLOCK_BIT.value(),
                        SoundSource.HOSTILE,.22f,b.fuseLeft==10?1.8f:1.4f);
            }
            if (--b.fuseLeft<=0) {
                BossBattleFx.sendArena(body,BossBattleFx.XL_BOMB_BOOM,b.pos,b.pos,b.radius,22,phase);
                // 类似 TNT 的经典爆破云团与爆炸轰鸣 + 负向子红光粒子
                w.sendParticles(ParticleTypes.EXPLOSION_EMITTER,b.pos.x,b.pos.y+.8,b.pos.z,1,0,0,0,0);
                w.sendParticles(ParticleTypes.EXPLOSION,b.pos.x,b.pos.y+1.0,b.pos.z,6,1.3,.7,1.3,.02);
                w.sendParticles(ParticleTypes.FLAME,b.pos.x,b.pos.y+.8,b.pos.z,16,.9,.6,.9,.12);
                w.sendParticles(RED,b.pos.x,b.pos.y+1.0,b.pos.z,28,1.3,.8,1.3,.08);
                w.playSound(null,b.pos.x,b.pos.y,b.pos.z,SoundEvents.GENERIC_EXPLODE.value(),
                        SoundSource.HOSTILE,.78f,.92f);
                for (var p:List.copyOf(targets.keySet())) {
                    if (!present(body,p)) continue;
                    if (p.position().subtract(b.pos).horizontalDistance()<b.radius && Math.abs(p.getY()-b.pos.y)<3.5) {
                        var mark=targets.get(p);
                        if (p.hurt(body.damageSources().mobAttack(body),20+phase*2) && p.isAlive() && mark!=null) {
                            Vec3 away=horizontal(p.position().subtract(b.pos));
                            p.setDeltaMovement(away.scale(1.35).add(0,.52,0));
                            p.hurtMarked=true;
                            mark.pushed=body.tickCount;
                        }
                    }
                }
                it.remove();
            }
        }
    }

    // ==================== 5. 星云闪电（持续范围随机落雷） ====================
    private void startLightningStorm() {
        lightningStormLeft=phase==2?80:phase==3?95:110;
        lightningClock=2;
        for (var p:targets.keySet()) if (present(body,p)) {
            p.displayClientMessage(text("lightning"),true);
            playWarnSfx(p,1.35f);
        }
    }

    private void spawnRandomLightning() {
        var focus=focus();
        if (focus==null) return;
        Vec3 c=body.center();
        var rng=body.getRandom();
        // 混合场地全域随机点与玩家周边偏置点，保证落雷既覆盖全场又有博弈感
        Vec3 base=rng.nextBoolean()?focus.position():c;
        double ang=rng.nextDouble()*Math.PI*2;
        double r=rng.nextBoolean()?2.0+rng.nextDouble()*8.0:3.0+rng.nextDouble()*17.0;
        Vec3 cand=new Vec3(base.x+Math.cos(ang)*r,c.y,base.z+Math.sin(ang)*r);
        Vec3 fromC=cand.subtract(c).multiply(1,0,1);
        if (fromC.lengthSqr()>22*22) cand=c.add(fromC.normalize().scale(22));
        pending.add(new Pending(focus,LIGHTNING,cand,cand,Vec3.ZERO,2.6f,26));
        BossBattleFx.sendArena(body,BossBattleFx.XL_LIGHTNING_WARN,cand,cand,2.6f,26,phase);
    }

    // ==================== 6. 全视者之羽（聚位子护盾 + 读条全场极高伤击退 AOE） ====================
    private void startFeatherUlt() {
        ultTotal=180;
        ultLeft=ultTotal;
        shieldMax=phase==3?36f:48f;
        shieldHp=shieldMax;
        BossBattleFx.sendArena(body,BossBattleFx.XL_FEATHER_SHIELD,body.center(),body.center(),28f,ultTotal,phase);
        body.level().playSound(null,body.getX(),body.getY(),body.getZ(),
                SoundEvents.BEACON_POWER_SELECT,SoundSource.HOSTILE,.45f,1.25f);
        updateUltBar();
    }

    private void tickFeatherUlt() {
        if (--ultLeft>0) {
            if (ultLeft%5==0) updateUltBar();
            return;
        }
        // 读条结束未被打破：触发全场大范围极高伤害 + 强力击退 AOE
        Vec3 origin=body.position();
        BossBattleFx.sendArena(body,BossBattleFx.XL_FEATHER_BURST,origin,origin,30f,34,phase);
        var w=(ServerLevel)body.level();
        w.playSound(null,origin.x,origin.y,origin.z,SoundEvents.WARDEN_SONIC_BOOM,SoundSource.HOSTILE,.42f,1.1f);
        w.sendParticles(ParticleTypes.ELECTRIC_SPARK,origin.x,origin.y+1.4,origin.z,36,2.2,1.2,2.2,.25);
        for (var p:List.copyOf(targets.keySet())) {
            if (!present(body,p)) continue;
            p.displayClientMessage(Component.empty(),true);
            if (p.position().subtract(origin).horizontalDistance()<30) {
                var mark=targets.get(p);
                float dmg=34+phase*4;
                if (p.hurt(body.damageSources().mobAttack(body),dmg) && p.isAlive() && mark!=null) {
                    Vec3 away=horizontal(p.position().subtract(body.center()));
                    p.setDeltaMovement(away.scale(3.8).add(0,.85,0));
                    p.hurtMarked=true;
                    mark.pushed=body.tickCount;
                }
            }
        }
    }

    private void updateUltBar() {
        int pct=Math.round((ultTotal-ultLeft)*100f/ultTotal);
        int hp=Math.max(1,Mth.ceil(shieldHp));
        int max=Math.round(shieldMax);
        var msg=text("feather_cast",pct,hp,max);
        for (var p:targets.keySet()) if (present(body,p)) p.displayClientMessage(msg,true);
    }

    // ==================== 7. 虫洞（星际穿越风格，进一洞随机从另一洞出） ====================
    private void startWormholes() {
        int count=phase==2?3:4;
        int life=240;
        var spots=pickArenaSpots(count,7.5);
        for (var spot:spots) {
            Vec3 pos=spot.add(0,1.60,0);
            wormholes.add(new Wormhole(pos,1.65f,life));
            BossBattleFx.sendArena(body,BossBattleFx.XL_WORMHOLE,pos,pos,1.65f,life,phase);
        }
        for (var p:targets.keySet()) if (present(body,p)) {
            p.displayClientMessage(text("wormhole"),true);
            playWarnSfx(p,.72f);
        }
    }

    private void tickWormholes() {
        wormholes.removeIf(wh->--wh.left<=0);
        if (wormholes.size()<2) return;
        var w=(ServerLevel)body.level();
        for (var entry:List.copyOf(targets.entrySet())) {
            var p=entry.getKey();
            var mark=entry.getValue();
            if (!present(body,p) || body.tickCount-mark.wormholeCd<32) continue;
            for (int i=0;i<wormholes.size();i++) {
                var in=wormholes.get(i);
                if (p.position().add(0,1.0,0).distanceToSqr(in.pos)<in.radius*in.radius) {
                    int outIdx=i;
                    while (outIdx==i) outIdx=body.getRandom().nextInt(wormholes.size());
                    var out=wormholes.get(outIdx);
                    mark.wormholeCd=body.tickCount;
                    BossBattleFx.sendArena(body,BossBattleFx.XL_WORMHOLE_WARP,in.pos,in.pos,2.2f,14,phase);
                    BossBattleFx.sendArena(body,BossBattleFx.XL_WORMHOLE_WARP,out.pos,out.pos,2.2f,14,phase);
                    // 从目标虫洞朝场地中心偏外一格安全涌出，避免立刻再次触发
                    Vec3 exitDir=horizontal(body.center().subtract(out.pos));
                    Vec3 exitPos=new Vec3(out.pos.x+exitDir.x*1.2,out.pos.y-1.15,out.pos.z+exitDir.z*1.2);
                    p.teleportTo(w,exitPos.x,exitPos.y,exitPos.z,p.getYRot(),p.getXRot());
                    p.setDeltaMovement(exitDir.scale(.55).add(0,.22,0));
                    p.hurtMarked=true;
                    p.playNotifySound(SoundEvents.ENDERMAN_TELEPORT,SoundSource.HOSTILE,.36f,1.25f);
                    break;
                }
            }
        }
    }

    // ==================== 8. 幻象（持续数秒的失神 buff） ====================
    private void startIllusion() {
        for (var p:List.copyOf(targets.keySet())) {
            if (!present(body,p)) continue;
            pending.add(new Pending(p,ILLUSION,body.position(),p.position(),Vec3.ZERO,16f,26));
            p.displayClientMessage(text("illusion"),true);
            playWarnSfx(p,1.45f);
            BossBattleFx.sendArena(body,BossBattleFx.XL_ILLUSION,body.position(),p.position(),16f,26,phase);
        }
    }

    // ==================== 挂起招式倒计时与结算 ====================
    private void tickPending() {
        var w=(ServerLevel)body.level();
        for (var a:List.copyOf(pending)) {
            if (!pending.contains(a)) continue;
            if (!present(body,a.target) && a.kind!=LIGHTNING) { pending.remove(a); continue; }
            // 掏枪前半段持续微调瞄准，后 40% 定格锁定留出清晰侧闪窗口
            if (a.kind==PISTOL && a.left>a.total*4/10) {
                a.origin=body.position();
                a.locked=a.target.position();
                a.axis=horizontal(a.locked.subtract(a.origin));
            }
            if (--a.left<=0) {
                pending.remove(a);
                resolvePending(a,w);
                if (targets.isEmpty() || !body.isAlive() || body.battle()!=this) return;
            }
        }
    }

    private void resolvePending(Pending a,ServerLevel w) {
        if (a.kind==PISTOL) {
            var p=a.target;
            var mark=targets.get(p);
            BossBattleFx.sendArena(body,BossBattleFx.XL_PISTOL_BEAM,a.origin,a.locked,a.radius,20,phase);
            playStrikeSfx(p,PISTOL);
            var delta=p.position().subtract(a.origin);
            double across=Math.abs(delta.x*a.axis.z-delta.z*a.axis.x);
            double along=delta.dot(a.axis);
            boolean hit=across<1.35 && along>=-.8 && along<=a.radius && Math.abs(p.getY()-a.locked.y)<3.0;
            w.sendParticles(CYAN,a.origin.x,a.origin.y+1.2,a.origin.z,14,.3,.3,.3,.08);
            if (pending.stream().noneMatch(q->q.target==p) && ultLeft==0) p.displayClientMessage(Component.empty(),true);
            if (hit && p.hurt(body.damageSources().mobAttack(body),24+phase*3) && p.isAlive() && mark!=null) {
                double force=2.1+phase*.25;
                p.setDeltaMovement(a.axis.scale(force).add(0,.48,0));
                p.hurtMarked=true;
                mark.pushed=body.tickCount;
            }
        } else if (a.kind==LIGHTNING) {
            // 使用 MC 原版纯视觉雷击实体（不点火不破坏方块，原汁原味雷柱闪光与雷鸣）
            var bolt=net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(w);
            if (bolt!=null) {
                bolt.moveTo(a.locked.x,a.locked.y,a.locked.z);
                bolt.setVisualOnly(true);
                w.addFreshEntity(bolt);
            }
            BossBattleFx.sendArena(body,BossBattleFx.XL_LIGHTNING_STRIKE,a.locked,a.locked,a.radius,16,phase);
            w.sendParticles(ParticleTypes.ELECTRIC_SPARK,a.locked.x,a.locked.y+.8,a.locked.z,16,.5,.5,.5,.2);
            for (var p:List.copyOf(targets.keySet())) {
                if (!present(body,p)) continue;
                if (p.position().subtract(a.locked).horizontalDistance()<a.radius && Math.abs(p.getY()-a.locked.y)<3.5) {
                    if (p.hurt(body.damageSources().mobAttack(body),14+phase*2) && p.isAlive()) {
                        Conditions.shock(p,body,30);
                    }
                }
            }
        } else if (a.kind==ILLUSION) {
            var p=a.target;
            if (!present(body,p)) return;
            int dur=phase>=3?90:70;
            p.addEffect(new MobEffectInstance(Conditions.trance(),dur,0,false,true,true),body);
            p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.HOSTILE,.38f,.68f);
            w.sendParticles(ParticleTypes.ENCHANT,p.getX(),p.getY()+1.1,p.getZ(),22,.6,.6,.6,.5);
            if (pending.stream().noneMatch(q->q.target==p) && ultLeft==0) p.displayClientMessage(Component.empty(),true);
        }
    }

    // 在空间架安全平台上挑选彼此留有间隔的随机点（优先分布在玩家活动区域）
    private List<Vec3> pickArenaSpots(int count,double minGap) {
        List<Vec3> out=new ArrayList<>(count);
        Vec3 c=body.center();
        var focus=focus();
        var rng=body.getRandom();
        for (int tries=0;tries<count*18 && out.size()<count;tries++) {
            Vec3 anchor=(tries<count*8 && focus!=null)?focus.position():c;
            double ang=rng.nextDouble()*Math.PI*2;
            double r=3.2+rng.nextDouble()*(anchor==c?16.5:9.5);
            Vec3 cand=new Vec3(anchor.x+Math.cos(ang)*r,c.y,anchor.z+Math.sin(ang)*r);
            Vec3 fromC=cand.subtract(c).multiply(1,0,1);
            if (fromC.lengthSqr()>20.5*20.5) continue;
            boolean ok=true;
            for (var prev:out) if (prev.distanceToSqr(cand)<minGap*minGap) { ok=false; break; }
            if (!ok) continue;
            var feet=BlockPos.containing(cand.x,c.y,cand.z);
            if (body.level().hasChunkAt(feet)) out.add(cand);
        }
        return out;
    }

    private static Vec3 horizontal(Vec3 delta) {
        var d=delta.multiply(1,0,1);
        return d.lengthSqr()<1e-6?new Vec3(0,0,1):d.normalize();
    }

    private void playWarnSfx(ServerPlayer p,float pitch) {
        if (body.tickCount-lastWarnSfx<16) return;
        lastWarnSfx=body.tickCount;
        p.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(),SoundSource.HOSTILE,.28f,pitch);
    }

    private void playStrikeSfx(ServerPlayer p,int kind) {
        if (body.tickCount-lastStrikeSfx<14) return;
        lastStrikeSfx=body.tickCount;
        if (kind==PISTOL) {
            p.playNotifySound(SoundEvents.WARDEN_SONIC_BOOM,SoundSource.HOSTILE,.28f,1.65f);
            p.playNotifySound(SoundEvents.FIREWORK_ROCKET_BLAST,SoundSource.HOSTILE,.24f,1.5f);
        }
    }
}
