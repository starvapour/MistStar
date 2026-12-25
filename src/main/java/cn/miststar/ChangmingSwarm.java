package cn.miststar;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.*;

// 战斗召唤的长明火分体：常规持续追击灼烧型 + 冲脸自爆高伤 AOE 型
final class ChangmingSwarm {
    final Changming host;
    final ServerPlayer player;
    final double angle;
    private final int phase;
    private final boolean bomber;
    private Vec3 aim;
    private int age;
    private boolean hit;

    private ChangmingSwarm(Changming host,ServerPlayer player,int phase,double angle,int delay,boolean bomber){
        this.host=host; this.player=player; this.phase=phase; this.angle=angle; this.age=-delay; this.bomber=bomber;
    }

    static int summon(Changming host,ServerPlayer player,int phase,int limit){
        var fight=host.battle();
        if (fight==null) return 0;
        int size=Math.min(limit,fight.birdCapacity(player,phase));
        if(size<1) return 0;
        var w=player.serverLevel();
        double a=w.random.nextDouble()*Math.PI*2;
        int spawned=0;
        for(int slot=0;slot<size;slot++){
            double angle=a+slot*Math.PI*2/size;
            for(int i=0;i<6;i++){
                double theta=angle+i*.77;
                Vec3 at=player.position().add(Math.cos(theta)*(5+i*.6),1.1+i%3*.8,Math.sin(theta)*(5+i*.6));
                var box=ColdflameMistbird.TYPE.get().getDimensions().makeBoundingBox(at);
                if(!ColdflameMistbird.air(w,box,null)) continue;
                var bird=ColdflameMistbird.TYPE.get().create(w);
                bird.swarm=new ChangmingSwarm(host,player,phase,theta,slot*7,false);
                bird.markCombat();
                bird.moveTo(at,0,0);
                bird.getAttribute(Attributes.MAX_HEALTH).setBaseValue(12+phase*3);
                bird.setHealth(bird.getMaxHealth());
                if(w.addFreshEntity(bird)) {
                    fight.summonedBird(player,bird);
                    BossBattleFx.sendArena(host,BossBattleFx.CM_SWARM,at,at,1.5f,16,phase);
                    w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,at.x,at.y,at.z,12,.32,.35,.32,.04);
                    spawned++;
                }
                break;
            }
        }
        return spawned;
    }

    // 召唤冲向玩家面部自爆造成高额 AOE 伤害的过载长明火
    static int summonBombers(Changming host,ServerPlayer player,int phase,int count){
        var fight=host.battle();
        if (fight==null) return 0;
        int size=Math.min(count,fight.bomberCapacity(player));
        if (size<1) return 0;
        var w=player.serverLevel();
        double a=w.random.nextDouble()*Math.PI*2;
        int spawned=0;
        for (int slot=0;slot<size;slot++) {
            double angle=a+slot*Math.PI*2/size;
            for (int i=0;i<6;i++) {
                double theta=angle+i*.65;
                Vec3 at=host.position().add(Math.cos(theta)*2.8,1.5+(slot%2)*.55,Math.sin(theta)*2.8);
                var box=ColdflameMistbird.TYPE.get().getDimensions().makeBoundingBox(at);
                if (!ColdflameMistbird.air(w,box,null)) continue;
                var bird=ColdflameMistbird.TYPE.get().create(w);
                bird.swarm=new ChangmingSwarm(host,player,phase,theta,slot*8,true);
                bird.markCombat();
                bird.moveTo(at,0,0);
                bird.getAttribute(Attributes.MAX_HEALTH).setBaseValue(8);
                bird.setHealth(bird.getMaxHealth());
                if (w.addFreshEntity(bird)) {
                    fight.summonedBomber(player,bird);
                    BossBattleFx.sendArena(host,BossBattleFx.CM_SWARM,at,at,1.7f,16,phase);
                    w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,at.x,at.y,at.z,14,.35,.35,.35,.06);
                    spawned++;
                }
                break;
            }
        }
        return spawned;
    }

    void move(ColdflameMistbird bird){
        if(!host.isAlive() || host.isRemoved() || !host.fighting(player) || bird.distanceToSqr(player)>900){
            bird.discard();
            return;
        }
        if (bomber) {
            moveBomber(bird);
            return;
        }
        age++;
        int beat=Math.max(0,age)%56;
        double t=angle+age*.055;
        Vec3 goal=player.position().add(3.6*Math.cos(t),1.5+.74*Math.sin(t*3),3.6*Math.sin(t));
        if(beat==24) {
            aim=player.position().add(0,.92,0);
            hit=false;
            player.serverLevel().sendParticles(player,ParticleTypes.SOUL_FIRE_FLAME,false,
                    bird.getX(),bird.getY(),bird.getZ(),6,.16,.23,.16,.04);
        }
        boolean attack=beat>=32 && beat<=45;
        Vec3 velocity=attack?aim.subtract(bird.position()):goal.subtract(bird.position());
        double speed=attack?.62:.27;
        if(velocity.lengthSqr()>speed*speed) velocity=velocity.normalize().scale(speed);
        if(!ColdflameMistbird.air(bird.level(),bird.getBoundingBox().expandTowards(velocity),bird)) velocity=Vec3.ZERO;
        bird.setDeltaMovement(velocity);
        bird.move(MoverType.SELF,velocity);
        bird.setYRot((float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z)));
        bird.yBodyRot=bird.yHeadRot=bird.getYRot();
        if(attack && !hit && bird.getBoundingBox().inflate(.28).intersects(player.getBoundingBox()) && bird.hasLineOfSight(player)){
            hit=true;
            if(player.hurt(bird.damageSources().mobAttack(host),6+phase*2)) {
                player.igniteForSeconds(4+phase);
                if(!player.isAlive() && !BossAdmin.active(host)) Wildlife.award(player,"changming_fallen");
            }
        }
    }

    // 自爆长明火：先短暂停滞蓄力预警，随后直扑玩家面部并在近身或超时后剧烈自爆
    private void moveBomber(ColdflameMistbird bird) {
        var w=player.serverLevel();
        age++;
        Vec3 face=player.getEyePosition().add(0,-.15,0);
        Vec3 toFace=face.subtract(bird.position());
        double dist=toFace.length();
        if (age<16) {
            Vec3 hover=new Vec3(0,.04*Math.sin(age*.5),0);
            bird.setDeltaMovement(hover);
            bird.move(MoverType.SELF,hover);
            bird.setYRot((float)Math.toDegrees(Math.atan2(-toFace.x,toFace.z)));
            bird.yBodyRot=bird.yHeadRot=bird.getYRot();
            if (age%3==0) w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,bird.getX(),bird.getY()+.25,bird.getZ(),6,.25,.25,.25,.05);
            return;
        }
        Vec3 dir=dist<1e-4?new Vec3(0,0,1):toFace.normalize();
        double speed=.52+phase*.04;
        Vec3 vel=dir.scale(speed);
        if (!ColdflameMistbird.air(w,bird.getBoundingBox().expandTowards(vel),bird)) {
            explodeBomber(bird,w);
            return;
        }
        bird.setDeltaMovement(vel);
        bird.move(MoverType.SELF,vel);
        bird.setYRot((float)Math.toDegrees(Math.atan2(-vel.x,vel.z)));
        bird.yBodyRot=bird.yHeadRot=bird.getYRot();
        if (age%2==0) w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,bird.getX(),bird.getY()+.2,bird.getZ(),4,.18,.18,.18,.04);
        if (dist<1.65 || age>=68) {
            explodeBomber(bird,w);
        }
    }

    private void explodeBomber(ColdflameMistbird bird,ServerLevel w) {
        Vec3 at=bird.position();
        BossBattleFx.sendArena(host,BossBattleFx.CM_BOMBER_BOOM,at,at,4.2f,22,phase);
        w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,at.x,at.y+.3,at.z,32,1.1,.8,1.1,.10);
        w.playSound(null,at.x,at.y,at.z,SoundEvents.FIREWORK_ROCKET_BLAST,SoundSource.HOSTILE,.42f,.88f);
        w.playSound(null,at.x,at.y,at.z,SoundEvents.SOUL_ESCAPE.value(),SoundSource.HOSTILE,.38f,1.1f);
        var fight=host.battle();
        if (fight!=null) fight.onBomberExplode(at,4.2,22+phase*3);
        bird.discard();
    }
}
