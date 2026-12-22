package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** A short-lived recording on the far side of a rift. No local body or transfer of control. */
final class ImitationVessel extends FlyingMob {
    static final String ID="imitation_vessel", DROP="imitation_duet";
    static final float WIDTH=1.8125f, HEIGHT=1.9375f;
    static final int QUIET=0, SURF=1, SWEEP=2, LIFE=3600;
    static DeferredHolder<EntityType<?>, EntityType<ImitationVessel>> TYPE;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(ImitationVessel.class,EntityDataSerializers.INT);
    private int remaining=LIFE, study=-1, timeout, matched, pause;
    private UUID reader;
    private boolean taken;
    static void register() {
        TYPE=Wildlife.animal(ID,ImitationVessel::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.01).add(Attributes.KNOCKBACK_RESISTANCE,1));
        Wildlife.item(DROP,Duet::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if (event.getEntity() instanceof ImitationVessel v && (!CanopyFanbackGiant.allowed(event.getSpawnType())
                    || !room(v.level(),v.getBoundingBox(),v))) event.setSpawnCancelled(true);
        });
    }
    ImitationVessel(EntityType<? extends ImitationVessel> type,Level w) {super(type,w);setNoGravity(true);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {super.defineSynchedData(b);b.define(MODE,QUIET);}
    static boolean room(LevelReader w,AABB bounds,Entity self) {
        return ShimmerMoteColony.air(w,bounds,self) && (!(w instanceof Level l) ||
                l.getEntities(self,bounds,e->e instanceof LivingEntity && e.isAlive() && !e.isSpectator()).isEmpty());
    }
    static boolean habitat(EntityType<ImitationVessel> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(why) && room(w,type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {return super.checkSpawnObstruction(w) && room(w,getBoundingBox(),this);}
    @Override protected int decreaseAirSupply(int air){return air;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isPushedByFluid(){return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean removeWhenFarAway(double d){return false;}
    @Override protected MovementEmission getMovementEmission(){return MovementEmission.NONE;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<48*48;}
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect){return false;}
    @Override protected boolean shouldDropLoot(){return !taken && super.shouldDropLoot();}
    @Override public void travel(Vec3 input){setDeltaMovement(Vec3.ZERO);}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("DuetTaken",taken);
        tag.putInt("PlaybackTime",remaining);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        taken=tag.getBoolean("DuetTaken");
        int max=taken?60:LIFE;
        remaining=tag.contains("PlaybackTime")?Math.clamp(tag.getInt("PlaybackTime"),1,max):max;
        release();
    }
    boolean recorded(){return taken;}
    int mode(){return study<0?entityData.get(MODE):study;}
    void preview(int form){if(!isAddedToLevel())study=Math.clamp(form,0,2);}
    boolean studying(){return study>=0;}
    private void release() {
        reader=null;
        timeout=matched=pause=0;
        entityData.set(MODE,QUIET);
    }
    private static Component msg(String s,Object... args) {
        return Component.translatable("message.miststar.imitation_vessel."+s,args);
    }
    private boolean valid(Player p) {
        return p!=null && p.level()==level() && p.isAlive() && !p.isRemoved() && !p.isSpectator()
                && p.distanceToSqr(this)<=16 && p.hasLineOfSight(this);
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && !studying() && isAlive()) advance();
    }
    void advance() {
        if (--remaining<=0) {release();discard();return;}
        if (reader==null) return;
        if (pause>0) pause--;
        var player=level().getPlayerByUUID(reader);
        if (--timeout<=0 || !valid(player)) release();
        else if (timeout%60==0 && player instanceof ServerPlayer p) cue(p);
    }
    private void cue(ServerPlayer p) {
        boolean voice=mode()==SURF;
        p.playNotifySound(voice?SoundEvents.PLAYER_SPLASH:SoundEvents.GRASS_STEP,SoundSource.NEUTRAL,.55f,voice?.72f:1.06f);
        p.displayClientMessage(msg(voice?"surf":"sweep",matched+1),true);
    }
    private void play(ServerPlayer p,int part) {
        entityData.set(MODE,part);
        timeout=300;
        pause=6;
        cue(p);
    }
    // The renderer faces each observer. Intersect the sight line with that viewer's front surface,
    // not the near wall of the selection box, so a player standing on the shore can select the feet.
    int target(Player p) {
        var eye=p.getEyePosition();
        var ray=p.getLookAngle();
        var offset=position().subtract(eye);
        double dist=offset.horizontalDistance(),along=offset.x*ray.x+offset.z*ray.z;
        if (dist<.95*getScale() || along<=0) return QUIET;
        double t=dist*(dist-.30*getScale())/along;
        if (t>4.75) return QUIET;
        var point=eye.add(ray.scale(t));
        var delta=point.subtract(position()).scale(1/getScale());
        if (delta.horizontalDistance()>.65 || level().clip(new ClipContext(eye,point,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS) return QUIET;
        return delta.y>1.08 && delta.y<=HEIGHT?SURF:delta.y>-.06 && delta.y<.82?SWEEP:QUIET;
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !isAlive() || !player.getMainHandItem().isEmpty() || !valid(player))
            return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (taken) p.displayClientMessage(msg("closed"),true);
        else if (reader==null) {
            reader=p.getUUID();
            play(p,random.nextBoolean()?SURF:SWEEP);
        } else if (!reader.equals(p.getUUID())) p.displayClientMessage(msg("busy"),true);
        else if (pause==0) {
            if (target(p)!=mode()) p.displayClientMessage(msg("aim"),true);
            else if (++matched==1) play(p,3-mode());
            else {
                taken=true;
                remaining=60;
                release();
                Survey.inventory(p);
                p.setItemInHand(hand,new ItemStack(Wildlife.get(DROP)));
                Survey.inventory(p);
                Wildlife.award(p,"two_sounds");
                p.displayClientMessage(msg("copied"),true);
            }
        }
        return InteractionResult.CONSUME;
    }

    /** Sample one of the 25 vanilla pitch settings, then report the forward clicks to match.
     * Sneak bypasses normal tuning; no note block update or redstone event is issued here. */
    static final class Duet extends Item {
        private static final String KEY="DuetPitch";
        Duet(){super(new Item.Properties().stacksTo(1));}
        static int saved(ItemStack stack) {
            var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            int n=data.getInt(KEY);
            return data.contains(KEY,3) && n>=0 && n<25?n:-1;
        }
        static int clicks(int reference,int here){return Math.floorMod(reference-here,25);}
        static void tone(ServerPlayer p,int key){
            p.playNotifySound(SoundEvents.NOTE_BLOCK_HARP.value(),SoundSource.PLAYERS,.7f,(float)Math.pow(2,(key-12)/12.0));
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag) {
            int n=saved(stack);
            lines.add(n<0?msg("sample"):msg("pitch",n));
        }
        @Override public InteractionResult useOn(UseOnContext c) {
            var world=c.getLevel();
            var pos=c.getClickedPos();
            if (!c.isSecondaryUseActive()) return InteractionResult.PASS;
            if (!world.hasChunkAt(pos) || !world.getBlockState(pos).is(Blocks.NOTE_BLOCK))
                return InteractionResult.sidedSuccess(world.isClientSide);
            if (c.getPlayer() instanceof ServerPlayer p && !p.isSpectator()) {
                int here=world.getBlockState(pos).getValue(NoteBlock.NOTE);
                var stack=c.getItemInHand();
                int ref=saved(stack);
                if (ref<0) {
                    CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putInt(KEY,here));
                    p.displayClientMessage(msg("pitch",here),true);
                } else p.displayClientMessage(msg("compare",here,ref,clicks(ref,here)),true);
                tone(p,here);
            }
            return InteractionResult.sidedSuccess(world.isClientSide);
        }
        @Override public InteractionResultHolder<ItemStack> use(Level world,Player user,InteractionHand hand) {
            var stack=user.getItemInHand(hand);
            if (user instanceof ServerPlayer p && !p.isSpectator() && !p.getCooldowns().isOnCooldown(this)) {
                int n=saved(stack);
                if (n<0) p.displayClientMessage(msg("sample"),true);
                else if (p.isShiftKeyDown()) {
                    var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
                    data.remove(KEY);
                    if (data.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
                    else stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
                    p.displayClientMessage(msg("reset"),true);
                } else {
                    tone(p,n);
                    p.displayClientMessage(msg("pitch",n),true);
                }
                p.getCooldowns().addCooldown(this,8);
            }
            return InteractionResultHolder.sidedSuccess(stack,world.isClientSide);
        }
    }
}
