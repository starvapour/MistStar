package cn.miststar;

import java.util.Arrays;
import java.util.Comparator;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** A torn Sea Tree sac nourishes an existing colony along its submerged support. */
final class SacFragment extends Item {
    static final String ID="sea_tree_silver_sac_fragment";

    SacFragment() { super(new Properties()); }

    @Override public InteractionResult useOn(UseOnContext ctx) {
        var world=ctx.getLevel();
        var pos=ctx.getClickedPos();
        var actor=ctx.getPlayer();
        var stack=ctx.getItemInHand();
        if (actor==null || actor.isSpectator() || !actor.mayBuild() || !stack.is(this)
                || !world.hasChunkAt(pos) || !world.mayInteract(actor,pos)) return InteractionResult.PASS;
        var state=world.getBlockState(pos);
        if (!(state.getBlock() instanceof LuminousColony) || !state.getValue(BlockStateProperties.LIT)
                || !world.getFluidState(pos).isSource()) return InteractionResult.PASS;
        var normal=state.getValue(BlockStateProperties.FACING);
        if (!world.hasChunkAt(pos.relative(normal.getOpposite())) || !state.canSurvive(world,pos))
            return InteractionResult.PASS;
        if (!(world instanceof ServerLevel w)) return InteractionResult.SUCCESS;

        // Closest edge first. Never cross a corner, overwrite a block or grow through a claim boundary.
        var sides=Direction.values();
        Arrays.sort(sides,Comparator.comparingDouble(d->pos.relative(d).getCenter().distanceToSqr(ctx.getClickLocation())));
        for (var side:sides) {
            if (side.getAxis()==normal.getAxis()) continue;
            var target=pos.relative(side);
            var support=target.relative(normal.getOpposite());
            if (!w.isInWorldBounds(target) || !w.isInWorldBounds(support) || !w.hasChunkAt(target)
                    || !w.hasChunkAt(support) || !w.getWorldBorder().isWithinBounds(target)
                    || !w.getWorldBorder().isWithinBounds(support) || !w.getBlockState(target).is(Blocks.WATER)
                    || !w.mayInteract(actor,target) || !w.mayInteract(actor,support)
                    || !actor.mayUseItemAt(target,normal,stack)) continue;
            if (!LuminousColony.seed(w,target,normal)) continue;
            stack.consume(1,actor);
            w.sendParticles(ParticleTypes.BUBBLE,target.getX()+.5,target.getY()+.5,target.getZ()+.5,5,.15,.15,.15,.02);
            w.playSound(null,target,SoundEvents.WET_GRASS_PLACE,SoundSource.BLOCKS,.5F,1.1F);
            Wildlife.award(actor,"silver_nursery");
            return InteractionResult.CONSUME;
        }
        return InteractionResult.FAIL;
    }
}
