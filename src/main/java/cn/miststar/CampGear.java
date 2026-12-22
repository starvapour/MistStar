package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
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
