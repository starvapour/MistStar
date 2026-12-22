package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.registries.DeferredHolder;

final class AukEgg extends EggItem {
    static final DeferredHolder<EntityType<?>, EntityType<Flight>> TYPE = Miststar.ENTITIES.register("auk_egg", () ->
            EntityType.Builder.<Flight>of(Flight::new, MobCategory.MISC).sized(.25F,.25F)
                    .clientTrackingRange(4).updateInterval(10).build("miststar:auk_egg"));

    static void register() { Wildlife.item("auk_egg", AukEgg::new); }
    AukEgg() { super(new Properties().stacksTo(16)); }

    @Override public Flight asProjectile(Level level, Position pos, ItemStack item, Direction direction) {
        var egg = new Flight(TYPE.get(),level);
        egg.setPos(pos.x(),pos.y(),pos.z());
        egg.setItem(item);
        return egg;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        level.playSound(null,player.getX(),player.getY(),player.getZ(),SoundEvents.EGG_THROW,SoundSource.PLAYERS,.5F,.45F);
        if (!level.isClientSide) {
            var egg = asProjectile(level,player.getEyePosition().add(0,-.1,0),stack,player.getDirection());
            egg.setOwner(player);
            egg.shootFromRotation(player,player.getXRot(),player.getYRot(),0,1.5F,1);
            level.addFreshEntity(egg);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        stack.consume(1,player);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    static class Flight extends ThrownEgg {
        Flight(EntityType<? extends Flight> type, Level level) { super(type,level); }
        @Override protected Item getDefaultItem() { return Wildlife.get("auk_egg"); }
        @Override protected void onHit(HitResult hit) {
            if (hit instanceof EntityHitResult entity) onHitEntity(entity);
            else if (hit instanceof net.minecraft.world.phys.BlockHitResult block) onHitBlock(block);
            if (level().isClientSide) return;
            int count = random.nextInt(8) == 0 ? (random.nextInt(32) == 0 ? 4 : 1) : 0;
            for (int i=0; i<count; i++) {
                var bird = Wildlife.AUK.get().create(level());
                bird.setBaby(true);
                bird.moveTo(getX(),getY(),getZ(),getYRot(),0);
                level().addFreshEntity(bird);
            }
            level().broadcastEntityEvent(this,(byte)3);
            discard();
        }
    }
}
