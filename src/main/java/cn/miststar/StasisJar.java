package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.registries.DeferredHolder;

final class StasisJar extends Item {
    static final String ID="stasis_jar",EMPTY="spent_stasis_jar",FULL="filled_stasis_jar";
    enum Metal {
        COPPER(""),IRON("iron_"),GOLD("gold_"),NETHERITE("netherite_"),
        QUARTZ("quartz_"),EMERALD("emerald_"),DIAMOND("diamond_");

        final String id,spentId,filledId;
        final DeferredHolder<Item, Item> ready,spent,filled;
        final DeferredHolder<Block, Block> block;
        Metal(String prefix) {
            id=prefix+ID;
            spentId="spent_"+id;
            filledId="filled_"+id;
            block=Miststar.BLOCKS.register(filledId,StasisDisplayBlock::new);
            ready=Miststar.ITEMS.register(id,()->new StasisJar(this));
            spent=Miststar.ITEMS.register(spentId,()->new StasisJar(this));
            filled=Miststar.ITEMS.register(filledId,()->new Full(this));
        }
    }

    static final DeferredHolder<Block, Block> BLOCK=Metal.COPPER.block;
    static final DeferredHolder<Item, Item> READY=Metal.COPPER.ready,SPENT=Metal.COPPER.spent,FILLED=Metal.COPPER.filled;
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StasisDisplay>> DISPLAY=Miststar.ANCHORS.register(FULL,()->
            BlockEntityType.Builder.of(StasisDisplay::new,Arrays.stream(Metal.values()).map(m->m.block.get()).toArray(Block[]::new)).build(null));
    static final float LIMIT=5f;
    private final Metal metal;

    private StasisJar(Metal metal) {
        super(new Properties().stacksTo(16));
        this.metal=metal;
    }

    static Metal metal(ItemStack stack) {
        if (stack.getItem() instanceof StasisJar jar) return jar.metal;
        return stack.getItem() instanceof Full jar?jar.metal:null;
    }

    static Metal metal(Block block) {
        for (var m:Metal.values()) if (block==m.block.get()) return m;
        throw new IllegalArgumentException("Not a stasis display");
    }

    static boolean filled(Item item) {return item instanceof Full;}

    private static boolean ready(ItemStack stack) {
        return stack.getItem() instanceof StasisJar jar && stack.is(jar.metal.ready.get());
    }

    static void register() {
        for (var m:Metal.values()) {
            Wildlife.GOODS.put(m.id,m.ready);
            Wildlife.GOODS.put(m.spentId,m.spent);
            Wildlife.GOODS.put(m.filledId,m.filled);
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,StasisJar::specific);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,StasisJar::interact);
        StasisEcho.register();
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(text(ready(stack)?"ready":"spent"));
    }

    private static Component text(String key,Object... args) {return Component.translatable("jar.miststar."+key,args);}

    private static InteractionResult deny(Player p,String key) {
        if (!p.level().isClientSide) p.displayClientMessage(text(key),true);
        return InteractionResult.FAIL;
    }

    private static void specific(PlayerInteractEvent.EntityInteractSpecific event) {
        var result=handle(event,event.getTarget());
        if (result==InteractionResult.PASS) return;
        event.setCanceled(true);
        event.setCancellationResult(result);
    }

    private static void interact(PlayerInteractEvent.EntityInteract event) {
        var result=handle(event,event.getTarget());
        if (result==InteractionResult.PASS) return;
        event.setCanceled(true);
        event.setCancellationResult(result);
    }

    private static InteractionResult handle(PlayerInteractEvent event,Entity target) {
        var p=event.getEntity();
        if (!ready(event.getItemStack()) || p.isSpectator()) return InteractionResult.PASS;
        if (target instanceof PartEntity<?> part) target=part.getParent();
        if (!(target instanceof LivingEntity mob) || mob instanceof ArmorStand) return InteractionResult.PASS;
        return capture(p,event.getHand(),mob);
    }

    static InteractionResult capture(Player p,InteractionHand hand,LivingEntity mob) {
        var stack=p.getItemInHand(hand);
        if (!ready(stack) || !mob.isAlive() || mob.isRemoved() || p==mob || mob.isSpectator()) return InteractionResult.FAIL;
        if (p.level().isClientSide) return InteractionResult.SUCCESS;
        if (mob.getHealth()>LIMIT) return deny(p,"strong");
        if (!StasisBosses.allowed(mob)) return deny(p,"practice");
        var level=(ServerLevel)p.level();
        var data=snapshot(mob);
        var full=packed(mob,data,metal(stack));
        copyLabel(stack,full);
        StasisArchive.get(level).store(data);
        if (!(mob instanceof Player)) {
            StasisBosses.taken(level,mob);
            if (mob instanceof Mob m && m.isLeashed()) m.dropLeash(true,true);
            mob.discard();
        }
        stack.shrink(1);
        if (stack.isEmpty()) p.setItemInHand(hand,full);
        else p.getInventory().placeItemBackInInventory(full);
        p.getCooldowns().addCooldown(full.getItem(),8);
        effect(level,mob.position(),true);
        Wildlife.award(p,"still_moment");
        return InteractionResult.CONSUME;
    }

    static CompoundTag snapshot(LivingEntity mob) {
        var data=new CompoundTag();
        if (mob instanceof ServerPlayer player) {
            // 真人仅贡献外观，不调用玩家存档序列化，也不改变其位置、血量或背包
            StasisEcho.capture(player,data);
        } else {
            mob.saveWithoutId(data);
            data.remove("Passengers");
            data.remove("leash");
            StasisBosses.snapshot(mob,data);
        }
        data.putString("id",EntityType.getKey(mob.getType()).toString());
        data.putUUID("StasisToken",UUID.randomUUID());
        data.putInt("StasisAge",mob.tickCount);
        data.putFloat("StasisSwing",mob.getAttackAnim(1));
        data.putFloat("StasisWalk",mob.walkAnimation.position());
        data.putFloat("StasisSpeed",mob.walkAnimation.speed());
        data.putFloat("StasisBody",mob.yBodyRot);
        data.putFloat("StasisHead",mob.yHeadRot);
        data.putFloat("StasisPitch",mob.getXRot());
        data.putString("StasisPose",mob.getPose().name());
        data.putBoolean("StasisBaby",mob.isBaby());
        return data;
    }

    private static void copyLabel(ItemStack from,ItemStack to) {
        var label=from.get(DataComponents.CUSTOM_NAME);
        if (label!=null) to.set(DataComponents.CUSTOM_NAME,label);
    }

    static ItemStack emptied(ItemStack source,boolean spent) {
        var m=metal(source);
        var out=new ItemStack(spent?m.spent.get():m.ready.get());
        copyLabel(source,out);
        return out;
    }

    static ItemStack transfer(ItemStack source,ItemStack destination) {
        var out=new ItemStack(metal(destination).filled.get());
        out.set(DataComponents.CUSTOM_DATA,source.get(DataComponents.CUSTOM_DATA));
        out.set(DataComponents.ITEM_NAME,source.get(DataComponents.ITEM_NAME));
        copyLabel(destination,out);
        return out;
    }

    static ItemStack packed(LivingEntity mob,CompoundTag data,Metal material) {
        var full=new ItemStack(material.filled.get());
        var view=data.copy();
        for (var key:PRIVATE_FIELDS) view.remove(key);
        view.putInt("StasisPhase",mob.getId());
        if (!(mob instanceof Player)) {
            view.putUUID("StasisVariant",mob.getUUID());
            var values=mob.getEntityData().getNonDefaultValues();
            if (values!=null) {
                // 坐姿、耳尾、展翼和变色等短时姿态常不写进实体存档，只在模型快照保留同步标志
                var flags=new CompoundTag();
                for (var v:values) {
                    String k=Integer.toString(v.id());
                    if (v.serializer()==EntityDataSerializers.BYTE) flags.putByte(k,(Byte)v.value());
                    if (v.serializer()==EntityDataSerializers.BOOLEAN) flags.putShort(k,(short)((Boolean)v.value()?1:0));
                    if (v.serializer()==EntityDataSerializers.INT) flags.putInt(k,(Integer)v.value());
                    if (v.serializer()==EntityDataSerializers.FLOAT) flags.putFloat(k,(Float)v.value());
                }
                view.put("StasisFlags",flags);
            }
        }
        StasisTooltip.capture(mob,view);
        full.set(DataComponents.CUSTOM_DATA,CustomData.of(view));
        full.set(DataComponents.ITEM_NAME,text(mob instanceof Player?"image":"occupied",mob.getName()));
        return full;
    }

    static void applyVisualFlags(LivingEntity preview,CompoundTag view) {
        var flags=view.getCompound("StasisFlags");
        var updates=new ArrayList<DataValue<?>>();
        for (var k:flags.getAllKeys()) {
            int id=Integer.parseInt(k);
            switch (flags.getTagType(k)) {
                case net.minecraft.nbt.Tag.TAG_BYTE -> updates.add(new DataValue<>(id,EntityDataSerializers.BYTE,flags.getByte(k)));
                case net.minecraft.nbt.Tag.TAG_SHORT -> updates.add(new DataValue<>(id,EntityDataSerializers.BOOLEAN,flags.getShort(k)!=0));
                case net.minecraft.nbt.Tag.TAG_INT -> updates.add(new DataValue<>(id,EntityDataSerializers.INT,flags.getInt(k)));
                case net.minecraft.nbt.Tag.TAG_FLOAT -> updates.add(new DataValue<>(id,EntityDataSerializers.FLOAT,flags.getFloat(k)));
            }
        }
        if (!updates.isEmpty()) preview.getEntityData().assignValues(updates);
    }

    private static final Set<String> PRIVATE_FIELDS=Set.of("Pos","UUID","Brain","Items","Inventory","Offers",
            "neoforge:attachments","NeoForgeData","BukkitValues","Tags","Owner","LoveCause","AngryAt","Trusted","DeathLootTable",
            "NeuralHall","StasisAnchor","DeathLootTableSeed","LastHurtBy","PatrolTarget","DropChances","ArmorDropChances","HandDropChances");

    // 每帧读取的是密封时的只读快照，渲染器不能修改组件
    static CompoundTag preview(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
    }

    private static void effect(ServerLevel level,Vec3 pos,boolean closing) {
        level.playSound(null,BlockPos.containing(pos),closing?SoundEvents.BOTTLE_FILL:SoundEvents.BOTTLE_EMPTY,
                SoundSource.PLAYERS,.68f,closing?1.18f:.86f);
        level.sendParticles(ParticleTypes.END_ROD,pos.x,pos.y+.4,pos.z,12,.23,.28,.23,.024);
    }

    static InteractionResult release(ServerPlayer player,InteractionHand hand,BlockPos feet) {
        var stack=player.getItemInHand(hand);
        var view=preview(stack);
        if (!filled(stack.getItem()) || !view.hasUUID("StasisToken")) return deny(player,"missing");
        var token=view.getUUID("StasisToken");
        var w=player.serverLevel();
        var archive=StasisArchive.get(w);
        var data=archive.find(token);
        if (data==null) return deny(player,"missing");
        var id=data.getString("id");
        Entity actor;
        if (id.equals("minecraft:player")) actor=StasisEcho.restore(w,data);
        else {
            var type=EntityType.byString(id).orElse(null);
            if (type==null || !(type.create(w) instanceof LivingEntity living)) return deny(player,"missing");
            // 以放生地点读入实体，保留 UUID、驯养关系、生命和装备，解除跨地点的坠落和冲量
            var tag=data.copy();
            var pos=new net.minecraft.nbt.ListTag();
            for (double v:new double[]{feet.getX()+.5,feet.getY(),feet.getZ()+.5}) pos.add(net.minecraft.nbt.DoubleTag.valueOf(v));
            tag.put("Pos",pos);
            living.load(tag);
            if (!living.isAlive()) return deny(player,"missing");
            if (living instanceof Mob m) m.setPersistenceRequired();
            actor=living;
        }
        actor.moveTo(feet.getBottomCenter(),actor.getYRot(),actor.getXRot());
        actor.setDeltaMovement(Vec3.ZERO);
        actor.resetFallDistance();
        var box=actor.getBoundingBox();
        if (box.minY<w.getMinBuildHeight() || box.maxY>w.getMaxBuildHeight()
                || !w.getWorldBorder().isWithinBounds(box) || !w.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ)) || !w.noCollision(actor) || !w.isUnobstructed(actor))
            return deny(player,"blocked");
        if (actor instanceof LivingEntity mob) StasisBosses.released(w,mob);
        if (!w.addFreshEntity(actor)) return deny(player,"blocked");
        archive.release(token);
        player.setItemInHand(hand,emptied(stack,true));
        effect(w,actor.position(),false);
        return InteractionResult.CONSUME;
    }

    private static final class Full extends BlockItem {
        private final Metal metal;
        Full(Metal metal) {
            super(metal.block.get(),new Properties().stacksTo(1));
            this.metal=metal;
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            lines.add(metal.ready.get().getDescription());
            StasisTooltip.append(preview(stack),lines);
            lines.add(text("release"));
            lines.add(text("display"));
        }

        @Override public String getDescriptionId() {return "item.miststar."+metal.filledId;}

        @Override public InteractionResult useOn(UseOnContext context) {
            var p=context.getPlayer();
            if (p==null) return InteractionResult.PASS;
            if (p.isSecondaryUseActive()) {
                var result=super.useOn(context);
                if (result.consumesAction() && p.hasInfiniteMaterials()) p.setItemInHand(context.getHand(),ItemStack.EMPTY);
                return result;
            }
            var pos=context.getClickedPos();
            if (!context.getLevel().getBlockState(pos).canBeReplaced()) pos=pos.relative(context.getClickedFace());
            if (!p.mayUseItemAt(pos,context.getClickedFace(),context.getItemInHand())) return InteractionResult.FAIL;
            return p instanceof ServerPlayer player?release(player,context.getHand(),pos):InteractionResult.SUCCESS;
        }
    }
}
