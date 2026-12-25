package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Chapter 389 describes this civilisation and several of its ordinary members. */
final class StarElf extends PathfinderMob {
    static final String ID="star_elf",DROP="star_elf_palette";
    static final float WIDTH=.9375f,HEIGHT=1.9375f;
    static final int TIMEOUT=400,CONTRAST=60;
    static DeferredHolder<EntityType<?>, EntityType<StarElf>> TYPE;
    private static final EntityDataAccessor<Integer> PAINT=SynchedEntityData.defineId(StarElf.class,EntityDataSerializers.INT);
    private UUID guest;
    private DyeColor first,second;
    private int rest,wave,time,study=-1;
    private boolean given;
    private Vec3 away=Vec3.ZERO;
    static void register() {
        TYPE=Wildlife.animal(ID,StarElf::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,16).add(Attributes.MOVEMENT_SPEED,.20));
        Wildlife.item(DROP,Palette::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if(event.getEntity() instanceof StarElf e && (!CanopyFanbackGiant.allowed(event.getSpawnType())
                    || !space(e.level(),e.getBoundingBox(),e)))event.setSpawnCancelled(true);
        });
    }
    StarElf(EntityType<? extends StarElf> type,Level level){super(type,level);setPersistenceRequired();}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PAINT,0);
    }
    static boolean space(LevelReader w,AABB box,Entity e) {
        if(!ShimmerMoteColony.air(w,box,e))return false;
        var low=BlockPos.containing(box.minX,box.minY-.03,box.minZ);
        var high=BlockPos.containing(Math.nextDown(box.maxX),box.minY-.03,Math.nextDown(box.maxZ));
        for(var q:BlockPos.betweenClosed(low,high))
            if(w.isOutsideBuildHeight(q) || !w.getBlockState(q).isFaceSturdy(w,q,Direction.UP)
                || w instanceof Level world && world.dimension()==Cocoon.KEY && !Cocoon.island(q.getX(),q.getZ()))return false;
        return !(w instanceof Level level) || level.getEntitiesOfClass(LivingEntity.class,box,a->a!=e && a.isAlive() && !a.isSpectator()).isEmpty();
    }
    static boolean habitat(EntityType<StarElf> type,ServerLevelAccessor w,MobSpawnType r,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(r) && space(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType r) {
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,r,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){return space(w,getBoundingBox(),this);}
    @Override public boolean canBeLeashed(){return false;}
    @Override protected boolean shouldDropLoot(){return !given && super.shouldDropLoot();}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("PaletteGiven",given);
        tag.putInt("StarElfRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        given=tag.getBoolean("PaletteGiven");
        rest=Math.clamp(tag.getInt("StarElfRest"),0,52);
        away=Vec3.ZERO;
        wave=0;
        reset();
    }
    void preview(int f){if(!isAddedToLevel())study=f;}
    boolean serving(Player p){return p.getUUID().equals(guest);}
    private void pose(int k) {
        int a=first==null?0:first.ordinal()+1,b=second==null?0:second.ordinal()+1;
        entityData.set(PAINT,k|(a<<4)|(b<<9));
    }
    int poseId(){return study>=0?study:entityData.get(PAINT)&15;}
    int beat(float part) {
        int k=poseId();
        if(study>=0)return Math.floorMod(tickCount/3,12);
        if(k==4 || k==7)return Math.floorMod(Math.round(walkAnimation.position(part)*6),12);
        return (tickCount/4)%12;
    }
    private static final DyeColor[] DYES=DyeColor.values();
    int paint(boolean right) {
        int fallback=right?0xfff7bb4f:0xff784a85;
        if(study>=0)return study>=(right?2:1) && study<=2?(right?DyeColor.BLUE:DyeColor.YELLOW).getTextureDiffuseColor():fallback;
        int code=(entityData.get(PAINT)>>(right?9:4))&31;
        return code==0?fallback:DYES[code-1].getTextureDiffuseColor();
    }
    private void reset() {
        guest=null;
        time=0;
        first=second=null;
        pose(given?8:0);
    }
    static int brightness(int rgb) {
        return (54*(rgb>>16&255)+183*(rgb>>8&255)+19*(rgb&255)+128)>>8;
    }
    static boolean pair(DyeColor a,DyeColor b) {
        return Math.abs(brightness(a.getTextureDiffuseColor())-brightness(b.getTextureDiffuseColor()))>=CONTRAST;
    }
    private static Component text(String k,Object...args){return Component.translatable("message.miststar.star_elf."+k,args);}
    private static void tell(Player p,String k,Object...args){p.displayClientMessage(text(k,args),true);}
    private void turn(Vec3 delta) {
        if(delta.horizontalDistanceSqr()<.00001)return;
        setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    private boolean contact(Player p) {
        return p!=null && p.level()==level() && !p.isRemoved() && p.isAlive() && !p.isSpectator()
                && !isPassenger() && !isNoAi() && isAlive() && !isRemoved() && onGround() && distanceToSqr(p)<=25
                && p.hasLineOfSight(this) && space(level(),getBoundingBox(),this);
    }
    private void chime(float pitch) {
        if(level().dimension()!=Transit.MOONS.get("to_ice"))playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.33f,pitch);
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if(!held.isEmpty() && !(held.getItem() instanceof DyeItem))return super.mobInteract(player,hand);
        if(!(player instanceof ServerPlayer p))return InteractionResult.SUCCESS;
        if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.CONSUME;
        if(rest>0 || guest!=null && !serving(p)){tell(p,"busy");return InteractionResult.CONSUME;}
        if(given){tell(p,"done");return InteractionResult.CONSUME;}
        if(!contact(p)){tell(p,"clear");return InteractionResult.CONSUME;}
        turn(p.position().subtract(position()));
        if(second!=null) {
            if(!held.isEmpty())tell(p,"take");
            else {
                given=true;
                reset();
                wave=34;
                pose(3);
                Survey.inventory(p);
                p.setItemInHand(hand,new ItemStack(Wildlife.get(DROP)));
                Survey.inventory(p);
                Wildlife.award(p,"two_tone_gateway");
                chime(1.42f);
                tell(p,"gift");
            }
            return InteractionResult.CONSUME;
        }
        if(held.getItem() instanceof DyeItem dye) {
            var hue=dye.getDyeColor();
            if(first==null) {
                guest=p.getUUID();
                first=hue;
                time=TIMEOUT;
                pose(1);
                chime(.86f);
            } else if(pair(first,hue)) {
                second=hue;
                time=TIMEOUT;
                pose(2);
                chime(1.13f);
            }
        }
        if(first==null)tell(p,"intro");
        else if(second==null)tell(p,brightness(first.getTextureDiffuseColor())>=128?"darker":"lighter",DyeItem.byColor(first).getDescription());
        else tell(p,"take");
        return InteractionResult.CONSUME;
    }
    private void step(Vec3 delta,double speed,boolean retreat) {
        Vec3 line=delta.multiply(1,0,1).normalize();
        if(line.horizontalDistanceSqr()<.1 || !space(level(),getBoundingBox().expandTowards(line.scale(speed*3)),this)) {
            pose(retreat?(given?6:5):given?8:0);
            return;
        }
        turn(line);
        setDeltaMovement(line.scale(speed).add(0,getDeltaMovement().y,0));
        pose(given?7:4);
    }
    void visit(ServerLevel w) {
        if(!onGround() || isPassenger()) {reset();return;}
        if(rest>0) {
            if(--rest>30)step(away,.075,true);
            else pose(given?6:5);
            return;
        }
        if(wave>0){--wave;pose(3);return;}
        if(guest!=null) {
            if(w.getPlayerByUUID(guest) instanceof ServerPlayer p && contact(p) && --time>0) {
                turn(p.position().subtract(position()));
                return;
            }
            if(w.getPlayerByUUID(guest) instanceof ServerPlayer p)tell(p,"stop");
            reset();
            return;
        }
        pose(given?8:0);
        if(Math.floorMod(tickCount+getId(),60)>=22)return;
        var p=w.getNearestPlayer(getX(),getY(),getZ(),5.5,false);
        if(p==null || p.isSpectator() || !hasLineOfSight(p))return;
        Vec3 to=p.position().subtract(position());
        if(!given && to.horizontalDistanceSqr()>6.25)step(to,.041,false);
        else turn(to);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        visit((ServerLevel)level());
    }
    @Override public boolean hurt(DamageSource cause,float amount) {
        boolean hit=super.hurt(cause,amount);
        if(hit && isAlive() && !level().isClientSide) {
            reset();
            rest=52;
            wave=0;
            var from=cause.getSourcePosition();
            away=from==null?getLookAngle().scale(-1):position().subtract(from);
            pose(given?6:5);
        }
        return hit;
    }
    static final class Palette extends Item {
        Palette(){super(new Item.Properties().stacksTo(1));}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag flag) {
            lines.add(text("hint"));
        }
        static DyeColor nearest(MapColor base) {
            if(base==MapColor.NONE)return null;
            int score=Integer.MAX_VALUE;
            DyeColor best=null;
            for(var dye:DYES) {
                int a=base.col,b=dye.getMapColor().col;
                int r=(a>>16&255)-(b>>16&255),g=(a>>8&255)-(b>>8&255),v=(a&255)-(b&255);
                int distance=2*r*r+4*g*g+v*v;
                if(distance<score){score=distance;best=dye;}
            }
            return best;
        }
        @Override public InteractionResult useOn(UseOnContext c) {
            if(c.getPlayer()==null || c.getPlayer().isSpectator())return InteractionResult.PASS;
            if(c.getLevel() instanceof ServerLevel w && c.getPlayer() instanceof ServerPlayer p) {
                var pos=c.getClickedPos();
                if(!w.hasChunkAt(pos) || !w.getWorldBorder().isWithinBounds(pos)
                        || !p.isAlive() || p.isRemoved() || !p.canInteractWithBlock(pos,0) || !w.mayInteract(p,pos))
                    return InteractionResult.FAIL;
                var eye=p.getEyePosition();
                var end=eye.add(p.getLookAngle().scale(Math.min(6,p.blockInteractionRange())));
                if(!CanopyFanbackGiant.loaded(w,new AABB(eye,end).inflate(.005)))return InteractionResult.FAIL;
                var hit=w.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
                if(hit.getType()!=HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos))return InteractionResult.FAIL;
                var dye=nearest(w.getBlockState(pos).getMapColor(w,pos));
                if(dye==null)tell(p,"no_color");
                else tell(p,"match",DyeItem.byColor(dye).getDescription());
            }
            return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
        }
    }
}
