package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 原著第604、607、610章。半格双股活组织，不覆写石面。 */
final class NeuralTree extends Block {
    static final String ID="neural_helix_tree",PIECE=ID+"_shell",SAMPLE=ID+"_shell_fragment";
    static final int MIN=4,MAX=40;
    static final IntegerProperty MASK=IntegerProperty.create("mask",1,255);
    static final IntegerProperty TISSUE=IntegerProperty.create("tissue",0,2);
    static final DeferredHolder<Block, Block> SHELL=Miststar.BLOCKS.register(PIECE,NeuralTree::new);
    static void register(){Wildlife.item(SAMPLE,Cutting::new);}

    // 走物品的标准放置流程，让 NeoForge 的多方块放置事件可以撤销整株
    private static final class Cutting extends Item {
        Cutting(){super(new Item.Properties());}
        @Override public InteractionResult useOn(UseOnContext context){
            var player=context.getPlayer();
            if(player==null || context.getClickedFace()!=Direction.UP)return InteractionResult.PASS;
            var level=context.getLevel();
            var floor=context.getClickedPos();
            var stack=context.getItemInHand();
            if(level.dimension()==Cocoon.KEY || player.isSpectator() || !player.mayBuild()
                    || !player.canInteractWithBlock(floor,0) || !readable(level,floor)
                    || !level.mayInteract(player,floor) || !player.mayUseItemAt(floor.above(),Direction.UP,stack))
                return InteractionResult.FAIL;
            if(level.isClientSide)return InteractionResult.SUCCESS;
            if(!place(level,floor.above(),level.getRandom(),player,false)){
                player.displayClientMessage(Component.translatable("message.miststar.neural.nursery"),true);
                return InteractionResult.FAIL;
            }
            stack.consume(1,player);
            return InteractionResult.CONSUME;
        }
    }
    private NeuralTree(){
        super(Properties.ofFullCopy(Blocks.MUSHROOM_STEM).strength(1.6f,2.5f).sound(SoundType.SCULK)
                .noOcclusion().pushReaction(PushReaction.BLOCK)
                .lightLevel(s->s.getValue(TISSUE)>0?8:0));
        registerDefaultState(defaultBlockState().setValue(MASK,255).setValue(TISSUE,1));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(MASK,TISSUE);}
    static boolean live(BlockState s){return s.is(SHELL.get()) && s.getValue(TISSUE)>0;}
    private static final class ShapesByMask {
        static final VoxelShape[] SHAPES=make();
        private static VoxelShape[] make(){
            var out=new VoxelShape[256];out[0]=Shapes.empty();
            for(int m=1;m<256;m++){
                int j=Integer.numberOfTrailingZeros(m);
                int x=(j&1)*8,y=((j>>1)&1)*8,z=(j>>2)*8;
                out[m]=Shapes.or(out[m&(m-1)],box(x,y,z,x+8,y+8,z+8)).optimize();
            }
            return out;
        }
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c){
        return ShapesByMask.SHAPES[s.getValue(MASK)];
    }
    @Override public ItemStack getCloneItemStack(BlockState s,HitResult hit,LevelReader level,BlockPos pos,Player player){
        return new ItemStack(Wildlife.get(SAMPLE));
    }
    @Override protected void tick(BlockState s,ServerLevel level,BlockPos pos,RandomSource r){
        NeuralGrove.awaken(level,pos);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState s,Level w,BlockPos p,Player who,
                                                        InteractionHand hand,BlockHitResult hit){
        if (!held.is(Items.SHEARS)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (who.isSpectator() || !who.mayBuild() || !w.mayInteract(who,p) || w.getBlockState(p)!=s
                || who.getEyePosition().distanceToSqr(hit.getLocation())>25)return ItemInteractionResult.FAIL;
        if(s.getValue(TISSUE)!=2){
            if(!w.isClientSide)who.displayClientMessage(Component.translatable(
                    s.getValue(TISSUE)==0?"message.miststar.neural.exhausted":"message.miststar.neural.base"),true);
            return ItemInteractionResult.FAIL;
        }
        if(w instanceof ServerLevel level){
            if(!rock(level,p.below(),Direction.UP) || !level.setBlockAndUpdate(p,s.setValue(TISSUE,0)))
                return ItemInteractionResult.FAIL;
            held.hurtAndBreak(1,who,hand==InteractionHand.MAIN_HAND?
                    net.minecraft.world.entity.EquipmentSlot.MAINHAND:net.minecraft.world.entity.EquipmentSlot.OFFHAND);
            who.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(SAMPLE)));
            level.playSound(null,p,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,.65f,.84f);
            level.gameEvent(who,GameEvent.SHEAR,p);
            Wildlife.award(who,"beneath_the_vault");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
    @Override public void animateTick(BlockState s,Level w,BlockPos p,RandomSource r){
        if (s.getValue(TISSUE)==2 && r.nextInt(4)==0) {
            int m=s.getValue(MASK)&51;
            int j=m==0?0:Integer.numberOfTrailingZeros(m);
            double x=(j&1)==0?-.045:1.045;
            double z=(j>>2)==0?-.045:1.045;
            if(r.nextBoolean())x=.25+.5*(j&1);else z=.25+.5*(j>>2);
            w.addParticle(ParticleTypes.END_ROD,p.getX()+x,p.getY()+.35,p.getZ()+z,0,.012,0);
        }
    }

    // 原包两株以及自适应高度用同一个半格掩码。只能缓存相对坐标和状态。
    private record Cell(int x,int y,int z,int mask) {}
    private record Layout(Map<String,Cell[]> templates){}
    record Plan(int height,Map<BlockPos,BlockState> cells){}
    private static final class Layouts {
        static final Map<String,Plan> ALL=load();
        private static Map<String,Plan> load(){
            var out=new HashMap<String,Plan>();
            for (String name:List.of(ID,ID+"_adaptive")){
                try(var raw=NeuralTree.class.getResourceAsStream("/assets/miststar/assembly/"+name+".json");
                    var in=new InputStreamReader(Objects.requireNonNull(raw,name),StandardCharsets.UTF_8)){
                    var forms=new Gson().fromJson(in,Layout.class).templates();
                    for (var row:forms.entrySet()){
                        var cells=new LinkedHashMap<BlockPos,BlockState>();
                        BlockPos foot=null;
                        int h=0;
                        for(var c:row.getValue()){
                            var q=new BlockPos(c.x,c.y,c.z);
                            if (c.y<0 || c.y>=MAX || Math.abs(c.x)>10 || Math.abs(c.z)>10
                                    || cells.put(q,SHELL.get().defaultBlockState().setValue(MASK,c.mask))!=null)
                                throw new IllegalArgumentException(row.getKey()+" "+q);
                            h=Math.max(h,c.y+1);
                            if (c.y==0 && (c.mask&51)!=0 && (foot==null || q.distManhattan(BlockPos.ZERO)<foot.distManhattan(BlockPos.ZERO)))foot=q;
                        }
                        if(foot==null || h<MIN || cells.size()>1024)throw new IllegalArgumentException(name);
                        cells.put(foot,cells.get(foot).setValue(TISSUE,2));
                        out.put(row.getKey(),new Plan(h,Collections.unmodifiableMap(cells)));
                    }
                } catch(IOException ex){throw new UncheckedIOException(ex);}
            }
            if (out.size()!=MAX-MIN+3)throw new IllegalStateException(ID);
            return Map.copyOf(out);
        }
    }
    static Plan preview(int form){
        return Layouts.ALL.get(switch(form){case 1->"vault";case 2->"rift";default->"9";});
    }
    static Plan compact(int height){return Layouts.ALL.get(Integer.toString(height));}
    private static boolean readable(LevelAccessor level,BlockPos p){
        return !level.isOutsideBuildHeight(p) && level.getWorldBorder().isWithinBounds(p)
            && level.hasChunkAt(p) && (!(level instanceof WorldGenLevel world) || world.ensureCanWrite(p));
    }
    private static boolean rock(LevelAccessor level,BlockPos p,Direction face){
        if(!readable(level,p))return false;
        var s=level.getBlockState(p);
        return (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.DRIPSTONE_BLOCK) || s.is(Blocks.CALCITE))
            && !s.hasBlockEntity() && s.getFluidState().isEmpty() && s.isFaceSturdy(level,p,face);
    }
    static int gap(LevelAccessor w,BlockPos air) {
        if (!rock(w,air.below(),Direction.UP))return -1;
        for(int n=0;n<=MAX;n++){
            var p=air.above(n);
            if(!readable(w,p))return -1;
            var s=w.getBlockState(p);
            if (!s.isAir() || !s.getFluidState().isEmpty())return n>=MIN && rock(w,p,Direction.DOWN)?n:-1;
        }
        return -1;
    }
    private static int rotate(int mask,int turns) {
        int result=0;
        for (int b=0;b<8;b++)if ((mask&(1<<b))!=0){
            int x=b&1,z=b>>2;
            for (int j=0;j<turns;j++){int a=x;x=1-z;z=a;}
            result|=1<<(x+(b&2)+4*z);
        }
        return result;
    }
    private static boolean fits(LevelAccessor w,BlockPos root,Plan plan,Rotation r,Player player){
        for(var row:plan.cells.entrySet()){
            var rel=row.getKey();
            var p=root.offset(rel.rotate(r));
            if (!readable(w,p))return false;
            var old=w.getBlockState(p);
            if (!old.isAir() || old.hasBlockEntity() || !old.getFluidState().isEmpty()
                    || player!=null && !player.level().mayInteract(player,p))return false;
            if (w instanceof ServerLevel level && !level.getEntities((Entity)null,new AABB(p),
                    e->e.isAlive() && !e.isSpectator() && (player!=null || e instanceof LivingEntity)).isEmpty())return false;
            int m=row.getValue().getValue(MASK);
            if (rel.getY()==0 && (m&51)!=0 && !rock(w,p.below(),Direction.UP))return false;
            if (rel.getY()==plan.height-1 && (m&204)!=0 && !rock(w,p.above(),Direction.DOWN))return false;
        }
        return true;
    }
    static boolean plant(LevelAccessor level,BlockPos air,RandomSource random){
        return place(level,air,random,null,false);
    }
    static boolean wild(WorldGenLevel w,BlockPos air,RandomSource random){
        return place(w,air,random,null,true);
    }
    static boolean admin(ServerPlayer player,BlockPos air){
        return place(player.serverLevel(),air,player.getRandom(),player,false);
    }
    private static boolean place(LevelAccessor w,BlockPos root,RandomSource random,Player player,boolean wild) {
        int h=gap(w,root);
        if(h<MIN)return false;
        var chosen=h==32?preview(1):h==40?preview(2):null;
        int turn=random.nextInt(4);
        if(chosen!=null && fits(w,root,chosen,Rotation.NONE,player))turn=0;
        else {
            chosen=compact(h);
            int i=0;
            for(;i<4;i++)if(fits(w,root,chosen,Rotation.values()[(turn+i)&3],player))break;
            if(i==4)return false;
            turn=(turn+i)&3;
        }
        var rotation=Rotation.values()[turn];
        var placed=new LinkedHashMap<BlockPos,BlockState>();
        int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
        for(var entry:chosen.cells.entrySet()){
            var at=root.offset(entry.getKey().rotate(rotation));
            var state=entry.getValue();
            if(turn!=0)state=state.setValue(MASK,rotate(state.getValue(MASK),turn));
            var was=w.getBlockState(at);
            if(!was.isAir() || !w.setBlock(at,state,flags)){
                placed.forEach((p,v)->{if(w.getBlockState(p).is(SHELL.get()))w.setBlock(p,v,flags);});
                return false;
            }
            placed.put(at,was);
        }
        if(wild){
            BlockPos target=root.above();
            placed.keySet().stream().filter(p->live(w.getBlockState(p)))
                    .min(Comparator.comparingInt(p->p.distManhattan(target)))
                    .ifPresent(p->w.scheduleTick(p,SHELL.get(),20));
        }
        return true;
    }
}
