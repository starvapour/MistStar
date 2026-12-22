package cn.miststar;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

final class StasisTooltip {
    private static final String KEY="StasisStatus";

    // 只记录捕捉瞬间的公开数值，不保存装备组件、效果来源或玩家存档
    static void capture(LivingEntity mob,CompoundTag view) {
        var status=new CompoundTag();
        status.putString("Species",mob.getType().getDescriptionId());
        var name=mob.getName();
        if (mob instanceof Player player) status.putString("Name",player.getGameProfile().getName());
        else if (name.getContents() instanceof TranslatableContents tr && tr.getArgs().length==0 && name.getSiblings().isEmpty())
            status.putString("Title",tr.getKey());
        else status.putString("Name",name.getString());
        status.putFloat("Health",mob.getHealth());
        status.putFloat("Max",mob.getMaxHealth());
        status.putFloat("Absorption",mob.getAbsorptionAmount());
        status.putInt("Armor",mob.getArmorValue());
        var effects=new ListTag();
        for (var effect:StasisCare.effects(mob)) {
            var tag=new CompoundTag();
            tag.putString("Key",effect.getDescriptionId());
            tag.putInt("Level",effect.getAmplifier()+1);
            tag.putInt("Ticks",effect.isInfiniteDuration()?-1:effect.getDuration());
            tag.putBoolean("Harmful",StasisCare.harmful(effect));
            effects.add(tag);
        }
        status.put("Effects",effects);
        view.put(KEY,status);
    }

    private static String number(float value) {
        return value==(int)value?Integer.toString((int)value):Float.toString(value);
    }

    static void append(CompoundTag view,List<Component> lines) {
        append(view,lines,0);
    }

    static void append(CompoundTag view,List<Component> lines,long cycles) {
        if (!view.contains(KEY,Tag.TAG_COMPOUND)) return;
        var status=view.getCompound(KEY);
        var name=status.contains("Title")?Component.translatable(status.getString("Title")):Component.literal(status.getString("Name"));
        if (!status.getString("Title").equals(status.getString("Species")))
            name.append(" (").append(Component.translatable(status.getString("Species"))).append(")");
        lines.add(Component.translatable("jar.miststar.profile",name).withStyle(ChatFormatting.AQUA));
        float health=Math.min(status.getFloat("Max"),status.getFloat("Health")+cycles);
        var vitals=Component.translatable("jar.miststar.vitals",Integer.toString(Math.round(health)),
                Integer.toString(Math.round(status.getFloat("Max"))),status.getInt("Armor")).withStyle(ChatFormatting.GRAY);
        if (status.getFloat("Absorption")>0) vitals.append("   ").append(Component.translatable(
                "jar.miststar.absorption",number(status.getFloat("Absorption"))).withStyle(ChatFormatting.GOLD));
        lines.add(vitals);
        var effects=status.getList("Effects",Tag.TAG_COMPOUND);
        int before=lines.size();
        for (int i=0;i<effects.size();i++) {
            var effect=effects.getCompound(i);
            if (cycles>0 && effect.getBoolean("Harmful")) {
                cycles--;
                continue;
            }
            int level=effect.getInt("Level"),ticks=effect.getInt("Ticks");
            var rank=level<=10?Component.translatable("enchantment.level."+level):Component.literal(Integer.toString(level));
            var duration=ticks<0?Component.translatable("effect.duration.infinite"):Component.literal(StringUtil.formatTickDuration(ticks,20f));
            var label=Component.translatable("potion.withAmplifier",Component.translatable(effect.getString("Key")),rank);
            lines.add(Component.translatable("potion.withDuration",label,duration)
                    .withStyle(effect.getBoolean("Harmful")?ChatFormatting.RED:ChatFormatting.GREEN));
        }
        if (lines.size()==before) lines.add(Component.translatable("effect.none").withStyle(ChatFormatting.DARK_GRAY));
    }
}
