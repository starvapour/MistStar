package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

final class BloomSeed extends Item {
    static final String PARASOL="cloud_bloom_parasol_seed", SHELL="cloud_bloom_shell_grains";

    BloomSeed() { super(new Properties()); }

    static void register() {
        Wildlife.item(PARASOL,BloomSeed::new);
        Wildlife.item(SHELL,()->new Item(new Properties()));
    }

    // 只让结实当刻放飞的一粒伞籽受风，装包再丢出的物品走普通掉落
    static boolean release(ServerLevel world,Vec3 center) {
        var seed=new ItemEntity(world,center.x,center.y+.76,center.z,new ItemStack(Wildlife.get(PARASOL)));
        var wind=Vec3.directionFromRotation(0,(world.getGameTime()/240L*67)%360);
        double speed=LocalWeather.at(world,BlockPos.containing(center)).thunder()?.165:.103;
        seed.setNoGravity(true);
        seed.setDeltaMovement(wind.scale(speed));
        seed.setPickUpDelay(14);
        return world.addFreshEntity(seed);
    }

    @Override public boolean onEntityItemUpdate(ItemStack stack,ItemEntity seed) {
        if (!seed.isNoGravity()) return false;
        int age=seed.getAge();
        if (age>=72 || seed.onGround() || seed.isInWater()) seed.setNoGravity(false);
        else {
            var v=seed.getDeltaMovement();
            seed.setDeltaMovement(v.x,Math.max(-.026,.097-.006*age),v.z);
        }
        return false;
    }

    @Override public InteractionResult useOn(UseOnContext ctx) {
        var world=ctx.getLevel();
        var player=ctx.getPlayer();
        var bed=ctx.getClickedPos();
        var spot=bed.above();
        var seed=ctx.getItemInHand();
        var soil=world.getBlockState(bed);
        boolean field=soil.getBlock() instanceof FarmBlock;
        if (ctx.getClickedFace()!=Direction.UP || !field && !soil.is(Shore.block("indigo_mat_soil")))
            return InteractionResult.PASS;
        if (player==null || !player.mayBuild() || player.isSpectator() || world.isOutsideBuildHeight(spot)
                || !world.mayInteract(player,spot) || !player.mayUseItemAt(spot,Direction.UP,seed)
                || !world.isEmptyBlock(spot)) return InteractionResult.FAIL;
        if (world instanceof ServerLevel server) {
            var bloom=field?FieldBlooms.seedling(server,spot):Shore.block("cloud_bloom_flower").defaultBlockState()
                    .setValue(Shore.Bloom.TONE,world.random.nextInt(Shore.Bloom.COLORS));
            if (!bloom.canSurvive(world,spot) || !server.setBlockAndUpdate(spot,bloom)) return InteractionResult.FAIL;
            seed.consume(1,player);
            world.gameEvent(player,GameEvent.BLOCK_PLACE,spot);
            world.playSound(null,spot,SoundEvents.GRASS_PLACE,SoundSource.BLOCKS,1,1);
            if (!field || soil.getBlock() instanceof IndigoFarmland) Wildlife.award(player,"over_the_sea");
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }
}
