package cn.miststar;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

final class PinnacleFeather extends SwordItem {
    private static final Tier TIER=new Tier() {
        public int getUses() { return Math.round((Tiers.IRON.getUses()+Tiers.DIAMOND.getUses())*.5f); }
        public float getSpeed() { return 7; }
        public float getAttackDamageBonus() { return 2.5f; }
        public int getEnchantmentValue() { return 12; }
        public TagKey<Block> getIncorrectBlocksForDrops() { return Tiers.IRON.getIncorrectBlocksForDrops(); }
        public Ingredient getRepairIngredient() { return Ingredient.of(Wildlife.get(PinnacleBird.DROP)); }
    };

    PinnacleFeather() {
        super(TIER,new Item.Properties().attributes(SwordItem.createAttributes(TIER,3,-2.4f)));
    }

    @Override public boolean hurtEnemy(ItemStack stack,LivingEntity target,LivingEntity attacker) {
        boolean hit=super.hurtEnemy(stack,target,attacker);
        if (hit && !target.level().isClientSide && target.isAlive())
            Radiation.strike(target,attacker);
        return hit;
    }
}
