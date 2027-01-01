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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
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
            Wildlife.item(name,()->LANDER.equals(name)?new Lander.Placer(entry.get()):new BlockItem(entry.get(),new Item.Properties()));
        }
        Lander.register();
        RocketShell.register();
        for (var id:RocketRecipes.ITEMS) Wildlife.item(id,()->new Item(new Item.Properties()));
        RocketRecipes.register();
        MENUS.register(bus);
        bus.addListener((RegisterCapabilitiesEvent e)->{
            var type=TYPE.get();
            e.registerBlockEntity(Capabilities.ItemHandler.BLOCK,type,(core,face)->core.lander?core.items:null);
            RocketPorts.register(e);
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

        @Override protected void onRemove(BlockState state,Level world,BlockPos pos,BlockState next,boolean moving) {
            if (!world.isClientSide && !next.is(this)) RocketPorts.removed(world,pos);
            super.onRemove(state,world,pos,next,moving);
        }

        private RocketCore target(Level world,BlockPos pos) {
            if (!VaporCloud.loaded(world,pos)) return null;
            if (this instanceof RocketShell) return RocketShell.owner(world,pos);
            if (this instanceof Control)
                return world.getBlockEntity(pos) instanceof RocketCore core?core:null;
            return RocketPorts.controller(world,pos);
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level world,BlockPos pos,
                                                           Player player,InteractionHand hand,BlockHitResult hit) {
            if (stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (stack.getItem() instanceof MachineWrench) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            // 主控保留直接加注，其他构件仅允许从实际开启的推进剂入口加注，管道等方块仍交给放置逻辑
            var core=target(world,pos);
            if (core!=null && core.pad && stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM)!=null) {
                var inlet=RocketPorts.port(world,pos,hit.getDirection());
                var tank=pos.equals(core.getBlockPos())?core.fuel:inlet!=null && inlet.core()==core
                        && MachinePortState.material(inlet.mode())==1?new FactoryPorts.Fluids(inlet,core.fuel):null;
                if (tank!=null) {
                    if (world.isClientSide) return ItemInteractionResult.SUCCESS;
                    var held=player.getItemInHand(hand);
                    if (RocketMenu.reachable(player,core,pos) && ItemStack.matches(held,stack)
                            && player.mayUseItemAt(pos,hit.getDirection(),held)) {
                        var result=FluidUtil.tryEmptyContainer(held,tank,Integer.MAX_VALUE,player,true);
                        if (result.isSuccess() && !player.isCreative()) {
                            if (held.getCount()==1) player.setItemInHand(hand,result.getResult());
                            else {
                                held.shrink(1);
                                player.getInventory().placeItemBackInInventory(result.getResult());
                            }
                        }
                        player.displayClientMessage(text(result.isSuccess()?"fueled":"fuel_only"),true);
                    }
                    return ItemInteractionResult.CONSUME;
                }
            }
            return stack.getItem() instanceof BlockItem?ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                    :ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level world,BlockPos pos,Player player,BlockHitResult hit) {
            if (this instanceof Control control && LANDER.equals(control.id)) return Lander.open(world,pos,player);
            if (player.isShiftKeyDown()) return InteractionResult.PASS;
            var core=target(world,pos);
            if (core==null) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) {
                if (!RocketMenu.reachable(p,core,pos)) return InteractionResult.FAIL;
                core.inspect();
                var head=core.getBlockPos();
                if (!head.equals(pos) && !core.formed()) return InteractionResult.FAIL;
                if (core.pad && core.formed()) Wildlife.award(p,"rocket_tower");
                if (!core.formed()) p.displayClientMessage(core.fault(),false);
                p.openMenu(new SimpleMenuProvider((i,inv,owner)->new RocketMenu(i,inv,core,pos),
                        core.getBlockState().getBlock().getName()),buf->{buf.writeBlockPos(head);buf.writeVarInt(core.kind);});
            }
            return InteractionResult.sidedSuccess(world.isClientSide);
        }
    }

    static final class Control extends Part implements EntityBlock {
        final String id;

        Control(Properties props,String id) {
            super(props);
            this.id=id;
            registerDefaultState(defaultBlockState().setValue(Machines.FACING,net.minecraft.core.Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(Machines.FACING); }
        @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
            return LANDER.equals(id)?LanderShape.CELLS.getFirst().shape(state.getValue(Machines.FACING))
                    :super.getShape(state,level,pos,ctx);
        }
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

        @Override public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,
                                                      boolean harvest,FluidState fluid) {
            if (LANDER.equals(id) && !level.isClientSide && level.getBlockEntity(pos) instanceof RocketCore core
                    && !Lander.mayRemove(player,core)) return false;
            return super.onDestroyedByPlayer(state,level,pos,player,harvest,fluid);
        }

        @Override protected void onRemove(BlockState state,Level world,BlockPos pos,BlockState next,boolean moving) {
            if (!world.isClientSide && !next.is(this)) {
                if (LANDER.equals(id)) Lander.removeShell(world,pos,state.getValue(Machines.FACING));
                else if (world instanceof ServerLevel level && RocketPorts.controller(world,pos)==null)
                    RocketShell.clear(level,pos,state.getValue(Machines.FACING),id,null);
                // 放置被取消时，快照回滚会保留原物品及其货物
                if (!world.restoringBlockSnapshots && world.getBlockEntity(pos) instanceof RocketCore core) core.scatter();
            }
            super.onRemove(state,world,pos,next,moving);
        }
    }
}
