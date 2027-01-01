package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

final class DawnMist extends LeavesBlock {
    static final String ID="dawn_mist_tree", LOG=ID+"_log", LEAVES=ID+"_leaves", SEED=ID+"_sapling", BOARD=ID+"_planks", DEW=ID+"_dew";
    private static final BooleanProperty DRY=BooleanProperty.create("harvested");
    private record Cell(int x,int y,int z,String axis,int distance) {}
    private record Forms(Cell[] riverfan,Cell[] twinbank,Cell[] highveil) {}
    private record Layout(Forms templates) {}

    DawnMist() {
        super(Properties.ofFullCopy(Blocks.OAK_LEAVES));
        registerDefaultState(defaultBlockState().setValue(DRY,false));
    }

    private static final class Crown {
        static final Cell[][] FORMS=load();
        private static Cell[][] load() {
            try (var in=DawnMist.class.getResourceAsStream("/assets/miststar/assembly/dawn_mist_tree.json");
                 var reader=new InputStreamReader(in,StandardCharsets.UTF_8)) {
                var forms=new Gson().fromJson(reader,Layout.class).templates;
                return new Cell[][]{forms.riverfan,forms.twinbank,forms.highveil};
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    static void structure(BlockPos p,int form,int turns,BiConsumer<BlockPos,BlockState> put) {
        var log=Shore.block(LOG).defaultBlockState();
        var leaf=Shore.block(LEAVES).defaultBlockState();
        var rotation=Rotation.values()[turns];
        for (var cell:Crown.FORMS[form]) {
            var pos=p.offset(new BlockPos(cell.x,cell.y,cell.z).rotate(rotation));
            var state=cell.axis==null?leaf.setValue(DISTANCE,cell.distance)
                    :log.setValue(RotatedPillarBlock.AXIS,Direction.Axis.byName(cell.axis)).rotate(rotation);
            put.accept(pos,state);
        }
    }

    // 只在邻近地表水的土岸上落种，水下和干河床留空
    static boolean bank(WorldGenLevel w,BlockPos p,RandomSource random) {
        if (!w.getBlockState(p.below()).is(BlockTags.DIRT)) return false;
        var cursor=p.mutable();
        for (var side:Direction.Plane.HORIZONTAL) {
            for (int i=1;i<=6;i++) {
                cursor.setWithOffset(p,side.getStepX()*i,0,side.getStepZ()*i);
                int y=w.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,cursor.getX(),cursor.getZ());
                if (y>p.getY()+1 || y<p.getY()-3) continue;
                if (w.isWaterAt(cursor.setY(y-1))) return Grove.grow(w,p,ID,random.nextInt(3));
            }
        }
        return false;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(DRY);
    }

    private static boolean living(BlockState s) {
        return !s.getValue(PERSISTENT) && !s.getValue(WATERLOGGED) && s.getValue(DISTANCE)<7;
    }

    private static boolean wet(BlockState s,Level w) {
        return living(s) && DawnFog.time(w.getDayTime())>0;
    }

    static int remaining(ServerLevel w,BlockPos p,BlockState s) {
        if (!living(s) || !w.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) || !PlantHarvest.get(w).picked(w,p)) return 0;
        return 24001-Math.floorMod(w.getDayTime()+3000,24000);
    }

    @Override public void animateTick(BlockState s,Level w,BlockPos p,RandomSource r) {
        if (r.nextInt(9)==0 && !s.getValue(DRY) && wet(s,w) && w.isEmptyBlock(p.below()))
            w.addParticle(ParticleTypes.DRIPPING_WATER,p.getX()+r.nextDouble(),p.getY()-.05,p.getZ()+r.nextDouble(),0,0,0);
    }

    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !living(s)) return InteractionResult.PASS;
        if (w instanceof ServerLevel server) {
            if (!player.mayBuild() || player.isSpectator() || !server.mayInteract(player,p)) return InteractionResult.FAIL;
            var harvest=PlantHarvest.get(server);
            if (harvest.picked(server,p)) {
                HarvestAnimal.notice(player,"message.miststar.harvest.plant.dew");
                return InteractionResult.PASS;
            }
            if (!wet(s,w)) return InteractionResult.PASS;
            harvest.pick(server,p);
            server.setBlock(p,s.setValue(DRY,true),UPDATE_CLIENTS);
            var dew=new ItemStack(Wildlife.get(DEW));
            if (!player.getInventory().add(dew)) player.drop(dew,false);
            server.playSound(null,p,SoundEvents.BOTTLE_FILL,SoundSource.BLOCKS,.3f,1.4f);
            Wildlife.award(player,"first_dew");
        }
        return wet(s,w)?InteractionResult.sidedSuccess(w.isClientSide):InteractionResult.PASS;
    }

    @Override public boolean isRandomlyTicking(BlockState s) { return s.getValue(DRY) || super.isRandomlyTicking(s); }

    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (super.isRandomlyTicking(s)) super.randomTick(s,w,p,r);
        else if (s.getValue(DRY) && (DawnFog.time(w.getDayTime())==0 || !PlantHarvest.get(w).picked(w,p))) w.setBlock(p,s.setValue(DRY,false),UPDATE_CLIENTS);
    }
}
