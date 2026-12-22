package cn.miststar;

import net.neoforged.neoforge.client.event.RenderFrameEvent;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

// 只在本机绘制这一帧时借用原版轮廓位，保留服务端已有的发光与其他共享标记
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
abstract class NightSight extends Entity {
    private static final ArrayList<Mob> marked=new ArrayList<>();
    private NightSight(EntityType<?> type,Level level) { super(type,level); }

    @SubscribeEvent
    public static void begin(RenderFrameEvent.Pre event) {
        var mc=Minecraft.getInstance();
        var viewer=mc.player;
        if (viewer==null || mc.getCameraEntity()!=viewer || !viewer.hasEffect(Conditions.keen())
                || viewer.level().getMaxLocalRawBrightness(viewer.blockPosition())>7) return;
        for (var mob:viewer.level().getEntitiesOfClass(Mob.class,viewer.getBoundingBox().inflate(20),
                m->!m.isCurrentlyGlowing() && FieldEffects.predator(viewer,m))) {
            marked.add(mob);
            var data=mob.getEntityData();
            data.set(DATA_SHARED_FLAGS_ID,(byte)(data.get(DATA_SHARED_FLAGS_ID) | 1<<FLAG_GLOWING));
        }
    }

    @SubscribeEvent
    public static void end(RenderFrameEvent.Post event) {
        for (var mob:marked) {
            var data=mob.getEntityData();
            data.set(DATA_SHARED_FLAGS_ID,(byte)(data.get(DATA_SHARED_FLAGS_ID) & ~(1<<FLAG_GLOWING)));
        }
        marked.clear();
    }
}
