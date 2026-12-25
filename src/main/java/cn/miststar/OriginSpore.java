package cn.miststar;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class OriginSpore extends FlyingMob implements Specimen.Animated {
    static final String ID="origin_spore_drifting_cloud", DROP="origin_spore_filament";
    static final int LOOSE=0,TANGLED=1,COMBED=2,THIN=3;
    static final float WIDTH=.91f,HEIGHT=.64f;
    static final int MIN_SECONDS=18*60, MAX_SECONDS=30*60;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(OriginSpore.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Direction> FACE=SynchedEntityData.defineId(OriginSpore.class,EntityDataSerializers.DIRECTION);
    static DeferredHolder<EntityType<?>, EntityType<OriginSpore>> TYPE;
    private Vec3 origin;
    private BlockPos support;
    private int timer,recover,turn;
    private float spread,lastSpread,tangle,lastTangle;
    private Vec3 drift=Vec3.ZERO;
    static void register(){
        TYPE=Wildlife.animal(ID,OriginSpore::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.15));
        Wildlife.item(DROP,()->new Item(new Item.Properties()){
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
                lines.add(Component.translatable("tooltip.miststar.origin_spore_filament").withStyle(ChatFormatting.AQUA));
            }
        });
    }
    OriginSpore(EntityType<? extends OriginSpore> type,Level w){super(type,w);setNoGravity(true);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(MODE,LOOSE);b.define(FACE,Direction.SOUTH);
    }
    @Override public boolean isPushable(){return false;}
    @Override public boolean canBeLeashed(){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<48*48;}
    @Override protected MovementEmission getMovementEmission(){return MovementEmission.NONE;}
    static boolean habitat(EntityType<OriginSpore> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION &&
                ShimmerMoteColony.air(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,reason,blockPosition(),random);
    }
    int mode(){return entityData.get(MODE);}
    Direction face(){return entityData.get(FACE);}
    float comb(float t){return Mth.lerp(t,lastSpread,spread);}
    float knot(float t){return Mth.lerp(t,lastTangle,tangle);}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(MODE,form);
        lastSpread=spread=form==COMBED?1:0;
        lastTangle=tangle=form==TANGLED?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/72)%3;
        entityData.set(MODE,form);
        lastSpread=spread;spread=Specimen.approach(spread,form==COMBED?1:0,.1f);
        lastTangle=tangle;tangle=Specimen.approach(tangle,form==TANGLED?1:0,.1f);
    }
    @Override public void tick(){
        super.tick();
        lastSpread=spread;lastTangle=tangle;
        spread=Mth.clamp(spread+(mode()==COMBED?.11f:-.09f),0,1);
        tangle=Mth.clamp(tangle+(mode()==TANGLED?.105f:-.12f),0,1);
    }
    private void release(int state,int time){
        support=null;timer=time;turn=0;
        entityData.set(MODE,state);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(isAlive() && level() instanceof ServerLevel){
            release(recover>0?THIN:LOOSE,0);
            var from=source.getSourcePosition();
            drift=from==null?new Vec3(0,.027,0):position().subtract(from).normalize().scale(.04);
            turn=18;
        }
        return true;
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        if(!isAlive() || p.level()!=level() || p.isSpectator() || mode()==THIN || isNoAi() || !p.hasLineOfSight(this)
                || distanceToSqr(p)>20.25)return super.mobInteract(p,hand);
        var stack=p.getItemInHand(hand);
        if(stack.isEmpty() && mode()!=COMBED){
            if(!level().isClientSide){
                if(mode()==TANGLED && validAnchor())Wildlife.award(p,"a_thread_adrift");
                release(COMBED,160);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if(stack.is(Items.SHEARS) && mode()==COMBED){
            if(level() instanceof ServerLevel w){
                if(!p.hasInfiniteMaterials()){
                    if(!w.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT) || spawnAtLocation(Wildlife.get(DROP))==null)
                        return InteractionResult.FAIL;
                    stack.hurtAndBreak(1,p,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
                }
                playSound(SoundEvents.SHEEP_SHEAR,.54f,1.26f);
                recover=20*Mth.nextInt(random,MIN_SECONDS,MAX_SECONDS);
                release(THIN,0);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(p,hand);
    }
    private Vec3 anchorPoint(BlockPos wall,Direction toward){
        return Vec3.atCenterOf(wall).relative(toward.getOpposite(),.5+getBbWidth()*.5).add(0,-getBbHeight()*.5,0);
    }
    private boolean solid(BlockPos wall,Direction toward){
        var w=level();
        return w.hasChunkAt(wall) && w.getWorldBorder().isWithinBounds(wall)
                && w.getBlockState(wall).isCollisionShapeFullBlock(w,wall)
                && w.getBlockState(wall).isFaceSturdy(w,wall,toward.getOpposite());
    }
    private boolean validAnchor(){
        return support!=null && solid(support,face()) && distanceToSqr(anchorPoint(support,face()))<.00001;
    }
    private boolean clear(ServerLevel w,Vec3 step){
        var next=position().add(step);
        return ShimmerMoteColony.air(w,getBoundingBox().expandTowards(step),this)
                && (w.dimension()!=Cocoon.KEY || Cocoon.island(Mth.floor(next.x),Mth.floor(next.z))
                && next.y>=Cocoon.surface(Mth.floor(next.x),Mth.floor(next.z)));
    }
    boolean snag(ServerLevel w,Direction toward){
        if(!toward.getAxis().isHorizontal() || mode()!=LOOSE || turn>0 && hurtTime>0)return false;
        var wall=BlockPos.containing(getBoundingBox().getCenter().relative(toward,.16+.5*getBbWidth()));
        if(!solid(wall,toward))return false;
        var delta=anchorPoint(wall,toward).subtract(position());
        if(delta.lengthSqr()>.13 || !clear(w,delta))return false;
        move(MoverType.SELF,delta);
        if(distanceToSqr(anchorPoint(wall,toward))>.00001)return false;
        support=wall;timer=260;entityData.set(FACE,toward);entityData.set(MODE,TANGLED);
        return true;
    }
    void starlight(ServerLevel w){
        if(recover>0 && w.dimension()==Cocoon.KEY && w.canSeeSky(blockPosition()) && (recover=Math.max(0,recover-20))==0)
            release(LOOSE,0);
    }
    @Override public void travel(Vec3 input){
        setDeltaMovement(Vec3.ZERO);
        if(!isEffectiveAi() || !isAlive() || isPassenger() || !(level() instanceof ServerLevel w))return;
        if(mode()==TANGLED){
            if(--timer>0 && validAnchor())return;
            release(LOOSE,0);turn=32;drift=Vec3.atLowerCornerOf(face().getOpposite().getNormal()).scale(.027);
        }
        if(mode()==COMBED){
            if(--timer>0)return;
            release(LOOSE,0);
        }
        if(recover>0 && tickCount%20==0)starlight(w);
        if(origin==null || distanceToSqr(origin)>49)origin=position();
        if(--turn<=0){
            double angle=random.nextDouble()*Math.PI*2;
            var target=origin.add(Math.cos(angle)*2.8,.65+random.nextDouble()*1.25,Math.sin(angle)*2.8);
            drift=target.subtract(position()).normalize().scale(.023);
            turn=42+random.nextInt(46);
        }
        if(mode()==LOOSE && tickCount%8==0){
            for(var d:Direction.Plane.HORIZONTAL)if(snag(w,d))return;
        }
        if(!clear(w,drift)){
            var face=Direction.getNearest(drift.x,0,drift.z);
            if(!snag(w,face))turn=0;
            return;
        }
        move(MoverType.SELF,drift);
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("RemainingLight",recover);t.putInt("PoseTicks",timer);
        t.putInt("Weave",mode());t.putInt("WallFace",face().get3DDataValue());
        if(support!=null)t.putLong("Wall",support.asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        recover=Mth.clamp(t.getInt("RemainingLight"),0,20*MAX_SECONDS);timer=Mth.clamp(t.getInt("PoseTicks"),0,260);
        var side=Direction.from3DDataValue(t.getInt("WallFace"));
        entityData.set(FACE,side.getAxis().isHorizontal()?side:Direction.SOUTH);
        support=t.contains("Wall")?BlockPos.of(t.getLong("Wall")):null;
        int state=t.getInt("Weave");
        entityData.set(MODE,recover>0?THIN:state==COMBED?COMBED:state==TANGLED && support!=null?TANGLED:LOOSE);
        turn=0;origin=null;
    }
}
