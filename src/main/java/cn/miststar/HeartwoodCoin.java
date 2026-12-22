package cn.miststar;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;

/** Personal keepsakes. No official face value or conversion to the four modern currencies. */
final class HeartwoodCoin extends Item {
    static final String BASE="moonprayer_heartwood_coin_";
    static final String COPPER=BASE+"copper", SILVER=BASE+"silver", GOLD=BASE+"gold";
    private static final String MSG="message.miststar.heartwood_coin.";
    static void register() {
        for(String id:List.of(COPPER,SILVER,GOLD))Wildlife.item(id,HeartwoodCoin::new);
    }
    private HeartwoodCoin(){super(new Properties());}
    static boolean back(ItemStack stack) {
        var value=stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return value!=null && value.value()==1;
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext ctx,List<Component> out,TooltipFlag flags) {
        super.appendHoverText(stack,ctx,out,flags);
        out.add(Component.translatable(MSG+(back(stack)?"furball":"sea")).withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable(MSG+"tip").withStyle(ChatFormatting.GRAY));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(!level.isClientSide && !player.isSpectator()) {
            if(player instanceof ServerPlayer p)OFFERS.remove(p);
            if(back(stack))stack.remove(DataComponents.CUSTOM_MODEL_DATA);
            else stack.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(1));
            player.displayClientMessage(Component.translatable(MSG+(back(stack)?"furball":"sea")),true);
            if(back(stack))Wildlife.award(player,"small_sea");
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    // Neither player relinquishes an item until the second explicit gesture. No inventory overflow.
    private record Offer(UUID to,int targetId,int slot,int otherSlot,ItemStack mine,ItemStack theirs,long at) {
        boolean confirms(ServerPlayer first,ServerPlayer second,long now) {
            return to.equals(second.getUUID()) && targetId==second.getId() && now>=at && now-at<=200 &&
                    slot==first.getInventory().selected && otherSlot==second.getInventory().selected &&
                    ItemStack.matches(mine,first.getMainHandItem()) && ItemStack.matches(theirs,second.getMainHandItem());
        }
    }
    private static final Map<ServerPlayer,Offer> OFFERS=new WeakHashMap<>();

    @Override public InteractionResult interactLivingEntity(ItemStack stack,Player player,LivingEntity target,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || !(target instanceof Player))
            return InteractionResult.PASS;
        if(player.level().isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer a) || !(target instanceof ServerPlayer b) || a==b || !a.isAlive() ||
                !b.isAlive() || a.level()!=b.level() || a.distanceToSqr(b)>9 || !a.hasLineOfSight(b) ||
                !b.hasLineOfSight(a) || a.isSpectator() || b.isSpectator() || a.isCreative() || b.isCreative())
            return InteractionResult.FAIL;
        ItemStack left=a.getMainHandItem(),right=b.getMainHandItem();
        OFFERS.remove(a);
        if(left.getItem()!=this || left.getCount()!=1 || !(right.getItem() instanceof HeartwoodCoin) || right.getCount()!=1) {
            a.displayClientMessage(Component.translatable(MSG+"single"),true);
            return InteractionResult.CONSUME;
        }
        long now=a.level().getGameTime();
        var first=OFFERS.get(b);
        if(first!=null && first.confirms(b,a,now)) {
            OFFERS.remove(b);
            a.setItemInHand(hand,right.copy());
            b.setItemInHand(hand,left.copy());
            a.displayClientMessage(Component.translatable(MSG+"received",right.getItem().getDescription()),true);
            b.displayClientMessage(Component.translatable(MSG+"received",left.getItem().getDescription()),true);
        } else {
            OFFERS.put(a,new Offer(b.getUUID(),b.getId(),a.getInventory().selected,b.getInventory().selected,left.copy(),right.copy(),now));
            a.displayClientMessage(Component.translatable(MSG+"wait",b.getDisplayName()),true);
            b.displayClientMessage(Component.translatable(MSG+"offer",a.getDisplayName(),left.getItem().getDescription(),right.getItem().getDescription()),true);
        }
        return InteractionResult.CONSUME;
    }
}
