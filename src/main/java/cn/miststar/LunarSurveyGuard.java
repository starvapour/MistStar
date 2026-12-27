package cn.miststar;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@EventBusSubscriber(modid="miststar")
public final class LunarSurveyGuard {
    private LunarSurveyGuard() {}

    private static final DeferredRegister<AttachmentType<?>> DATA=
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES,"miststar");
    private static final Supplier<AttachmentType<CompoundTag>> SITE=DATA.register("archive_footprint",
            ()->AttachmentType.builder(()->new CompoundTag()).serialize(CompoundTag.CODEC,tag->!tag.isEmpty()).build());
    private static final String VISITOR="miststar:archive_visitor";

    static void register(IEventBus bus) { DATA.register(bus); }

    // 仅登记已生成的格子，由区块接管存储，分别标出建筑占位和访客净空
    static final class Layout {
        private final BlockPos center;
        private final CompoundTag tag;

        Layout(ChunkAccess chunk,BlockPos center) {
            this.center=center;
            tag=chunk.getData(SITE);
            tag.putLong("Center",center.asLong());
        }

        void record(BlockPos pos,BlockState state,boolean passage) {
            int x=pos.getX()-center.getX(),y=pos.getY()-center.getY(),z=pos.getZ()-center.getZ();
            mark(tag,pos,"Built",true);
            boolean inside=Math.abs(x)<=6 && Math.abs(z)<=6 && y>=-47 && y<=-38;
            boolean door=x==-7 && Math.abs(z)<=1 && y>=-47 && y<=-45;
            boolean path=passage && x<-7 && y<=0 && (state.isAir() || state.getBlock() instanceof StairBlock);
            mark(tag,pos,"Walk",inside || door || path);
        }
    }

    private static int cell(BlockPos pos) {
        return (pos.getY()&15)<<8 | (pos.getZ()&15)<<4 | pos.getX()&15;
    }

    private static void mark(CompoundTag tag,BlockPos pos,String layer,boolean value) {
        String key=layer+(pos.getY()>>4);
        if (!tag.contains(key)) {
            if (!value) return;
            tag.putLongArray(key,new long[64]);
        }
        long[] words=tag.getLongArray(key);
        int bit=cell(pos);
        if (value) words[bit>>6]|=1L<<(bit&63);
        else words[bit>>6]&=~(1L<<(bit&63));
    }

    static CompoundTag data(ChunkAccess chunk) {
        return chunk!=null && chunk.hasData(SITE)?chunk.getData(SITE):null;
    }

    static CompoundTag data(ServerLevel level,BlockPos pos) {
        if (level.dimension()!=Transit.MOONS.get("to_storm")) return null;
        return data(level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4));
    }

    private static boolean marked(ServerLevel level,BlockPos pos,String layer) {
        var tag=data(level,pos);
        if (tag==null) return false;
        long[] words=tag.getLongArray(layer+(pos.getY()>>4));
        int bit=cell(pos);
        return words.length==64 && (words[bit>>6] & 1L<<(bit&63))!=0;
    }

    public static boolean protectedAt(ServerLevel level,BlockPos pos) { return marked(level,pos,"Built"); }

    // 保留避雷针等方块自身的通电状态，开关门一次只授权一个实际写入的位置和目标状态
    private record Edit(ServerLevel level,BlockPos pos,BlockState target) {}
    private static final ThreadLocal<Edit> EDIT=new ThreadLocal<>();

    public static boolean denyChange(ServerLevel world,BlockPos pos,BlockState state) {
        if (!protectedAt(world,pos)) return false;
        var edit=EDIT.get();
        if (edit!=null && edit.level==world && edit.pos.equals(pos) && edit.target==state) return false;
        return !world.getBlockState(pos).is(state.getBlock()) || !state.getFluidState().isEmpty();
    }

    static void display(ServerLevel world,BlockPos pos,BlockState state) {
        EDIT.set(new Edit(world,pos,state));
        try {
            world.setBlock(pos,state,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        } finally {
            EDIT.remove();
        }
    }

    private static boolean visiting(Player player) {
        if (!(player.level() instanceof ServerLevel level) || level.dimension()!=Transit.MOONS.get("to_storm")) return false;
        var box=player.getBoundingBox();
        var pos=new BlockPos.MutableBlockPos();
        for (int x=Mth.floor(box.minX);x<Mth.ceil(box.maxX);x++)
            for (int z=Mth.floor(box.minZ);z<Mth.ceil(box.maxZ);z++)
                for (int y=Mth.floor(box.minY);y<Mth.ceil(box.maxY);y++)
                    if (marked(level,pos.set(x,y,z),"Walk")) return true;
        return false;
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel world && protectedAt(world,event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void place(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel world) || world.dimension()!=Transit.MOONS.get("to_storm")) return;
        if (protectedAt(world,event.getPos()) || event instanceof BlockEvent.EntityMultiPlaceEvent multi
                && multi.getReplacedBlockSnapshots().stream().anyMatch(s->protectedAt(world,s.getPos()))) event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void modify(BlockEvent.BlockToolModificationEvent event) {
        if (event.getLevel() instanceof ServerLevel world && protectedAt(world,event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void liquid(BlockEvent.FluidPlaceBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel world && protectedAt(world,event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void ignition(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel world) || world.dimension()!=Transit.MOONS.get("to_storm")) return;
        var item=event.getItemStack().getItem();
        if (item instanceof BucketItem || item instanceof FlintAndSteelItem || item instanceof FireChargeItem) {
            if (event.getFace()!=null && protectedAt(world,event.getPos().relative(event.getFace()))) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void explosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel world) || world.dimension()!=Transit.MOONS.get("to_storm")) return;
        event.getAffectedBlocks().removeIf(pos->protectedAt(world,pos));
        if (event.getExplosion().getIndirectSourceEntity() instanceof Player owner)
            event.getAffectedEntities().removeIf(e->e instanceof Player target && target!=owner && (visiting(owner) || visiting(target)));
    }

    @SubscribeEvent
    public static void piston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel world) || world.dimension()!=Transit.MOONS.get("to_storm")) return;
        if (protectedAt(world,event.getPos()) || protectedAt(world,event.getFaceOffsetPos())) {
            event.setCanceled(true);
            return;
        }
        var plan=event.getStructureHelper();
        if (plan==null || !plan.resolve()) return;
        for (var pos:plan.getToPush())
            if (protectedAt(world,pos) || protectedAt(world,pos.relative(plan.getPushDirection()))) {
                event.setCanceled(true);
                return;
            }
        if (plan.getToDestroy().stream().anyMatch(p->protectedAt(world,p))) event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void attack(AttackEntityEvent event) {
        if (event.getTarget() instanceof Player target && target!=event.getEntity()
                && (visiting(event.getEntity()) || visiting(target))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void launch(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || event.getLevel().dimension()!=Transit.MOONS.get("to_storm")) return;
        if (event.getEntity() instanceof Projectile shot && shot.getOwner() instanceof Player owner && visiting(owner))
            shot.getPersistentData().putUUID(VISITOR,owner.getUUID());
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void harm(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player target) || target.level().dimension()!=Transit.MOONS.get("to_storm")) return;
        var source=event.getSource();
        if (source.getDirectEntity() instanceof Projectile shot && shot.getPersistentData().hasUUID(VISITOR)
                && !shot.getPersistentData().getUUID(VISITOR).equals(target.getUUID())) {
            event.setCanceled(true);
            return;
        }
        Entity cause=source.getEntity();
        if (cause instanceof OwnableEntity pet) cause=pet.getOwner();
        if (cause instanceof Player attacker && target!=attacker && (visiting(target) || visiting(attacker)))
            event.setCanceled(true);
    }
}
