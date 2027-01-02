package cn.miststar;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Timber {
    static final Timber SEA=new Timber("sea",Miststar.TREE,Miststar.PLANKS);
    static final Timber STRIPE=new Timber("stripe",Miststar.STRIPE_LOG,Miststar.STRIPE_PLANKS);
    static final List<Timber> ALL=new ArrayList<>(List.of(SEA,STRIPE));
    static final DeferredHolder<Block, Block> SHELL_DOOR=Miststar.BLOCKS.register("ironbark_shell_door",
            ()->new DoorBlock(BlockSetType.IRON,Properties.ofFullCopy(Blocks.IRON_DOOR)));
    final String name;
    final WoodType type;
    final DeferredHolder<Block, Block> log,planks;
    final Map<String,DeferredHolder<Block, Block>> blocks=new LinkedHashMap<>();
    final Map<String,DeferredHolder<Item, Item>> items=new LinkedHashMap<>();
    final Map<String,DeferredHolder<EntityType<?>, EntityType<Boat>>> boats=new LinkedHashMap<>();

    static void registerSigns(BlockEntityTypeAddBlocksEvent event) {
        event.modify(BlockEntityType.SIGN,signs("sign"));
        event.modify(BlockEntityType.HANGING_SIGN,signs("hanging_sign"));
    }

    private static Block[] signs(String suffix) {
        return ALL.stream().flatMap(w->java.util.stream.Stream.of(w.block(suffix),w.block("wall_"+suffix))).toArray(Block[]::new);
    }

    private Timber(String name,DeferredHolder<Block, Block> log,DeferredHolder<Block, Block> planks) {
        this.name=name;
        this.log=log;
        this.planks=planks;
        type=WoodType.register(new WoodType("miststar:"+name,BlockSetType.OAK));
    }

    static void register() {
        // 生态木材在 Shore 注册完毕后接入，倒树用既有心材替代原木
        Shore.parts.forEach((id,planks)->{
            if (!id.endsWith("_planks")) return;
            String name=id.substring(0,id.length()-"_planks".length());
            String log=name.equals(InvertedRoot.ID)?InvertedRoot.WOOD:name+"_log";
            ALL.add(new Timber(name,Shore.parts.get(log),planks));
        });
        for (var wood : ALL) {
            wood.family();
            if (wood.name.equals(Ironbark.ID)) NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,wood::barkChip);
        }
        Miststar.ITEMS.register("ironbark_shell_door",()->new DoubleHighBlockItem(SHELL_DOOR.get(),new Item.Properties()));
        NeoForge.EVENT_BUS.addListener(Timber::strip);
    }

    // 工具查询可能只是预览，等服务端实际将峋铁原木换成去皮原木再发皮片
    private void barkChip(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getPlacedBlock().is(block("stripped_log"))
                && event.getBlockSnapshot().getState().is(log.get())
                && player.isHolding(stack->stack.canPerformAction(ItemAbilities.AXE_STRIP)))
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(Ironbark.CHIP)));
    }

    private static void strip(BlockEvent.BlockToolModificationEvent event) {
        if (event.getItemAbility()!=ItemAbilities.AXE_STRIP) return;
        var state=event.getState();
        for (var wood : ALL) {
            boolean log=state.is(wood.log.get()) || wood.name.equals(SpireTree.ID) && state.is(Shore.block(SpireTree.DOWN));
            if (log || state.is(wood.block("wood"))) {
                if (state.hasProperty(SeaLog.SECTION) && (state.getValue(SeaLog.SECTION)!=SeaLog.Section.STEM
                        || state.getValue(BlockStateProperties.WATERLOGGED))) return;
                event.setFinalState(wood.block(log ? "stripped_log" : "stripped_wood")
                        .defaultBlockState().setValue(RotatedPillarBlock.AXIS,state.getOptionalValue(RotatedPillarBlock.AXIS).orElse(Direction.Axis.Y)));
                return;
            }
        }
    }

    void display(CreativeModeTab.Output output) { items.values().forEach(i->output.accept(i.get())); }
    Block block(String part) { return blocks.get(part).get(); }

    private void part(String key,Supplier<Block> factory) {
        String id=name+"_"+key;
        blocks.put(key,Miststar.BLOCKS.register(id,factory));
        if (key.startsWith("wall_")) return;
        items.put(key,Miststar.ITEMS.register(id,()->switch(key) {
            case "sign" -> new SignItem(new Item.Properties().stacksTo(16),block(key),block("wall_sign"));
            case "hanging_sign" -> new HangingSignItem(block(key),block("wall_hanging_sign"),new Item.Properties().stacksTo(16));
            case "door" -> new DoubleHighBlockItem(block(key),new Item.Properties());
            default -> new BlockItem(block(key),new Item.Properties());
        }));
    }

    private void family() {
        for (String key : List.of("wood","stripped_log","stripped_wood"))
            part(key,()->new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG)));
        if (this!=SEA) part("slab",()->new SlabBlock(Properties.ofFullCopy(Blocks.OAK_SLAB)));
        if (name.equals(InvertedRoot.ID)) {
            blocks.put("stairs",Shore.parts.get(InvertedRoot.STAIRS));
            items.put("stairs",Wildlife.GOODS.get(InvertedRoot.STAIRS));
        } else part("stairs",()->new StairBlock(planks.get().defaultBlockState(),Properties.ofFullCopy(Blocks.OAK_STAIRS)));
        part("fence",()->new FenceBlock(Properties.ofFullCopy(Blocks.OAK_FENCE)));
        part("fence_gate",()->new FenceGateBlock(type,Properties.ofFullCopy(Blocks.OAK_FENCE_GATE)));
        part("door",()->new DoorBlock(BlockSetType.OAK,Properties.ofFullCopy(Blocks.OAK_DOOR)));
        part("trapdoor",()->new TrapDoorBlock(BlockSetType.OAK,Properties.ofFullCopy(Blocks.OAK_TRAPDOOR)));
        part("pressure_plate",()->new PressurePlateBlock(BlockSetType.OAK,Properties.ofFullCopy(Blocks.OAK_PRESSURE_PLATE)));
        part("button",()->new ButtonBlock(BlockSetType.OAK,30,Properties.ofFullCopy(Blocks.OAK_BUTTON)));
        part("sign",()->new StandingSignBlock(type,Properties.ofFullCopy(Blocks.OAK_SIGN)));
        part("wall_sign",()->new WallSignBlock(type,Properties.ofFullCopy(Blocks.OAK_WALL_SIGN).lootFrom(()->block("sign"))));
        part("hanging_sign",()->new CeilingHangingSignBlock(type,Properties.ofFullCopy(Blocks.OAK_HANGING_SIGN)));
        part("wall_hanging_sign",()->new WallHangingSignBlock(type,Properties.ofFullCopy(Blocks.OAK_WALL_HANGING_SIGN).lootFrom(()->block("hanging_sign"))));
        vessel("boat",false);
        vessel("chest_boat",true);
    }

    private void vessel(String key,boolean storage) {
        String id=name+"_"+key;
        boats.put(key,Miststar.ENTITIES.register(id,()->EntityType.Builder.<Boat>of((entity,level)->storage
                ? new ChestBoat(entity,level) {
                    @Override public Item getDropItem() { return items.get(key).get(); }
                    @Override public ItemEntity spawnAtLocation(ItemLike item) { return super.spawnAtLocation(item==Blocks.OAK_PLANKS ? planks.get() : item); }
                } : new Boat(entity,level) {
                    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount) {
                        // 致命一击会先弹出乘客，结算成功后再通知原船主
                        var rider=getFirstPassenger();
                        boolean hit=super.hurt(source,amount);
                        if (hit && amount>0 && rider instanceof LanxingNpc npc && SeaAngler.is(npc)
                                && source.getEntity() instanceof ServerPlayer player) SeaAngler.attacked(npc,player);
                        return hit;
                    }
                    @Override public Item getDropItem() { return items.get(key).get(); }
                    @Override public ItemEntity spawnAtLocation(ItemLike item) { return super.spawnAtLocation(item==Blocks.OAK_PLANKS ? planks.get() : item); }
                },MobCategory.MISC).sized(1.375f,.5625f).eyeHeight(.5625f).clientTrackingRange(10).build("miststar:"+id)));
        items.put(key,Miststar.ITEMS.register(id,()->new Item(new Item.Properties().stacksTo(1)) {
            @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
                var stack=player.getItemInHand(hand);
                var hit=getPlayerPOVHitResult(level,player,ClipContext.Fluid.ANY);
                if (hit.getType()!=HitResult.Type.BLOCK) return InteractionResultHolder.pass(stack);
                for (var e : level.getEntities(player,player.getBoundingBox().inflate(1),EntitySelector.NO_SPECTATORS))
                    if (e.isPickable() && e.getBoundingBox().inflate(e.getPickRadius()).contains(player.getEyePosition()))
                        return InteractionResultHolder.pass(stack);
                var boat=boats.get(key).get().create(level);
                boat.setPos(hit.getLocation());
                boat.setYRot(player.getYRot());
                if (!level.noCollision(boat)) return InteractionResultHolder.fail(stack);
                if (level instanceof net.minecraft.server.level.ServerLevel world) {
                    EntityType.<Boat>createDefaultStackConfig(world,stack,player).accept(boat);
                    world.addFreshEntity(boat);
                    world.gameEvent(player,GameEvent.ENTITY_PLACE,boat.position());
                    stack.consume(1,player);
                }
                player.awardStat(Stats.ITEM_USED.get(this));
                return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
            }
        }));
    }

    static void setup() {
        var fire=(FireBlock)Blocks.FIRE;
        for (var wood : ALL) {
            if (!wood.name.equals(Ironbark.ID)) {
                fire.setFlammable(wood.planks.get(),5,20);
                fire.setFlammable(wood.log.get(),5,5);
                for (String key : List.of("wood","stripped_log","stripped_wood")) fire.setFlammable(wood.block(key),5,5);
                for (String key : List.of("stairs","fence","fence_gate")) fire.setFlammable(wood.block(key),5,20);
                fire.setFlammable(wood==SEA ? Miststar.SLAB.get() : wood.block("slab"),5,20);
            }
            wood.boats.forEach((key,entry)->DispenserBlock.registerBehavior(wood.items.get(key).get(),
                    new net.minecraft.core.dispenser.DefaultDispenseItemBehavior() {
                @Override protected ItemStack execute(net.minecraft.core.dispenser.BlockSource source,ItemStack stack) {
                    Direction face=source.state().getValue(DispenserBlock.FACING);
                    var target=source.pos().relative(face);
                    var level=source.level();
                    boolean water=level.isWaterAt(target);
                    if (!water && !(level.isEmptyBlock(target) && level.isWaterAt(target.below())))
                        return super.execute(source,stack);
                    var boat=entry.get().create(level);
                    var point=source.center().relative(face,1.125);
                    boat.setPos(point.x,point.y+(water ? 1 : 0),point.z);
                    boat.setYRot(face.toYRot());
                    EntityType.<Boat>createDefaultStackConfig(level,stack,null).accept(boat);
                    level.addFreshEntity(boat);
                    stack.shrink(1);
                    return stack;
                }
            }));
        }
    }
}
