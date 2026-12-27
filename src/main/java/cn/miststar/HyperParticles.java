package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class HyperParticles {
    static final String TANK="aggregation_tank";
    static final int CAPACITY=16000;
    private static final List<Integer> CAPACITIES=List.of(CAPACITY,64000,256000,1024000,4096000);
    static final int TIERS=CAPACITIES.size();
    private static final List<String> IDS=List.of("hyperkineton","negaton","cohesionon","baseffecton","polaron");
    private static final DeferredRegister<Particle> PARTICLES=DeferredRegister.create(
            ResourceLocation.fromNamespaceAndPath("miststar","hyper_particle"),"miststar");
    static final Registry<Particle> REGISTRY=PARTICLES.makeRegistry(builder->builder.sync(true));
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<Contents>> CONTENTS=
            ToolHandles.COMPONENTS.registerComponentType("hyper_contents",
                    builder->builder.persistent(Contents.CODEC).networkSynchronized(Contents.STREAM));
    private static final List<DeferredHolder<Block,Block>> BLOCKS=IntStream.range(0,TIERS)
            .mapToObj(i->Miststar.BLOCKS.<Block>register(tank(i),()->new Tank(i))).toList();
    static final DeferredHolder<Block,Block> BLOCK=BLOCKS.getFirst();
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Vessel>> TYPE=Miststar.ANCHORS.register(TANK,
            ()->BlockEntityType.Builder.of(Vessel::new,BLOCKS.stream().map(ref->ref.get()).toArray(Block[]::new)).build(null));

    record Particle(String id) {}

    static int capacity(int tier) {
        return tier>=0 && tier<TIERS?CAPACITIES.get(tier):0;
    }

    static String tank(int tier) {
        return tier==0?TANK:TANK+"_"+(CAPACITIES.get(tier)/1000);
    }

    static int tier(ItemStack stack) {
        return stack.getItem() instanceof TankItem item && item.getBlock() instanceof Tank tank?tank.tier:-1;
    }

    static int tier(BlockState state) {
        return state.getBlock() instanceof Tank tank?tank.tier:-1;
    }

    // 罐壳决定容量。组件也记录档位，少量内容跨档移植同样无效。
    private record Contents(Particle particle,int amount,int tier) {
        private static final Codec<Contents> CODEC=RecordCodecBuilder.<Contents>create(instance->instance.group(
                REGISTRY.byNameCodec().fieldOf("particle").forGetter(Contents::particle),
                Codec.intRange(1,CAPACITIES.getLast()).fieldOf("amount").forGetter(Contents::amount),
                Codec.intRange(0,TIERS-1).fieldOf("tier").forGetter(Contents::tier)
        ).apply(instance,Contents::new)).validate(c->c.fits(c.tier)?DataResult.success(c)
                :DataResult.error(()->"Particle amount exceeds tank capacity"));
        private static final StreamCodec<RegistryFriendlyByteBuf,Contents> STREAM=StreamCodec.composite(
                ByteBufCodecs.registry(PARTICLES.getRegistryKey()),Contents::particle,
                ByteBufCodecs.VAR_INT,Contents::amount,ByteBufCodecs.VAR_INT,Contents::tier,
                (particle,amount,tier)->{
                    if (amount<1 || amount>capacity(tier)) throw new IllegalArgumentException("Invalid aggregation tank contents");
                    return new Contents(particle,amount,tier);
                });

        boolean fits(int shell) { return tier==shell && amount>=1 && amount<=capacity(shell); }
    }

    static void register(IEventBus bus) {
        for (String id:IDS) PARTICLES.register(id,()->new Particle(id));
        PARTICLES.register(bus);
        for (var ref:BLOCKS) Wildlife.item(ref.getId().getPath(),()->new TankItem(ref.get()));
    }

    static List<String> ids() {return IDS;}

    static ItemStack filled(String id,int amount) {return filled(id,amount,0);}

    static ItemStack filled(String id,int amount,int tier) {
        if (id==null || !IDS.contains(id) || amount<1 || amount>capacity(tier)) return ItemStack.EMPTY;
        var particle=REGISTRY.get(ResourceLocation.fromNamespaceAndPath("miststar",id));
        var stack=new ItemStack(BLOCKS.get(tier).get());
        stack.set(CONTENTS.get(),new Contents(particle,amount,tier));
        return stack;
    }

    private static Contents contents(ItemStack stack) {
        var c=stack.get(CONTENTS.get());
        return c!=null && c.fits(tier(stack))?c:null;
    }

    private static final class TankItem extends BlockItem {
        TankItem(Block block) {super(block,new Properties().stacksTo(1));}

        @Override public boolean isBarVisible(ItemStack stack) {
            return amount(stack)>0;
        }

        @Override public int getBarWidth(ItemStack stack) {
            return Math.clamp(Math.round(13f*amount(stack)/capacity(tier(stack))),1,13);
        }

        @Override public int getBarColor(ItemStack stack) {
            return color(id(stack));
        }

        @Override public void verifyComponentsAfterLoad(ItemStack stack) {
            super.verifyComponentsAfterLoad(stack);
            if (CONTENTS.isBound() && stack.has(CONTENTS.get()) && contents(stack)==null) stack.remove(CONTENTS.get());
        }

        @Override public InteractionResult place(BlockPlaceContext context) {
            var stack=context.getItemInHand();
            if (!stack.is(this) || stack.getCount()!=1 || stack.has(CONTENTS.get()) && contents(stack)==null)
                return InteractionResult.FAIL;
            return super.place(context);
        }
    }

    static String id(ItemStack stack) {
        var contents=contents(stack);
        return contents==null?"":contents.particle().id();
    }

    static int color(String id) {
        return switch (id) {
            case "hyperkineton" -> 0x15e6f6;
            case "negaton" -> 0xff294f;
            case "cohesionon" -> 0x3f74ff;
            case "baseffecton" -> 0xc767ff;
            case "polaron" -> 0xffb132;
            default -> 0xffffff;
        };
    }

    static int amount(ItemStack stack) {
        var contents=contents(stack);
        return contents==null?0:contents.amount();
    }

    static final class Vessel extends BlockEntity {
        Vessel(BlockPos pos,BlockState state) {super(TYPE.get(),pos,state);}

        private Contents checked() {
            var c=components().get(CONTENTS.get());
            return c!=null && c.fits(tier(getBlockState()))?c:null;
        }

        String id() {
            var contents=checked();
            return contents==null?"":contents.particle().id();
        }

        int amount() {
            var contents=checked();
            return contents==null?0:contents.amount();
        }

        // 原版先读方块实体数据，再导入组件。存档或同步时清除与当前方块不符的内容，仍保留原罐壳和自定义名称。
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            if (components().has(CONTENTS.get()) && checked()==null)
                setComponents(DataComponentMap.builder().addAll(components()).set(CONTENTS.get(),null).build());
            super.saveAdditional(tag,registries);
        }

        private ItemStack asStack() {
            var stack=new ItemStack(getBlockState().getBlock());
            stack.applyComponents(components());
            return stack;
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            return saveWithId(registries);
        }

        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    private static Component reading(Contents contents,int tier) {
        if (contents==null) return Component.translatable("tooltip.miststar.aggregation_tank.empty",capacity(tier));
        return Component.translatable("tooltip.miststar.aggregation_tank",
                Component.translatable("atlas.miststar."+contents.particle().id()),contents.amount(),capacity(tier));
    }

    private static final class Tank extends Block implements EntityBlock {
        private static final VoxelShape BODY=Shapes.or(box(.5,0,.5,15.5,15.5,15.5),box(4,15.5,4,12,16,12));

        private final int tier;

        Tank(int tier) {
            super(Properties.of().strength(2.5f,6f).sound(SoundType.METAL).noOcclusion().noLootTable()
                    .pushReaction(PushReaction.BLOCK));
            this.tier=tier;
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new Vessel(pos,state);}

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,
                                                               Player player,BlockHitResult hit) {
            if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()
                    || !(level.getBlockEntity(pos) instanceof Vessel vessel)) return InteractionResult.PASS;
            if (!level.isClientSide) player.displayClientMessage(reading(vessel.checked(),tier),true);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
            return BODY;
        }

        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
            if (!level.isClientSide) level.sendBlockUpdated(pos,state,state,UPDATE_CLIENTS);
        }

        // 采掘和爆炸都只通过掉落流程交还整罐，移除方块实体时不再抛出内容
        @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
            return params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof Vessel vessel && vessel.getBlockState().is(this)
                    ?List.of(vessel.asStack()):List.of();
        }

        @Override public ItemStack getCloneItemStack(LevelReader level,BlockPos pos,BlockState state) {
            return level.getBlockEntity(pos) instanceof Vessel vessel && vessel.getBlockState().is(this)?vessel.asStack():ItemStack.EMPTY;
        }

        @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
            var contents=contents(stack);
            lines.add(Component.translatable("hint.miststar.hyper_particle").withStyle(ChatFormatting.LIGHT_PURPLE));
            lines.add(reading(contents,tier).copy().withStyle(contents==null?ChatFormatting.GRAY:ChatFormatting.AQUA));
        }
    }
}
