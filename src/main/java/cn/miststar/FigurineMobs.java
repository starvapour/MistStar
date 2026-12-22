package cn.miststar;

import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;

final class FigurineMobs {
    private static final Set<String> KEYS=Set.copyOf(Figurines.KEYS);

    static String key(LivingEntity mob) {
        if (mob instanceof ColdflameMistbird bird && bird.swarm!=null) return null;
        var id=BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (!id.getNamespace().equals("miststar")) return null;
        // 共用实体类的访客和鱼类按注册名区分，毛球的稀有形态另有手办
        String key=mob instanceof Furball ball && (ball.giant() || ball.prismatic())?"rare_furball":id.getPath();
        return KEYS.contains(key) && Figurines.randomDrop(key)?key:null;
    }
}
