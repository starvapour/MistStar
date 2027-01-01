package cn.miststar;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Suit extends ArmorItem {
    static final String TANK="eva_oxygen_tank";
    static final List<String> IDS=List.of("eva_helmet","eva_chestplate","eva_leggings","eva_boots",TANK);
    private static final String EXPOSURE="miststar_lunar_exposure";

    static void register(DeferredRegister<ArmorMaterial> materials,IEventBus bus) {
        var material=materials.register("eva",()->{
            var base=ArmorMaterials.IRON.value();
            return new ArmorMaterial(base.defense(),base.enchantmentValue(),base.equipSound(),
                    ()->Ingredient.of(Machines.item("resin_gasket")),List.of(new ArmorMaterial.Layer(Cocoon.id("eva"))),
                    base.toughness(),base.knockbackResistance());
        });
        for (var type:SiphonArmor.PIECES) Wildlife.item("eva_"+type.getName(),()->new Suit(material,type));
        Wildlife.item(TANK,Bottle::new);
        bus.addListener((RegisterCapabilitiesEvent e)->e.registerItem(Capabilities.FluidHandler.ITEM,
                (stack,ctx)->new DiveSuit.Cylinder(stack),Wildlife.get(TANK)));
        var events=NeoForge.EVENT_BUS;
        events.addListener(Suit::tick);
        events.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->clear(e.getEntity()));
        events.addListener((LivingIncomingDamageEvent e)->{
            if (e.getEntity() instanceof ServerPlayer p && p.level().dimension()==Transit.MOONS.get("to_storm")
                    && e.getSource().is(DamageTypes.LIGHTNING_BOLT) && sealed(p)) {
                e.setCanceled(true);
                p.clearFire();
            }
        });
    }

    private Suit(Holder<ArmorMaterial> material,Type type) {
        super(material,type,new Properties().durability(type.getDurability(22)));
    }

    private static net.minecraft.network.chat.MutableComponent text(String key,Object... args) {
        return Component.translatable("suit.miststar."+key,args);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        lines.add(text("seal").withColor(0x9ceafa));
    }

    static final class Bottle extends Item {
        Bottle() { super(new Properties().stacksTo(1)); }
        @Override public boolean isBarVisible(ItemStack stack) { return true; }
        @Override public int getBarWidth(ItemStack stack) { return Math.round(13f*DiveSuit.oxygen(stack)/DiveSuit.CAPACITY); }
        @Override public int getBarColor(ItemStack stack) { return DiveSuit.oxygen(stack)<=60?0xf5925f:0x66def0; }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.miststar.diving.oxygen",DiveSuit.oxygen(stack),DiveSuit.CAPACITY).withColor(0x80e2ff));
            lines.add(text("filler").withColor(0x99ccc9));
        }
    }

    static boolean sealed(Player player) {
        for (var part:SiphonArmor.PIECES)
            if (!(player.getItemBySlot(part.getSlot()).getItem() instanceof Suit piece) || piece.getType()!=part) return false;
        return true;
    }

    // 只接通随身的独立气瓶。副手优先，背包中下一只满瓶可自动接替
    static int supply(Player p,boolean consume) {
        var inv=p.getInventory();
        int total=0;
        for (int slot=-1;slot<inv.items.size();slot++) {
            var item=slot<0?p.getOffhandItem():inv.items.get(slot);
            if (!(item.getItem() instanceof Bottle)) continue;
            int amount=DiveSuit.oxygen(item);
            if (consume && total==0 && amount>0) {
                new DiveSuit.Cylinder(item).drain(1,FluidAction.EXECUTE);
                inv.setChanged();
            }
            total+=amount;
        }
        return total;
    }

    static Component safety(Player p,String route) {
        var hazard=text(switch (route) {
            case "to_ice" -> "vacuum";
            case "to_fire" -> "heat";
            default -> "storm";
        });
        int air=supply(p,false);
        return text(!sealed(p)?"open":air==0?"empty":"ready",hazard,air).copy().withColor(
                sealed(p) && air>60?0x8af5c2:0xff976f);
    }

    private static void effect(Player p,Holder<MobEffect> effect,boolean expose) {
        var old=p.getEffect(effect);
        if (expose) {
            if (old==null || old.getDuration()<=25) p.addEffect(new MobEffectInstance(effect,55,0,true,false,true));
        } else if (old!=null && old.isAmbient()) p.removeEffect(effect);
    }

    private static void clear(Player player) {
        player.getPersistentData().remove(EXPOSURE);
        effect(player,Conditions.VACUUM,false);
        effect(player,Conditions.HEAT,false);
        effect(player,Conditions.HYPOXIA,false);
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount%20!=0 || !p.isAlive() || !Transit.lunar(p.level())) return;
        if (p.isCreative() || p.isSpectator() || Transit.active(p)) {
            clear(p);
            return;
        }
        exposure(p);
    }

    static void exposure(ServerPlayer p) {
        var world=p.level().dimension();
        boolean pressurized=sealed(p);
        boolean vacuum=world==Transit.MOONS.get("to_ice") && !pressurized;
        boolean hot=world==Transit.MOONS.get("to_fire") && !pressurized;
        int air=pressurized?supply(p,true):0;
        effect(p,Conditions.VACUUM,vacuum);
        effect(p,Conditions.HEAT,hot);
        effect(p,Conditions.HYPOXIA,air==0);
        var data=p.getPersistentData();
        if (air>0) {
            data.remove(EXPOSURE);
            int remaining=air-1;
            if (remaining==60 || remaining==30 || remaining==10 || remaining==0)
                p.displayClientMessage(text("remaining",remaining).withColor(0xff9966),true);
            return;
        }
        int seconds=data.getInt(EXPOSURE)+1;
        data.putInt(EXPOSURE,seconds);
        if (seconds<=10 || seconds%5==0)
            p.displayClientMessage(text(pressurized?"no_oxygen":"leak").copy().withColor(0xff895c),true);
        // 留出穿戴、换瓶与使用调查终端返航的时间
        if (seconds>10 && seconds%2==0) {
            if (hot && seconds%4==0) p.hurt(p.damageSources().onFire(),3);
            else p.hurt(p.damageSources().drown(),vacuum?3:2);
        }
    }
}
