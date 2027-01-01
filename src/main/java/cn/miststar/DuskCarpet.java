package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class DuskCarpet extends Block implements HarvestTempo.Growth {
    static final String ID="dusk_carpet_colony";
    static final IntegerProperty FORM=IntegerProperty.create("mat",0,2);
    static final int PATCH=0,RIDGE=1,FADED=2;
    static void register(){Shore.parts.put(ID,Miststar.BLOCKS.register(ID,DuskCarpet::new));}
    DuskCarpet(){
        super(Properties.of().strength(.1f).sound(SoundType.MOSS_CARPET).noCollission()
                .noOcclusion().randomTicks().pushReaction(PushReaction.DESTROY));
        registerDefaultState(defaultBlockState().setValue(FORM,PATCH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FORM);}
    static BlockState mat(int form){return Shore.block(ID).defaultBlockState().setValue(FORM,form);}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx){
        return box(0,0,0,16,2,16);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p){
        return !(w instanceof Level level && level.dimension()==Cocoon.KEY)
            && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        var p=ctx.getClickedPos();var w=ctx.getLevel();
        return w.getFluidState(p).isEmpty() && defaultBlockState().canSurvive(w,p)?defaultBlockState():null;
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos q){
        return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    static int light(ServerLevel w,BlockPos p){
        return w.getMaxLocalRawBrightness(p);
    }
    static boolean glare(ServerLevel w,BlockPos p){
        // 暴晒需天空可见且天空光本身达到上限。灯和地下火把不算天朔强光。
        return w.isDay() && w.canSeeSky(p) && w.getBrightness(LightLayer.SKY,p)==15 && w.getSkyDarken()==0
             && !LocalWeather.obscured(w,p);
    }
    static boolean dim(int n){return n>=1 && n<=7;}
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r){
        change(w,p,s,glare(w,p),light(w,p));
    }
    void change(ServerLevel w,BlockPos p,BlockState s,boolean bright,int level){
        if(!w.getBlockState(p).equals(s) || !s.is(this) || w.dimension()==Cocoon.KEY)return;
        int form=s.getValue(FORM);
        if(bright){
            if(form!=FADED && !w.getBlockTicks().hasScheduledTick(p,this)){
                w.setBlockAndUpdate(p,mat(FADED));
                w.scheduleTick(p,this,400);
            }
        }else if(form==FADED)w.setBlockAndUpdate(p,mat(PATCH));
        else if(form==PATCH && dim(level) && !HarvestTempo.growing(w,p,this))w.setBlockAndUpdate(p,mat(RIDGE));
    }
    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,net.minecraft.world.entity.LivingEntity placer,ItemStack stack) {
        super.setPlacedBy(w,p,s,placer,stack);
        if (w instanceof ServerLevel server) HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage){
        if(s.getValue(FORM)!=PATCH || !dim(light(w,p)) || glare(w,p) || w.dimension()==Cocoon.KEY)return false;
        if(stage==2)w.setBlockAndUpdate(p,mat(RIDGE));
        return true;
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r){
        if(s.getValue(FORM)==FADED)finish(w,p,glare(w,p));
    }
    void finish(ServerLevel w,BlockPos p,boolean bright){
        var s=w.getBlockState(p);
        if(!s.is(this) || s.getValue(FORM)!=FADED)return;
        if(!bright){w.setBlockAndUpdate(p,mat(PATCH));return;}
        w.removeBlock(p,false);
        w.sendParticles(ParticleTypes.ASH,p.getX()+.5,p.getY()+.115,p.getZ()+.5,9,.22,.03,.22,.003);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit){
        if(!player.getMainHandItem().isEmpty() || !player.mayBuild()
                || player.isSpectator() || !w.mayInteract(player,p))return InteractionResult.PASS;
        if(s.getValue(FORM)!=RIDGE){
            if(s.getValue(FORM)==PATCH)HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.ridge");
            return InteractionResult.PASS;
        }
        if(w instanceof ServerLevel server && w.getBlockState(p).equals(s)){
            if(!server.setBlockAndUpdate(p,mat(PATCH)))return InteractionResult.FAIL;
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
            if(!player.hasInfiniteMaterials())popResource(w,p,new ItemStack(asItem()));
            Wildlife.award(player,"light_to_spare");
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
}
