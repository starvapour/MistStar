package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid="miststar")
record AccidentEffects(BlockPos pos) implements CustomPacketPayload {
    private static final Type<AccidentEffects> TYPE=MiststarPayloads.type("reactor_burst");
    @Override public Type<AccidentEffects> type() { return TYPE; }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE,StreamCodec.composite(BlockPos.STREAM_CODEC,
                AccidentEffects::pos,AccidentEffects::new),(message,context)->AccidentEffectsView.receive(message.pos));
    }

    // 以堆底中心为原点，按机壳模型的 1/32 格坐标交错选取泵盖、法兰、侧管、集管和控制棒顶端
    private record Vent(int right,int height,int front) {}
    private static final Vent[] VENTS={
            new Vent(60,50,49),new Vent(-16,68,41),new Vent(78,49,-24),new Vent(-31,63,-60),
            new Vent(12,98,12),new Vent(-78,49,24),new Vent(58,66,-26),new Vent(0,50,47),
            new Vent(-12,98,-12),new Vent(78,49,24),new Vent(-60,50,49),new Vent(31,63,-60),
            new Vent(-58,66,26),new Vent(16,68,41),new Vent(-78,49,-24),new Vent(12,98,-12)
    };

    static void warning(ServerLevel level,BlockPos root,Direction front,int temperature) {
        int period=temperature<480?20:temperature<800?13:temperature<1080?8:temperature<1250?5:temperature<1350?4:3;
        long clock=level.getGameTime()+Integer.toUnsignedLong(root.hashCode());
        if (clock%period!=0) return;
        long event=clock/period;
        var vent=VENTS[Math.floorMod(event,VENTS.length)];
        var pos=root.getBottomCenter().relative(front,vent.front/32d-2)
                .relative(front.getCounterClockWise(),vent.right/32d).add(0,vent.height/32d,0);
        float heat=Math.clamp((temperature-ReactorAccident.NORMAL)/(float)(ReactorAccident.MELTDOWN-ReactorAccident.NORMAL),0f,1f);
        // 原版单个爆炸粒子以 X 速度参数缩放，近处无人接收时不再发送伴随粒子
        if (level.sendParticles(ParticleTypes.EXPLOSION,pos.x,pos.y,pos.z,0,1.52-.42*heat,0,0,1)==0) return;
        level.sendParticles(ParticleTypes.FLAME,pos.x,pos.y,pos.z,2+(int)(5*heat),.13,.12,.13,.035+.05*heat);
        level.sendParticles(ParticleTypes.LAVA,pos.x,pos.y,pos.z,heat<.65f?1:2,.10,.08,.10,.04);
        level.sendParticles(ParticleTypes.LARGE_SMOKE,pos.x,pos.y,pos.z,1+(int)(4*heat),.16,.10,.16,.045);
        if (event%Math.ceilDiv(14,period)==0 && level.dimension()!=Transit.MOONS.get("to_ice"))
            level.playSound(null,pos.x,pos.y,pos.z,SoundEvents.GENERIC_EXPLODE.value(),SoundSource.BLOCKS,
                    .34f+.4f*heat,1.8f-.3f*heat+level.random.nextFloat()*.15f);
    }

    // 每次事故只同步一次堆心坐标，不发送物理爆炸包
    static void burst(ServerLevel level,BlockPos pos) {
        var center=pos.getCenter();
        PacketDistributor.sendToPlayersNear(level,null,center.x,center.y,center.z,128,new AccidentEffects(pos.immutable()));
    }
}
