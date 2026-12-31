package cn.miststar;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Entity;

// 一次移动可能经过几个相邻液面，在同一刻内只补足更高温度的热伤
final class ThermalContact {
    private ThermalContact() {}

    private record Touch(long tick,int damage) {}
    private static final Map<Entity,Touch> CONTACTS=new WeakHashMap<>();

    static int damage(int celsius,boolean gas) {
        return celsius>=(gas?1000:700)?4:celsius>=(gas?500:300)?2:celsius>=(gas?150:100)?1:0;
    }

    static void apply(Entity entity,int celsius,boolean gas) {
        if (entity.level().isClientSide || entity.fireImmune() || !entity.isAlive() || entity.isSpectator()) return;
        int damage=damage(celsius,gas);
        if (damage==0) return;
        long tick=entity.level().getGameTime();
        var previous=CONTACTS.get(entity);
        if (previous!=null && previous.tick==tick && previous.damage>=damage) return;
        CONTACTS.put(entity,new Touch(tick,damage));
        if (damage==4) entity.lavaHurt();
        else {
            if (damage==2) entity.igniteForSeconds(4);
            entity.hurt(entity.damageSources().hotFloor(),damage);
        }
    }
}
