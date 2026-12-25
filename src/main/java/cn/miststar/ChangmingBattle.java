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

// 长明首领战（天荒 / 万众 / 风祈）：7 大特色技能体系
// 1.长发攻击 2.持续存在灼烧长明火 3.投掷冥刺(冥毒) 4.巨石怪大型分体(持续+击退) 5.快速移动3击消散分身 6.冲脸自爆长明火 7.大范围烟雾掩护分体围攻
final class ChangmingBattle {
    static final int HAIR=6, MISTBIRD=7, NEEDLE=8, BOULDER=9, CLONE=10, KAMIKAZE=11, SMOKE=12;
    private static final DustParticleOptions WHITE=new DustParticleOptions(new Vector3f(.86f,.93f,1),1.15f);
    private static final DustParticleOptions PURPLE=new DustParticleOptions(new Vector3f(.68f,.25f,1),1.20f);

    private static final class Mark {
        final List<ColdflameMistbird> birds=new ArrayList<>(4);
        final List<ColdflameMistbird> bombers=new ArrayList<>(4);
        final List<Ruststone> boulders=new ArrayList<>(2);
        final List<Changming> clones=new ArrayList<>(3);
    }

    private static final class SmokeField {
        final Vec3 pos;
        final float radius;
        int left;
        SmokeField(Vec3 pos,float radius,int left) { this.pos=pos; this.radius=radius; this.left=left; }
    }

    // 挂起长发穿刺与冥刺蓄力槽
    private static final class Pending {
        final ServerPlayer target;
        final int kind;
        final Vec3 origin,locked;
        final float angleOffset;
        int left;
        Pending(ServerPlayer target,int kind,Vec3 origin,Vec3 locked,float angleOffset,int ticks) {
            this.target=target; this.kind=kind; this.origin=origin; this.locked=locked;
            this.angleOffset=angleOffset; this.left=ticks;
        }
    }

    // 飞行中的冥刺（命中附加冥毒 buff）
    private static final class NeedleDart {
        final ServerPlayer target;
        Vec3 pos,vel;
        int age;
        NeedleDart(ServerPlayer target,Vec3 pos,Vec3 vel) { this.target=target; this.pos=pos; this.vel=vel; }
    }

    private final Changming body;
    final Set<UUID> participants=new HashSet<>();
    private final Map<ServerPlayer,Mark> targets=new LinkedHashMap<>();
    private final List<Pending> pending=new ArrayList<>();
    private final List<NeedleDart> needles=new ArrayList<>();
    private final List<SmokeField> smokes=new ArrayList<>();
    final ServerBossEvent bar=new ServerBossEvent(text("phase1"),BossEvent.BossBarColor.BLUE,BossEvent.BossBarOverlay.PROGRESS);
    private int phase,lastSkill=-1,castClock=18,castAnim,animLeft,lastLineTick=-200;
    private int lastWarnSfx=-40,lastStrikeSfx=-40;
    // 各类召唤物与控制技的独立冷却（刻），确保清理小怪与烟雾/冥毒间有清晰节奏空档
    private int nextBirdTick,nextBoulderTick,nextCloneTick,nextKamikazeTick,nextNeedleTick,nextSmokeTick;

    private static final int MAX_BIRDS=4, MAX_BOULDERS=2, MAX_CLONES=2, MAX_BOMBERS=2;
    private static final Set<ChangmingBattle> ACTIVE=new LinkedHashSet<>();

    private static Component text(String key) { return Component.translatable("boss.miststar.changming."+key); }
    ChangmingBattle(Changming body) {
        this.body=body;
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
            boolean removed=false;
            for (var p:List.copyOf(fight.targets.keySet())) {
                if (fight.present(p)) continue;
                var mark=fight.targets.remove(p);
                if (mark!=null) {
                    fight.release(p,mark);
                    removed=true;
                }
            }
            if (removed && fight.targets.isEmpty()) fight.body.endBattle(true);
        }
    }

    static void onPlayerLeft(ServerPlayer p) {
        if (ACTIVE.isEmpty()) return;
        for (var fight:List.copyOf(ACTIVE)) {
            if (!fight.targets.containsKey(p)) continue;
            if (fight.depart(p)) fight.body.endBattle(true);
        }
    }

    static void clearAll() {
        for (var fight:List.copyOf(ACTIVE)) fight.clear();
        ACTIVE.clear();
    }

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

    int spell() { return animLeft>0?castAnim:0; }
    int phase() { return phase; }
    ServerPlayer focus() {
        for (var p:targets.keySet()) if (present(p)) return p;
        return null;
    }
    boolean fighting(ServerPlayer p) { return targets.containsKey(p) && present(p); }

    void announce(String key) {
        var line=Component.translatable("npc.miststar.changming."+key);
        for (var p:targets.keySet()) if (present(p)) p.sendSystemMessage(line);
        lastLineTick=body.tickCount;
    }

    void chatter(String key) {
        if (body.tickCount-lastLineTick<460 || body.getRandom().nextInt(3)!=0) return;
        announce(key);
    }

    float damageMultiplier() { return 1f; }

    // 玩家击碎长明火分体时推进补充冷却，避免刚打掉就瞬间补满
    void onBirdBroken(ServerPlayer killer) {
        if (!body.isAlive()) return;
        nextBirdTick=Math.max(nextBirdTick,body.tickCount+150);
        if (killer!=null && present(killer)) {
            killer.playNotifySound(SoundEvents.AMETHYST_CLUSTER_BREAK,SoundSource.HOSTILE,.40f,1.35f);
        }
    }

    // 每 5 刻巡检召唤物阵亡情况，一旦巨石怪/长明火/分身被打掉，立即触发补充间隔冷却
    private void pruneSummons() {
        for (var mark:targets.values()) {
            if (mark.birds.removeIf(b->!b.isAlive()))
                nextBirdTick=Math.max(nextBirdTick,body.tickCount+150);
            mark.bombers.removeIf(b->!b.isAlive());
            if (mark.boulders.removeIf(b->!b.isAlive()))
                nextBoulderTick=Math.max(nextBoulderTick,body.tickCount+280);
            if (mark.clones.removeIf(c->!c.isAlive()))
                nextCloneTick=Math.max(nextCloneTick,body.tickCount+180);
        }
    }

    private int aliveBirds() {
        int n=0;
        for (var mark:targets.values()) {
            if (mark.birds.removeIf(b->!b.isAlive()))
                nextBirdTick=Math.max(nextBirdTick,body.tickCount+150);
            n+=mark.birds.size();
        }
        return n;
    }

    private int aliveBombers() {
        int n=0;
        for (var mark:targets.values()) {
            mark.bombers.removeIf(b->!b.isAlive());
            n+=mark.bombers.size();
        }
        return n;
    }

    private int aliveBoulders() {
        int n=0;
        for (var mark:targets.values()) {
            if (mark.boulders.removeIf(b->!b.isAlive()))
                nextBoulderTick=Math.max(nextBoulderTick,body.tickCount+280);
            n+=mark.boulders.size();
        }
        return n;
    }

    private int aliveClones() {
        int n=0;
        for (var mark:targets.values()) {
            if (mark.clones.removeIf(c->!c.isAlive()))
                nextCloneTick=Math.max(nextCloneTick,body.tickCount+180);
            n+=mark.clones.size();
        }
        return n;
    }

    // 各类分体严格执行全场硬上限：长明火<=4、巨型锈蚀怪<=2、长明分身<=2、自爆长明火<=2，达上限绝不继续召唤
    int birdCapacity(ServerPlayer p,int stage) {
        var own=targets.get(p);
        if (own==null || !present(p)) return 0;
        int remaining=MAX_BIRDS-aliveBirds();
        return Math.max(0,Math.min(remaining,Math.min(MAX_BIRDS,stage+1)-own.birds.size()));
    }

    int bomberCapacity(ServerPlayer p) {
        var own=targets.get(p);
        if (own==null || !present(p)) return 0;
        return Math.max(0,MAX_BOMBERS-aliveBombers());
    }

    private boolean canSummonBird(ServerPlayer p) {
        return body.tickCount>=nextBirdTick && birdCapacity(p,phase)>0;
    }

    private boolean canSummonBoulder(ServerPlayer p) {
        return body.tickCount>=nextBoulderTick && boulderCapacity(p)>0;
    }

    private boolean canSummonClone(ServerPlayer p) {
        return body.tickCount>=nextCloneTick && cloneCapacity(p)>0;
    }

    private boolean canSummonKamikaze(ServerPlayer p) {
        return body.tickCount>=nextKamikazeTick && bomberCapacity(p)>0;
    }

    void summonedBird(ServerPlayer p,ColdflameMistbird bird) {
        var mark=targets.get(p);
        if (mark!=null) mark.birds.add(bird);
        else bird.discard();
    }

    void summonedBomber(ServerPlayer p,ColdflameMistbird bird) {
        var mark=targets.get(p);
        if (mark!=null) mark.bombers.add(bird);
        else bird.discard();
    }

    void onBomberExplode(Vec3 at,double radius,float dmg) {
        for (var p:List.copyOf(targets.keySet())) {
            if (!present(p)) continue;
            if (p.position().distanceTo(at)<radius) {
                if (p.hurt(body.damageSources().mobAttack(body),dmg)) {
                    p.igniteForSeconds(5);
                    Vec3 away=p.position().subtract(at).multiply(1,0,1);
                    Vec3 dir=away.lengthSqr()<1e-4?new Vec3(0,0,1):away.normalize();
                    p.setDeltaMovement(dir.scale(1.15).add(0,.42,0));
                    p.hurtMarked=true;
                    if (!p.isAlive() && !BossAdmin.active(body)) Wildlife.award(p,"changming_fallen");
                }
            }
        }
    }

    private int boulderCapacity(ServerPlayer p) {
        var own=targets.get(p);
        if (own==null || !present(p)) return 0;
        int cap=phase>=3?MAX_BOULDERS:1;
        return Math.max(0,Math.min(MAX_BOULDERS-aliveBoulders(),cap-own.boulders.size()));
    }

    private int cloneCapacity(ServerPlayer p) {
        var own=targets.get(p);
        if (own==null || !present(p)) return 0;
        int cap=phase>=3?MAX_CLONES:1;
        return Math.max(0,Math.min(MAX_CLONES-aliveClones(),cap-own.clones.size()));
    }

    boolean depart(ServerPlayer p) {
        var mark=targets.remove(p);
        if (mark==null) return false;
        release(p,mark);
        return targets.keySet().stream().noneMatch(this::present);
    }

    private void release(ServerPlayer p,Mark mark) {
        bar.removePlayer(p);
        if (!p.isRemoved()) p.displayClientMessage(Component.empty(),true);
        pending.removeIf(a->a.target==p);
        needles.removeIf(n->n.target==p);
        for (var bird:mark.birds) if (!bird.isRemoved()) bird.discard();
        for (var bm:mark.bombers) if (!bm.isRemoved()) bm.discard();
        for (var b:mark.boulders) if (!b.isRemoved()) b.discard();
        for (var c:mark.clones) if (!c.isRemoved()) c.discard();
        mark.birds.clear();
        mark.bombers.clear();
        mark.boulders.clear();
        mark.clones.clear();
    }

    void clear() {
        ACTIVE.remove(this);
        targets.forEach(this::release);
        targets.clear();
        pending.clear();
        needles.clear();
        smokes.clear();
        BossBattleFx.clearBoss(body);
        phase=castAnim=animLeft=nextBirdTick=nextBoulderTick=nextCloneTick=nextKamikazeTick=nextNeedleTick=nextSmokeTick=0;
        castClock=18;
    }

    private void update() {
        float ratio=body.getHealth()/body.getMaxHealth();
        bar.setProgress(ratio);
        int next=ratio>2f/3?1:ratio>1f/3?2:3;
        if (phase==next) return;
        boolean escalate=phase>0 && next>phase;
        phase=next;
        bar.setColor(next==1?BossEvent.BossBarColor.BLUE:next==2?BossEvent.BossBarColor.PURPLE:BossEvent.BossBarColor.RED);
        bar.setName(BossMusic.phase(body,"boss.miststar.changming.phase"+phase));
        if (escalate) {
            BossBattleFx.sendArena(body,BossBattleFx.CM_PHASE,body.position(),body.position(),16f,32,phase);
            body.level().playSound(null,body.getX(),body.getY(),body.getZ(),
                    SoundEvents.BEACON_ACTIVATE,SoundSource.HOSTILE,.52f,.85f+.12f*phase);
            announce("phase"+phase);
        }
    }

    private boolean present(ServerPlayer p) {
        return p.isAlive() && !p.isRemoved() && p.level()==body.level() && !p.isCreative() && !p.isSpectator()
                && p.distanceToSqr(body)<=36*36 && Math.abs(p.getY()-body.getY())<=9;
    }

    private boolean visible(ServerPlayer p,int kind) {
        var a=body.blockPosition();
        var b=p.blockPosition();
        return body.level().hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b)) && (kind==HAIR || body.hasLineOfSight(p));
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
            pruneSummons();
            update();
        }
        if (animLeft>0) animLeft--;

        // 推进挂起招式（长发穿刺、冥刺投掷蓄力）
        for (var a:List.copyOf(pending)) {
            if (!pending.contains(a)) continue;
            if (!present(a.target)) { pending.remove(a); continue; }
            if (--a.left<=0) {
                pending.remove(a);
                if (a.kind==NEEDLE) launchNeedles(a.target);
                else if (visible(a.target,a.kind)) resolveHair(a);
                if (!body.isAlive() || body.battle()!=this) return false;
            }
        }

        // 推进飞行中的冥刺与大范围烟雾
        tickNeedles();
        tickSmokes();
        if (!body.isAlive() || body.battle()!=this) return false;

        // 并发出招调度：天荒 1 / 万众与风祈 2（兼顾场上持久分体压迫感与玩家可读反打节奏）
        int maxConcurrent=phase==1?1:2;
        if (--castClock<=0 && activeSkills()<maxConcurrent) {
            launchSkill();
            castClock=phase==1?76:phase==2?62:50;
        }
        return true;
    }

    private int activeSkills() {
        Set<Integer> kinds=new HashSet<>();
        for (var a:pending) kinds.add(a.kind);
        if (!needles.isEmpty()) kinds.add(NEEDLE);
        return kinds.size();
    }

    private void launchSkill() {
        var focus=focus();
        if (focus==null) return;
        List<Integer> pool=new ArrayList<>();
        // P1 天荒：长发攻击、召唤长明火、投掷冥刺
        pool.add(HAIR);
        if (body.tickCount>=nextNeedleTick) pool.add(NEEDLE);
        if (canSummonBird(focus)) pool.add(MISTBIRD);
        // P2 万众 & P3 风祈：解锁巨型锈蚀怪、长明分身、自爆长明火、大范围烟雾（达到上限或冷却中绝不继续召唤）
        if (phase>=2) {
            if (canSummonBoulder(focus)) pool.add(BOULDER);
            if (canSummonClone(focus)) pool.add(CLONE);
            if (canSummonKamikaze(focus)) pool.add(KAMIKAZE);
            if (smokes.isEmpty() && body.tickCount>=nextSmokeTick) pool.add(SMOKE);
        }
        Set<Integer> busy=new HashSet<>();
        for (var a:pending) busy.add(a.kind);
        if (!needles.isEmpty()) busy.add(NEEDLE);
        if (!smokes.isEmpty()) busy.add(SMOKE);
        pool.removeIf(busy::contains);
        if (pool.size()>1) pool.remove(Integer.valueOf(lastSkill));
        if (pool.isEmpty()) pool.add(HAIR);
        int chosen=pool.get(body.getRandom().nextInt(pool.size()));
        lastSkill=chosen;

        castAnim=chosen==HAIR?6:chosen==MISTBIRD||chosen==BOULDER||chosen==KAMIKAZE?7:8;
        animLeft=24;

        String line=switch (chosen) {
            case HAIR -> "cast_hair";
            case MISTBIRD -> "cast_mistbird";
            case NEEDLE -> "cast_needle";
            case BOULDER -> "cast_boulder";
            case CLONE -> "cast_clone";
            case KAMIKAZE -> "cast_kamikaze";
            default -> "cast_smoke";
        };
        chatter(line);

        for (var p:List.copyOf(targets.keySet())) {
            if (!present(p)) continue;
            switch (chosen) {
                case HAIR -> startHair(p);
                case MISTBIRD -> startMistbirds(p);
                case NEEDLE -> startNeedleWarn(p);
                case BOULDER -> startBoulder(p);
                case CLONE -> startClones(p);
                case KAMIKAZE -> startKamikaze(p);
                case SMOKE -> startSmoke(p);
            }
        }
    }

    // ==================== 1. 长发攻击 ====================
    private void startHair(ServerPlayer p) {
        Vec3 lock=p.position();
        Vec3 origin=body.position();
        int blades=phase==1?1:phase==2?3:5;
        float step=phase==2?.36f:.28f;
        int ticks=phase==1?40:phase==2?36:32;
        p.displayClientMessage(text("hair"),true);
        playWarnSfx(p,1.18f);
        for (int i=0;i<blades;i++) {
            float ang=(i-(blades-1)/2f)*step;
            Vec3 targetPos=lock;
            if (Math.abs(ang)>1e-3f) {
                Vec3 d=lock.subtract(origin).multiply(1,0,1);
                double len=Math.max(4,d.length());
                double base=Math.atan2(d.z,d.x)+ang;
                targetPos=new Vec3(origin.x+Math.cos(base)*len,lock.y,origin.z+Math.sin(base)*len);
            }
            pending.add(new Pending(p,HAIR,origin,targetPos,ang,ticks));
            BossBattleFx.sendPlayer(p,body,BossBattleFx.CM_WARN_HAIR,origin,targetPos,1.25f,ticks,phase);
        }
    }

    private void resolveHair(Pending a) {
        var p=a.target;
        var w=p.serverLevel();
        Vec3 at=a.locked;
        double x=p.getX()-at.x,z=p.getZ()-at.z;
        double dx=at.x-a.origin.x,dz=at.z-a.origin.z;
        double t=Mth.clamp(1+(dx*x+dz*z)/Math.max(.01,dx*dx+dz*dz),0,1.15);
        double ax=x+(1-t)*dx,az=z+(1-t)*dz;
        boolean hit=ax*ax+az*az<1.25*1.25 && Math.abs(p.getY()-at.y)<=2.5;
        BossBattleFx.sendArena(body,BossBattleFx.CM_STRIKE_HAIR,a.origin,at,1.25f,18,phase);
        w.sendParticles(WHITE,at.x,at.y+.9,at.z,14,.7,.5,.7,.06);
        playStrikeSfx(p,HAIR);
        if (pending.stream().noneMatch(q->q.target==p)) p.displayClientMessage(Component.empty(),true);
        if (!hit) return;
        if (!p.hurt(body.damageSources().mobAttack(body),13+2*(phase-1))) return;
        if (!p.isAlive()) {
            if (!BossAdmin.active(body)) Wildlife.award(p,"changming_fallen");
        } else {
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,24,1),body);
        }
    }

    // ==================== 2. 召唤持续存在且附加燃烧的长明火 ====================
    private void startMistbirds(ServerPlayer p) {
        int want=phase==1?2:phase==2?2:3;
        int n=ChangmingSwarm.summon(body,p,phase,want);
        if (n>0) {
            nextBirdTick=Math.max(nextBirdTick,body.tickCount+180);
            p.displayClientMessage(text("mistbird"),true);
            playWarnSfx(p,.95f);
        }
    }

    // ==================== 3. 投掷冥刺（附加冥毒 buff） ====================
    private void startNeedleWarn(ServerPlayer p) {
        int ticks=22;
        nextNeedleTick=Math.max(nextNeedleTick,body.tickCount+180);
        pending.add(new Pending(p,NEEDLE,body.position(),p.position(),0f,ticks));
        p.displayClientMessage(text("needle"),true);
        playWarnSfx(p,1.35f);
        BossBattleFx.sendArena(body,BossBattleFx.CM_NEEDLE_WARN,body.position(),p.position(),1.4f,ticks,phase);
    }

    private void launchNeedles(ServerPlayer p) {
        int count=phase==1?3:phase==2?5:7;
        Vec3 from=body.position().add(0,1.2,0);
        Vec3 to=p.position().add(0,1.0,0).subtract(from).multiply(1,0,1);
        double base=Math.atan2(to.z,to.x);
        for (int i=0;i<count;i++) {
            double ang=base+(i-(count-1)/2.0)*.18;
            double speed=.52+(i%2)*.06;
            Vec3 vel=new Vec3(Math.cos(ang)*speed,0,Math.sin(ang)*speed);
            needles.add(new NeedleDart(p,from.add(Math.cos(ang)*.7,0,Math.sin(ang)*.7),vel));
        }
        playStrikeSfx(p,NEEDLE);
        if (pending.stream().noneMatch(q->q.target==p)) p.displayClientMessage(Component.empty(),true);
    }

    private void tickNeedles() {
        var w=(ServerLevel)body.level();
        var it=needles.iterator();
        while (it.hasNext()) {
            var n=it.next();
            if (++n.age>60 || !present(n.target)) { it.remove(); continue; }
            Vec3 prev=n.pos;
            n.pos=n.pos.add(n.vel);
            // 碰到实体墙自动销毁，不穿墙
            var blk=BlockPos.containing(n.pos);
            if (w.hasChunkAt(blk) && w.getBlockState(blk).isSolidRender(w,blk)) {
                w.sendParticles(PURPLE,n.pos.x,n.pos.y,n.pos.z,6,.15,.15,.15,.03);
                it.remove();
                continue;
            }
            if (n.age%2==0) BossBattleFx.sendArena(body,BossBattleFx.CM_NEEDLE_FLY,prev,n.pos.add(n.vel.scale(2)),.45f,4,phase);
            if (n.pos.distanceToSqr(n.target.position().add(0,1.0,0))<1.1*1.1) {
                if (n.target.hurt(body.damageSources().mobAttack(body),8+phase*2)) {
                    int dur=phase==1?100:140;
                    n.target.addEffect(new MobEffectInstance(Conditions.venom(),dur,0,false,true,true),body);
                    if (!n.target.isAlive() && !BossAdmin.active(body)) Wildlife.award(n.target,"changming_fallen");
                }
                w.sendParticles(PURPLE,n.pos.x,n.pos.y,n.pos.z,12,.25,.25,.25,.05);
                it.remove();
            }
        }
    }

    // ==================== 4. 召唤剧情巨石怪大型分体 ====================
    private void startBoulder(ServerPlayer p) {
        if (!canSummonBoulder(p)) return;
        var rs=ChangmingBoulder.summon(body,p,phase);
        if (rs!=null) {
            var mark=targets.get(p);
            if (mark!=null) mark.boulders.add(rs);
            else rs.discard();
            nextBoulderTick=Math.max(nextBoulderTick,body.tickCount+240);
            p.displayClientMessage(text("boulder"),true);
        }
    }

    // ==================== 5. 召唤快速移动、3 击消散的临时长明分身 ====================
    private void startClones(ServerPlayer p) {
        int cap=cloneCapacity(p);
        if (cap<=0) return;
        int want=Math.min(cap,phase>=3?2:1);
        int made=0;
        var mark=targets.get(p);
        for (int i=0;i<want;i++) {
            var c=ChangmingClone.summon(body,p,phase);
            if (c!=null) {
                if (mark!=null) mark.clones.add(c);
                else c.discard();
                made++;
            }
        }
        if (made>0) {
            nextCloneTick=Math.max(nextCloneTick,body.tickCount+200);
            p.displayClientMessage(text("clone"),true);
            playWarnSfx(p,1.08f);
        }
    }

    // ==================== 6. 召唤冲脸自爆高伤 AOE 长明火 ====================
    private void startKamikaze(ServerPlayer p) {
        int cap=bomberCapacity(p);
        if (cap<=0) return;
        int want=Math.min(cap,2);
        int n=ChangmingSwarm.summonBombers(body,p,phase,want);
        if (n>0) {
            nextKamikazeTick=Math.max(nextKamikazeTick,body.tickCount+200);
            p.displayClientMessage(text("kamikaze"),true);
            playWarnSfx(p,1.42f);
        }
    }

    // ==================== 7. 大范围烟雾遮蔽视野 + 分体持续围攻 ====================
    private void startSmoke(ServerPlayer p) {
        Vec3 center=body.position().lerp(p.position(),.55);
        int dur=phase>=3?150:130;
        nextSmokeTick=Math.max(nextSmokeTick,body.tickCount+dur+320);
        smokes.add(new SmokeField(center,12f,dur));
        BossBattleFx.sendArena(body,BossBattleFx.CM_SMOKE,center,center,12f,dur,phase);
        p.displayClientMessage(text("smoke"),true);
        playWarnSfx(p,.74f);
        // 仅在补充冷却就绪时顺带补召分体，绝不无视玩家刚清完小怪的冷却空档
        if (canSummonBird(p)) startMistbirds(p);
        else if (canSummonClone(p)) startClones(p);
    }

    private void tickSmokes() {
        var w=(ServerLevel)body.level();
        var it=smokes.iterator();
        while (it.hasNext()) {
            var s=it.next();
            if (--s.left<=0) { it.remove(); continue; }
            if (s.left%8==0) {
                var rng=body.getRandom();
                for (int i=0;i<6;i++) {
                    double ang=rng.nextDouble()*Math.PI*2;
                    double r=rng.nextDouble()*s.radius*.85;
                    w.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            s.pos.x+Math.cos(ang)*r,s.pos.y+.8+rng.nextDouble()*2.2,s.pos.z+Math.sin(ang)*r,
                            1,.3,.3,.3,.015);
                }
            }
            if (s.left%10==0) {
                for (var p:List.copyOf(targets.keySet())) {
                    if (!present(p)) continue;
                    double d=p.position().subtract(s.pos).horizontalDistance();
                    if (d<s.radius && Math.abs(p.getY()-s.pos.y)<6.0) {
                        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS,55,0,false,false,true),body);
                        if (d<6.5) p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,40,0,false,false,true),body);
                    }
                }
            }
        }
    }

    private void playWarnSfx(ServerPlayer p,float pitch) {
        if (body.tickCount-lastWarnSfx<16) return;
        lastWarnSfx=body.tickCount;
        p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.HOSTILE,.28f,pitch);
    }

    private void playStrikeSfx(ServerPlayer p,int kind) {
        if (body.tickCount-lastStrikeSfx<14) return;
        lastStrikeSfx=body.tickCount;
        if (kind==HAIR) {
            p.playNotifySound(SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.HOSTILE,.30f,1.35f);
        } else if (kind==NEEDLE) {
            p.playNotifySound(SoundEvents.TRIDENT_THROW.value(),SoundSource.HOSTILE,.30f,1.45f);
        }
    }
}
