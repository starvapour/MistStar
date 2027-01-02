package cn.miststar;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class FieldProbe extends Item {
    record MapReading(InteractionHand hand,Direction facing,int[] light) implements CustomPacketPayload {
        static final Type<MapReading> TYPE = MiststarPayloads.type("survey/light");
        @Override public Type<MapReading> type() { return TYPE; }
    }
    private final boolean slate;

    static void register() {
        Wildlife.item("skyprint_slate",()->new FieldProbe(true));
        Wildlife.item("tail_feeler",()->new FieldProbe(false));
    }

    private FieldProbe(boolean slate) {
        super(new Properties().durability(slate?96:128));
        this.slate=slate;
    }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) {
        return material.is(Wildlife.get(slate?"starplate_shell_shard":"night_cat_thread"));
    }

    private static HitResult trace(Player player,Vec3 from,Vec3 to) {
        return player.level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
    }

    static int[] sample(Player player,BlockPos center,Direction facing) {
        var level=player.level();
        int[] light=new int[9];
        java.util.Arrays.fill(light,-1);
        // 采样时固定朝向，两个四位读数共用一字节，负数表示无法取样
        for (int i=0;i<9;i++) {
            var pos=center.relative(facing,1-i/3).relative(facing.getClockWise(),i%3-1);
            var air=pos.above();
            if (!level.hasChunkAt(pos) || !level.isEmptyBlock(air) || !level.getBlockState(pos).isCollisionShapeFullBlock(level,pos)) continue;
            if (trace(player,player.getEyePosition(),Vec3.atBottomCenterOf(air).add(0,.01,0)).getType()!=HitResult.Type.MISS) continue;
            light[i]=level.getBrightness(LightLayer.SKY,air)*16+level.getBrightness(LightLayer.BLOCK,air);
        }
        return light;
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (!slate || context.getClickedFace()!=Direction.UP) return InteractionResult.PASS;
        if (context.getPlayer() instanceof ServerPlayer p) {
            var facing=p.getDirection();
            var light=sample(p,context.getClickedPos(),facing);
            if (light[4]==-1) {
                p.displayClientMessage(Component.translatable("hud.miststar.unreadable"),true);
                return InteractionResult.FAIL;
            }
            Survey.showLight(p,new MapReading(context.getHand(),facing,light));
            p.getCooldowns().addCooldown(this,10);
            context.getItemInHand().hurtAndBreak(1,p,LivingEntity.getSlotForHand(context.getHand()));
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (slate || !player.onGround() || player.isPassenger()) return InteractionResultHolder.pass(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override public int getUseDuration(ItemStack stack,LivingEntity user) { return 72000; }

    static int footing(Player p) {
        if (!p.onGround() || p.isPassenger() || p.isInWater() || p.onClimbable() || p.getAbilities().flying) return -1;
        var forward=Vec3.directionFromRotation(0,p.getYRot());
        var right=new Vec3(-forward.z,0,forward.x);
        var start=p.position().add(0,.51,0);
        int bits=0;
        // 先横探再垂直下探，半砖按实际碰撞面判断，遮挡和危险面不返回安全读数
        for (int i=0;i<3;i++) {
            var tip=start.add(forward.scale(1.125)).add(right.scale((i-1)*.51));
            if (!p.level().hasChunkAt(BlockPos.containing(tip)) || trace(p,start,tip).getType()!=HitResult.Type.MISS) return -1;
            for (int dy=0;dy<=1;dy++) {
                var state=p.level().getBlockState(BlockPos.containing(tip.add(0,-dy,0)));
                if (!state.getFluidState().isEmpty() || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.CACTUS)
                        || state.is(Blocks.MAGMA_BLOCK) || state.is(net.minecraft.tags.BlockTags.FIRE)) return -1;
            }
            var hit=trace(p,tip,tip.add(0,-1.26,0));
            if (hit.getType()==HitResult.Type.BLOCK && hit.getLocation().y>=p.getY()-.5) bits|=1<<i;
        }
        return bits;
    }

    @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
        if (slate || !(user instanceof ServerPlayer p)) return;
        int elapsed=getUseDuration(stack,user)-remaining;
        if (elapsed<6 || (elapsed-6)%4!=0) return;
        int mask=footing(p);
        if (mask<0) {
            p.displayClientMessage(Component.translatable("hud.miststar.unreadable"),true);
            p.stopUsingItem();
            return;
        }
        Object[] marks=new Object[3];
        for (int i=0;i<3;i++) {
            boolean solid=(mask&(1<<i))!=0;
            marks[i]=Component.literal(solid?"▲":"▽").withStyle(solid?ChatFormatting.GREEN:ChatFormatting.RED);
        }
        p.displayClientMessage(Component.translatable("hud.miststar.tail_feeler",marks),true);
        if ((elapsed-6)%20==0) stack.hurtAndBreak(1,p,LivingEntity.getSlotForHand(p.getUsedItemHand()));
    }
}
