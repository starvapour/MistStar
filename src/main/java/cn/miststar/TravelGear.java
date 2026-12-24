package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class TravelGear extends Item {
    private enum Kind {
        FINS("wake_fins",96,"cavitation_eel_fin_web"),
        GRIPS("brachiation_grips",128,null),
        SKIM("snow_skim",96,SnowMembrane.SAMPLE),
        CABLE("stone_mooring",80,"dried_anchorgrass");

        final String id,repair;
        final int durability;
        Kind(String id,int durability,String repair) {
            this.id=id;
            this.durability=durability;
            this.repair=repair;
        }
    }

    private final Kind kind;
    private static final Map<ServerPlayer,Motion> MOTION=new WeakHashMap<>();
    private static final Map<ServerPlayer,Mooring> LINES=new WeakHashMap<>();
    private static final class Motion {
        Vec3 last,delta=Vec3.ZERO,direction;
        BlockPos hook;
        int submerged,rising,run,age;
        ItemStack active=ItemStack.EMPTY;
    }

    private record Mooring(Boat boat,Vec3 start,BlockPos bed,int until) {}
    record Rope(int boat,BlockPos bed,boolean visible) implements CustomPacketPayload {
        static final Type<Rope> TYPE = MiststarPayloads.type("mooring");
        @Override public Type<Rope> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Rope.TYPE,StreamCodec.ofMember(
                (s,b)->{ b.writeVarInt(s.boat); b.writeBlockPos(s.bed); b.writeBoolean(s.visible); },
                b->new Rope(b.readVarInt(),b.readBlockPos(),b.readBoolean())),
                (s,ctx)->TravelGearView.receive(s));
    }

    static void register() {
        for (var k:Kind.values()) Wildlife.item(k.id,()->new TravelGear(k));
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(TravelGear::tick);
        bus.addListener(TravelGear::logout);
        bus.addListener(TravelGear::changedWorld);
    }

    private TravelGear(Kind kind) {
        super(new Properties().durability(kind.durability));
        this.kind=kind;
    }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack ingredient) {
        return ingredient.is(kind==Kind.GRIPS?Items.IRON_INGOT:Wildlife.get(kind.repair));
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar."+kind.id).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return 72000; }

    @Override public InteractionResultHolder<ItemStack> use(Level w,Player user,InteractionHand hand) {
        var stack=user.getItemInHand(hand);
        if (hand!=InteractionHand.MAIN_HAND || user.getCooldowns().isOnCooldown(this) || user.isSpectator())
            return InteractionResultHolder.pass(stack);
        if (kind==Kind.CABLE && user.getVehicle() instanceof Boat boat) {
            if (user instanceof ServerPlayer p && !toggle(p,boat,stack)) return InteractionResultHolder.fail(stack);
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
        if (blocked(user)) return InteractionResultHolder.fail(stack);
        if (user instanceof ServerPlayer p) {
            var m=MOTION.computeIfAbsent(p,k->new Motion());
            m.age=0;
            m.direction=p.getLookAngle().multiply(1,0,1).normalize();
            switch (kind) {
                case SKIM -> {
                    if (m.run<2 || !snow(p) || m.direction.dot(m.delta)<.12) return InteractionResultHolder.fail(stack);
                }
                case GRIPS -> {
                    if (!(p.pick(5,1,false) instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK
                            || !branch(p,hit.getBlockPos()) || p.isInWater() || p.fallDistance>2)
                        return InteractionResultHolder.fail(stack);
                    m.hook=hit.getBlockPos();
                }
                case FINS -> {
                    if (m.submerged==0 && !w.isWaterAt(p.blockPosition())) return InteractionResultHolder.fail(stack);
                }
                case CABLE -> {
                    if (!nearLine(p)) return InteractionResultHolder.fail(stack);
                }
            }
            m.active=stack;
        }
        user.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    private static boolean blocked(Player p) {
        return p.isPassenger() || p.isFallFlying() || p.getAbilities().flying || p.isShiftKeyDown()
                || p.isAutoSpinAttack() || p.hurtTime>0 || !p.isAlive() || p.isSpectator();
    }

    private static boolean snow(Player p) {
        var w=p.level();
        var pos=BlockPos.containing(p.getX(),p.getY()-.03,p.getZ());
        var ground=w.getBlockState(pos);
        return p.onGround() && !p.isInWater() && !p.isInPowderSnow
                && (ground.is(Blocks.SNOW_BLOCK) || ground.is(Blocks.SNOW) && !ground.getCollisionShape(w,pos).isEmpty());
    }

    private static boolean branch(Player p,BlockPos pos) {
        var w=p.level();
        if (!w.hasChunkAt(pos) || !w.getWorldBorder().isWithinBounds(pos) || pos.getY()<p.getEyeY()
                || p.getEyePosition().distanceToSqr(Vec3.atBottomCenterOf(pos))>25) return false;
        var state=w.getBlockState(pos);
        return state.is(BlockTags.LOGS) && state.isCollisionShapeFullBlock(w,pos) && state.getFluidState().isEmpty();
    }

    private static void tick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p) update(p);
    }

    static void update(ServerPlayer p) {
        var line=LINES.get(p);
        if (line!=null) maintain(p,line);
        if (!(p.getMainHandItem().getItem() instanceof TravelGear gear)) {
            MOTION.remove(p);
            return;
        }
        // 专服玩家的速度字段不包含客户端按键产生的完整位移，以相邻服务器位置确认助跑和破水
        var m=MOTION.computeIfAbsent(p,k->new Motion());
        m.delta=m.last==null?Vec3.ZERO:p.position().subtract(m.last);
        m.last=p.position();
        double speed=m.delta.horizontalDistance();
        m.run=gear.kind==Kind.SKIM && snow(p) && speed>=.14 && speed<=.42?m.run+1:0;
        if (gear.kind!=Kind.FINS || blocked(p) || p.onGround()) {
            m.submerged=0;
            m.rising=0;
        } else {
            if (p.level().isWaterAt(BlockPos.containing(p.getEyePosition()))) m.submerged=30;
            else if (m.submerged>0) m.submerged--;
            if (m.delta.y>=.065) m.rising=3;
            else if (m.rising>0) m.rising--;
        }
        if (m.active.isEmpty()) return;
        if (p.getUseItem()!=m.active || blocked(p) || p.horizontalCollision || m.delta.lengthSqr()>4 || !gear.move(p,m)) {
            if (p.getUseItem()==m.active) p.stopUsingItem();
            if (m.age>0 && gear.kind!=Kind.CABLE) p.getCooldowns().addCooldown(gear,gear.kind==Kind.FINS?40:16);
            m.active=ItemStack.EMPTY;
        }
    }

    private boolean move(ServerPlayer p,Motion m) {
        var w=p.serverLevel();
        var pos=p.blockPosition();
        int step=m.age++;
        switch (kind) {
            case FINS -> {
                if (step>=40 || m.submerged==0 || p.onGround() || w.getBlockState(pos).is(Blocks.BUBBLE_COLUMN)) return false;
                // 仅在上浮越过实际水面时发力一次，避免在空中反复展开
                if (w.isWaterAt(BlockPos.containing(p.position().add(0,.32,0)))) return true;
                if (!w.isWaterAt(BlockPos.containing(p.position().add(0,-.45,0))) || m.rising==0 || m.delta.y<0) return false;
                m.submerged=0;
                var heading=p.getLookAngle().multiply(1,0,1).normalize();
                if (heading.lengthSqr()<.5) heading=Vec3.atLowerCornerOf(p.getDirection().getNormal());
                if (!push(p,heading.scale(.55).add(0,.5,0))) return false;
                spend(p,m.active);
                w.sendParticles(ParticleTypes.SPLASH,p.getX(),p.getY(),p.getZ(),18,.35,.1,.35,.13);
                return false;
            }
            case GRIPS -> {
                if (step>=60 || p.isInWater() || !branch(p,m.hook)) return false;
                var toward=Vec3.atBottomCenterOf(m.hook).subtract(p.position());
                if (toward.horizontalDistance()>3) return false;
                // 每次交替换扣都重新检查相邻承重点，不能沿已砍掉的树干继续前行
                if (step>0 && step%8==0) {
                    var next=m.hook.relative(p.getDirection());
                    if (!branch(p,next)) return false;
                    m.hook=next;
                    toward=Vec3.atBottomCenterOf(next).subtract(p.position());
                }
                double y=Math.clamp((toward.y-2.25)*.35+.105*Math.cos(step*Math.PI/4),-.2,.36);
                if (!push(p,toward.multiply(.28,0,.28).add(0,y,0))) return false;
                if (step%8==0) {
                    spend(p,m.active);
                    w.playSound(null,m.hook,SoundEvents.CHAIN_HIT,SoundSource.PLAYERS,.65f,step%16==0?1.35f:1.07f);
                }
            }
            case SKIM -> {
                if (step>=40 || !snow(p) || m.direction.dot(p.getLookAngle())<.7) return false;
                var glide=m.direction.scale(Math.min(.48,.32+step*.016));
                if (!push(p,glide)) return false;
                // Gravity presses the player onto the snow just checked, which stops it. Without that contact the glide would end
                p.setDeltaMovement(glide.add(0,-p.getGravity(),0));
                if (step==0) spend(p,m.active);
                if (step%2==0) w.sendParticles(ParticleTypes.SNOWFLAKE,p.getX(),p.getY()+.05,p.getZ(),3,.2,.03,.2,.02);
            }
            case CABLE -> {
                if (!nearLine(p) || !push(p,new Vec3(0,.45,0))) return false;
                if (step%4==0) w.sendParticles(ParticleTypes.BUBBLE,p.getX(),p.getY(),p.getZ(),4,.2,.1,.2,.03);
            }
        }
        return true;
    }

    private static boolean push(ServerPlayer p,Vec3 speed) {
        var path=p.getBoundingBox().expandTowards(speed);
        if (!p.level().getWorldBorder().isWithinBounds(path) || !p.level().noCollision(p,path)) return false;
        p.setDeltaMovement(speed);
        p.hurtMarked=true;
        return true;
    }

    private static void spend(ServerPlayer p,ItemStack stack) {
        if (!p.hasInfiniteMaterials()) stack.hurtAndBreak(1,p,EquipmentSlot.MAINHAND);
    }

    private static BlockPos seabed(Boat boat) {
        var w=boat.level();
        var pos=boat.blockPosition();
        if (!w.isWaterAt(pos)) pos=pos.below();
        for (int depth=0;depth<=64;depth++,pos=pos.below()) {
            if (!w.hasChunkAt(pos) || !w.getWorldBorder().isWithinBounds(pos)) return null;
            var state=w.getBlockState(pos);
            if (!w.isWaterAt(pos)) return depth>=3 && state.isFaceSturdy(w,pos,Direction.UP)?pos:null;
            if (state.is(Blocks.BUBBLE_COLUMN) || !state.getCollisionShape(w,pos).isEmpty()) return null;
        }
        return null;
    }

    private static boolean toggle(ServerPlayer p,Boat boat,ItemStack stack) {
        var old=LINES.get(p);
        if (old!=null && old.boat==boat) {
            clear(p);
            return true;
        }
        if (boat.getControllingPassenger()!=p || boat.getPassengers().size()!=1 || boat.getDeltaMovement().horizontalDistance()>.08
                || LINES.values().stream().anyMatch(s->s.boat==boat)) return false;
        var bed=seabed(boat);
        if (bed==null) return false;
        clear(p);
        var line=new Mooring(boat,boat.position(),bed,p.tickCount+2400);
        LINES.put(p,line);
        spend(p,stack);
        sync(line,true);
        p.level().playSound(null,boat.blockPosition(),SoundEvents.CHAIN_PLACE,SoundSource.PLAYERS,.8f,.75f);
        return true;
    }

    private static void maintain(ServerPlayer owner,Mooring line) {
        var boat=line.boat;
        if (!boat.isAlive() || !owner.isAlive() || owner.level()!=boat.level() || owner.tickCount>=line.until
                || owner.distanceToSqr(boat)>80*80 || boat.position().subtract(line.start).horizontalDistance()>2
                || boat.getHurtTime()>0 || boat.getPaddleState(0) || boat.getPaddleState(1)
                || boat.isVehicle() && (boat.getControllingPassenger()!=owner || boat.getPassengers().size()>1)
                || owner.tickCount%10==0 && !line.bed.equals(seabed(boat))) {
            clear(owner);
            return;
        }
        // 只修正水平漂移，保留水面浮沉和原版碰撞
        var drift=line.start.subtract(boat.position());
        boat.setDeltaMovement(drift.x*.18,boat.getDeltaMovement().y,drift.z*.18);
        if (owner.tickCount%20==0) sync(line,true);
    }

    private static boolean nearLine(ServerPlayer p) {
        var line=LINES.get(p);
        return line!=null && p.level().isWaterAt(p.blockPosition()) && p.getY()>line.bed.getY()
                && p.getY()<line.boat.getY() && p.position().subtract(line.start).horizontalDistance()<1.25;
    }

    private static void sync(Mooring line,boolean visible) {
        if (!line.boat.isRemoved()) PacketDistributor.sendToPlayersTrackingEntity(line.boat, new Rope(line.boat.getId(),line.bed,visible));
    }

    private static void clear(Player p) {
        var line=LINES.remove(p);
        if (line!=null) sync(line,false);
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        clear(e.getEntity());
        MOTION.remove(e.getEntity());
    }

    private static void changedWorld(PlayerEvent.PlayerChangedDimensionEvent e) {
        clear(e.getEntity());
        MOTION.remove(e.getEntity());
    }
}
