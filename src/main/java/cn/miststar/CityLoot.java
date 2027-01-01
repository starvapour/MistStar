package cn.miststar;

import com.google.gson.Gson;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.entries.*;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.registries.*;

final class CityLoot extends LootPoolSingletonContainer {
    private static final MapCodec<CityLoot> CODEC=RecordCodecBuilder.mapCodec(i->singletonFields(i).apply(i,CityLoot::new));
    private static final DeferredRegister<LootPoolEntryType> TYPES=DeferredRegister.create(Registries.LOOT_POOL_ENTRY_TYPE,"miststar");
    private static final DeferredHolder<LootPoolEntryType, LootPoolEntryType> TYPE=TYPES.register("structure_reward",()->new LootPoolEntryType(CODEC));
    static final ResourceKey<LootTable> TABLE=ResourceKey.create(Registries.LOOT_TABLE,Cocoon.id("chests/structure_rewards"));
    static final String KEY="miststar:structure_reward";

    private record Tier(int minRolls,int maxRolls,double multiplier) {}
    private record Region(String pool,String kind,int tier,double chance,double multiplier,int maxChests,int maxItems) {}
    private record Reward(int weight,double chance,int tier,int min,int max,int cap) {}
    // 实例启动时读取一次，每个生成线程共用同一份只读规则
    private static final Settings RULES=Settings.load();

    static UnderdeepLoot.Policy underdeepPolicy() {
        return new UnderdeepLoot.Policy(RULES.enabled,RULES.placementMultiplier,RULES.quantityMultiplier,
                RULES.maxChests,RULES.maxItems,RULES.maxPerItem,RULES.banned);
    }

    private CityLoot(int weight,int quality,List<LootItemCondition> conditions,List<LootItemFunction> functions) {
        super(weight,quality,conditions,functions);
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        CityProperty.register();
    }

    @Override public LootPoolEntryType getType() { return TYPE.get(); }

    private record Settings(boolean enabled,double placementMultiplier,double quantityMultiplier,Double discChance,Double tridentChance,int maxChests,
                            int maxItems,int maxPerItem,Set<String> banned,List<Tier> tiers,Map<String,Region> regions,
                            Map<String,List<String>> pools,Map<String,Reward> items) {
        private Settings {
            // 已有实例的配置不随版本覆盖，缺项沿用默认概率，显式填零可关闭
            if (discChance==null) discChance=.1;
            if (tridentChance==null) tridentChance=.08;
        }
        private boolean banned(ResourceLocation key) {
            return banned.contains(key.toString()) || key.getNamespace().equals("miststar") && banned.contains(key.getPath());
        }
        private static boolean multiplier(double value) { return Double.isFinite(value) && value>=0; }
        private static boolean probability(double value) { return value>=0 && value<=1; }

        // 只识别整份未改动的旧默认配置。保留磁盘上的设置和所有自定义限额
        private Settings updateDefaults() throws IOException {
            if (maxChests!=3 || regions.size()!=27 || regions.containsKey("bank_outpost")) return this;
            Settings current;
            try (var input=CityLoot.class.getResourceAsStream("/data/miststar/structure_rewards.json");
                    var reader=new InputStreamReader(Objects.requireNonNull(input),java.nio.charset.StandardCharsets.UTF_8)) {
                current=new Gson().fromJson(reader,Settings.class);
            }
            var legacy=new HashMap<>(current.regions);
            legacy.remove("bank_outpost");
            legacy.replaceAll((id,r)->{
                double probability=switch(id) {
                    case "sacred_city","qiyue_ancestral_land" -> .75;
                    case "underground_great_wall" -> .78;
                    case "xun_city" -> .72;
                    default -> r.chance;
                };
                int cap=r.kind.equals("city") || id.equals("underground_great_wall")?2:1;
                return new Region(r.pool,r.kind,r.tier,probability,r.multiplier,cap,r.maxItems);
            });
            var prior=new Settings(current.enabled,current.placementMultiplier,current.quantityMultiplier,
                    current.discChance,current.tridentChance,3,current.maxItems,current.maxPerItem,current.banned,
                    current.tiers,legacy,current.pools,current.items);
            return equals(prior)?current:this;
        }

        private static Settings load() {
            var path=FMLPaths.CONFIGDIR.get().resolve("miststar/structure_rewards.json");
            try {
                if (Files.notExists(path)) {
                    Files.createDirectories(path.getParent());
                    try (var in=CityLoot.class.getResourceAsStream("/data/miststar/structure_rewards.json")) {
                        Files.copy(Objects.requireNonNull(in),path);
                    }
                }
                try (var reader=Files.newBufferedReader(path)) {
                    var rules=new Gson().fromJson(reader,Settings.class);
                    if (!probability(rules.discChance)) throw new IllegalArgumentException("Invalid structure disc chance");
                    if (!probability(rules.tridentChance)) throw new IllegalArgumentException("Invalid structure trident chance");
                    if (rules.banned==null || !multiplier(rules.placementMultiplier) || !multiplier(rules.quantityMultiplier)
                            || rules.maxChests<0 || rules.maxItems<0 || rules.maxPerItem<0)
                        throw new IllegalArgumentException("Invalid global reward limits, multipliers or banned list");
                    if (rules.tiers.size()!=5) throw new IllegalArgumentException("Expected 5 reward tiers");
                    for (var tier:rules.tiers)
                        if (tier.minRolls<0 || tier.maxRolls<tier.minRolls || tier.maxRolls>27 || !multiplier(tier.multiplier))
                            throw new IllegalArgumentException("Invalid reward tier "+tier);
                    for (var region:rules.regions.values())
                        if (!rules.pools.containsKey(region.pool) || region.tier<0 || region.tier>5
                                || !probability(region.chance) || !multiplier(region.multiplier)
                                || region.maxItems<0 || region.maxChests<0
                                || !Set.of("city","private","public","ruin").contains(region.kind))
                            throw new IllegalArgumentException("Invalid structure region "+region);
                    for (var pool:rules.pools.values()) for (var name:pool) {
                        id(name);
                        var item=rules.items.get(name);
                        if (item==null || item.weight<=0 || item.min<1 || item.max<item.min || item.max>Integer.MAX_VALUE-1
                                || item.cap<0 || !probability(item.chance) || item.tier<1 || item.tier>5)
                            throw new IllegalArgumentException("Invalid structure reward "+name);
                    }
                    return rules.updateDefaults();
                }
            } catch (IOException|RuntimeException ex) {
                throw new IllegalStateException("Invalid miststar/structure_rewards.json",ex);
            }
        }
    }

    // 等物品注册完成后首次开箱再取唱片目录，避免维护另一份曲目清单
    private static final class Discs {
        static final List<Item> ALL=Miststar.RECORDS.stream().filter(entry->!RULES.banned(entry.getId()))
                .map(entry->entry.get()).toList();
    }

    static int limit(String city) {
        var config=RULES;
        var rule=config.regions.get(city);
        if (!config.enabled || rule==null || config.maxItems<=0 || rule.maxItems<=0 || rule.multiplier<=0
                || config.quantityMultiplier<=0 || rule.chance<=0 || config.placementMultiplier<=0) return 0;
        return Math.max(0,Math.min(config.maxChests,rule.maxChests));
    }

    // 各候选点有独立随机源，不消耗地形与居民生成的随机序列
    static void candidates(WorldGenLevel w,String id,long seed,List<BlockPos> slots) {
        if (slots.isEmpty() || limit(id)==0) return;
        var shuffled=new ArrayList<>(slots);
        Collections.shuffle(shuffled,new Random(RandomSupport.mixStafford13(seed)));
        int remaining=limit(id);
        for (var pos:shuffled) {
            if (w.ensureCanWrite(pos) && w.getBlockEntity(pos) instanceof ChestBlockEntity chest
                    && id.equals(metadata(chest).getString("region")) && --remaining==0) return;
        }
        for (var pos:shuffled) {
            if (!available(w,pos)) continue;
            // 限额按合格候选位计算，概率落空不在备用位置重抽
            place(w,pos,id,1,false,seed);
            if (--remaining==0) return;
        }
    }

    private static boolean available(WorldGenLevel w,BlockPos pos) {
        if (!w.ensureCanWrite(pos)) return false;
        var old=w.getBlockState(pos);
        var above=w.getBlockState(pos.above());
        return (old.isAir() || old.is(Blocks.WATER)) && (above.isAir() || above.is(Blocks.WATER))
                && w.getBlockState(pos.below()).isFaceSturdy(w,pos.below(),Direction.UP);
    }

    static boolean place(WorldGenLevel w,BlockPos pos,String city,int tier,boolean owned,long seed) {
        return place(w,pos,city,tier,owned,seed,null);
    }

    static boolean place(WorldGenLevel w,BlockPos pos,String city,int tier,boolean owned,long seed,Direction desired) {
        if (limit(city)==0) return false;
        var config=RULES;
        var region=config.regions.get(city);
        long salt=RandomSupport.mixStafford13(seed+31L*pos.asLong()+city.hashCode());
        if (RandomSource.create(salt).nextDouble()>=region.chance*config.placementMultiplier || !available(w,pos)) return false;
        var old=w.getBlockState(pos);
        Direction face=null;
        for (var side:Direction.Plane.HORIZONTAL) {
            var next=pos.relative(side);
            var state=w.getBlockState(next);
            if (state.is(Blocks.CHEST)) return false;
            if ((desired==null || desired==side) && (state.isAir() || state.is(Blocks.WATER))) face=side;
        }
        if (face==null) return false;
        var state=Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,face)
                .setValue(ChestBlock.WATERLOGGED,old.is(Blocks.WATER));
        if (!w.setBlock(pos,state,2)) return false;
        if (!(w.getBlockEntity(pos) instanceof ChestBlockEntity chest)) {
            w.setBlock(pos,old,2);
            return false;
        }
        String kind=region.kind.equals("city")?(owned?"private":"public"):region.kind;
        var label=new ItemStack(Items.CHEST);
        label.set(DataComponents.CUSTOM_NAME,Component.translatable("container.miststar."+kind));
        var data=new CompoundTag();
        data.putString("region",city);
        data.putString("kind",kind);
        data.putInt("tier",Math.clamp(region.tier==0?tier:region.tier,1,5));
        var tag=new CompoundTag();
        tag.put(KEY,data);
        label.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        chest.applyComponentsFromItemStack(label);
        chest.setLootTable(TABLE,RandomSupport.mixStafford13(~salt));
        chest.setChanged();
        return true;
    }

    private static ResourceLocation id(String name) {
        return name.contains(":")?ResourceLocation.parse(name):Cocoon.id(name);
    }

    static CompoundTag metadata(ChestBlockEntity chest) {
        return chest.components().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(KEY);
    }

    // 原版容器在首次访问前清除 LootTable 字段，空箱和已取走的物资都不会重抽
    @Override public void createItemStack(Consumer<ItemStack> output,LootContext context) {
        var origin=context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin==null || !(context.getLevel().getBlockEntity(BlockPos.containing(origin)) instanceof ChestBlockEntity chest)) return;
        var data=metadata(chest);
        roll(data.getString("region"),data.getInt("tier"),data.getString("kind"),chest.getLootTableSeed(),context.getRandom(),output);
    }

    static void roll(String city,int level,RandomSource random,Consumer<ItemStack> output) {
        var region=RULES.regions.get(city);
        if (region!=null) roll(city,level,region.kind,random,random::nextDouble,output);
    }

    static void roll(String city,int level,String kind,long seed,RandomSource random,Consumer<ItemStack> output) {
        // 独立使用箱子的战利品种子，不推进普通补给和原版分槽的随机序列
        roll(city,level,kind,random,()->RandomSource.create(RandomSupport.mixStafford13(seed)).nextDouble(),output);
    }

    private static void roll(String city,int level,String kind,RandomSource random,DoubleSupplier tridentRoll,Consumer<ItemStack> output) {
        var c=RULES;
        var r=c.regions.get(city);
        if (r==null || !c.enabled || level<1 || level>5) return;
        var tier=c.tiers.get(level-1);
        int remaining=Math.min(c.maxItems,r.maxItems);
        double scale=c.quantityMultiplier*r.multiplier*tier.multiplier;
        if (remaining<=0 || scale<=0 || c.maxPerItem<=0) return;
        var choices=new LinkedHashMap<Item,Reward>();
        for (String name:c.pools.get(r.pool)) {
            var spec=c.items.get(name);
            if (spec.tier>level || spec.cap<=0 || random.nextDouble()>=spec.chance) continue;
            var key=id(name);
            if (c.banned(key)) continue;
            BuiltInRegistries.ITEM.getOptional(key).filter(i->i!=Items.AIR).ifPresent(i->choices.put(i,spec));
        }
        var amounts=new LinkedHashMap<Item,Integer>();
        int rolls=random.nextIntBetweenInclusive(tier.minRolls,tier.maxRolls);
        for (int roll=0;roll<rolls && remaining>0 && !choices.isEmpty();roll++) {
            double weight=0;
            for (var spec:choices.values()) weight+=spec.weight;
            double pick=random.nextDouble()*weight;
            var it=choices.entrySet().iterator();
            while (it.hasNext()) {
                var option=it.next();
                var spec=option.getValue();
                if ((pick-=spec.weight)>=0) continue;
                var item=option.getKey();
                int previous=amounts.getOrDefault(item,0);
                int cap=Math.min(Math.min(c.maxPerItem,spec.cap),item.getDefaultMaxStackSize());
                double count=random.nextIntBetweenInclusive(spec.min,spec.max)*scale;
                int amount=Math.min(Math.min(cap-previous,remaining),(int)(count+random.nextDouble()));
                if (amount>0) amounts.put(item,previous+amount);
                if (previous+amount>=cap) it.remove();
                remaining-=amount;
                break;
            }
        }
        // 普通补给优先，只有剩余件数和空位都足够时才额外抽一次唱片
        if (remaining>0 && amounts.size()<27 && c.discChance>0 && random.nextDouble()<c.discChance && !Discs.ALL.isEmpty()) {
            var disc=Discs.ALL.get(random.nextInt(Discs.ALL.size()));
            if (amounts.putIfAbsent(disc,1)==null) remaining--;
        }
        // 深海公仓和海树守望台可留有一把三叉戟，同池的私人泊位不参与
        if (remaining>0 && amounts.size()<27 && c.tridentChance>0 && kind.equals("public")
                && (city.equals("tide") || city.equals("watch")) && !amounts.containsKey(Items.TRIDENT)
                && !c.banned(BuiltInRegistries.ITEM.getKey(Items.TRIDENT)) && tridentRoll.getAsDouble()<c.tridentChance)
            amounts.put(Items.TRIDENT,1);
        amounts.forEach((item,n)->output.accept(new ItemStack(item,n)));
    }
}
