package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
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
    // 存档与网络载荷保留原有硬上限，降低游戏容量不影响读取和拆装旧罐。
    static final int CAPACITY=4096000;
    private static final List<String> IDS=List.of("hyperkineton","negaton","cohesionon","baseffecton","polaron");
    private static final DeferredRegister<Particle> PARTICLES=DeferredRegister.create(
            ResourceLocation.fromNamespaceAndPath("miststar","hyper_particle"),"miststar");
    static final Registry<Particle> REGISTRY=PARTICLES.makeRegistry(builder->builder.sync(true));
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<Contents>> CONTENTS=
            ToolHandles.COMPONENTS.registerComponentType("hyper_contents",
                    builder->builder.persistent(Contents.CODEC).networkSynchronized(Contents.STREAM));
    static final DeferredHolder<Block,Block> BLOCK=Miststar.BLOCKS.register(TANK,Tank::new);
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Vessel>> TYPE=Miststar.ANCHORS.register(TANK,
            ()->BlockEntityType.Builder.of(Vessel::new,BLOCK.get()).build(null));

    record Particle(String id) {}

    private record Contents(Particle particle,int amount) {
        private static final Codec<Contents> CODEC=RecordCodecBuilder.create(instance->instance.group(
                REGISTRY.byNameCodec().fieldOf("particle").forGetter(Contents::particle),
                Codec.intRange(1,CAPACITY).fieldOf("amount").forGetter(Contents::amount)
        ).apply(instance,Contents::new));
        private static final StreamCodec<RegistryFriendlyByteBuf,Contents> STREAM=StreamCodec.composite(
                ByteBufCodecs.registry(PARTICLES.getRegistryKey()),Contents::particle,
                ByteBufCodecs.VAR_INT,Contents::amount,(particle,amount)->{
                    if (amount<1 || amount>CAPACITY) throw new IllegalArgumentException("Invalid aggregation tank contents");
                    return new Contents(particle,amount);
                });
    }

    static void register(IEventBus bus) {
        for (String id:IDS) PARTICLES.register(id,()->new Particle(id));
        PARTICLES.register(bus);
        Wildlife.item(TANK,()->new TankItem(BLOCK.get()));
    }

    static List<String> ids() {return IDS;}

    static int capacity() {return TankTuning.aggregationCapacity();}

    static ItemStack filled(String id,int amount) {
        if (id==null || !IDS.contains(id) || amount<1 || amount>capacity()) return ItemStack.EMPTY;
        var particle=REGISTRY.get(ResourceLocation.fromNamespaceAndPath("miststar",id));
        var stack=new ItemStack(BLOCK.get());
        stack.set(CONTENTS.get(),new Contents(particle,amount));
        return stack;
    }

    private static Contents contents(ItemStack stack) {
        return stack.getCount()==1 && stack.getItem() instanceof TankItem?stack.get(CONTENTS.get()):null;
    }

    private static final class TankItem extends BlockItem {
        TankItem(Block block) {super(block,new Properties().stacksTo(1));}

        @Override public boolean isBarVisible(ItemStack stack) {
            return amount(stack)>0;
        }

        @Override public int getBarWidth(ItemStack stack) {
            return Math.clamp(Math.round(13f*amount(stack)/capacity()),1,13);
        }

        @Override public int getBarColor(ItemStack stack) {
            return color(id(stack));
        }

        @Override public InteractionResult place(BlockPlaceContext context) {
            var stack=context.getItemInHand();
            if (!stack.is(this) || stack.getCount()!=1) return InteractionResult.FAIL;
            return super.place(context);
        }
    }

    static String id(ItemStack stack) {
        var contents=contents(stack);
        return contents==null?"":contents.particle().id();
    }

    static int color(String id) {
        return switch (id) {
            case "hyperkineton" -> 0x4fcbff;
            case "negaton" -> 0xff3d4e;
            case "cohesionon" -> 0x2c65ff;
            case "baseffecton" -> 0x0d121a;
            case "polaron" -> 0xba45ff;
            default -> 0xffffff;
        };
    }

    static int amount(ItemStack stack) {
        var contents=contents(stack);
        return contents==null?0:contents.amount();
    }

    static final class Vessel extends BlockEntity {
        Vessel(BlockPos pos,BlockState state) {super(TYPE.get(),pos,state);}

        private Contents stored() { return components().get(CONTENTS.get()); }

        String id() {
            var contents=stored();
            return contents==null?"":contents.particle().id();
        }

        int amount() {
            var contents=stored();
            return contents==null?0:contents.amount();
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

    private static Component reading(Contents contents) {
        if (contents==null) return Component.translatable("tooltip.miststar.aggregation_tank.empty",capacity());
        return Component.translatable("tooltip.miststar.aggregation_tank",
                Component.translatable("atlas.miststar."+contents.particle().id()),contents.amount(),capacity());
    }

    private static final class Tank extends Block implements EntityBlock {
        // 三环绕中心转动，固定交互轮廓覆盖低座、环心与外环扫过的范围
        private static final VoxelShape BODY=Shapes.or(box(2,0,2,14.5,2,14.5),box(4.5,1.08,4.5,11.5,15.92,11.5),
                box(2,3,2,14,14,14),box(.58,5,4,15.42,12,12),box(4,5,.58,12,12,15.42));

        Tank() {
            super(Properties.of().strength(2.5f,6f).sound(SoundType.METAL).noOcclusion().noLootTable()
                    .pushReaction(PushReaction.BLOCK));
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new Vessel(pos,state);}

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,
                                                               Player player,BlockHitResult hit) {
            if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()
                    || !(level.getBlockEntity(pos) instanceof Vessel vessel)) return InteractionResult.PASS;
            if (!level.isClientSide) player.displayClientMessage(reading(vessel.stored()),true);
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
            lines.add(reading(contents).copy().withStyle(contents==null?ChatFormatting.GRAY:ChatFormatting.AQUA));
        }
    }
}
