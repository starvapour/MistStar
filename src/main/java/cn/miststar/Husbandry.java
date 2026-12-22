package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class Husbandry {
    private static final String FED="MiststarFedUntil";
    private static final int WINDOW=600, REST=6000, GROW=24000;
    static final float SMALL=.62f;
    private static final AttributeModifier SIZE=new AttributeModifier(Cocoon.id("nursery"),SMALL-1,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private enum Habitat { LAND, WATER, BANK, BRANCH, AIR }

    private static Habitat match(Mob mob,ItemStack stack) {
        String food=ingredient(stack);
        return switch (DayNightEcology.id(mob)) {
            case "hong_turtle" -> stack.is(Wildlife.FORAGE)?Habitat.LAND:null;
            case "forest_mouse" -> fruit(food)?Habitat.LAND:null;
            case "paired_arm_primate" -> fruit(food)?Habitat.BRANCH:null;
            case "shadow_fox" -> food.equals("auk_feather")?Habitat.LAND:null;
            case "ember_mouse" -> food.equals("fruit_mimic_bug_meat")?Habitat.LAND:null;
            case "silkbind_spider" -> food.equals("sunback")?Habitat.LAND:null;
            case "snow_crystal_rabbit" -> food.equals(Whiplash.RAW) && mob.getHealth()>=mob.getMaxHealth()?Habitat.LAND:null;
            case "whitestone_clam" -> food.equals("leaf_meal")?Habitat.BANK:null;
            case "sea_crow","polar_gull" -> food.equals(Baitfish.DROP)?Habitat.AIR:null;
            case "gilded_crown_turtle" -> food.equals("ribbonweed")?Habitat.WATER:null;
            case "leaper" -> food.equals("jawreed")?Habitat.WATER:null;
            case "canopy_fish","silver_bream","sevenstripe_fish","marine_furball","baitfish" ->
                food.equals("leaf_meal")?Habitat.WATER:null;
            default -> null;
        };
    }

    private static String ingredient(ItemStack stack) {
        var key=BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key.getNamespace().equals("miststar")?key.getPath():"";
    }
    private static boolean fruit(String id) {
        return id.equals("vapor_cloud_fruit_whole") || id.equals("vinefruit_whole");
    }
    static boolean fruit(ItemStack stack) { return fruit(ingredient(stack)); }

    static boolean isYoung(Mob mob) {
        return mob.isBaby() || mob.getAttribute(Attributes.SCALE).hasModifier(SIZE.id());
    }

    static void young(Mob child,int ticks) {
        child.setPersistenceRequired();
        if (child instanceof CrownTurtle turtle) turtle.setAge(-ticks);
        else if (child instanceof SnowRabbit rabbit) rabbit.kit(ticks);
        else if (child instanceof Understory mouse && mouse.mouse()) mouse.growIn(ticks);
        else {
            child.getPersistentData().putInt(FishNursery.YOUNG,ticks);
            var scale=child.getAttribute(Attributes.SCALE);
            if (!scale.hasModifier(SIZE.id())) scale.addPermanentModifier(SIZE);
        }
        child.refreshDimensions();
    }

    @SubscribeEvent public static void grow(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) return;
        var size=mob.getAttribute(Attributes.SCALE);
        if (size==null || !size.hasModifier(SIZE.id())) return;
        var data=mob.getPersistentData();
        int left=data.getInt(FishNursery.YOUNG)-1;
        if (left>0) {
            data.putInt(FishNursery.YOUNG,left);
            return;
        }
        // 对臂悬挂时双手的支点固定，长高的部分向下展开
        var at=mob.position();
        var adult=mob.getType().getDimensions().scale(mob.getScale()/SMALL);
        if (mob instanceof PairedArm arm && arm.hanging())
            at=new Vec3(at.x,mob.getBoundingBox().maxY-adult.height(),at.z);
        var box=adult.makeBoundingBox(at);
        if (!mob.level().noCollision(mob,box)) {
            data.putInt(FishNursery.YOUNG,100);
            return;
        }
        data.remove(FishNursery.YOUNG);
        size.removeModifier(SIZE.id());
        mob.refreshDimensions();
        mob.setPos(at);
    }

    @SubscribeEvent public static void drops(LivingDropsEvent event) {
        if (event.getEntity() instanceof Mob mob && mob.getPersistentData().contains(FishNursery.YOUNG))
            event.getDrops().removeIf(drop->!(mob instanceof ShadowFox && drop.getItem().is(ShadowFox.FEATHERS)));
    }

    private static boolean nearWater(Level level,BlockPos pos) {
        return BlockPos.findClosestMatch(pos,2,1,p->level.hasChunkAt(p) && level.isWaterAt(p)).isPresent();
    }
    private static boolean ready(Mob mob,Habitat habitat,long now) {
        if (!mob.isAlive() || isYoung(mob) || mob.isVehicle() || mob.isPassenger() || mob.getTarget()!=null
                || mob.getPersistentData().getLong(FishNursery.REST)>now) return false;
        var level=mob.level();
        var p=mob.blockPosition();
        return switch (habitat) {
            case WATER -> level.isWaterAt(p);
            case BANK -> !level.isWaterAt(p) && nearWater(level,p);
            case BRANCH -> ((PairedArm)mob).hanging();
            case AIR,LAND -> level.getFluidState(p).isEmpty();
        };
    }

    private static boolean room(ServerLevel w,Mob child,Mob parent,Habitat habitat) {
        if (habitat==Habitat.BRANCH) {
            var b=PairedArm.branch(w,parent.blockPosition(),true);
            if (b==null) return false;
            ((PairedArm)child).attach(b);
            return w.noCollision(child);
        }
        for (var p:BlockPos.withinManhattan(parent.blockPosition(),2,1,2)) {
            if (!w.hasChunkAt(p) || w.isOutsideBuildHeight(p) || !w.getWorldBorder().isWithinBounds(p)) continue;
            if (habitat==Habitat.WATER) {
                if (!w.isWaterAt(p)) continue;
            } else {
                if (!w.getFluidState(p).isEmpty()) continue;
                if (habitat!=Habitat.AIR && !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) continue;
                if (habitat==Habitat.BANK && !nearWater(w,p)) continue;
            }
            child.moveTo(p.getBottomCenter(),parent.getYRot(),0);
            if (!w.noCollision(child) || !w.getEntities(child,child.getBoundingBox(),e->e instanceof LivingEntity && e.isAlive()).isEmpty()) continue;
            if (parent.hasLineOfSight(child)) return true;
        }
        return false;
    }

    @SubscribeEvent public static void feed(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Mob mob) || event.getEntity().isSpectator() || event.getItemStack().isEmpty()) return;
        var habitat=match(mob,event.getItemStack());
        if (habitat==null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (!(mob.level() instanceof ServerLevel world)) return;
        Player player=event.getEntity();
        long now=world.getGameTime();
        var data=mob.getPersistentData();
        if (!ready(mob,habitat,now) || data.getLong(FED)>now) {
            String why=isYoung(mob)?"young":data.getLong(FishNursery.REST)>now?"rest":data.getLong(FED)>now?"fed":"habitat";
            player.displayClientMessage(Component.translatable("message.miststar.nursery."+why),true);
            return;
        }
        var neighbors=world.getEntitiesOfClass(Mob.class,mob.getBoundingBox().inflate(8),
                e->e.getType()==mob.getType() && e.isAlive());
        if (neighbors.size()>=12) {
            player.displayClientMessage(Component.translatable("message.miststar.nursery.crowded"),true);
            return;
        }
        var mate=neighbors.stream().filter(e->e!=mob && mob.distanceToSqr(e)<=36 && e.getPersistentData().getLong(FED)>now
                && ready(e,habitat,now) && mob.hasLineOfSight(e))
                .min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
        if (mate==null) {
            data.putLong(FED,now+WINDOW);
            player.displayClientMessage(Component.translatable("message.miststar.nursery.fed"),true);
        } else {
            var child=(Mob)mob.getType().create(world);
            young(child,GROW);
            if ((!room(world,child,mob,habitat) && !room(world,child,mate,habitat)) || !world.addFreshEntity(child)) {
                player.displayClientMessage(Component.translatable("message.miststar.nursery.space"),true);
                return;
            }
            mate.getPersistentData().remove(FED);
            mate.getPersistentData().putLong(FishNursery.REST,now+REST);
            data.putLong(FishNursery.REST,now+REST);
            data.remove(FED);
            mate.setPersistenceRequired();
            mob.setPersistenceRequired();
            Wildlife.award(player,"new_litter");
        }
        event.getItemStack().consume(1,player);
        mob.playSound(mob instanceof ShadowFox?SoundEvents.WOOL_PLACE:SoundEvents.GENERIC_EAT,.6f,1.2f);
        world.sendParticles(ParticleTypes.HEART,mob.getX(),mob.getY(1.1),mob.getZ(),5,.23,.15,.23,.01);
    }
}
