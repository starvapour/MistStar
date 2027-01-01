package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;

/** 第849章。寻氧的是海洋动物，活菌落铺在水面。 */
public final class WatermoonMat extends Block implements HarvestTempo.Growth {
    static final String ID="watermoon_surface_mat";
    static final IntegerProperty GROWTH=IntegerProperty.create("growth",0,2);
    static final int ACTIVE=2,DEPTH=3;

    static void register(){
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,WatermoonMat::new));
        NeoForge.EVENT_BUS.addListener(WatermoonMat::breathe);
    }

    WatermoonMat(){
        super(Properties.of().strength(.08f).noCollission().noOcclusion().randomTicks()
                .sound(SoundType.WET_GRASS).pushReaction(PushReaction.DESTROY));
        registerDefaultState(defaultBlockState().setValue(GROWTH,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(GROWTH);}
    static BlockState film(int stage){return Shore.block(ID).defaultBlockState().setValue(GROWTH,stage);}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx){
        return s.getValue(GROWTH)==0?box(2,0,2,14,1,14):box(0,0,0,16,2,16);
    }
    private static boolean still(BlockState s){
        return s.is(Blocks.WATER) && s.getFluidState().isSource();
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p){
        return !(w instanceof Level level && level.dimension()==Cocoon.KEY) && still(w.getBlockState(p.below()));
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        var p=ctx.getClickedPos();
        var w=ctx.getLevel();
        return w.isEmptyBlock(p) && defaultBlockState().canSurvive(w,p)?defaultBlockState():null;
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState neighbor,LevelAccessor w,BlockPos p,BlockPos q){
        return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    @Override protected boolean isRandomlyTicking(BlockState s){return s.getValue(GROWTH)<ACTIVE;}
    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,net.minecraft.world.entity.LivingEntity placer,ItemStack stack) {
        super.setPlacedBy(w,p,s,placer,stack);
        if (w instanceof ServerLevel server) HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (!s.canSurvive(w,p)) return false;
        if (stage>s.getValue(GROWTH)) w.setBlock(p,s.setValue(GROWTH,stage),UPDATE_CLIENTS);
        return true;
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r){
        int stage=s.getValue(GROWTH);
        if(stage<ACTIVE && w.getBlockState(p).equals(s) && s.canSurvive(w,p) && !HarvestTempo.growing(w,p,this))
            w.setBlock(p,film(stage+1),UPDATE_CLIENTS);
    }
    @Override public void animateTick(BlockState s,Level w,BlockPos p,RandomSource r){
        if(s.getValue(GROWTH)!=ACTIVE || r.nextInt(6)!=0)return;
        w.addParticle(ParticleTypes.BUBBLE,p.getX()+.2+r.nextDouble()*.6,p.getY()-.86,p.getZ()+.2+r.nextDouble()*.6,0,.028,0);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                         InteractionHand hand,BlockHitResult hit){
        if(!stack.is(Items.SHEARS))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(s.getValue(GROWTH)!=ACTIVE){
            HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.mat");
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if(!player.mayBuild() || player.isSpectator() || !w.mayInteract(player,p))return ItemInteractionResult.FAIL;
        if(w instanceof ServerLevel server){
            if(!w.getBlockState(p).equals(s) || !s.canSurvive(w,p) || !server.setBlockAndUpdate(p,film(0)))
                return ItemInteractionResult.FAIL;
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
            if(!player.hasInfiniteMaterials()){
                popResource(w,p,new ItemStack(asItem()));
                stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            }
            server.playSound(null,p,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,.6f,1.2f);
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }

    // 仅检索眼睛所在水柱。阻断、流水、含水方块和旁列都不传氧。
    static boolean supplied(Level w,BlockPos eye){
        if(w.dimension()==Cocoon.KEY || !w.hasChunkAt(eye))return false;
        var pos=eye.mutable();
        for(int n=0;n<DEPTH;n++){
            if(!still(w.getBlockState(pos)))return false;
            var next=w.getBlockState(pos.move(Direction.UP));
            if(next.is(Shore.block(ID)))return next.getValue(GROWTH)==ACTIVE;
        }
        return false;
    }

    // 复用 NeoForge 的单次呼吸计算。无区域扫描、附加状态或存档计时器。
    static void breathe(LivingBreatheEvent event){
        if(event.canBreathe())return;
        var living=event.getEntity();
        if(living.isSpectator() || !living.isAlive() || !living.isEyeInFluid(FluidTags.WATER))return;
        var w=living.level();
        if(!supplied(w,BlockPos.containing(living.getEyePosition())))return;
        event.setCanBreathe(true);
        event.setRefillAirAmount(2);
        if(living instanceof ServerPlayer player && !player.isCreative() && living.getAirSupply()<living.getMaxAirSupply()
                && living.getAirSupply()+2>=living.getMaxAirSupply())Wildlife.award(player,"under_a_breath");
    }
}
