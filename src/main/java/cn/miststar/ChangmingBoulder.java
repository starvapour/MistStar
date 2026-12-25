package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

// 长明召唤的剧情巨石怪大型分体：持续存在，重踏追击并附带强力击退
final class ChangmingBoulder {
    final Changming host;
    final ServerPlayer player;
    private final int phase;
    private int slamCd=20, windup, stepTick;

    private ChangmingBoulder(Changming host,ServerPlayer player,int phase) {
        this.host=host; this.player=player; this.phase=phase;
    }

    static Ruststone summon(Changming host,ServerPlayer player,int phase) {
        var w=player.serverLevel();
        var rng=w.random;
        for (int i=0;i<16;i++) {
            double ang=rng.nextDouble()*Math.PI*2;
            double r=4.5+rng.nextDouble()*4.0;
            double x=player.getX()+Math.cos(ang)*r;
            double z=player.getZ()+Math.sin(ang)*r;
            double y=host.getY();
            var pos=BlockPos.containing(x,y,z);
            if (!w.hasChunkAt(pos) || !w.getWorldBorder().isWithinBounds(pos)) continue;
            // 寻找立足实心地面
            BlockPos floor=pos;
            for (int dy=2;dy>=-3;dy--) {
                var p=pos.offset(0,dy,0);
                if (w.getBlockState(p.below()).isSolid() && w.isEmptyBlock(p) && w.isEmptyBlock(p.above())) {
                    floor=p;
                    break;
                }
            }
            Vec3 at=Vec3.atBottomCenterOf(floor);
            var box=Ruststone.AVATAR_SIZE.makeBoundingBox(at);
            if (!w.noCollision(box)) continue;
            var rs=Wildlife.RUST.get().create(w);
            if (rs==null) return null;
            rs.boulder=new ChangmingBoulder(host,player,phase);
            rs.markCombatAvatar();
            rs.setCustomName(Component.translatable("boss.miststar.changming.giant_ruststone"));
            rs.getAttribute(Attributes.MAX_HEALTH).setBaseValue(phase>=3?85:60);
            rs.getAttribute(Attributes.ARMOR).setBaseValue(8);
            rs.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(.85);
            rs.setHealth(rs.getMaxHealth());
            rs.moveTo(at.x,at.y,at.z,rng.nextFloat()*360,0);
            if (w.addFreshEntity(rs)) {
                BossBattleFx.sendArena(host,BossBattleFx.CM_BOULDER_SUMMON,at,at,2.6f,24,phase);
                w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,at.x,at.y+1.1,at.z,22,.8,.8,.8,.05);
                w.playSound(null,at.x,at.y,at.z,SoundEvents.IRON_GOLEM_STEP,SoundSource.HOSTILE,.65f,.58f);
                return rs;
            }
        }
        return null;
    }

    void tick(Ruststone mob) {
        if (!host.isAlive() || host.isRemoved() || !host.fighting(player) || mob.distanceToSqr(player)>960) {
            mob.discard();
            return;
        }
        var w=(ServerLevel)mob.level();
        var toPlayer=player.position().subtract(mob.position());
        double dist=toPlayer.horizontalDistance();
        float yaw=(float)Math.toDegrees(Math.atan2(-toPlayer.x,toPlayer.z));
        mob.setYRot(Mth.rotLerp(.18f,mob.getYRot(),yaw));
        mob.yBodyRot=mob.yHeadRot=mob.getYRot();

        if (slamCd>0) slamCd--;
        // 蓄力重砸期间定身释放蓝色冷焰震荡预警，结束后强力击退
        if (windup>0) {
            mob.setDeltaMovement(0,mob.getDeltaMovement().y,0);
            if (windup%3==0) {
                w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,mob.getX(),mob.getY()+.6,mob.getZ(),6,.9,.4,.9,.03);
            }
            if (--windup==0) {
                BossBattleFx.sendArena(host,BossBattleFx.CM_BOULDER_SLAM,mob.position(),mob.position(),4.2f,18,phase);
                w.playSound(null,mob.getX(),mob.getY(),mob.getZ(),SoundEvents.IRON_GOLEM_ATTACK,SoundSource.HOSTILE,.55f,.72f);
                if (dist<4.2 && Math.abs(player.getY()-mob.getY())<3.0) {
                    if (player.hurt(mob.damageSources().mobAttack(host),12+phase*2)) {
                        Vec3 away=dist<1e-4?new Vec3(0,0,1):toPlayer.multiply(1,0,1).normalize();
                        player.setDeltaMovement(away.scale(1.65).add(0,.56,0));
                        player.hurtMarked=true;
                        if (!player.isAlive() && !BossAdmin.active(host)) Wildlife.award(player,"changming_fallen");
                    }
                }
                slamCd=44;
            }
            return;
        }

        if (dist<3.3 && slamCd==0 && Math.abs(player.getY()-mob.getY())<2.6) {
            windup=14;
            w.playSound(null,mob.getX(),mob.getY(),mob.getZ(),SoundEvents.GRINDSTONE_USE,SoundSource.HOSTILE,.42f,.55f);
            return;
        }

        // 重步迈向玩家（移速减半，沉稳笨重符合巨型锈蚀怪体态）
        if (dist>1.8) {
            Vec3 dir=toPlayer.multiply(1,0,1).normalize();
            double speed=.08+phase*.009;
            Vec3 step=new Vec3(dir.x*speed,mob.onGround()?0:-.08,dir.z*speed);
            if (!w.noCollision(mob,mob.getBoundingBox().move(step.x,0,step.z))) {
                // 轻跃越过单格低阶
                if (mob.onGround() && w.noCollision(mob,mob.getBoundingBox().move(step.x,1.05,step.z))) {
                    step=new Vec3(step.x,.42,step.z);
                } else {
                    step=new Vec3(0,step.y,0);
                }
            }
            mob.setDeltaMovement(step);
            mob.move(MoverType.SELF,step);
            if (++stepTick%18==0 && mob.onGround()) {
                w.playSound(null,mob.getX(),mob.getY(),mob.getZ(),SoundEvents.IRON_GOLEM_STEP,SoundSource.HOSTILE,.32f,.62f);
            }
        }
    }
}
