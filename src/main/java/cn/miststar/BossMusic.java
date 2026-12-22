package cn.miststar;

import java.util.Collection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

final class BossMusic {
    static final String XINGLAN="silicon_hymn",CHANGMING="frost_gate";

    private BossMusic() {}

    // 角色可被带往其他维度，给栏名附加当前战场的维度参数，标题本身无需显示它
    static Component phase(Entity body,String key) {
        return Component.translatable(key,body.level().dimension().location().toString());
    }

    // 本机收到的首领栏按实例区分，同一角色换阶段时只换栏名，保留正在播放的曲目
    static String select(Player player,Collection<? extends BossEvent> bars) {
        if (bars.isEmpty() || !player.isAlive() || player.isSpectator() || player.isCreative()) return null;
        var dimension=player.level().dimension().location().toString();
        for (var bar:bars) {
            if (!(bar.getName().getContents() instanceof TranslatableContents name)) continue;
            if (name.getArgs().length!=1 || !dimension.equals(name.getArgs()[0])) continue;
            if (name.getKey().startsWith("boss.miststar.xinglan.phase")) return XINGLAN;
            if (name.getKey().startsWith("boss.miststar.changming.phase")) return CHANGMING;
        }
        return null;
    }
}
