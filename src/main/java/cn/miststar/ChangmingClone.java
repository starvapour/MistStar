package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

// 临时存在的长明分身：高速游走突袭，被有效攻击 3 次后即消散
final class ChangmingClone {
    final Changming host;
    final ServerPlayer player;
    private final int phase;
    private int hitsLeft=3;
    private int lifeLeft=240;
    private int strafeDir=1, strafeClock=22, strikeCd=18, hitGrace;

    private ChangmingClone(Changming host,ServerPlayer player,int phase) {
        this.host=host; this.player=player; this.phase=phase;
        this.strafeDir=host.getRandom().nextBoolean()?1:-1;
    }

    static Changming summon(Changming host,ServerPlayer player,int phase) {
        var w=player.serverLevel();
        var rng=w.random;
        for (int i=0;i<14;i++) {
            double ang=rng.nextDouble()*Math.PI*2;
            double r=4.2+rng.nextDouble()*3.5;
            double x=player.getX()+Math.cos(ang)*r;
            double z=player.getZ()+Math.sin(ang)*r;
            double y=player.getY()+.45;
            var pos=BlockPos.containing(x,y,z);
            if (!w.hasChunkAt(pos) || !w.getWorldBorder().isWithinBounds(pos)) continue;
            Vec3 at=new Vec3(x,y,z);
            var box=Changming.TYPE.get().getDimensions().makeBoundingBox(at);
            if (!w.noCollision(box)) continue;
            var body=Changming.TYPE.get().create(w);
            if (body==null) return null;
            body.markClone(new ChangmingClone(host,player,phase),phase);
            body.moveTo(at.x,at.y,at.z,rng.nextFloat()*360,0);
            if (w.addFreshEntity(body)) {
                BossBattleFx.sendArena(host,BossBattleFx.CM_CLONE_SUMMON,at,at,1.6f,16,phase);
                w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,at.x,at.y+.9,at.z,14,.35,.55,.35,.05);
                return body;
            }
        }
        return null;
    }

    void tick(Changming body) {
        if (!host.isAlive() || host.isRemoved() || !host.fighting(player) || --lifeLeft<=0 || body.distanceToSqr(player)>900) {
            dissolve(body,false);
            return;
        }
        body.setNoGravity(true);
        if (hitGrace>0) hitGrace--;
        if (strikeCd>0) strikeCd--;
        if (--strafeClock<=0) {
            strafeDir=-strafeDir;
            strafeClock=18+body.getRandom().nextInt(18);
        }
        var w=(ServerLevel)body.level();
        var toPlayer=player.position().subtract(body.position());
        double dist=toPlayer.horizontalDistance();
        float yaw=(float)Math.toDegrees(Math.atan2(-toPlayer.x,toPlayer.z));
        body.setYRot(Mth.rotLerp(.34f,body.getYRot(),yaw));
        body.setYBodyRot(body.getYRot());
        body.setYHeadRot(body.getYRot());

        // 轻快突刺与短暂停顿交替：出斩后短暂停留让玩家能顺利反击命中 3 下，不让玩家抓不到
        Vec3 horiz=dist<1e-4?new Vec3(1,0,0):toPlayer.multiply(1,0,1).normalize();
        Vec3 tangent=new Vec3(-horiz.z*strafeDir,0,horiz.x*strafeDir);
        boolean postSlash=strikeCd>22;
        boolean lunging=strikeCd<=8;
        Vec3 desired=postSlash?Vec3.ZERO:lunging?horiz.scale(1.1).add(tangent.scale(.2)):tangent.scale(.85).add(horiz.scale(dist<2.4?-.25:.55));
        double speed=lunging?.28:.21;
        Vec3 moveH=desired.lengthSqr()>1e-4?desired.normalize().scale(speed):Vec3.ZERO;
        double targetY=player.getY()+.35+.25*Math.sin(body.tickCount*.22);
        double dy=Mth.clamp((targetY-body.getY())*.24,-.14,.14);
        Vec3 step=new Vec3(moveH.x,dy,moveH.z);
        if (!w.noCollision(body,body.getBoundingBox().move(step))) {
            strafeDir=-strafeDir;
            step=new Vec3(-moveH.x*.6,dy,-moveH.z*.6);
            if (!w.noCollision(body,body.getBoundingBox().move(step))) step=new Vec3(0,dy,0);
        }
        body.setDeltaMovement(step);
        body.move(MoverType.SELF,step);

        if (strikeCd==0 && dist<2.15 && Math.abs(player.getY()-body.getY())<2.2) {
            strikeCd=32;
            if (player.hurt(body.damageSources().mobAttack(host),8+phase*2) && !player.isAlive() && !BossAdmin.active(host)) {
                Wildlife.award(player,"changming_fallen");
            }
            w.playSound(null,body.getX(),body.getY(),body.getZ(),SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.HOSTILE,.30f,1.45f);
            strafeDir=-strafeDir;
        }
    }

    // 每次有效受击计 1 次，同步客户端受击红闪、受击动作、音效与轻度击退，累计 3 次立即消散
    boolean onHurt(Changming body,DamageSource source) {
        if (source.is(DamageTypes.GENERIC_KILL)) {
            dissolve(body,true);
            return true;
        }
        if (hitGrace>0 || source.is(DamageTypes.THORNS)) return false;
        hitGrace=6;
        hitsLeft--;
        var w=(ServerLevel)body.level();
        body.hurtTime=body.hurtDuration=10;
        body.triggerCloneRecoil();
        w.broadcastDamageEvent(body,source);
        w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,body.getX(),body.getY()+1.0,body.getZ(),10,.30,.40,.30,.05);
        // 附加受击击退手感，与真实命中生物一致
        var attacker=source.getEntity();
        if (attacker!=null) {
            Vec3 push=body.position().subtract(attacker.position()).multiply(1,0,1);
            if (push.lengthSqr()>1e-4) {
                Vec3 back=push.normalize().scale(.42);
                if (w.noCollision(body,body.getBoundingBox().move(back))) body.move(MoverType.SELF,back);
            }
        }
        if (hitsLeft<=0) {
            dissolve(body,true);
        } else {
            w.playSound(null,body.getX(),body.getY(),body.getZ(),SoundEvents.PLAYER_HURT,
                    SoundSource.HOSTILE,.65f,1.15f);
        }
        return true;
    }

    private void dissolve(Changming body,boolean broken) {
        if (body.level() instanceof ServerLevel w) {
            if (broken) {
                BossBattleFx.sendArena(host,BossBattleFx.CM_CLONE_BREAK,body.position(),body.position(),2.0f,16,phase);
                w.playSound(null,body.getX(),body.getY(),body.getZ(),SoundEvents.AMETHYST_CLUSTER_BREAK,
                        SoundSource.HOSTILE,.48f,1.4f);
            }
            w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,body.getX(),body.getY()+.9,body.getZ(),20,.45,.55,.45,.07);
        }
        body.discard();
    }
}
