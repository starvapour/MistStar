package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

/** Only a deliberately suspended carving gets a persistent root. Wild colonies never tick. */
class FissureMoss extends Block {
    static final String WILD="stone_fissure_moss", ROOT="fissure_moss_heart", SPRIG=WILD+"_sprig";
    static final String CAVE="cave_fissure_moss";
    static final int LIMIT=64, REACH=6, PERIOD=100;
    // Only full, inert stone cubes. No ore, containers, custom names or block data.
    static final List<Block> STONE=List.of(Blocks.STONE,Blocks.COBBLESTONE,Blocks.STONE_BRICKS,
            Blocks.CHISELED_STONE_BRICKS,Blocks.CRACKED_STONE_BRICKS,Blocks.SMOOTH_STONE);
    FissureMoss() {
        super(Properties.ofFullCopy(Blocks.MOSSY_COBBLESTONE).strength(2.6f,8).noOcclusion());
    }
    static boolean patch(WorldGenLevel world,BlockPos p,RandomSource random,boolean cave) {
        var colony=Shore.block(WILD).defaultBlockState();
        if (cave) {
            for (int i=0;i<48 && p.getY()-i>world.getMinBuildHeight();i++) {
                var at=p.below(i);
                if (!world.isEmptyBlock(at) || !world.isEmptyBlock(at.above())) continue;
                var bed=at.below();
                if (world.getBlockState(bed).is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                        && world.getBiome(bed).is(GlowEyeVulture.CAVE) && world.ensureCanWrite(bed))
                    return !Vinefruit.nearby(world,bed) && world.setBlock(bed,colony,2);
            }
            return false;
        }
        if (!world.isEmptyBlock(p) || !world.ensureCanWrite(p.below())) return false;
        var below=world.getBlockState(p.below());
        if (below.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD))
            return !Vinefruit.nearby(world,p.below()) && world.setBlock(p.below(),colony,2);
        if (!world.getBiome(p).is(GlowEyeVulture.FOREST) || !below.is(Blocks.GRASS_BLOCK) || random.nextInt(7)!=0)
            return false;
        // On deep soil, expose the tip of a short rock outcrop, never overwrite a trunk or a pond.
        for (int i=2;i<=6;i++) {
            var rock=world.getBlockState(p.below(i));
            if (rock.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)) {
                for (int k=2;k<i;k++) world.setBlock(p.below(k),Blocks.STONE.defaultBlockState(),2);
                return world.setBlock(p.below(),colony,2);
            }
            if (!rock.is(Blocks.DIRT)) return false;
        }
        return false;
    }
    static boolean near(BlockPos delta) {
        return Math.abs(delta.getX())<=REACH && Math.abs(delta.getY())<=REACH && Math.abs(delta.getZ())<=REACH;
    }
    static boolean loaded(Level w,BlockPos p) {
        return !w.isOutsideBuildHeight(p) && w.getWorldBorder().isWithinBounds(p) && w.hasChunkAt(p);
    }
    // Breadth-first order also defines where the next repair can start.
    static Map<BlockPos,Block> outline(Level w,BlockPos root) {
        Map<BlockPos,Block> cells=new LinkedHashMap<>();
        var seen=new HashSet<BlockPos>();
        var todo=new ArrayDeque<BlockPos>();
        todo.add(root);
        seen.add(root);
        while (!todo.isEmpty()) {
            var p=todo.removeFirst();
            for (var side:Direction.values()) {
                var q=p.relative(side);
                if (!seen.add(q)) continue;
                if (!loaded(w,q)) return Map.of();
                var s=w.getBlockState(q);
                if (s.isAir()) continue;
                var offset=q.subtract(root);
                if (!STONE.contains(s.getBlock()) || !near(offset) || cells.size()>=LIMIT-1) return Map.of();
                cells.put(offset,s.getBlock());
                todo.addLast(q);
            }
        }
        return cells.size()<2?Map.of():cells;
    }
    static void say(Player player,String key,Object... args) {
        player.displayClientMessage(Component.translatable("moss.miststar."+key,args),true);
    }
    static void pulse(ServerLevel w,BlockPos p) {
        w.sendParticles(ParticleTypes.HAPPY_VILLAGER,p.getX()+.5,p.getY()+.6,p.getZ()+.5,7,.42,.44,.42,.02);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (player.isSpectator() || !player.mayBuild() || !w.mayInteract(player,p)) return InteractionResult.FAIL;
        if (w instanceof ServerLevel world) {
            var shape=outline(w,p);
            if (shape.isEmpty()) say(player,"isolate");
            else if (w.setBlockAndUpdate(p,Shore.block(ROOT).defaultBlockState()) && w.getBlockEntity(p) instanceof Memory memory) {
                memory.shape.putAll(shape);
                memory.setChanged();
                w.scheduleTick(p,Shore.block(ROOT),PERIOD);
                say(player,"taking",shape.size()+1);
                pulse(world,p);
            }
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }

    static final class Heart extends FissureMoss implements EntityBlock {
        static final BooleanProperty FIXED=BooleanProperty.create("fixed");
        Heart() { registerDefaultState(defaultBlockState().setValue(FIXED,false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FIXED); }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s) { return new Memory(p,s); }
        @Override public ItemStack getCloneItemStack(LevelReader w,BlockPos p,BlockState s) {
            return new ItemStack(Shore.block(WILD));
        }
        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            if (s.getValue(FIXED) || !(w.getBlockEntity(p) instanceof Memory m)) return;
            if (m.shape.isEmpty() || !m.shape.equals(outline(w,p))) {
                w.setBlockAndUpdate(p,Shore.block(WILD).defaultBlockState());
                w.playSound(null,p,SoundEvents.ROOTS_BREAK,SoundSource.BLOCKS,1,.8f);
                return;
            }
            m.stages++;
            m.setChanged();
            pulse(w,p);
            if (m.stages<4) w.scheduleTick(p,this,PERIOD);
            else {
                w.setBlockAndUpdate(p,s.setValue(FIXED,true));
                w.playSound(null,p,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.8f,1.25f);
            }
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
            if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
            if (!w.isClientSide && w.getBlockEntity(p) instanceof Memory m) {
                if (!s.getValue(FIXED)) say(player,"setting",m.stages*25);
                else {
                    int loss=m.loss(w);
                    if (loss<0) say(player,"unloaded");
                    else if (m.lost(loss)) say(player,"lost");
                    else say(player,"outline",m.shape.size()+1,loss);
                }
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit) {
            boolean clip=stack.is(Items.SHEARS);
            if (!clip && !stack.is(Items.STONE) && !stack.is(Items.COBBLESTONE))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!w.mayInteract(player,p) || !player.mayBuild() || player.isSpectator()) return ItemInteractionResult.FAIL;
            if (w instanceof ServerLevel level && w.getBlockEntity(p) instanceof Memory m) {
                if (!s.getValue(FIXED)) say(player,"setting",m.stages*25);
                else if (clip) m.prune(level,player,stack,hand);
                else m.restore(level,player,stack);
            }
            return ItemInteractionResult.sidedSuccess(w.isClientSide);
        }
    }

    static final class Memory extends BlockEntity {
        final Map<BlockPos,Block> shape=new LinkedHashMap<>();
        private int stages;
        Memory(BlockPos p,BlockState s) { super(Miststar.MOSS_HEART.get(),p,s); }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.saveAdditional(tag,provider);
            tag.putInt("Stages",stages);
            int[] cells=new int[shape.size()];
            int i=0;
            for (var entry:shape.entrySet()) {
                var d=entry.getKey();
                cells[i++]=(STONE.indexOf(entry.getValue())<<12) | ((d.getX()+8)<<8) | ((d.getY()+8)<<4) | (d.getZ()+8);
            }
            tag.putIntArray("Carving",cells);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
            super.loadAdditional(tag,provider);
            stages=Math.clamp(tag.getInt("Stages"),0,4);
            shape.clear();
            int[] cells=tag.getIntArray("Carving");
            if (cells.length<2 || cells.length>=LIMIT) return;
            for (int n:cells) {
                int id=n>>>12;
                var d=new BlockPos(((n>>8)&15)-8,((n>>4)&15)-8,(n&15)-8);
                if (id>=STONE.size() || !near(d) || d.equals(BlockPos.ZERO) || shape.containsKey(d)) {
                    shape.clear();
                    return;
                }
                shape.put(d,STONE.get(id));
            }
        }
        int loss(Level w) {
            int missing=0;
            for (var entry:shape.entrySet()) {
                var q=worldPosition.offset(entry.getKey());
                if (!loaded(w,q)) return -1;
                if (!w.getBlockState(q).is(entry.getValue())) missing++;
            }
            return missing;
        }
        boolean lost(int missing) { return shape.isEmpty() || missing*2>shape.size()+1; }
        private boolean viable(ServerLevel w,Player player,int missing) {
            if (missing<0) { say(player,"unloaded"); return false; }
            if (!lost(missing)) return true;
            say(player,"lost");
            w.setBlockAndUpdate(worldPosition,Shore.block(WILD).defaultBlockState());
            return false;
        }
        private void prune(ServerLevel w,Player player,ItemStack stack,InteractionHand hand) {
            if (!viable(w,player,loss(w))) return;
            int left=HarvestTempo.get(w).remaining(worldPosition,getBlockState().getBlock());
            if (left>0) {
                say(player,"regrow",(left+19)/20);
                return;
            }
            HarvestTempo.start(w,worldPosition,HarvestTempo.Cycle.SOFT);
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            popResource(w,worldPosition.above(),new ItemStack(Wildlife.get(SPRIG)));
            w.playSound(null,worldPosition,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,.7f,1);
        }
        private void restore(ServerLevel w,Player player,ItemStack stone) {
            int missing=loss(w);
            if (!viable(w,player,missing)) return;
            if (missing==0) { say(player,"intact"); return; }
            var connected=new HashSet<BlockPos>();
            var todo=new ArrayDeque<BlockPos>();
            connected.add(BlockPos.ZERO);
            todo.add(BlockPos.ZERO);
            while (!todo.isEmpty()) {
                var d=todo.removeFirst();
                for (var side:Direction.values()) {
                    var next=d.relative(side);
                    var material=shape.get(next);
                    if (material==null || !connected.add(next)) continue;
                    var q=worldPosition.offset(next);
                    var current=w.getBlockState(q);
                    if (current.is(material)) { todo.addLast(next); continue; }
                    if (!current.isAir() || !w.mayInteract(player,q) || !player.mayUseItemAt(q,side,stone)
                            || !w.noCollision(new AABB(q)) || !w.getEntities((net.minecraft.world.entity.Entity)null,new AABB(q),e->e.isAlive() && !e.isSpectator()).isEmpty()) continue;
                    var before=BlockSnapshot.create(w.dimension(),w,q);
                    if (!w.setBlock(q,material.defaultBlockState(),2)) continue;
                    if (EventHooks.onBlockPlace(player,before,side)) {
                        before.restore(Block.UPDATE_CLIENTS);
                        say(player,"blocked");
                        return;
                    }
                    stone.consume(1,player);
                    w.updateNeighborsAt(q,material);
                    w.playSound(null,q,SoundEvents.STONE_PLACE,SoundSource.BLOCKS,.85f,.9f);
                    pulse(w,q);
                    Wildlife.award(player,"carved_in_memory");
                    say(player,"repaired",missing-1);
                    return;
                }
            }
            say(player,"blocked");
        }
    }
}
