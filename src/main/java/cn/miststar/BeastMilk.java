package cn.miststar;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MilkBucketItem;

final class BeastMilk {
    static final String SUNBACK="sunback_milk_bucket", BELLHART="bellhart_milk_bucket";

    static void register() {
        for (String id:java.util.List.of(SUNBACK,BELLHART))
            Wildlife.item(id,()->new MilkBucketItem(new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    }

    static InteractionResult fill(Player player,InteractionHand hand,String milk) {
        player.playSound(SoundEvents.COW_MILK,1F,1F);
        player.setItemInHand(hand,ItemUtils.createFilledResult(player.getItemInHand(hand),player,Wildlife.get(milk).getDefaultInstance()));
        if (player instanceof ServerPlayer server) {
            var entry=server.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("miststar","field/two_milks"));
            if (entry!=null) server.getAdvancements().award(entry,milk);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }
}
