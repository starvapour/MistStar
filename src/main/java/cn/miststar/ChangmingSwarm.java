package cn.miststar;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.*;

// 第605章多条通道汇聚的长明火。召出的分体复用野生形态，独立围捕，不进入采集和掉落流程
final class ChangmingSwarm {
    final Changming host;
    final ServerPlayer player;
    final double angle;
    private final int phase;
    private Vec3 aim;
    private int age;
    private boolean hit;

    private ChangmingSwarm(Changming host,ServerPlayer player,int phase,double angle,int delay){
        this.host=host; this.player=player; this.phase=phase; this.angle=angle; age=-delay;
    }
    static void tick(Changming host,ServerPlayer player,int phase){
        if(host.tickCount%(160-24*phase)!=6) return;
        summon(host,player,phase);
    }
    static void summon(Changming host,ServerPlayer player,int phase){
        var fight=host.battle();
        if (fight==null) return;
        int size=fight.capacity(player,phase);
        if(size<1) return;
        var w=player.serverLevel();
        double a=w.random.nextDouble()*Math.PI*2;
        for(int slot=0;slot<size;slot++){
            double angle=a+slot*Math.PI*2/size;
            for(int i=0;i<6;i++){
                double theta=angle+i*.77;
                Vec3 at=player.position().add(Math.cos(theta)*(5+i*.6),1.1+i%3*.8,Math.sin(theta)*(5+i*.6));
                var box=ColdflameMistbird.TYPE.get().getDimensions().makeBoundingBox(at);
                if(!ColdflameMistbird.air(w,box,null)) continue;
                var bird=ColdflameMistbird.TYPE.get().create(w);
                bird.swarm=new ChangmingSwarm(host,player,phase,theta,slot*7);
                bird.moveTo(at,0,0);
                bird.getAttribute(Attributes.MAX_HEALTH).setBaseValue(10+phase*2);
                bird.setHealth(bird.getMaxHealth());
                if(w.addFreshEntity(bird)) {
                    fight.summoned(player,bird);
                    w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,at.x,at.y,at.z,7,.22,.25,.22,.01);
                }
                break;
            }
        }
    }
    void move(ColdflameMistbird bird){
        if(!host.isAlive() || host.isRemoved() || !host.fighting(player) || ++age>178 || bird.distanceToSqr(player)>625){
            bird.discard();
            return;
        }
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
        if(attack && !hit && bird.getBoundingBox().inflate(.24).intersects(player.getBoundingBox()) && bird.hasLineOfSight(player)){
            hit=true;
            if(player.hurt(bird.damageSources().mobAttack(host),5+phase*2) && !player.isAlive() && !BossAdmin.active(host)) Wildlife.award(player,"changming_fallen");
        }
    }
}
