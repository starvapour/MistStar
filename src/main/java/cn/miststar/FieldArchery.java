package cn.miststar;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
public final class FieldArchery extends BowItem {
    static final String SHORT="arcbamboo_bow", SEA="silverweb_bow", LONG="qiyue_longbow";
    static final String FIRE="firegod_burst_arrow", SILK="silkbind_arrow", SEEK="prismcoat_arrow",
            ECHO="echo_lure_arrow", ARC="bell_crown_arrow";
    static final List<String> BOWS=List.of(SHORT,SEA,LONG), ARROWS=List.of(FIRE,SILK,SEEK,ECHO,ARC);
    static final DeferredHolder<EntityType<?>, EntityType<FieldArcheryArrow>> TYPE=Miststar.ENTITIES.register("field_arrow",()->
            EntityType.Builder.<FieldArcheryArrow>of(FieldArcheryArrow::new,MobCategory.MISC)
                    .sized(.5f,.5f).eyeHeight(.13f).clientTrackingRange(4).updateInterval(20).build("miststar:field_arrow"));

    static void register() {
        Wildlife.item(SHORT,()->new FieldArchery(SHORT,14,288));
        Wildlife.item(SEA,()->new FieldArchery(SEA,20,384));
        Wildlife.item(LONG,()->new FieldArchery(LONG,26,512));
        for (var id:ARROWS) Wildlife.item(id,()->new Head(id));
    }

    @SubscribeEvent public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(()->ARROWS.forEach(id->DispenserBlock.registerProjectileBehavior(Wildlife.get(id))));
    }

    private final String id;
    private final int ticks;
    private FieldArchery(String id,int ticks,int durability) {
        super(new Properties().durability(durability));
        this.id=id;
        this.ticks=ticks;
    }

    int drawTicks(ItemStack stack) { return RangedGear.rhythm(stack,ticks); }

    @Override public void releaseUsing(ItemStack stack,Level level,LivingEntity shooter,int remaining) {
        // 只归一实际拉弓时长，弹药、附魔、消耗和取消事件仍走原版弓
        int duration=getUseDuration(stack,shooter);
        int charge=Math.min(20,(duration-remaining)*20/drawTicks(stack));
        super.releaseUsing(stack,level,shooter,duration-charge);
    }

    @Override protected Projectile createProjectile(Level world,LivingEntity shooter,ItemStack bow,ItemStack ammo,boolean full) {
        // 银丝弓的普通箭也使用带水阻同步的箭体，药箭和光灵箭保留各自行为
        if (id.equals(SEA) && ammo.is(Items.ARROW)) {
            var arrow=new FieldArcheryArrow(world,shooter,ammo,bow);
            arrow.setCritArrow(full);
            return arrow;
        }
        var shot=super.createProjectile(world,shooter,bow,ammo,full);
        if (id.equals(SHORT) && shot instanceof AbstractArrow arrow) arrow.setBaseDamage(arrow.getBaseDamage()*.8);
        return shot;
    }

    @Override protected void shootProjectile(LivingEntity shooter,Projectile shot,int index,float speed,float spread,float yaw,LivingEntity target) {
        boolean boost=id.equals(LONG) && shot instanceof AbstractArrow arrow && arrow.isCritArrow();
        super.shootProjectile(shooter,shot,index,boost?speed*1.2f:speed,spread,yaw,target);
    }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) {
        return switch (id) {
            case SHORT -> material.is(Wildlife.get("arcbamboo")) || material.is(Wildlife.get("arcbamboo_harvest"));
            case SEA -> material.is(Miststar.FIBER.get());
            default -> material.is(Wildlife.get("forgewire_vine_segment"));
        };
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar."+id).withStyle(ChatFormatting.GRAY));
    }

    private static final class Head extends ArrowItem {
        private final String id;
        Head(String id) { super(new Properties()); this.id=id; }

        @Override public AbstractArrow createArrow(Level level,ItemStack ammo,LivingEntity shooter,ItemStack weapon) {
            return new FieldArcheryArrow(level,shooter,ammo,weapon);
        }

        @Override public Projectile asProjectile(Level level,Position pos,ItemStack stack,Direction direction) {
            return new FieldArcheryArrow(level,pos,stack);
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.miststar."+id).withStyle(ChatFormatting.GRAY));
        }
    }
}
