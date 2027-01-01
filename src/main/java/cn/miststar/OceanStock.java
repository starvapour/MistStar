package cn.miststar;

import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class OceanStock extends PathfinderMob {
    final HerdAlarm alarm;
    static final String LIZARD="island_lizard", BEAST="flute_beast";
    static final String CUT="island_lizard_cut", PORTION="flute_beast_portion";
    static final DeferredHolder<EntityType<?>, EntityType<OceanStock>> ISLAND=register(LIZARD,.90f,.58f,8,.24);
    static final DeferredHolder<EntityType<?>, EntityType<OceanStock>> FLUTE=register(BEAST,1.10f,1.25f,14,.2);

    private static DeferredHolder<EntityType<?>, EntityType<OceanStock>> register(String id,float width,float height,double hp,double speed) {
        return Wildlife.animal(id,OceanStock::new,width,height,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,hp).add(Attributes.MOVEMENT_SPEED,speed));
    }

    static void registerFood() {
        Wildlife.item(CUT,()->new Item(new Item.Properties().food(Foods.RABBIT)));
        Wildlife.item(PORTION,()->new Item(new Item.Properties().food(Foods.RABBIT)));
    }

    private OceanStock(EntityType<? extends OceanStock> type,Level world) {
        super(type,world);
        goalSelector.addGoal(0,new FloatGoal(this));
        if (type==FLUTE.get()) {
            alarm=new HerdAlarm(this,1.45,11);
            goalSelector.addGoal(1,alarm);
        } else {
            alarm=null;
            // 岛蜥遭远袭先伏低不动，近身或着火则立即窜逃
            goalSelector.addGoal(1,new Goal() {
                { setFlags(java.util.EnumSet.of(Flag.MOVE,Flag.LOOK)); }
                @Override public boolean canUse() {
                    var attacker=getLastHurtByMob();
                    return onGround() && !isInWater() && !isOnFire() && hurtTime>0 && attacker!=null
                            && attacker.isAlive() && distanceToSqr(attacker)>16;
                }
                @Override public void start() { getNavigation().stop(); }
            });
        }
        goalSelector.addGoal(2,new PanicGoal(this,alarm==null?1.78:1.45));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.8));
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }

    @Override public boolean checkSpawnRules(LevelAccessor level,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION && super.checkSpawnRules(level,reason);
    }
}
