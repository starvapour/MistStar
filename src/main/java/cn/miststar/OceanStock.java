package cn.miststar;

import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class OceanStock extends PathfinderMob {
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
        goalSelector.addGoal(1,new PanicGoal(this,1.55));
        goalSelector.addGoal(2,new WaterAvoidingRandomStrollGoal(this,.8));
        goalSelector.addGoal(3,new RandomLookAroundGoal(this));
    }

    @Override public boolean checkSpawnRules(LevelAccessor level,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION && super.checkSpawnRules(level,reason);
    }
}
