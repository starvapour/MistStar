package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

final class FigurineDrops {
    static ModConfigSpec.DoubleValue deathChance, ownChance, plantChance, enchantmentBonusPerLevel;
    static ModConfigSpec.BooleanValue naturalDeaths, naturalBreaks;

    static void configure(ModConfigSpec.Builder b) {
        b.push("figurines");
        deathChance=b.comment("Base chance per eligible death before Looting.").defineInRange("deathChance",.01,0.,1.);
        ownChance=b.comment("Share of successful death rolls that match the victim. The rest exclude it.")
                .defineInRange("ownChance",2.0/3,0.,1.);
        plantChance=b.comment("Base chance per eligible plant block lost before Fortune.").defineInRange("plantChance",.01,0.,1.);
        enchantmentBonusPerLevel=b.comment("Fraction of base chance added per Looting or Fortune level. Final chance is capped at 100%.")
                .defineInRange("enchantmentBonusPerLevel",.25,0.,1.);
        naturalDeaths=b.comment("Allow deaths without recent player credit.").define("naturalDeaths",true);
        naturalBreaks=b.comment("Allow non-player block loot, including natural leaf decay.").define("naturalBreaks",true);
        b.pop();
    }

    static int choose(int own,int size,double chance,RandomSource rng) {
        if (size==1 || rng.nextDouble()<chance) return own;
        int other=rng.nextInt(size-1);
        return other<own?other:other+1;
    }

    static double chance(double base,int level) {
        return Math.min(1.,base*(1+level*enchantmentBonusPerLevel.get()));
    }

    private static int level(RegistryAccess access,ItemStack tool,ResourceKey<Enchantment> key) {
        if (tool==null || tool.isEmpty()) return 0;
        var enchantment=access.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
        return EnchantmentHelper.getItemEnchantmentLevel(enchantment,tool);
    }

    static int looting(DamageSource source,boolean credited) {
        if (!credited || !(source.getEntity() instanceof ServerPlayer player)) return 0;
        if (source instanceof LandingLoot) return LandingLoot.LOOTING;
        // 弹射物自带发射武器记录，不能按箭命中时玩家手里的物品计算
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !(source.getDirectEntity() instanceof Projectile)) return 0;
        return level(player.registryAccess(),source.getWeaponItem(),Enchantments.LOOTING);
    }

    static int fortune(Entity source,ItemStack tool) {
        return source instanceof ServerPlayer player?level(player.registryAccess(),tool,Enchantments.FORTUNE):0;
    }

    // 初代体包含四族和植物模型，只有具名首领模型保留专属来源
    private static final class Pool {
        static final List<String> keys=Figurines.KEYS.stream().filter(Figurines::randomDrop).toList();
        static final List<Integer> firstGeneration=java.util.stream.IntStream.range(0,Figurines.KEYS.size())
                .filter(i->!Figurines.CHARACTERS.contains(Figurines.KEYS.get(i))).boxed().toList();
    }

    static ItemStack roll(LivingEntity mob,boolean credited,DamageSource source) {
        if (!credited && !naturalDeaths.get() || !mob.level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT))
            return ItemStack.EMPTY;
        if (LifeEmbryo.firstGeneration(mob)) {
            var pool=Pool.firstGeneration;
            return new ItemStack(Figurines.item(pool.get(mob.getRandom().nextInt(pool.size()))));
        }
        String key=FigurineMobs.key(mob);
        if (key==null || mob.getRandom().nextDouble()>=chance(deathChance.get(),looting(source,credited))) return ItemStack.EMPTY;
        int index=choose(Pool.keys.indexOf(key),Pool.keys.size(),ownChance.get(),mob.getRandom());
        return new ItemStack(Figurines.item(Figurines.KEYS.indexOf(Pool.keys.get(index))));
    }

    static void death(LivingDropsEvent event) {
        var mob=event.getEntity();
        if (mob.level().isClientSide) return;
        var model=roll(mob,event.isRecentlyHit(),event.getSource());
        if (model.isEmpty()) return;
        var drop=new ItemEntity(mob.level(),mob.getX(),mob.getY(),mob.getZ(),model);
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }

    static void harvest(List<ItemStack> drops,LootContext context) {
        var level=context.getLevel();
        var state=context.getParam(LootContextParams.BLOCK_STATE);
        var id=context.getQueriedLootTableId();
        if (!id.getNamespace().equals("miststar") || !id.equals(state.getBlock().getLootTable().location())
                || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return;
        var source=context.getParamOrNull(LootContextParams.THIS_ENTITY);
        var pos=BlockPos.containing(context.getParam(LootContextParams.ORIGIN));
        if (source instanceof ServerPlayer player) {
            // 真实采掘结算时原方块已移走，排除 /loot mine 等原地试算。
            if (player.isCreative() || player.isSpectator() || level.getBlockState(pos).is(state.getBlock())) return;
        } else if (!naturalBreaks.get()) return;
        String key=FigurinePlants.key(state);
        if (key==null || state.getBlock() instanceof SpireSkein && !SpireSkein.modelAnchor(level,pos)) return;
        // 只在特色材料实际掉落时抽取。剪刀、精准采集或休眠无产物均跳过。
        if (PlantMaterials.SPECIES.contains(key)
                && drops.stream().noneMatch(s->s.is(Wildlife.get(PlantMaterials.material(key))))) return;
        for (var stack:drops) {
            if (key.equals(Forgewire.ID) && stack.is(Wildlife.get(Forgewire.SEGMENT))) return;
            if (key.equals(Stormlink.ID) && stack.is(Wildlife.get(Stormlink.SAMPLE))) return;
            if (key.equals(Heartbind.ID) && stack.is(Wildlife.get(Heartbind.SEGMENT))) return;
            if (!key.equals(Heartbind.ID) && !key.equals(Forgewire.ID) && stack.is(state.getBlock().asItem())) return;
        }
        int index=Figurines.KEYS.indexOf(key);
        int fortune=fortune(source,context.getParamOrNull(LootContextParams.TOOL));
        if (index>=0 && context.getRandom().nextDouble()<chance(plantChance.get(),fortune))
            drops.add(new ItemStack(Figurines.item(index)));
    }
}
