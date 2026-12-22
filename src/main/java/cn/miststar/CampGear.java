package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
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

        @Override public InteractionResult onItemUseFirst(ItemStack stack,UseOnContext ctx) {
            Level world=ctx.getLevel();
            BlockPos pos=ctx.getClickedPos();
            var bed=world.getBlockState(pos);
            if (!(bed.getBlock() instanceof BedBlock) || ctx.getHand()!=InteractionHand.MAIN_HAND
                    || !BedBlock.canSetSpawn(world) || !PlanetEcology.nativeWorld(world)) return InteractionResult.PASS;
            if (world.isClientSide) return InteractionResult.SUCCESS;
            if (!(ctx.getPlayer() instanceof ServerPlayer p) || p.getMainHandItem()!=stack || p.isSleeping()
                    || p.isSpectator() || !p.canInteractWithBlock(pos,0) || !world.mayInteract(p,pos)) return InteractionResult.FAIL;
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
            try {
                var hit=new BlockHitResult(ctx.getClickLocation(),ctx.getClickedFace(),pos,ctx.isInside());
                var result=bed.useWithoutItem(world,p,hit);
                if (p.isSleeping()) stack.hurtAndBreak(1,p,EquipmentSlot.MAINHAND);
                return result.consumesAction()?result:InteractionResult.FAIL;
            } finally {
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

    // 仅在快捷栏丢弃前拦下请求，客户端预测移除的槽位由服务端重发
    public static boolean tether(ServerPlayer p) {
        var loop=p.getOffhandItem();
        var tool=p.getMainHandItem();
        if (!(loop.getItem() instanceof Lanyard) || p.isShiftKeyDown() || p.isCreative() || p.isSpectator()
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
        Remedy() { super(new Properties().stacksTo(1)); }
        @Override public boolean canFitInsideContainerItems() { return false; }

        static List<ItemStack> doses(ItemStack box) {
            return new ArrayList<>(box.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY)
                    .nonEmptyStream().toList());
        }

        private static boolean accepts(ItemStack dose) {
            return PrismaticTowel.accepts(dose) && (dose.is(Items.POTION) || dose.is(Items.HONEY_BOTTLE)
                    || dose.is(Wildlife.get(RadiantScorpion.SHELL)) || dose.is(Wildlife.get("leaper_chowder"))
                    && dose.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getBoolean("MiststarAurora"));
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(Component.translatable("camp.miststar.load").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("camp.miststar.cure").withStyle(ChatFormatting.GRAY));
            for (var dose:doses(stack)) lines.add(dose.getHoverName().copy().withStyle(ChatFormatting.AQUA));
        }

        @Override public InteractionResultHolder<ItemStack> use(Level world,Player p,InteractionHand hand) {
            var box=p.getItemInHand(hand);
            if (hand!=InteractionHand.MAIN_HAND || p.isSpectator() || !p.isAlive() || p.containerMenu!=p.inventoryMenu)
                return InteractionResultHolder.pass(box);
            var contents=doses(box);
            if (!p.isShiftKeyDown()) {
                if (contents.isEmpty()) return InteractionResultHolder.pass(box);
                p.startUsingItem(hand);
                return InteractionResultHolder.consume(box);
            }

            var dose=p.getOffhandItem();
            if (dose.isEmpty() && contents.size()==2) Collections.swap(contents,0,1);
            else if (contents.size()<2 && accepts(dose)) {
                contents.add(dose.copyWithCount(1));
                if (!world.isClientSide) dose.shrink(1);
            } else return InteractionResultHolder.fail(box);
            if (!world.isClientSide) {
                box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(contents));
                p.displayClientMessage(Component.translatable("camp.miststar.ready",contents.getFirst().getHoverName(),contents.size()),true);
            }
            return InteractionResultHolder.sidedSuccess(box,world.isClientSide);
        }

        @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return 6; }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.DRINK; }

        @Override public ItemStack finishUsingItem(ItemStack box,Level world,LivingEntity user) {
            if (!(user instanceof ServerPlayer p) || p.getMainHandItem()!=box || !p.isAlive() || p.isSpectator()) return box;
            var contents=doses(box);
            if (contents.isEmpty() || !accepts(contents.getFirst())) return box;
            // 先移出本次用量，再交给原物品与食用结束事件处理药效、抗电和空容器
            var dose=contents.removeFirst();
            if (contents.isEmpty()) box.remove(DataComponents.CONTAINER);
            else box.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(contents));
            var before=dose.copy();
            var result=dose.finishUsingItem(world,p);
            result=EventHooks.onItemUseFinish(p,before,0,result);
            if (before.is(Items.HONEY_BOTTLE) || before.is(Wildlife.get(RadiantScorpion.SHELL)))
                p.removeEffect(Conditions.venom());
            if (!result.isEmpty()) p.getInventory().placeItemBackInInventory(result);
            p.getCooldowns().addCooldown(this,12);
            return box;
        }
    }
}
