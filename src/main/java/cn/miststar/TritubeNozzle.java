package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;

final class TritubeNozzle extends Item {
    static final String ID="tritube_nozzle";
    private static final int HOLD=8;
    private static final Map<ServerPlayer,Use> active=new WeakHashMap<>();

    static void register(IEventBus bus) {
        Wildlife.item(ID,TritubeNozzle::new);
        // 主手冷却或使用被取消时，原版仍可能继续尝试副手。
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,TritubeNozzle::guardBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,TritubeNozzle::guardItem);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,TritubeNozzle::guardEntity);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,TritubeNozzle::guardPart);
    }

    private TritubeNozzle() { super(new Properties().durability(160)); }

    private static boolean reserved(PlayerInteractEvent event) {
        return event.getHand()==InteractionHand.OFF_HAND && event.getEntity().getMainHandItem().getItem() instanceof TritubeNozzle;
    }

    private static void guardBlock(PlayerInteractEvent.RightClickBlock event) {
        if (reserved(event)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static void guardItem(PlayerInteractEvent.RightClickItem event) {
        if (reserved(event)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static void guardEntity(PlayerInteractEvent.EntityInteract event) {
        if (reserved(event)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static void guardPart(PlayerInteractEvent.EntityInteractSpecific event) {
        if (reserved(event)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) {
        return material.is(Wildlife.get("triple_tube_fish_sensory_tubes"));
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("hint.miststar."+ID).withStyle(ChatFormatting.GRAY));
    }

    static boolean waterBucket(ItemStack stack) {
        return stack.is(Items.WATER_BUCKET) && stack.getCount()==1 && stack.getComponentsPatch().isEmpty();
    }

    private static void message(Player player,String key) {
        if (player instanceof ServerPlayer p)
            p.displayClientMessage(Component.translatable("message.miststar."+ID+"."+key),true);
    }

    private static boolean available(Level w,BlockPos pos) {
        return !w.isOutsideBuildHeight(pos) && w.getWorldBorder().isWithinBounds(pos) && VaporCloud.loaded(w,pos);
    }

    // 仅越过空气、普通源水和气泡。其余方块整格遮挡，含水方块也不例外。
    // 提交事件返回后再走一次同一射线，此时仅本次写入的源水仍视为命中。
    private static BlockPos aim(Player p,BlockPos placed) {
        var eye=p.getEyePosition();
        var end=eye.add(p.getLookAngle().scale(p.blockInteractionRange()));
        var miss=BlockHitResult.miss(end,Direction.UP,BlockPos.containing(end));
        var hit=BlockGetter.traverseBlocks(eye,end,p.level(),(w,q)->{
            if (!available(w,q)) return miss;
            var s=w.getBlockState(q);
            if (s.isAir() || s.is(Blocks.BUBBLE_COLUMN)) return null;
            if (!s.is(Blocks.WATER)) return miss;
            var water=s.getFluidState();
            if (water.isSource()) {
                if (!water.is(Fluids.WATER)) return miss;
                if (!q.equals(placed)) return null;
            } else if (!water.is(Fluids.FLOWING_WATER)) return miss;
            var layer=Shapes.box(0,0,0,1,water.getHeight(w,q),1);
            return layer.clip(eye,end,q.immutable());
        },w->miss);
        if (hit.getType()!=HitResult.Type.BLOCK || !p.canInteractWithBlock(hit.getBlockPos(),0)) return null;
        // 逐格射线恰好擦过棱角时只会访问其中一侧，补查紧邻射线的另一侧。
        var point=hit.getLocation();
        boolean clear=BlockGetter.traverseBlocks(eye,point,p.level(),(w,q)->{
            for (var side:Direction.values()) {
                var near=q.relative(side);
                var box=new AABB(near).inflate(1e-6);
                if (!box.contains(eye) && box.clip(eye,point).isEmpty()) continue;
                if (!available(w,near)) return false;
                var s=w.getBlockState(near);
                if (!s.isAir() && !s.is(Blocks.WATER) && !s.is(Blocks.BUBBLE_COLUMN)) return false;
            }
            return null;
        },w->true);
        return clear ? hit.getBlockPos() : null;
    }

    private record Gap(BlockPos pos,boolean down) {}

    private static Gap inspect(Player p,BlockPos placed) {
        var w=p.level();
        var pos=aim(p,placed);
        if (pos==null || !available(w,pos.above()) || !available(w,pos.below())
                || !w.mayInteract(p,pos) || !p.getAbilities().mayBuild
                || !p.mayUseItemAt(pos,Direction.UP,p.getMainHandItem())) return null;
        var base=w.getBlockState(pos.below());
        if (!base.is(Blocks.BUBBLE_COLUMN) && !base.is(Blocks.SOUL_SAND) && !base.is(Blocks.MAGMA_BLOCK)) return null;
        boolean down=base.is(Blocks.BUBBLE_COLUMN) ? base.getValue(BubbleColumnBlock.DRAG_DOWN) : base.is(Blocks.MAGMA_BLOCK);
        var top=w.getBlockState(pos.above());
        if (!top.isAir() && !top.is(Blocks.WATER)
                && !(top.is(Blocks.BUBBLE_COLUMN) && top.getValue(BubbleColumnBlock.DRAG_DOWN)==down)) return null;
        var front=p.getDirection().getAxis();
        for (var side:Direction.Plane.HORIZONTAL) {
            var q=pos.relative(side);
            if (!available(w,q)) return null;
            var state=w.getBlockState(q);
            if (side.getAxis()==front && state.is(Blocks.WATER) && state.getFluidState().isSource()) continue;
            if (!state.getFluidState().isEmpty() || !state.isFaceSturdy(w,q,side.getOpposite())) return null;
        }
        if (!w.getEntitiesOfClass(LivingEntity.class,new AABB(pos),e->e.isAlive() && !e.isSpectator()).isEmpty())
            return null;
        if (!p.getOffhandItem().isEmpty() && (!p.mayUseItemAt(pos,Direction.UP,p.getOffhandItem())
                || w.dimensionType().ultraWarm()
                || Fluids.WATER.getFluidType().isVaporizedOnPlacement(w,pos,new FluidStack(Fluids.WATER,1000)))) return null;
        return new Gap(pos,down);
    }

    private static final class Use {
        final ServerLevel level;
        final ItemStack tool,other;
        final boolean fill;
        final Gap gap;
        int ticks;

        Use(ServerPlayer p,Gap gap) {
            level=p.serverLevel();
            tool=p.getMainHandItem();
            other=p.getOffhandItem();
            fill=!other.isEmpty();
            this.gap=gap;
        }

        boolean valid(ServerPlayer p,boolean placed) {
            return p.level()==level && p.isAlive() && !p.isSpectator() && p.isUsingItem() && p.getUseItem()==tool
                    && p.getUsedItemHand()==InteractionHand.MAIN_HAND && p.getMainHandItem()==tool && !tool.isEmpty()
                    && p.getOffhandItem()==other && (fill ? waterBucket(other) : other.isEmpty())
                    && !p.getCooldowns().isOnCooldown(tool.getItem()) && gap.equals(inspect(p,placed ? gap.pos : null));
        }
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack,UseOnContext context) {
        var p=context.getPlayer();
        return p==null ? InteractionResult.PASS : use(context.getLevel(),p,context.getHand()).getResult();
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (hand!=InteractionHand.MAIN_HAND || !stack.is(this)) return InteractionResultHolder.pass(stack);
        if (!player.isAlive() || player.isSpectator() || player.isUsingItem() || player.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.fail(stack);
        if (!player.getOffhandItem().isEmpty() && !waterBucket(player.getOffhandItem())) {
            message(player,"bucket");
            return InteractionResultHolder.fail(stack);
        }
        var gap=inspect(player,null);
        if (gap==null) {
            message(player,"miss");
            return InteractionResultHolder.fail(stack);
        }
        var action=player instanceof ServerPlayer p ? new Use(p,gap) : null;
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer p && p.isUsingItem()) active.put(p,action);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return HOLD; }

    @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
        if (!(user instanceof ServerPlayer p)) return;
        var action=active.get(p);
        if (action==null || action.ticks!=HOLD-remaining || !action.valid(p,false)) p.stopUsingItem();
        else action.ticks++;
    }

    @Override public void onStopUsing(ItemStack stack,LivingEntity user,int remaining) {
        if (user instanceof ServerPlayer p) active.remove(p);
    }

    @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity user) {
        if (!(user instanceof ServerPlayer p)) return stack;
        var action=active.remove(p);
        if (action==null || action.tool!=stack || action.ticks!=HOLD || !action.valid(p,false)) return stack;
        if (!action.fill) message(p,action.gap.down ? "down" : "up");
        else if (!fill(p,action)) message(p,"blocked");
        return stack;
    }

    // 长按完成时已离开原本的 useOn。按 NeoForge 放置顺序暂存单格快照，
    // 保护事件及二次校验通过后才通知井底，由原版安排气泡柱更新。
    private static boolean fill(ServerPlayer p,Use action) {
        var w=action.level;
        if (w.captureBlockSnapshots || w.restoringBlockSnapshots || !w.capturedBlockSnapshots.isEmpty()) return false;
        var pos=action.gap.pos;
        var source=Blocks.WATER.defaultBlockState();
        w.captureBlockSnapshots=true;
        try {
            if (!w.setBlock(pos,source,Block.UPDATE_ALL)) return false;
        } finally {
            w.captureBlockSnapshots=false;
        }
        var before=w.capturedBlockSnapshots.removeFirst();
        boolean accepted=false;
        try {
            accepted=!EventHooks.onBlockPlace(p,before,Direction.UP) && action.valid(p,true) && w.getBlockState(pos)==source;
        } finally {
            if (!accepted && VaporCloud.loaded(w,pos) && w.getBlockState(pos)==source) {
                w.restoringBlockSnapshots=true;
                try {
                    before.restore(Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_CLIENTS);
                } finally {
                    w.restoringBlockSnapshots=false;
                }
            }
        }
        if (!accepted) return false;
        if (!p.getAbilities().instabuild) {
            p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.BUCKET));
            action.tool.hurtAndBreak(1,p,EquipmentSlot.MAINHAND);
        }
        p.getCooldowns().addCooldown(Wildlife.get(ID),10);
        source.onPlace(w,pos,before.getState(),false);
        w.markAndNotifyBlock(pos,w.getChunkAt(pos),before.getState(),source,Block.UPDATE_ALL,512);
        w.playSound(null,pos,SoundEvents.BUCKET_EMPTY,SoundSource.PLAYERS,1,1);
        w.gameEvent(p,GameEvent.FLUID_PLACE,pos);
        Wildlife.award(p,ID);
        return true;
    }
}
