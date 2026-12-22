package cn.miststar;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;

// 残影只负责投影与受击，不进入生物死亡、掉落或再次收容流程
final class StasisEcho extends Entity {
    private static final EntityDataAccessor<CompoundTag> APPEARANCE=
            SynchedEntityData.defineId(StasisEcho.class,EntityDataSerializers.COMPOUND_TAG);
    static DeferredHolder<EntityType<?>, EntityType<StasisEcho>> TYPE;
    // 客户端渲染代理随残影释放，不加入世界，也不引用真人
    Player projection;

    static void register() {
        TYPE=Miststar.ENTITIES.register("stasis_echo",()->EntityType.Builder.<StasisEcho>of(StasisEcho::new,MobCategory.MISC)
                .sized(.6f,1.8f).noSave().noSummon().clientTrackingRange(4).build("miststar:stasis_echo"));
    }

    private StasisEcho(EntityType<? extends StasisEcho> type,Level level) {
        super(type,level);
        noPhysics=true;
        setNoGravity(true);
    }

    static void capture(ServerPlayer player,CompoundTag data) {
        var profile=player.getGameProfile();
        var look=new CompoundTag();
        look.putString("Name",profile.getName());
        look.putUUID("SkinId",profile.getId());
        // 只取原版公开的皮肤属性，离线后仍能加载捕捉时的外观
        profile.getProperties().get("textures").stream().findFirst().ifPresent(texture->{
            look.putString("Texture",texture.value());
            if (texture.signature()!=null) look.putString("Signature",texture.signature());
        });
        int mask=0;
        for (var part:PlayerModelPart.values()) if (player.isModelPartShown(part)) mask|=part.getMask();
        look.putByte("Layers",(byte)mask);
        look.putBoolean("Left",player.getMainArm()==HumanoidArm.LEFT);
        look.putInt("Pose",player.getPose().id());
        // 装备只取外观 ID，不保存物品组件、容器内容或玩家存档
        for (var slot:EquipmentSlot.values()) {
            var stack=player.getItemBySlot(slot);
            if (!stack.isEmpty()) look.putString(slot.getName(),BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
        data.put("PlayerLook",look);
    }

    static StasisEcho restore(ServerLevel level,CompoundTag data) {
        var echo=new StasisEcho(TYPE.get(),level);
        var look=data.getCompound("PlayerLook");
        var image=data.copy();
        image.remove("StasisToken");
        echo.entityData.set(APPEARANCE,image);
        echo.setCustomName(Component.translatable("entity.miststar.stasis_echo.named",look.getString("Name")));
        echo.setCustomNameVisible(true);
        echo.setPose(Pose.BY_ID.apply(look.getInt("Pose")));
        echo.setYRot(data.getFloat("StasisBody"));
        echo.setXRot(data.getFloat("StasisPitch"));
        return echo;
    }

    CompoundTag appearance() {return entityData.get(APPEARANCE);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {b.define(APPEARANCE,new CompoundTag());}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean isPickable() {return isAlive();}
    @Override public boolean isIgnoringBlockTriggers() {return true;}
    @Override protected boolean canRide(Entity vehicle) {return false;}
    @Override public boolean canChangeDimensions(Level from,Level to) {return false;}

    @Override public EntityDimensions getDimensions(Pose pose) {
        return switch (pose) {
            case CROUCHING -> EntityDimensions.scalable(.6f,1.5f).withEyeHeight(1.27f);
            case SWIMMING,FALL_FLYING,SPIN_ATTACK -> EntityDimensions.scalable(.6f,.6f).withEyeHeight(.4f);
            default -> Player.STANDING_DIMENSIONS;
        };
    }

    @Override public boolean hurt(DamageSource source,float damage) {
        if (!isAlive() || damage<=0) return false;
        if (level() instanceof ServerLevel server) dissolve(server);
        return true;
    }

    @Override public void tick() {
        super.tick();
        if (tickCount>=100 && isAlive() && level() instanceof ServerLevel server) dissolve(server);
    }

    private void dissolve(ServerLevel level) {
        var center=getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.END_ROD,center.x,center.y,center.z,30,.23,getBbHeight()*.3,.23,.035);
        level.sendParticles(ParticleTypes.GLOW,center.x,center.y,center.z,12,.18,getBbHeight()*.25,.18,.05);
        discard();
    }
}
