package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class LuminousThreadworm extends FlyingMob {
    static final String ID="luminous_threadworm", DROP=ID+"_observation";
    static DeferredHolder<EntityType<?>, EntityType<LuminousThreadworm>> TYPE;
    private LivingEntity contact;
    private int remaining=-1;
    static void register() {
        TYPE=Wildlife.animal(ID,LuminousThreadworm::new,.1875f,.09375f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,2).add(Attributes.MOVEMENT_SPEED,.12));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    LuminousThreadworm(EntityType<? extends LuminousThreadworm> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override public float getPickRadius() { return .06f; }
    static boolean release(ServerLevel w,BlockPos p,LivingEntity victim) {
        if (!w.getEntitiesOfClass(LuminousThreadworm.class,new AABB(p).inflate(2)).isEmpty()) return false;
        var worm=TYPE.get().create(w);
        if (worm==null) return false;
        worm.setPos(p.getX()+.5,p.getY()+.45,p.getZ()+.5);
        if (!w.noCollision(worm)) return false;
        worm.contact=victim;
        worm.remaining=120;
        return w.addFreshEntity(worm);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Emergence",remaining);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        remaining=tag.contains("Emergence")?tag.getInt("Emergence"):-1;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (remaining>=0 && --remaining<=0) { discard(); return; }
        if (contact!=null) {
            if (!contact.isAlive() || contact.level()!=level() || remaining<108 || distanceToSqr(contact)>5 || !hasLineOfSight(contact)) contact=null;
            else {
                var b=contact.getBoundingBox();
                if (b.intersects(getBoundingBox())) {
                    if (level().getDifficulty()!=Difficulty.PEACEFUL && !(contact instanceof AbstractGolem)
                            && contact.getArmorValue()<15 && !contact.hasEffect(MobEffects.POISON))
                        contact.addEffect(new MobEffectInstance(MobEffects.POISON,40,0),this);
                    contact=null;
                } else {
                    var aim=new Vec3(b.getCenter().x,Math.clamp(getY(),b.minY+.01,b.maxY-.01),b.getCenter().z);
                    setDeltaMovement(aim.subtract(position()).normalize().scale(.08));
                    return;
                }
            }
        }
        double phase=(tickCount+getId())*.14;
        setDeltaMovement(.016*Math.cos(phase),.008*Math.sin(phase*2),.016*Math.sin(phase));
    }
}
