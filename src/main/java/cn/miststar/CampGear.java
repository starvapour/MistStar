package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class CampGear {
    private CampGear() {}

    static void register() {
        Wildlife.item("bellhart_pillow",Pillow::new);
        Wildlife.item("thaw_caddy",()->new Item(new Item.Properties().stacksTo(1)));
        Wildlife.item("remedy_case",Remedy::new);
        Wildlife.item("needle_lanyard",Lanyard::new);
    }

    // 床在检查时间和敌人之前就会尝试写重生点，只在这次原版调用中拦截对应床头
    private record Rest(ServerPlayer guest,BlockPos head) {}
    private static Rest rest;
    private record CampSite(BlockPos pos,AABB support) {}
    private static final WeakHashMap<ServerPlayer,CampSite> camping=new WeakHashMap<>();

    public static int sleepPercentage(ServerLevel world,int original) {
        if (PlanetEcology.nativeWorld(world)) return 50;
        if (!camping.isEmpty()) {
            for (var player:world.players()) {
                if (!player.isSpectator() && player.isSleeping() && camping.containsKey(player)) return 50;
            }
        }
        return original;
    }

    // 独立维度只读主世界的时钟，原版在 DerivedLevelData 上写入清晨时间不会生效。
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void dawn(SleepFinishedTimeEvent event) {
        if (event.getLevel() instanceof ServerLevel world && world.dimension()==Transit.STAR)
            world.getServer().overworld().setDayTime(event.getNewTime());
    }

    @SubscribeEvent
    public static void camp(CanContinueSleepingEvent event) {
        if (event.getProblem()!=Player.BedSleepingProblem.NOT_POSSIBLE_HERE
                || !(event.getEntity() instanceof ServerPlayer p)) return;
        var site=camping.get(p);
        if (site!=null && site.support!=null && p.getSleepingPos().filter(site.pos::equals).isPresent()
                && p.level().isEmptyBlock(site.pos) && p.level().getBlockCollisions(p,site.support).iterator().hasNext())
            event.setContinueSleeping(true);
    }

    @SubscribeEvent
    public static void wake(PlayerWakeUpEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) camping.remove(p);
    }

    // 原版主手的床交互先于副手物品，须在此确定实际持枕的手。
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void pillowBed(PlayerInteractEvent.RightClickBlock event) {
        var player=event.getEntity();
        if (event.getHand()!=InteractionHand.MAIN_HAND || player.isSpectator() || !player.isAlive()
                || event.getUseBlock()==TriState.FALSE || event.getUseItem()==TriState.FALSE
                || !player.isHolding(Wildlife.get("bellhart_pillow"))) return;
        var world=player.level();
        if (!(world.getBlockState(event.getPos()).getBlock() instanceof BedBlock) || !BedBlock.canSetSpawn(world)) return;
        var hand=player.getMainHandItem().getItem() instanceof Pillow?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND;
        event.setCanceled(true);
        event.setCancellationResult(Pillow.bed(player,hand,event));
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void preserve(PlayerSetSpawnEvent event) {
        if (rest!=null && event.getEntity()==rest.guest && !event.isForced()
                && event.getSpawnLevel()==rest.guest.level().dimension() && rest.head.equals(event.getNewSpawn()))
            event.setCanceled(true);
    }

    private static final class Pillow extends Item {
        Pillow() { super(new Properties().durability(64)); }

        @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) {
            return material.is(Wildlife.get("bellhart_leather"));
        }

        @Override public InteractionResultHolder<ItemStack> use(Level world,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if (player.isSpectator() || player.isSleeping() || !player.isAlive()
                    || player.pick(player.blockInteractionRange(),1,false).getType()!=HitResult.Type.MISS)
                return InteractionResultHolder.pass(stack);
            if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.success(stack);
            var pos=p.blockPosition();
            var problem=checkSite(p,pos);
            if (problem==null) {
                var start=p.position();
                var feet=p.getBoundingBox();
                var support=new AABB(feet.minX,feet.minY-0.05,feet.minZ,feet.maxX,feet.minY,feet.maxZ);
                // 原版会在 startSleepInBed 返回前播报所需人数。
                camping.put(p,new CampSite(pos,support));
                try {
                    problem=p.startSleepInBed(pos).left().orElse(null);
                } finally {
                    if (!p.isSleeping()) camping.remove(p);
                }
                if (problem==null) {
                    // 原版会移至床面高度，露营应留在玩家原来的地面上。
                    p.setPos(start);
                    stack.hurtAndBreak(1,p,LivingEntity.getSlotForHand(hand));
                    return InteractionResultHolder.consume(stack);
                }
            }
            if (problem.getMessage()!=null) p.displayClientMessage(problem.getMessage(),true);
            return InteractionResultHolder.fail(stack);
        }

        // 对无 FACING 属性的方块，NeoForge 会跳过原版的时间、障碍和敌怪判定。
        private static Player.BedSleepingProblem checkSite(ServerPlayer p,BlockPos pos) {
            var world=p.level();
            if (!BedBlock.canSetSpawn(world) || !world.dimensionType().natural())
                return Player.BedSleepingProblem.NOT_POSSIBLE_HERE;
            if (world.isDay()) return Player.BedSleepingProblem.NOT_POSSIBLE_NOW;
            if (!p.onGround() || p.isPassenger() || p.isInWaterOrBubble() || p.isInLava()
                    || !world.isEmptyBlock(pos) || !world.noCollision(p,p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(p.position())))
                return Player.BedSleepingProblem.OBSTRUCTED;
            if (!p.isCreative() && !world.getEntitiesOfClass(Monster.class,
                    AABB.ofSize(Vec3.atBottomCenterOf(pos),16,10,16),m->m.isPreventingPlayerRest(p)).isEmpty())
                return Player.BedSleepingProblem.NOT_SAFE;
            return null;
        }

        private static InteractionResult bed(Player player,InteractionHand hand,PlayerInteractEvent.RightClickBlock event) {
            Level world=player.level();
            BlockPos pos=event.getPos();
            var bed=world.getBlockState(pos);
            if (world.isClientSide) return InteractionResult.SUCCESS;
            if (!(player instanceof ServerPlayer p) || p.isSleeping()
                    || !p.canInteractWithBlock(pos,0) || !world.mayInteract(p,pos)) return InteractionResult.FAIL;
            var stack=p.getItemInHand(hand);
            var facing=bed.getValue(BedBlock.FACING);
            var head=bed.getValue(BedBlock.PART)==BedPart.HEAD?pos:pos.relative(facing);
            var foot=head.relative(facing.getOpposite());
            if (!world.getBlockState(head).is(bed.getBlock()) || !world.getBlockState(foot).is(bed.getBlock())
                    || world.getBlockState(head).getValue(BedBlock.PART)!=BedPart.HEAD
                    || world.getBlockState(foot).getValue(BedBlock.PART)!=BedPart.FOOT
                    || world.getBlockState(head).getValue(BedBlock.FACING)!=facing
                    || world.getBlockState(foot).getValue(BedBlock.FACING)!=facing
                    || world.getBlockState(head).getValue(BedBlock.OCCUPIED)) return InteractionResult.FAIL;
            var previous=rest;
            rest=new Rest(p,head);
            camping.put(p,new CampSite(head,null));
            try {
                var result=bed.useWithoutItem(world,p,event.getHitVec());
                if (p.isSleeping()) stack.hurtAndBreak(1,p,LivingEntity.getSlotForHand(hand));
                return result.consumesAction()?result:InteractionResult.FAIL;
            } finally {
                if (!p.isSleeping()) camping.remove(p);
                rest=previous;
            }
        }
    }

    @SubscribeEvent
    public static void warm(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.isAlive() && !p.isSpectator()
                && p.isHolding(Wildlife.get("thaw_caddy"))) warmHands(p);
    }

    static void warmHands(ServerPlayer p) {
        if (p.getTicksFrozen()>0) p.setTicksFrozen(0);
        p.removeEffect(Conditions.frost());
        if (p.tickCount%5!=0 || !DayNightEcology.active(p.level())) return;
        for (var shade:p.level().getEntitiesOfClass(FrostShade.class,p.getBoundingBox().inflate(6)))
            if (shade.distanceToSqr(p)<=36 && shade.hasLineOfSight(p)) CombatCounterplay.reveal(shade);
    }

    private static final class Lanyard extends Item {
        Lanyard() { super(new Properties().durability(64)); }
        @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) {
            return material.is(Wildlife.get("silkbind_spider_silk"));
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(Component.translatable("camp.miststar.tether").withStyle(ChatFormatting.GRAY));
        }
    }

    static boolean lanyard(ItemStack stack) { return stack.getItem() instanceof Lanyard; }

    // 仅在快捷栏丢弃前拦下请求，客户端预测移除的槽位由服务端重发
    public static boolean tether(ServerPlayer p) {
        var loop=p.getOffhandItem();
        var tool=p.getMainHandItem();
        if (!lanyard(loop) || p.isShiftKeyDown() || p.isSpectator()
                || p.containerMenu!=p.inventoryMenu || !p.isAlive() || !tool.isDamageableItem()
                || tool.getCount()!=1 || !tool.getItem().canFitInsideContainerItems()
                || tool.getItem() instanceof ArmorItem || tool.getItem() instanceof ElytraItem) return false;
        if (!p.getCooldowns().isOnCooldown(loop.getItem())) {
            p.getCooldowns().addCooldown(loop.getItem(),12);
            loop.hurtAndBreak(1,p,EquipmentSlot.OFFHAND);
            p.playNotifySound(SoundEvents.LEASH_KNOT_PLACE,p.getSoundSource(),.8f,1.3f);
        }
        p.inventoryMenu.sendAllDataToRemote();
        return true;
    }

    static final class Remedy extends Item {
        static final int CAPACITY=9;
        Remedy() { super(new Properties().stacksTo(1)); }
        @Override public boolean canFitInsideContainerItems() { return false; }
        @Override public boolean canContinueUsing(ItemStack before,ItemStack now) { return before==now; }

        static ItemContainerContents contents(ItemStack box) {
            return box.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
        }

        static void store(ItemStack box,List<ItemStack> slots) {
            var contents=ItemContainerContents.fromItems(slots);
            if (contents==ItemContainerContents.EMPTY) box.remove(DataComponents.CONTAINER);
            else box.set(DataComponents.CONTAINER,contents);
        }

        static boolean accepts(ItemStack dose) {
            return PrismaticTowel.accepts(dose) && (dose.is(Items.POTION) || dose.is(Items.HONEY_BOTTLE)
                    || dose.is(Wildlife.get(RadiantScorpion.SHELL)) || dose.is(Wildlife.get("leaper_chowder"))
                    && dose.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getBoolean("MiststarAurora"));
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(Component.translatable("camp.miststar.load").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("camp.miststar.cure").withStyle(ChatFormatting.GRAY));
            var doses=contents(stack).nonEmptyStream().toList();
            if (!doses.isEmpty()) {
                lines.add(Component.translatable("camp.miststar.ready",doses.getFirst().getHoverName(),doses.size())
                        .withStyle(ChatFormatting.AQUA));
                for (int i=1;i<doses.size();i++) lines.add(doses.get(i).getHoverName().copy().withStyle(ChatFormatting.GRAY));
            }
        }

        @Override public InteractionResultHolder<ItemStack> use(Level world,Player p,InteractionHand hand) {
            var box=p.getItemInHand(hand);
            if (!box.is(this) || p.isSpectator() || !p.isAlive() || p.containerMenu!=p.inventoryMenu || p.isUsingItem()
                    || p.getCooldowns().isOnCooldown(this))
                return InteractionResultHolder.pass(box);
            if (p.isShiftKeyDown() || !contents(box).nonEmptyItems().iterator().hasNext()) {
                if (p instanceof ServerPlayer server)
                    server.openMenu(new SimpleMenuProvider((id,inv,owner)->new RemedyMenu(id,inv,hand),box.getHoverName()));
                return InteractionResultHolder.sidedSuccess(box,world.isClientSide);
            }
            p.startUsingItem(hand);
            return InteractionResultHolder.consume(box);
        }

        @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return 6; }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.DRINK; }

        @Override public ItemStack finishUsingItem(ItemStack box,Level world,LivingEntity user) {
            if (!(user instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || p.containerMenu!=p.inventoryMenu
                    || p.getUseItem()!=box || p.getItemInHand(p.getUsedItemHand())!=box || p.getCooldowns().isOnCooldown(this)) return box;
            var slots=NonNullList.withSize(CAPACITY,ItemStack.EMPTY);
            contents(box).copyInto(slots);
            var next=slots.stream().filter(s->!s.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
            if (!accepts(next)) return box;
            // 保留空位和原有顺序，先扣一份再由原物品处理药效和空容器
            var dose=next.split(1);
            store(box,slots);
            p.getCooldowns().addCooldown(this,12);
            var before=dose.copy();
            var result=dose.finishUsingItem(world,p);
            result=EventHooks.onItemUseFinish(p,before,0,result);
            if (before.is(Items.HONEY_BOTTLE) || before.is(Wildlife.get(RadiantScorpion.SHELL)))
                p.removeEffect(Conditions.venom());
            if (!result.isEmpty()) p.getInventory().placeItemBackInInventory(result);
            return box;
        }
    }
}
