package cn.miststar;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.EatBlockGoal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

enum HarvestAnimal {
    CAPS(9,15), CHARGED_MIST(4,6),
    FIRST_MIST_EGG(1,2), MIST_EGG(6,9), AUK_EGG(4,6), BONE_EGG(6,9), CHAFF_MATURITY(5,7.5f),
    CRYSTAL_EGG(4,6), FROST_MEAL(2.5f,4), GRAY_HAIR(4,6), TUBE_FLUID(4,7),
    MIRAGE_SKIN(7.5f,12), SPRING_SKIN(6,9), SPONGE_TISSUE(5,8), CRAB_MOLT(9,15),
    SHORE_ROE(5,9), FRUIT_EGGS(6,9);

    final int min,max;

    HarvestAnimal(float from,float to) {
        min=Math.round(from*HarvestTempo.MINUTE);
        max=Math.round(to*HarvestTempo.MINUTE);
    }

    int duration(RandomSource random) { return min+random.nextInt(max-min+1); }

    interface Target {
        // 命中点为世界坐标。整只动物共用一个计时器时允许省略。
        int harvestRemaining(Vec3 hit);
    }

    static int remaining(Entity entity,Vec3 hit) {
        if (entity instanceof LongTube.Segment part) entity=part.getParent();
        return entity instanceof Target target && entity.isAlive()?Math.max(0,target.harvestRemaining(hit)):0;
    }

    // 长按和两只手接连尝试时只提示一次，不写入玩家存档。
    private record Notice(String key,int tick) {}
    private static final Map<ServerPlayer,Notice> LAST_WAIT=new WeakHashMap<>();
    static void waiting(Player player,int ticks,String key) {
        if (ticks>0) notice(player,key);
    }

    static void notice(Player player,String key) {
        if (!(player instanceof ServerPlayer p) || p.isSpectator()) return;
        var previous=LAST_WAIT.put(p,new Notice(key,p.tickCount));
        if (previous==null || !previous.key.equals(key) || p.tickCount-previous.tick>=20)
            p.displayClientMessage(Component.translatable(key),true);
    }

    // 与羊共用抽签频率、低头动画和 ate()。线叶草、蓝淀草先于脚下的草方块吃掉。
    static final class BellhartGrazing extends EatBlockGoal {
        private final Sheep deer;
        private int finishing;

        BellhartGrazing(Sheep deer) {
            super(deer);
            this.deer=deer;
        }

        private static boolean nativeGrass(BlockState state) {
            return state.getBlock() instanceof NativeMeadow.Grass || state.getBlock() instanceof Shore.Indigo;
        }

        @Override public boolean canUse() {
            if (deer.getRandom().nextInt(deer.isBaby()?50:1000)!=0) return false;
            var p=deer.blockPosition();
            var plant=deer.level().getBlockState(p);
            return nativeGrass(plant) || plant.is(Blocks.SHORT_GRASS) || deer.level().getBlockState(p.below()).is(Blocks.GRASS_BLOCK);
        }

        @Override public void tick() {
            if (finishing>0) {
                finishing--;
                return;
            }
            if (getEatAnimationTick()==adjustedTickDelay(4)+1) {
                var p=deer.blockPosition();
                var level=deer.level();
                if (nativeGrass(level.getBlockState(p))) {
                    // 保留原版最后四刻的咀嚼动作，避免同一口再啃掉下面一层。
                    super.stop();
                    finishing=adjustedTickDelay(4);
                    if (EventHooks.canEntityGrief(level,deer)) level.destroyBlock(p,false);
                    deer.ate();
                    return;
                }
            }
            super.tick();
        }

        @Override public boolean canContinueToUse() { return finishing>0 || super.canContinueToUse(); }
        @Override public void stop() {
            super.stop();
            finishing=0;
        }
    }

    // 进食和再生可以先后完成。倒计时跟随活体存档，离开模拟范围或收入静滞罐时暂停
    abstract static class Grazer extends Sheep implements Target {
        private final HarvestAnimal growth;
        private int remaining;
        private boolean fed;

        @Override public int harvestRemaining(Vec3 hit) { return isSheared()?remaining:0; }

        Grazer(EntityType<? extends Sheep> type,Level level,HarvestAnimal growth) {
            super(type,level);
            this.growth=growth;
        }

        final void harvested() {
            setSheared(true);
            remaining=growth.duration(random);
            fed=false;
        }

        @Override public void shear(SoundSource source) {
            if (level().isClientSide || !readyForShearing()) return;
            super.shear(source);
            harvested();
        }

        @Override public void ate() {
            if (isSheared() && remaining>0 && !isBaby()) fed=true;
            else super.ate();
        }

        @Override public void aiStep() {
            super.aiStep();
            if (!level().isClientSide && remaining>0 && --remaining==0 && fed) setSheared(false);
        }

        @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if (!isSheared() || isBaby()) return super.mobInteract(player,hand);
            if (stack.is(Items.SHEARS) || growth==CAPS && stack.is(Items.BOWL)) {
                if (remaining>0) waiting(player,remaining,stack.is(Items.BOWL)
                        ?"message.miststar.harvest.animal.soup":"message.miststar.harvest.animal.caps");
                else if (!fed) notice(player,"message.miststar.harvest.forage");
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (!player.isShiftKeyDown() || !isFood(stack)) return super.mobInteract(player,hand);
            if (!level().isClientSide && !fed) {
                stack.consume(1,player);
                ate();
                playSound(SoundEvents.GENERIC_EAT,.75f,.9f);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }

        @Override public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            tag.putInt("CoatRecovery",remaining);
            tag.putBoolean("CoatFed",fed);
        }

        @Override public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            remaining=tag.getInt("CoatRecovery");
            fed=tag.getBoolean("CoatFed");
        }
    }
}
