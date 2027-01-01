package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Rocket {
    static final String LANDER="rocket_lander";
    private static final Map<String,DeferredHolder<Block,Block>> BLOCKS=new HashMap<>();
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<RocketMenu>> MENU=MENUS.register("rocket",()->
            IMenuTypeExtension.create((id,inv,buf)->new RocketMenu(id,inv,buf.readBlockPos(),buf.readVarInt())));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<RocketCore>> TYPE=Miststar.ANCHORS.register("rocket",()->
            BlockEntityType.Builder.of(RocketCore::new,BLOCKS.values().stream().map(v->v.get())
                    .filter(Control.class::isInstance).toArray(Block[]::new)).build(null));

    static void register(IEventBus bus) {
        for (var group:List.of(RocketPlan.IDS,RocketRecipes.BLOCKS)) for (String name:group) {
            var entry=Miststar.BLOCKS.<Block>register(name,()->{
                var props=Block.Properties.of().strength(4f,8f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK);
                if (!name.equals("rocket_foundation")) props.noOcclusion();
                return RocketPlan.IDS.contains(name) || LANDER.equals(name)?new Control(props,name):new Part(props);
            });
            BLOCKS.put(name,entry);
            Wildlife.item(name,()->new BlockItem(entry.get(),new Item.Properties()));
        }
        for (var id:RocketRecipes.ITEMS) Wildlife.item(id,()->new Item(new Item.Properties()));
        RocketRecipes.register();
        MENUS.register(bus);
        bus.addListener((RegisterCapabilitiesEvent e)->{
            var type=TYPE.get();
            e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,type,(core,face)->core.lander?null:core.power);
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK,type,(core,face)->core.pad?core.fuel:null);
            e.registerBlockEntity(Capabilities.ItemHandler.BLOCK,type,(core,face)->core.items);
        });
        Spaceflight.register();
        if (FMLEnvironment.dist==Dist.CLIENT) {
            RocketScreen.register(bus);
            RocketVisuals.register(bus);
        }
    }

    static Component text(String key,Object... args) { return Component.translatable("rocket.miststar."+key,args); }
    static Block block(String id) { return BLOCKS.get(id).get(); }
    static Item get(String id) {
        return id.contains(":")?BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)):Machines.item(id);
    }

    record Recipe(List<ItemStack> inputs,ItemStack result,int ticks) {}
    private record Order(String id,int count,int ticks,Object[] inputs) {
        Recipe resolve() {
            var list=new ArrayList<ItemStack>();
            for (int i=0;i<inputs.length;i+=2) list.add(new ItemStack(get((String)inputs[i]),(int)inputs[i+1]));
            return new Recipe(List.copyOf(list),new ItemStack(get(id),count),ticks);
        }
    }

    // 只在注册表完成后解析物品。工单、菜单提示、JEI 与实际设备共用同一批数据
    private static final Map<String,List<Order>> ORDERS=new HashMap<>();
    private static final Map<String,List<Recipe>> RECIPES=new java.util.concurrent.ConcurrentHashMap<>();

    static void recipe(String machine,String result,int count,int ticks,Object... inputs) {
        ORDERS.computeIfAbsent(machine,k->new ArrayList<>()).add(new Order(result,count,ticks,inputs));
    }

    static List<Recipe> recipes(String id) {
        return RECIPES.computeIfAbsent(id,k->ORDERS.getOrDefault(k,List.of()).stream().map(Order::resolve).toList());
    }

    static class Part extends Block {
        Part(Properties props) { super(props); }
    }

    static final class Control extends Part implements EntityBlock {
        final String id;

        Control(Properties props,String id) {
            super(props);
            this.id=id;
            registerDefaultState(defaultBlockState().setValue(Machines.FACING,net.minecraft.core.Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(Machines.FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return defaultBlockState().setValue(Machines.FACING,ctx.getHorizontalDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState state,Rotation rotation) {
            return state.setValue(Machines.FACING,rotation.rotate(state.getValue(Machines.FACING)));
        }
        @Override protected BlockState mirror(BlockState state,Mirror mirror) {
            return rotate(state,mirror.getRotation(state.getValue(Machines.FACING)));
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new RocketCore(pos,state); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            return !level.isClientSide && type==TYPE.get() && !LANDER.equals(id)?(w,p,s,e)->((RocketCore)e).tick():null;
        }

        @Override protected void onRemove(BlockState state,Level world,BlockPos pos,BlockState next,boolean moving) {
            if (!world.isClientSide && !next.is(this) && world.getBlockEntity(pos) instanceof RocketCore core) core.scatter();
            super.onRemove(state,world,pos,next,moving);
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level world,BlockPos pos,
                                                           Player player,InteractionHand hand,BlockHitResult hit) {
            if (RocketPlan.PAD.equals(id) && world.getBlockEntity(pos) instanceof RocketCore core
                    && stack.getCapability(Capabilities.FluidHandler.ITEM)!=null) {
                if (world.isClientSide) return ItemInteractionResult.SUCCESS;
                if (player.mayBuild() && !player.isSpectator() && world.mayInteract(player,pos)
                        && player.mayUseItemAt(pos,hit.getDirection(),stack)) {
                    var result=FluidUtil.tryEmptyContainer(stack,core.fuel,Integer.MAX_VALUE,player,true);
                    if (result.isSuccess() && !player.isCreative()) {
                        if (stack.getCount()==1) player.setItemInHand(hand,result.getResult());
                        else {
                            stack.shrink(1);
                            player.getInventory().placeItemBackInInventory(result.getResult());
                        }
                    }
                    player.displayClientMessage(text(result.isSuccess()?"fueled":"fuel_only"),true);
                }
                return ItemInteractionResult.CONSUME;
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level world,BlockPos pos,Player player,BlockHitResult hit) {
            if (player.isShiftKeyDown()) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p && !p.isSpectator() && world.mayInteract(p,pos)
                    && world.getBlockEntity(pos) instanceof RocketCore core) {
                if (core.lander) {
                    p.openMenu(new SimpleMenuProvider((i,inv,owner)->new ChestMenu(MenuType.GENERIC_9x1,i,inv,core.cargo,1),getName()));
                } else {
                    core.inspect();
                    if (core.pad && core.formed()) Wildlife.award(p,"rocket_tower");
                    if (!core.formed()) p.displayClientMessage(core.fault(),false);
                    p.openMenu(new SimpleMenuProvider((i,inv,owner)->new RocketMenu(i,inv,core),getName()),
                            buf->{buf.writeBlockPos(pos);buf.writeVarInt(RocketPlan.IDS.indexOf(id));});
                }
            }
            return InteractionResult.sidedSuccess(world.isClientSide);
        }
    }
}
