package cn.miststar;

import static cn.miststar.weather.WeatherKind.METEOR;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// 只向附近观察者发送粒子。真空中不发爆炸包，也不调用带声音的破坏接口。
final class IceMeteor {
    private record Flight(BlockPos target, Vec3 offset, long arrival) {}
    private static final WeakHashMap<ServerLevel,Flight> flights=new WeakHashMap<>();

    static void tick(ServerLevel level) {
        var f=flights.get(level);
        if (METEOR.strength()==0 || level.players().isEmpty()) {
            if (f!=null) flights.remove(level);
            return;
        }
        long now=level.getGameTime();
        if (f==null) {
            if (now%20!=0 || level.random.nextInt(METEOR.chance.get())!=0) return;
            var p=level.players().get(level.random.nextInt(level.players().size()));
            if (!WeatherControl.enabled(level,p.blockPosition(),METEOR) || !p.isAlive() || p.isSpectator() || !level.canSeeSky(p.blockPosition())) return;
            double a=level.random.nextDouble()*Math.PI*2;
            int r=18+level.random.nextInt(24);
            var sample=p.blockPosition().offset((int)(r*Math.cos(a)),0,(int)(r*Math.sin(a)));
            if (!level.isPositionEntityTicking(sample)) return;
            var target=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,sample);
            if (!valid(level,target) || !WeatherControl.enabled(level,target,METEOR)) return;
            flights.put(level,new Flight(target,new Vec3(48*Math.sin(a),78,-48*Math.cos(a)),now+30));
        } else if (now>=f.arrival) {
            flights.remove(level);
            impact(level,f.target,METEOR.breakBlocks.get(),METEOR.damageEntities.get());
            if (METEOR.moveEntities.get()) WeatherPhysics.gust(level,f.target,METEOR,5);
        } else {
            var end=Vec3.atBottomCenterOf(f.target);
            for (var p:level.players()) if (p.distanceToSqr(end)<128*128) {
                for (int i=0;i<3;i++) {
                    var v=end.add(f.offset.scale((f.arrival-now+i/3.)/30));
                    level.sendParticles(p,ParticleTypes.END_ROD,true,v.x,v.y,v.z,3,.19,.19,.19,.012);
                    if (i==0) level.sendParticles(p,ParticleTypes.EXPLOSION,true,v.x,v.y,v.z,1,0,0,0,0);
                }
            }
        }
    }

    private static boolean valid(ServerLevel level,BlockPos pos) {
        return level.dimension()==Transit.MOONS.get("to_ice") && level.hasChunkAt(pos)
                && level.getWorldBorder().isWithinBounds(pos) && level.isEmptyBlock(pos)
                && level.getBlockState(pos.below()).is(Blocks.PACKED_ICE) && level.canSeeSky(pos);
    }

    static void impact(ServerLevel level,BlockPos pos,boolean blocks,boolean damage) {
        if (!valid(level,pos)) return;
        var v=Vec3.atBottomCenterOf(pos);
        for (var p:level.players()) if (p.distanceToSqr(v)<128*128) {
            level.sendParticles(p,ParticleTypes.FLASH,true,v.x,v.y+1,v.z,1,0,0,0,0);
            level.sendParticles(p,ParticleTypes.EXPLOSION_EMITTER,true,v.x,v.y+1,v.z,1,0,0,0,0);
            level.sendParticles(p,new BlockParticleOption(ParticleTypes.BLOCK,Blocks.PACKED_ICE.defaultBlockState()),
                    true,v.x,v.y+1,v.z,96,1,.6,1,.55);
            for (int i=0;i<36;i++) {
                double a=i*Math.PI/18;
                level.sendParticles(p,ParticleTypes.END_ROD,true,v.x,v.y+.4,v.z,0,Math.cos(a),.1,Math.sin(a),.48);
            }
        }
        if (damage) for (var e:level.getEntitiesOfClass(LivingEntity.class,new AABB(pos).inflate(5))) {
            double distance=e.position().distanceTo(v);
            if (distance<5) e.hurt(level.damageSources().generic(),(float)(10-2*distance));
        }
        if (blocks) for (var b:BlockPos.betweenClosed(pos.offset(-3,-3,-3),pos.offset(3,-1,3)))
            if (b.distSqr(pos)<=10 && level.hasChunkAt(b) && level.getWorldBorder().isWithinBounds(b)
                    && level.getBlockState(b).is(Blocks.PACKED_ICE)) level.setBlock(b,Blocks.AIR.defaultBlockState(),3);
    }
}
