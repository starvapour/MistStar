package cn.miststar;

import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

final class HollowVine extends Block implements HarvestTempo.Growth {
    static final String ID="hollow_vine_flower", LEAF=ID+"_leaf", FRUIT=ID+"_fruit", SAP=LEAF+"_sap";
    static final int[][] CELLS=HollowVineLayout.CELLS;
    static final int CROWN=CELLS.length-1;
    static final IntegerProperty PART=IntegerProperty.create("part",0,CROWN);
    static final BooleanProperty SPENT=BooleanProperty.create("spent");
    static final ResourceLocation HOME=ResourceLocation.parse("miststar:gulong_rainforest");
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,HollowVine::new));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
        Wildlife.item(LEAF,()->new Item(new Item.Properties()));
        Wildlife.item(FRUIT,()->new Dressing(1));
        Wildlife.item(SAP,()->new Dressing(4));
    }
    HollowVine() {
        super(Properties.of().strength(.5f).noCollission().noOcclusion().sound(SoundType.GRASS));
        registerDefaultState(defaultBlockState().setValue(PART,0).setValue(SPENT,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(PART,SPENT); }
    private static BlockPos root(BlockPos p,int i) {
        var c=CELLS[i];
        return p.offset(-c[0],-c[1],-c[2]);
    }
    static void structure(BlockPos base,boolean cut,BiConsumer<BlockPos,BlockState> put) {
        var s=Shore.block(ID).defaultBlockState();
        for (int i=0;i<CELLS.length;i++) {
            var c=CELLS[i];
            put.accept(base.offset(c[0],c[1],c[2]),s.setValue(PART,i).setValue(SPENT,cut && (leaf(i) || i==CROWN-1)));
        }
    }
    static boolean leaf(int i) { return i>=1 && i<=4; }
    static boolean ground(LevelReader w,BlockPos p) {
        var s=w.getBlockState(p.below());
        return s.is(BlockTags.DIRT) && s.isFaceSturdy(w,p.below(),Direction.UP);
    }
    static boolean plant(LevelAccessor w,BlockPos p,ServerPlayer player) {
        if (!ground(w,p) || w.isOutsideBuildHeight(p.above(5))) return false;
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
            var q=p.offset(x,0,z);
            if (player!=null && !w.hasChunkAt(q)) return false;
            if (player==null && (!(w instanceof WorldGenLevel gen) || !gen.ensureCanWrite(q) || !w.getBiome(q).is(HOME))) return false;
            if (!ground(w,q)) return false;
            for (int y=0;y<6;y++) {
                var pos=q.above(y);
                if (!w.isEmptyBlock(pos) || player!=null && !player.serverLevel().mayInteract(player,pos)) return false;
            }
        }
        if (player==null) {
            // Local clearing only. Never remove living trees to make room.
            for (int x=-4;x<=4;x++) for (int z=-4;z<=4;z++) {
                var q=p.offset(x,0,z);
                if (x*x+z*z>16) continue;
                for (int y=0;y<=5;y+=2) {
                    var s=w.getBlockState(q.above(y));
                    if (s.is(Shore.block(ID)) || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES)) return false;
                }
            }
        }
        structure(p,false,(pos,state)->w.setBlock(pos,state,UPDATE_CLIENTS));
        w.scheduleTick(p.above(5),Shore.block(ID),20);
        return true;
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext context) {
        int k=s.getValue(PART);
        var c=CELLS[k];
        if (leaf(k)) return box(c[3],0,c[5],c[6],9,c[8]);
        if (k==CROWN) return box(5,0,5,11,3,11);
        return box(c[3],c[4],c[5],c[6],c[7],c[8]);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        int i=s.getValue(PART);
        if (i==0) return ground(w,p);
        var r=w.getBlockState(root(p,i));
        return r.is(this) && r.getValue(PART)==0 && (!leaf(i) || ground(w,p));
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    @Override protected void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving) {
        super.onRemove(s,w,p,next,moving);
        if (w.isClientSide || next.is(this)) return;
        int i=s.getValue(PART);
        if (i!=0) {
            var base=root(p,i);
            var r=w.getBlockState(base);
            if (r.is(this) && r.getValue(PART)==0) w.removeBlock(base,false);
            return;
        }
        structure(p,false,(q,part)->{
            if (q.equals(p)) return;
            var here=w.getBlockState(q);
            if (here.is(this) && here.getValue(PART).equals(part.getValue(PART))) w.removeBlock(q,false);
        });
    }
    @Override public void playerDestroy(Level w,Player player,BlockPos p,BlockState s,
            net.minecraft.world.level.block.entity.BlockEntity entity,ItemStack tool) {
        super.playerDestroy(w,player,p,s,entity,tool);
        if (w instanceof ServerLevel server) plume(server,root(p,s.getValue(PART)),3);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState s,Level w,BlockPos p,Player player,
                                                       InteractionHand hand,BlockHitResult hit) {
        int k=s.getValue(PART);
        if (!held.is(Items.SHEARS) || !leaf(k) && k!=CROWN-1)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (s.getValue(SPENT)) {
            HarvestTempo.waiting(w,p,this,player,leaf(k)?"message.miststar.harvest.plant.leaf":"message.miststar.harvest.plant.fruit");
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p)) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel server && w.getBlockState(p)==s && w.setBlock(p,s.setValue(SPENT,true),UPDATE_CLIENTS)) {
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
            held.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(leaf(k)?LEAF:FRUIT)));
            plume(server,root(p,k),leaf(k)?1:2);
            if (leaf(k)) Wildlife.award(player,"small_snip");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (!s.canSurvive(w,p)) return false;
        if (stage==2) w.setBlock(p,s.setValue(SPENT,false),UPDATE_CLIENTS);
        return true;
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if (s.getValue(PART)!=CROWN) return;
        if (!s.canSurvive(w,p)) { w.removeBlock(p,false); return; }
        boolean active=Math.floorMod(w.getDayTime()+p.asLong(),96000L)<4000;
        plume(w,p.below(5),active?2:0);
        w.scheduleTick(p,this,active?20:60);
    }
    static void plume(ServerLevel w,BlockPos p,int mode) {
        var origin=Vec3.atBottomCenterOf(p.above(5)).add(0,.15,0);
        int radius=switch(mode) { case 0 -> 3; case 1 -> 5; case 2 -> 9; default -> 14; };
        w.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,origin.x,origin.y,origin.z,mode==0?1:3*mode,.035,.09,.035,.005);
        if (mode>=2) w.sendParticles(ParticleTypes.CLOUD,origin.x,origin.y-2,origin.z,mode*12,mode,1.4,mode,.025);
        if (w.getDifficulty()==Difficulty.PEACEFUL) return;
        var center=p.getCenter().add(0,1,0);
        Mob first=null;
        int count=0;
        for (var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(p).inflate(radius,6,radius))) {
            if (!e.isAlive() || e.isSpectator() || e.distanceToSqr(center)>radius*radius) continue;
            if (w.clip(new ClipContext(origin,e.getEyePosition(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e)).getType()!=HitResult.Type.MISS) continue;
            if (e instanceof Player player) {
                if (!player.isCreative() && mode!=0) player.addEffect(new MobEffectInstance(MobEffects.CONFUSION,50+mode*25));
            } else if (mode>=2 && count<6 && e instanceof Mob m && !(m instanceof TamableAnimal)
                    && !m.isPassenger() && !m.isVehicle() && !m.hasCustomName() && m.getType().getCategory()==MobCategory.CREATURE
                    && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getNamespace().equals("miststar")) {
                count++;
                if (first==null) { first=m; continue; }
                if (first.hasLineOfSight(m) && !first.isAlliedTo(m)) {
                    first.getNavigation().moveTo(m,1.05);
                    m.getNavigation().moveTo(first,1.05);
                    if (first.distanceToSqr(m)<4 && first.getAttribute(Attributes.ATTACK_DAMAGE)!=null) first.doHurtTarget(m);
                }
                first=null;
            }
        }
    }
    private static final class Dressing extends Item {
        private final int amount;
        Dressing(int amount) { super(new Item.Properties()); this.amount=amount; }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if (player.isSpectator() || player.getHealth()>=player.getMaxHealth()) return InteractionResultHolder.pass(stack);
            if (!w.isClientSide) {
                player.heal(amount);
                stack.consume(1,player);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
