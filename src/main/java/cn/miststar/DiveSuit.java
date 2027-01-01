package cn.miststar;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.registries.DeferredRegister;

final class DiveSuit extends ArmorItem {
    static final int CAPACITY=1000;
    private static final String OXYGEN="miststar_oxygen", BREATH="miststar_dive_ticks";
    private static final AttributeModifier FINS=new AttributeModifier(Cocoon.id("diving_fins"),1,
            AttributeModifier.Operation.ADD_VALUE);

    static void register(DeferredRegister<ArmorMaterial> materials,IEventBus bus) {
        var material=materials.register("diving",()->{
            var base=ArmorMaterials.LEATHER.value();
            return new ArmorMaterial(base.defense(),base.enchantmentValue(),base.equipSound(),
                    ()->Ingredient.of(Wildlife.get("resin_gasket")),
                    List.of(new ArmorMaterial.Layer(Cocoon.id("diving"))),base.toughness(),base.knockbackResistance());
        });
        for (var type:SiphonArmor.PIECES)
            Wildlife.item("diving_"+type.getName(),()->new DiveSuit(material,type));
        Wildlife.item("diving_gloves",Gloves::new);
        bus.addListener((RegisterCapabilitiesEvent event)->event.registerItem(Capabilities.FluidHandler.ITEM,
                (stack,ctx)->new Cylinder(stack),Wildlife.get("diving_chestplate")));
        var events=NeoForge.EVENT_BUS;
        events.addListener(EventPriority.LOWEST,DiveSuit::breathe);
        events.addListener(DiveSuit::mine);
        events.addListener((ItemAttributeModifierEvent event)->{
            if (piece(event.getItemStack(),Type.BOOTS))
                event.addModifier(Attributes.WATER_MOVEMENT_EFFICIENCY,FINS,EquipmentSlotGroup.FEET);
        });
        // 铁砧保留左槽的组件，砂轮双件修补可能丢弃其中一件的组件
        events.addListener((AnvilUpdateEvent event)->{
            if (oxygen(event.getRight())>0) event.setCanceled(true);
        });
        events.addListener((GrindstoneEvent.OnPlaceItem event)->{
            if (!event.getTopItem().isEmpty() && !event.getBottomItem().isEmpty()
                    && (oxygen(event.getTopItem())>0 || oxygen(event.getBottomItem())>0)) event.setCanceled(true);
        });
    }

    private DiveSuit(Holder<ArmorMaterial> material,Type type) {
        super(material,type,new Item.Properties().durability(type.getDurability(12)));
    }

    private static boolean piece(ItemStack stack,Type type) {
        return stack.getCount()==1 && stack.getItem() instanceof DiveSuit suit && suit.getType()==type;
    }

    // 工作台的双件修补会创建没有氧气数据的新胸甲
    @Override public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && oxygen(stack)==0;
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        if (getType()==Type.CHESTPLATE) lines.add(Component.translatable("tooltip.miststar.diving.oxygen",
                oxygen(stack),CAPACITY).withColor(0x80e2ff));
        if (getType()==Type.LEGGINGS) lines.add(Component.translatable("tooltip.miststar.diving.buoyancy").withColor(0x80e2ff));
    }

    static void holdDepth(Player player) {
        if (!player.isInWater() || !piece(player.getItemBySlot(EquipmentSlot.LEGS),Type.LEGGINGS)
                || !player.isEyeInFluid(FluidTags.WATER) || player.isSwimming() || player.isPassenger()
                || player.getAbilities().flying || player.isSpectator() || player.hurtTime>0
                || player.getInBlockState().is(Blocks.BUBBLE_COLUMN)) return;
        var motion=player.getDeltaMovement();
        player.setDeltaMovement(motion.x,0,motion.z);
    }

    private static boolean vessel(ItemStack stack) {
        return piece(stack,Type.CHESTPLATE) || stack.getCount()==1 && stack.getItem() instanceof Suit.Bottle;
    }

    static int oxygen(ItemStack stack) {
        if (!vessel(stack)) return 0;
        var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY);
        return Math.clamp(data.copyTag().getInt(OXYGEN),0,CAPACITY);
    }

    private static void store(ItemStack stack,int amount) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{
            if (amount==0) tag.remove(OXYGEN);
            else tag.putInt(OXYGEN,amount);
        });
    }

    record Cylinder(ItemStack stack) implements IFluidHandlerItem {
        @Override public ItemStack getContainer() { return stack; }
        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) { return tank==0?CAPACITY:0; }
        @Override public FluidStack getFluidInTank(int tank) {
            int amount=tank==0?oxygen(stack):0;
            return amount>0?new FluidStack(ReactorGases.oxygen(),amount):FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank,FluidStack fluid) {
            return tank==0 && fluid.is(ReactorGases.oxygen()) && fluid.isComponentsPatchEmpty();
        }
        @Override public int fill(FluidStack fluid,FluidAction action) {
            if (!vessel(stack) || fluid.isEmpty() || !isFluidValid(0,fluid)) return 0;
            int current=oxygen(stack);
            int accepted=Math.min(CAPACITY-current,fluid.getAmount());
            if (accepted>0 && action.execute()) store(stack,current+accepted);
            return accepted;
        }
        @Override public FluidStack drain(FluidStack fluid,FluidAction action) {
            return isFluidValid(0,fluid)?drain(fluid.getAmount(),action):FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int amount,FluidAction action) {
            int current=oxygen(stack);
            int taken=Math.min(current,amount);
            if (taken<=0) return FluidStack.EMPTY;
            if (action.execute()) store(stack,current-taken);
            return new FluidStack(ReactorGases.oxygen(),taken);
        }
    }

    private static void breathe(LivingBreatheEvent event) {
        if (event.canBreathe() || !(event.getEntity() instanceof Player player) || !player.isAlive()
                || player.isCreative() || player.isSpectator() || !player.isEyeInFluid(FluidTags.WATER)
                || !piece(player.getItemBySlot(EquipmentSlot.HEAD),Type.HELMET)) return;
        var tank=player.getItemBySlot(EquipmentSlot.CHEST);
        int supply=oxygen(tank);
        if (supply==0) return;
        event.setCanBreathe(true);
        event.setRefillAirAmount(4);
        if (!(player instanceof ServerPlayer server)) return;
        // 零散的水下呼吸也累计，装备数据每消耗一毫桶才同步一次
        var data=server.getPersistentData();
        int ticks=data.getInt(BREATH)+1;
        if (ticks==1) Wildlife.award(server,"first_dive");
        if (ticks>=20) {
            store(tank,supply-1);
            data.remove(BREATH);
        } else data.putInt(BREATH,ticks);
    }

    static final class Gloves extends Item {
        Gloves() { super(new Properties().stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.miststar.diving.gloves").withColor(0x80e2ff));
        }
    }

    private static boolean gloves(Player player,boolean visible) {
        if (player.getOffhandItem().getItem() instanceof Gloves) return true;
        return player instanceof ServerPlayer server?WornRing.gloves(server,visible):RingAppearance.gloves(player,visible);
    }

    static boolean glovesVisible(Player player) { return gloves(player,true); }

    private static void mine(PlayerEvent.BreakSpeed event) {
        var player=event.getEntity();
        if (!player.isEyeInFluid(FluidTags.WATER) || !gloves(player,false)) return;
        // 只抵消原版水下和悬浮惩罚，水下速掘已生效时不重复增幅
        double water=player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
        double scale=(player.onGround()?1:5)/Math.clamp(water,.2,1);
        event.setNewSpeed((float)(event.getNewSpeed()*scale));
    }
}
