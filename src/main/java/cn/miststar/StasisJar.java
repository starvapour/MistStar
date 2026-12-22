package cn.miststar;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.registries.DeferredHolder;

final class StasisJar extends BlockItem {
    static final String ID="stasis_jar",EMPTY="spent_stasis_jar",FULL="filled_stasis_jar";
    private static final String SEALS="StasisSeals",UNLOCKED="StasisUnlocked";
    private static final int GOLD_SEALS=4;
    enum Metal {
        COPPER(""),IRON("iron_"),QUARTZ("quartz_"),GOLD("gold_"),
        EMERALD("emerald_"),DIAMOND("diamond_"),NETHERITE("netherite_");

        final String id,spentId,filledId;
        final DeferredHolder<Item, Item> ready,spent,filled;
        final DeferredHolder<Block, Block> block;
        Metal(String prefix) {
            id=prefix+ID;
            spentId="spent_"+id;
            filledId="filled_"+id;
            block=Miststar.BLOCKS.register(filledId,StasisDisplayBlock::new);
            ready=Miststar.ITEMS.register(id,()->new StasisJar(this,false));
            spent=Miststar.ITEMS.register(spentId,()->new StasisJar(this,false));
            filled=Miststar.ITEMS.register(filledId,()->new StasisJar(this,true));
        }

        int limit() {return this==DIAMOND || this==NETHERITE?15:5;}
    }

    static final DeferredHolder<Block, Block> BLOCK=Metal.COPPER.block;
    static final DeferredHolder<Item, Item> READY=Metal.COPPER.ready,SPENT=Metal.COPPER.spent,FILLED=Metal.COPPER.filled;
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StasisDisplay>> DISPLAY=Miststar.ANCHORS.register(FULL,()->
            BlockEntityType.Builder.of(StasisDisplay::new,Arrays.stream(Metal.values()).map(m->m.block.get()).toArray(Block[]::new)).build(null));
    private final Metal metal;
    private final boolean occupied;

    private StasisJar(Metal metal,boolean occupied) {
        super(metal.block.get(),(metal==Metal.NETHERITE?new Properties().fireResistant():new Properties()).stacksTo(occupied?1:16));
        this.metal=metal;
        this.occupied=occupied;
    }

    @Override public String getDescriptionId() {return getOrCreateDescriptionId();}

    @Override public void registerBlocks(Map<Block,Item> items,Item item) {
        if (occupied) super.registerBlocks(items,item);
    }

    @Override public boolean canBeHurtBy(ItemStack stack,DamageSource source) {
        return metal!=Metal.NETHERITE || !source.is(DamageTypeTags.IS_EXPLOSION);
    }

    static Metal metal(ItemStack stack) {
        return stack.getItem() instanceof StasisJar jar?jar.metal:null;
    }

    static Metal metal(Block block) {
        for (var m:Metal.values()) if (block==m.block.get()) return m;
        throw new IllegalArgumentException("Not a stasis display");
    }

    static boolean filled(Item item) {return item instanceof StasisJar jar && jar.occupied;}

    // 解锁只属于当前罐壳。没有显式解锁的满罐（包括旧罐）都处于锁定状态。
    static boolean locked(ItemStack stack) {
        return filled(stack.getItem()) && !preview(stack).getBoolean(UNLOCKED);
    }

    private static Component lockStatus(boolean locked) {
        return Component.translatable(locked?"jar.miststar.locked":"jar.miststar.unlocked")
                .withStyle(locked?ChatFormatting.GOLD:ChatFormatting.GREEN);
    }

    private static boolean ready(ItemStack stack) {
        return stack.getItem() instanceof StasisJar jar && !jar.occupied && (jar.metal==Metal.NETHERITE || stack.is(jar.metal.ready.get()));
    }

    static void register() {
        for (var m:Metal.values()) {
            Wildlife.GOODS.put(m.id,m.ready);
            Wildlife.GOODS.put(m.spentId,m.spent);
            Wildlife.GOODS.put(m.filledId,m.filled);
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,StasisJar::specific);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,StasisJar::interact);
        NeoForge.EVENT_BUS.addListener(StasisCare::crafted);
        StasisEcho.register();
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        if (occupied) {
            lines.add(metal.ready.get().getDescription());
            lines.add(lockStatus(locked(stack)));
            var view=preview(stack);
            StasisTooltip.append(view,lines,StasisCare.cycles(view,context.level()));
        } else lines.add(ready(stack)?text("ready",metal.limit()):text("spent"));
        switch (metal) {
            case GOLD -> lines.add(text("seals",seals(stack),GOLD_SEALS));
            case QUARTZ -> lines.add(text("quartz"));
            case EMERALD -> lines.add(text("emerald"));
            case NETHERITE -> lines.add(text("netherite"));
        }
        if (occupied) {
            lines.add(text("toggle"));
            if (!locked(stack)) lines.add(text("release"));
        }
        lines.add(text(occupied?"display":"place"));
    }

    private static Component text(String key,Object... args) {return Component.translatable("jar.miststar."+key,args);}

    private static InteractionResult deny(Player p,String key,Object... args) {
        if (!p.level().isClientSide) p.displayClientMessage(text(key,args),true);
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
        var material=metal(stack);
        if (mob.getHealth()>material.limit()) return deny(p,"strong",material.limit());
        if (!StasisBosses.allowed(mob)) return deny(p,"practice");
        var level=(ServerLevel)p.level();
        var data=snapshot(mob);
        if (material==Metal.EMERALD && !(mob instanceof Player)) StasisCare.start(data,level);
        var full=packed(mob,data,material);
        if (material==Metal.GOLD) setSeals(full,seals(stack));
        copyLabel(stack,full);
        StasisArchive.get(level).store(data);
        if (!(mob instanceof Player)) {
            if (mob instanceof LanxingNpc npc && p instanceof ServerPlayer player) npc.onCaptured(player);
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
        if (mob instanceof Changming || mob instanceof Xinglan) Wildlife.award(p,"stasis_boss_jar");
        if ((material==Metal.DIAMOND || material==Metal.NETHERITE) && mob.getHealth()>5f) Wildlife.award(p,"stasis_high_hp");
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

    static int seals(ItemStack stack) {
        if (stack.is(Metal.GOLD.spent.get())) return 0;
        var tag=preview(stack);
        return tag.contains(SEALS)?tag.getInt(SEALS):GOLD_SEALS;
    }

    private static void setSeals(ItemStack stack,int count) {
        if (count!=GOLD_SEALS) CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.putInt(SEALS,count));
    }

    // 换入已密封的罐子时各自保留余量，换入泄压罐时随内容物移交一次封口
    static ItemStack emptied(ItemStack source,boolean useSeal) {
        var m=metal(source);
        int left=(m==Metal.GOLD?seals(source):1)-(useSeal?1:0);
        var out=new ItemStack(left==0 && m!=Metal.NETHERITE?m.spent.get():m.ready.get());
        if (m==Metal.GOLD && left>0) setSeals(out,left);
        copyLabel(source,out);
        return out;
    }

    static ItemStack transfer(ItemStack source,ItemStack destination) {
        var target=metal(destination);
        var out=new ItemStack(target.filled.get());
        out.set(DataComponents.CUSTOM_DATA,source.get(DataComponents.CUSTOM_DATA));
        CustomData.update(DataComponents.CUSTOM_DATA,out,tag->{
            tag.remove(SEALS);
            tag.remove(UNLOCKED);
        });
        if (target==Metal.GOLD) setSeals(out,Math.max(1,seals(destination)));
        out.set(DataComponents.ITEM_NAME,source.get(DataComponents.ITEM_NAME));
        copyLabel(destination,out);
        return out;
    }

    static ItemStack packed(LivingEntity mob,CompoundTag data,Metal material) {
        var full=new ItemStack(material.filled.get());
        var view=data.copy();
        view.remove(UNLOCKED);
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
        if (locked(stack)) return deny(player,"unlock_first");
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
            float beforeHeal=living.getHealth();
            StasisCare.restore(living,data);
            if (metal(stack)==Metal.EMERALD && beforeHeal<living.getMaxHealth() && living.getHealth()>=living.getMaxHealth())
                Wildlife.award(player,"stasis_emerald_cure");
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
        if (metal(stack)==Metal.GOLD && seals(stack)>1) Wildlife.award(player,"stasis_gold_reuse");
        player.setItemInHand(hand,emptied(stack,true));
        effect(w,actor.position(),false);
        return InteractionResult.CONSUME;
    }

    // 工作台快速合成会在确认背包有空位前调用此方法，玩家换罐以实际取出事件为准
    @Override public void onCraftedBy(ItemStack stack,Level level,Player player) {}

    @Override public void onCraftedPostProcess(ItemStack stack,Level level) {
        if (occupied && level instanceof ServerLevel server) StasisCare.transfer(stack,server);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand) {
        var stack=p.getItemInHand(hand);
        if (!occupied || !p.isSecondaryUseActive() || p.isSpectator() || !preview(stack).hasUUID("StasisToken"))
            return InteractionResultHolder.pass(stack);
        // 方块放置失败或实体未接管交互时也可能调用 use，只有真正对空气使用才切换。
        if (p.pick(p.blockInteractionRange(),1,false).getType()!=HitResult.Type.MISS)
            return InteractionResultHolder.pass(stack);
        var start=p.getEyePosition();
        double reach=p.entityInteractionRange();
        var ray=p.getLookAngle().scale(reach);
        if (ProjectileUtil.getEntityHitResult(p,start,start.add(ray),p.getBoundingBox().expandTowards(ray).inflate(1),
                e->e.isPickable() && !e.isSpectator(),reach*reach)!=null) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide) {
            boolean unlock=locked(stack);
            CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{
                if (unlock) tag.putBoolean(UNLOCKED,true);
                else tag.remove(UNLOCKED);
            });
            p.displayClientMessage(lockStatus(!unlock),true);
            p.getCooldowns().addCooldown(this,8);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        var p=context.getPlayer();
        if (p==null) return InteractionResult.PASS;
        if (!occupied || p.isSecondaryUseActive()) {
            var stack=context.getItemInHand();
            var result=super.useOn(context);
            if (result.consumesAction() && p.hasInfiniteMaterials()) p.setItemInHand(context.getHand(),stack.copyWithCount(stack.getCount()-1));
            return result;
        }
        if (context.getLevel().isClientSide && locked(context.getItemInHand())) return InteractionResult.FAIL;
        var pos=context.getClickedPos();
        if (!context.getLevel().getBlockState(pos).canBeReplaced()) pos=pos.relative(context.getClickedFace());
        if (!p.mayUseItemAt(pos,context.getClickedFace(),context.getItemInHand())) return InteractionResult.FAIL;
        return p instanceof ServerPlayer player?release(player,context.getHand(),pos):InteractionResult.SUCCESS;
    }
}
