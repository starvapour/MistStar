package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;

final class CityProperty {
    private static final String KEY="miststar:standing";
    private static final Map<ServerPlayer,BlockPos> joined=new WeakHashMap<>();
    private static final Map<ServerPlayer,Watch> watching=new IdentityHashMap<>();

    static void register() {
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST,CityProperty::broken);
        bus.addListener(EventPriority.LOWEST,CityProperty::clicked);
        bus.addListener(CityProperty::open);
        bus.addListener((PlayerContainerEvent.Close event)->{
            if (event.getEntity() instanceof ServerPlayer p) close(p);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event)->{
            if (event.getEntity() instanceof ServerPlayer p) close(p);
        });
        bus.addListener(EventPriority.LOWEST,(ItemTossEvent event)->{
            if (event.getPlayer() instanceof ServerPlayer p) {
                var watch=watching.get(p);
                if (watch!=null) watch.check(event.getEntity().getItem());
            }
        });
    }

    private static String home(LanxingNpc npc) {
        if (npc.homePos()==null) return "";
        if (npc.settlement()!=null) return npc.settlement().id;
        if (npc.landmark()!=null) return npc.landmark().name().toLowerCase(Locale.ROOT);
        if (npc.cityResident() && npc.level() instanceof net.minecraft.server.level.ServerLevel level)
            return CityWorld.at(level,npc.homePos());
        return "";
    }

    private static CompoundTag standing(ServerPlayer p) {
        var root=p.getPersistentData();
        if (!root.contains(ServerPlayer.PERSISTED_NBT_TAG)) root.put(ServerPlayer.PERSISTED_NBT_TAG,new CompoundTag());
        var persistent=root.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        if (!persistent.contains(KEY)) persistent.put(KEY,new CompoundTag());
        return persistent.getCompound(KEY);
    }

    static int reputation(ServerPlayer p,String city) {
        if (city.isEmpty()) return 0;
        var data=standing(p);
        int score=data.getInt(city);
        if (score>=0) return score;
        // 每个地区独立计时，休战一天恢复五点，读档与跨维度不重置
        String since=city+"_since";
        long now=p.serverLevel().getGameTime();
        if (!data.contains(since)) data.putLong(since,now);
        long start=data.getLong(since),days=(now-start)/24000L;
        if (days<=0) return score;
        score=(int)Math.min(0,score+5*days);
        data.putInt(city,score);
        if (score==0) data.remove(since);
        else data.putLong(since,start+days*24000L);
        return score;
    }

    static int reputation(ServerPlayer p,LanxingNpc npc) { return reputation(p,home(npc)); }

    static int change(ServerPlayer p,String city,int delta) {
        if (city.isEmpty()) return 0;
        var data=standing(p);
        int score=Math.clamp(reputation(p,city)+delta,-100,100);
        data.putInt(city,score);
        if (score>=0) data.remove(city+"_since");
        else if (delta<0) data.putLong(city+"_since",p.serverLevel().getGameTime());
        return score;
    }

    static void trade(ServerPlayer p,LanxingNpc npc) {
        if (!p.isCreative() && !p.isSpectator()) change(p,home(npc),1);
    }

    static void assault(ServerPlayer p,LanxingNpc npc) {
        String place=home(npc);
        if (place.isEmpty() || p.isCreative() || p.isSpectator()) return;
        p.displayClientMessage(Component.translatable("property.miststar.assault",change(p,place,-20)),true);
    }

    // 只观察实际生成的私人物品箱，合并箱也只追踪被标记的一半
    private static void clicked(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        var level=p.serverLevel();
        var pos=event.getPos();
        var state=level.getBlockState(pos);
        if (!state.is(Blocks.CHEST) || state.getValue(ChestBlock.TYPE)==ChestType.SINGLE) return;
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest && isPrivate(chest)) joined.put(p,pos.immutable());
        else joined.put(p,pos.relative(ChestBlock.getConnectedDirection(state)));
    }

    private static boolean isPrivate(ChestBlockEntity chest) {
        return CityLoot.metadata(chest).getString("kind").equals("private");
    }

    private static void open(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getContainer() instanceof ChestMenu menu)
                || p.isCreative() || p.isSpectator()) return;
        var pos=joined.remove(p);
        var inventory=menu.getContainer();
        ChestBlockEntity chest;
        if (inventory instanceof ChestBlockEntity single) chest=single;
        else if (inventory instanceof CompoundContainer pair && pos!=null && p.serverLevel().hasChunkAt(pos)
                && p.serverLevel().getBlockEntity(pos) instanceof ChestBlockEntity part && pair.contains(part)) chest=part;
        else return;
        if (!isPrivate(chest)) return;
        var watch=new Watch(p,menu,chest);
        watching.put(p,watch);
        menu.addSlotListener(watch);
        p.displayClientMessage(Component.translatable("property.miststar.private"),true);
    }

    private static void close(ServerPlayer p) {
        var watch=watching.remove(p);
        if (watch!=null) {
            watch.check(ItemStack.EMPTY);
            watch.menu.removeSlotListener(watch);
        }
    }

    private static final class Watch implements ContainerListener {
        private final ServerPlayer player;
        private final ChestMenu menu;
        private final ChestBlockEntity chest;
        private final String city;
        private Map<Item,Integer> stock=Map.of(),carried=Map.of();
        private final Map<Item,Integer> deposited=new IdentityHashMap<>();
        private boolean reported;

        Watch(ServerPlayer player,ChestMenu menu,ChestBlockEntity chest) {
            this.player=player;
            this.menu=menu;
            this.chest=chest;
            city=CityLoot.metadata(chest).getString("region");
            check(ItemStack.EMPTY);
        }

        private static void add(Map<Item,Integer> counts,ItemStack stack) {
            if (!stack.isEmpty()) counts.merge(stack.getItem(),stack.getCount(),Integer::sum);
        }

        private static Map<Item,Integer> count(net.minecraft.world.Container container) {
            var result=new IdentityHashMap<Item,Integer>();
            for (int slot=0;slot<container.getContainerSize();slot++) add(result,container.getItem(slot));
            return result;
        }

        // 箱内净减少且同一玩家背包、光标或丢出的物品增加，旁观者与箱内移位不算取走
        void check(ItemStack drop) {
            if (reported || chest.isRemoved()) return;
            var next=count(chest);
            var now=count(player.getInventory());
            add(now,menu.getCarried());
            for (var entry:next.entrySet()) {
                var item=entry.getKey();
                int increase=entry.getValue()-stock.getOrDefault(item,0);
                int given=carried.getOrDefault(item,0)-now.getOrDefault(item,0);
                if (increase>0 && given>0) deposited.merge(item,Math.min(increase,given),Integer::sum);
            }
            for (var entry:stock.entrySet()) {
                var item=entry.getKey();
                int decrease=entry.getValue()-next.getOrDefault(item,0);
                int gained=now.getOrDefault(item,0)+(drop.is(item)?drop.getCount():0)-carried.getOrDefault(item,0);
                int taken=Math.min(decrease,gained);
                if (taken<=0) continue;
                int own=deposited.getOrDefault(item,0);
                if (own>0) deposited.put(item,Math.max(0,own-taken));
                if (taken>own) {
                    reported=report(player,chest.getBlockPos(),city,true);
                    break;
                }
            }
            stock=next;
            carried=now;
        }

        @Override public void slotChanged(AbstractContainerMenu menu,int slot,ItemStack stack) { check(ItemStack.EMPTY); }
        @Override public void dataChanged(AbstractContainerMenu menu,int id,int value) {}
    }

    private static boolean building(BlockState s) {
        var block=s.getBlock();
        if (block instanceof WhiteStoneStatue || s.is(BlockTags.BEDS) || s.is(Blocks.GRINDSTONE)
                || s.is(Blocks.STONECUTTER) || s.is(Blocks.LADDER)) return true;
        if (s.is(BlockTags.PLANKS) || s.is(BlockTags.STAIRS) || s.is(BlockTags.SLABS) || s.is(BlockTags.WALLS)
                || s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.FENCES)
                || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.ALL_SIGNS) || s.is(BlockTags.WOOL)
                || block instanceof IronBarsBlock || block instanceof AbstractFurnaceBlock
                || block instanceof CraftingTableBlock || block instanceof LanternBlock || block instanceof AbstractCauldronBlock
                || s.is(Blocks.SMOOTH_STONE) || s.is(Blocks.SEA_LANTERN) || s.is(Blocks.CHAIN)
                || s.is(Blocks.GLASS) || s.is(Blocks.BOOKSHELF) || s.is(Blocks.LECTERN)
                || s.is(Blocks.BREWING_STAND) || s.is(Blocks.LOOM) || s.is(Blocks.CARTOGRAPHY_TABLE)
                || s.is(Blocks.BARREL) || s.is(Blocks.SMITHING_TABLE)) return true;
        var id=BuiltInRegistries.BLOCK.getKey(block).getPath();
        return id.endsWith("_bricks") || id.endsWith("_planks") || id.endsWith("_lamp")
                || id.endsWith("_tiles") || id.endsWith("_terracotta") || id.endsWith("_concrete") || id.endsWith("_panel")
                || id.startsWith("polished_") || id.startsWith("chiseled_") || id.endsWith("_stained_glass");
    }

    private static void broken(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer p) || p.isCreative() || p.isSpectator()) return;
        var level=p.serverLevel();
        var pos=event.getPos();
        if (event.getState().is(Blocks.CHEST) && level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            if (isPrivate(chest)) report(p,pos,CityLoot.metadata(chest).getString("region"),true);
        } else if (building(event.getState()) || event.getState().is(Blocks.CALCITE)) {
            var city=CityWorld.find(level,pos);
            if (city!=null && city.layer(pos.getY())) {
                var planned=CityWorld.plan(city).planned(pos);
                if (planned!=null && planned.is(event.getState().getBlock())) report(p,pos,city.kind().id,false);
            } else if (!event.getState().is(Blocks.CALCITE)) report(p,pos,"",false);
        }
    }

    static boolean report(ServerPlayer p,BlockPos pos,String city,boolean theft) {
        if (p.isCreative() || p.isSpectator()) return false;
        for (var npc:p.serverLevel().getEntitiesOfClass(LanxingNpc.class,new AABB(pos).inflate(14))) {
            if (!npc.isAlive() || npc.isSleeping() || npc.homePos()==null || npc.distanceToSqr(pos.getCenter())>196) continue;
            var home=home(npc);
            if (home.isEmpty() || !city.isEmpty() && !city.equals(home)) continue;
            if (npc.cityResident() && city.isEmpty()) continue;
            if (npc.settlement()!=null) {
                var site=npc.settlement();
                var offset=pos.subtract(npc.homePos());
                if (Math.abs(offset.getX())>site.width/2 || Math.abs(offset.getZ())>site.depth/2
                        || offset.getY() < -1 || offset.getY()>site.height) continue;
            }
            if (npc.landmark()!=null && npc.homePos().distSqr(pos)>144) continue;
            if (!npc.hasLineOfSight(p)) continue;
            int score=change(p,home,theft?-15:-6);
            p.displayClientMessage(Component.translatable(theft?"property.miststar.theft":"property.miststar.damage",score),true);
            CityResidents.witnessed(p,npc,home,pos,theft);
            return true;
        }
        return false;
    }
}
