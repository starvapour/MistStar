package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

/** 第1507、1515、1528章。只模拟不具名的独立个体。 */
final class Whisperer extends PathfinderMob {
    static final String ID="crystal_whisperer_folk",DROP="whisperer_signal_crystal";
    static final float SIZE=.8125f,WIDTH=.84375f,HEIGHT=.75f,EYE=.397f;
    static final byte REST=0,STAND=1,REPLY=2;
    static final int LISTEN=20,WINDOW=80,REST_TICKS=200;
    static DeferredHolder<EntityType<?>, EntityType<Whisperer>> TYPE;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Whisperer.class,EntityDataSerializers.BYTE);
    private static final DustParticleOptions[] COLORS={
        new DustParticleOptions(new Vector3f(.22f,.8f,.78f),.46f),
        new DustParticleOptions(new Vector3f(.98f,.62f,.21f),.39f),
        new DustParticleOptions(new Vector3f(.89f,.32f,.47f),.42f)};
    private int left,cooldown;
    private UUID partner;

    static void register(){
        TYPE=Wildlife.animal(ID,Whisperer::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,.10).add(Attributes.STEP_HEIGHT,.45));
        Wildlife.item(DROP,SignalCrystal::new);
    }
    Whisperer(EntityType<? extends Whisperer> type,Level w) {
        super(type,w);
        setPersistenceRequired();
    }
    @Override public boolean canBeLeashed(){return false;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);
        b.define(MODE,REST);
    }
    byte mode(){return entityData.get(MODE);}
    void preview(int state){
        if(!isAddedToLevel())entityData.set(MODE,(byte)state);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putInt("WhisperRest",cooldown);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        // 交谈不会预扣材料。卸载后回到静息，防止把回应交给其他玩家。
        rest(Math.clamp(tag.getInt("WhisperRest"),0,REST_TICKS));
    }
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(2,new LookAtPlayerGoal(this,Player.class,4));
        goalSelector.addGoal(3,new RandomLookAroundGoal(this));
    }
    static boolean support(ServerLevelAccessor w,BlockPos p,AABB b){
        var a=BlockPos.containing(b.minX,b.minY,b.minZ);
        var z=BlockPos.containing(b.maxX-1e-6,b.maxY-1e-6,b.maxZ-1e-6);
        if(w.isOutsideBuildHeight(a.below()) || w.isOutsideBuildHeight(z) || !w.hasChunksAt(a.below(),z)
                || !w.getWorldBorder().isWithinBounds(a) || !w.getWorldBorder().isWithinBounds(z)
                || w.containsAnyLiquid(b) || !w.noCollision(b))return false;
        for(var q:BlockPos.betweenClosed(a.below(),z.atY(p.getY()-1)))
            if(!w.getFluidState(q).isEmpty() || !w.getBlockState(q).isFaceSturdy(w,q,Direction.UP))return false;
        return true;
    }
    static boolean habitat(EntityType<Whisperer> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                && support(w,p,type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5));
    }

    private void rest(int ticks){
        partner=null;
        left=0;
        cooldown=ticks;
        entityData.set(MODE,REST);
    }
    private void plume(ServerLevel w){
        for(var dust:COLORS)
            w.sendParticles(dust,getX(),getY()+.61*getScale(),getZ(),2,.15*getScale(),.06*getScale(),.1*getScale(),.008);
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.20f,1.35f);
    }
    private void step(ServerLevel w){
        // 隐足只够换位，不驱动长途寻路。整片腹面有支撑时才移动。
        if(!onGround() || isInWater() || tickCount%100!=0 || random.nextInt(3)!=0)return;
        var target=blockPosition().relative(Direction.Plane.HORIZONTAL.getRandomDirection(random));
        var dest=Vec3.atBottomCenterOf(target);
        var delta=dest.subtract(position());
        var ahead=getBoundingBox().move(delta);
        if(Math.abs(delta.y)>.02 || !support(w,target,ahead) || !w.noCollision(this,getBoundingBox().expandTowards(delta))
                || !w.getEntities(this,ahead,Entity::isAlive).isEmpty())return;
        getNavigation().moveTo(dest.x,dest.y,dest.z,.75);
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!(level() instanceof ServerLevel w) || !isAlive() || isNoAi())return;
        if(cooldown>0){cooldown--;return;}
        if(left<=0){
            step(w);
            entityData.set(MODE,getDeltaMovement().horizontalDistanceSqr()>.00003?STAND:REST);
            return;
        }
        var player=w.getPlayerByUUID(partner);
        if(player==null || !player.isAlive() || player.isSpectator() || distanceToSqr(player)>25 || !hasLineOfSight(player)){
            rest(0);
            return;
        }
        getLookControl().setLookAt(player,30,20);
        if(--left==0){rest(20);return;}
        if(left==WINDOW){
            entityData.set(MODE,REPLY);
            plume(w);
            hint(player,"offer");
        }else if(left==WINDOW-8 || left==WINDOW-16)playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.16f,1.1f+left*.008f);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        boolean hit=super.hurt(source,amount);
        if(hit && !level().isClientSide && isAlive()){
            getNavigation().stop();
            rest(Math.max(cooldown,80));
        }
        return hit;
    }
    private static void hint(Player player,String key){
        player.displayClientMessage(Component.translatable("message.miststar.whisperer."+key),true);
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand){
        var stack=player.getItemInHand(hand);
        if(!stack.isEmpty() && !stack.is(Items.AMETHYST_SHARD))return super.mobInteract(player,hand);
        if(!isAlive() || isNoAi() || player.isSpectator() || !player.mayBuild() || !level().mayInteract(player,blockPosition())
                || player.level()!=level() || distanceToSqr(player)>16 || !hasLineOfSight(player))return InteractionResult.FAIL;
        if(!(level() instanceof ServerLevel w))return InteractionResult.SUCCESS;
        if(cooldown>0){hint(player,"quiet");return InteractionResult.CONSUME;}
        if(partner!=null && !partner.equals(player.getUUID())){hint(player,"busy");return InteractionResult.CONSUME;}
        if(stack.isEmpty()){
            if(partner==null){
                partner=player.getUUID();
                left=LISTEN+WINDOW;
                entityData.set(MODE,STAND);
                getNavigation().stop();
                setDeltaMovement(0,getDeltaMovement().y,0);
            }
            hint(player,left>WINDOW?"listen":"offer");
        }else if(partner==null)hint(player,"greet");
        else if(left>WINDOW)hint(player,"listen");
        else{
            var crystal=new ItemStack(Wildlife.get(DROP));
            // A single shard frees its own slot, even if the rest of the pack is full.
            if (!player.hasInfiniteMaterials() && stack.getCount()==1) {
                player.setItemInHand(hand,crystal);
            } else {
                var bag=player.getInventory();
                if ((bag.getFreeSlot()<0 && bag.getSlotWithRemainingSpace(crystal)<0) || !bag.add(crystal)) {
                    hint(player,"full");
                    return InteractionResult.CONSUME;
                }
                stack.consume(1,player);
            }
            rest(REST_TICKS);
            plume(w);
            Wildlife.award(player,"quiet_reply");
            hint(player,"received");
        }
        return InteractionResult.CONSUME;
    }
    static final class SignalCrystal extends Item {
        SignalCrystal(){super(new Item.Properties());}
        static int read(Level w,BlockPos p){return w.getBestNeighborSignal(p);}
        @Override public InteractionResult useOn(UseOnContext ctx){
            var w=ctx.getLevel();
            var player=ctx.getPlayer();
            var p=ctx.getClickedPos();
            if(player==null || player.isSpectator() || !w.mayInteract(player,p) || !w.hasChunksAt(p.offset(-2,0,-2),p.offset(2,0,2)))
                return InteractionResult.FAIL;
            if(!w.isClientSide)player.displayClientMessage(
                    Component.translatable("message.miststar.whisperer.strength",read(w,p)),true);
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
