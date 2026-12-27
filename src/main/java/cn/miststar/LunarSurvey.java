package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;

final class LunarSurvey extends Item {
    static final List<String> TOOLS=List.of("ice_scope","crust_gauge","pulse_fork");
    private final String route;

    private LunarSurvey(String route) {
        super(new Properties().stacksTo(1));
        this.route=route;
    }

    static void register(IEventBus bus) {
        LunarSurveyGuard.register(bus);
        Wildlife.item("ice_scope",()->new LunarSurvey("to_ice"));
        Wildlife.item("crust_gauge",()->new LunarSurvey("to_fire"));
        Wildlife.item("pulse_fork",()->new LunarSurvey("to_storm"));
    }

    record Reading(String key,int step) {
        Component message() {
            return step==0?Component.translatable("moon.miststar."+key)
                    :Component.translatable("moon.miststar."+key,step);
        }
    }

    @Override public InteractionResult useOn(UseOnContext use) {
        var world=use.getLevel();
        var player=use.getPlayer();
        var pos=use.getClickedPos();
        if (player==null || world.dimension()!=Transit.MOONS.get(route) || player.isSpectator()
                || !world.hasChunkAt(pos) || player.getCooldowns().isOnCooldown(this)) return InteractionResult.PASS;
        var state=world.getBlockState(pos);
        if (route.equals("to_storm")) {
            if (!state.is(LunarMaterials.block("module_hull"))) return InteractionResult.PASS;
        } else {
            if (use.getClickedFace()!=Direction.UP || !player.getOnPos().equals(pos)) return InteractionResult.PASS;
            if (route.equals("to_ice")) {
                if (!LunarDetails.ice(state) || !world.canSeeSky(pos.above())) return InteractionResult.PASS;
            } else if (!footing(world,pos,state)) return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer visitor)) return InteractionResult.SUCCESS;
        var level=visitor.serverLevel();
        Reading reading;
        if (route.equals("to_ice")) {
            reading=new Reading(ice(level,pos),0);
            if (reading.key.equals("below") || reading.key.equals("deep") || reading.key.equals("deeper"))
                Wildlife.award(visitor,"below_the_mirror");
        } else if (route.equals("to_fire")) {
            reading=route(level,pos,visitor.getDirection());
            if (reading.key.equals("lava")) Wildlife.award(visitor,"before_the_next_step");
        } else {
            var center=LunarSurveyArchive.control(visitor,pos);
            if (center==null) return InteractionResult.PASS;
            reading=new Reading(LunarSurveyArchive.status(level,center),0);
        }
        visitor.displayClientMessage(reading.message(),true);
        for (String id:TOOLS) visitor.getCooldowns().addCooldown(Wildlife.get(id),20);
        return InteractionResult.CONSUME;
    }

    // 遇到岩层、冰夹层或太窄的气隙立即停止，不透视下方矿物
    static String ice(ServerLevel level,BlockPos top) {
        var chunk=level.getChunkSource().getChunkNow(top.getX()>>4,top.getZ()>>4);
        if (chunk==null) return "unreadable";
        int gap=0;
        for (int depth=0;depth<48;depth++) {
            var pos=top.below(depth);
            if (level.isOutsideBuildHeight(pos)) return "unreadable";
            var state=chunk.getBlockState(pos);
            if (gap==0 && LunarDetails.ice(state)) continue;
            if (depth<6 || !state.isAir()) return "solid";
            if (++gap==4) {
                int thick=depth+1-gap;
                return thick<16?"below":thick<32?"deep":"deeper";
            }
        }
        return "solid";
    }

    private static boolean footing(Level world,BlockPos pos,BlockState state) {
        return state.getFluidState().isEmpty() && state.is(BlockTags.MINEABLE_WITH_PICKAXE)
                && !state.is(Blocks.MAGMA_BLOCK) && state.isCollisionShapeFullBlock(world,pos);
    }

    // 从上一处落脚面继续爬坡，完整桥板下面的熔岩不算路面危险
    static Reading route(ServerLevel level,BlockPos floor,Direction direction) {
        var column=new BlockState[5];
        for (int step=1;step<=6;step++) {
            var next=floor.relative(direction);
            if (!level.hasChunkAt(next) || level.isOutsideBuildHeight(next.below()) || level.isOutsideBuildHeight(next.above(3)))
                return new Reading("unreadable",0);
            int index=-1;
            for (int i=4;i>=0;i--) {
                var pos=next.above(i-1);
                column[i]=level.getBlockState(pos);
                if (index<0 && i<=2 && footing(level,pos,column[i])) index=i;
            }
            for (int i=index+1;i<5;i++) if (column[i].getFluidState().is(FluidTags.LAVA)) return new Reading("lava",step);
            for (int i=index+1;i<5;i++)
                if (column[i].is(BlockTags.FIRE) || column[i].is(Blocks.MAGMA_BLOCK)) return new Reading("fire",step);
            if (index<0) return new Reading(column[0].isAir() && column[1].isAir() && column[2].isAir()?"gap":"blocked",step);
            if (!column[index+1].isAir() || !column[index+2].isAir()
                    || index==2 && !level.getBlockState(floor.above(3)).isAir()) return new Reading("blocked",step);
            floor=next.above(index-1);
        }
        return new Reading("clear",0);
    }
}
