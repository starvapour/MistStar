package cn.miststar;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Research {
    static final String DATA="high_energy_physics_data";
    static final String COLLIDER="particle_collider",TRAP="magnetic_trap";
    static final String MAGNETIC="magnetic_particle_pipe",GRAVITY="gravity_particle_pipe";
    static final List<String> IDS=List.of(COLLIDER,TRAP,MAGNETIC,GRAVITY,"research_support","vacuum_beam_tube",
            "vacuum_feedthrough","thermal_shield","cryogenic_head","vacuum_pump_set","dipole_magnet",
            "quadrupole_magnet","radiofrequency_cavity","pulse_power_supply","beam_injector","beam_detector",
            "beam_synchronizer","trap_coil","trap_electrode");
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty FORMED=BooleanProperty.create("formed"),LIT=BlockStateProperties.LIT;
    static final EnumProperty<Direction.Axis> AXIS=BlockStateProperties.AXIS;
    private static final Map<String,Supplier<Block>> BLOCKS=new LinkedHashMap<>();
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ResearchCore>> CORE=
            Miststar.ANCHORS.register("research_core",()->BlockEntityType.Builder.of(ResearchCore::new,get(COLLIDER),get(TRAP)).build(null));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ResearchNode>> NODE=
            Miststar.ANCHORS.register("research_node",()->BlockEntityType.Builder.of(ResearchNode::new,
                    IDS.stream().skip(4).map(Research::get).toArray(Block[]::new)).build(null));
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<ResearchMenu>> MENU=MENUS.register("research",
            ()->IMenuTypeExtension.create((id,inv,buf)->new ResearchMenu(id,inv,null,null,buf.readBoolean())));

    static Block get(String id) { return BLOCKS.get(id).get(); }
    static String id(Block block) { return block instanceof Part part?part.id:block instanceof Pipe pipe?pipe.id:""; }
    static MutableComponent text(String key,Object... args) { return Component.translatable("research.miststar."+key,args); }

    static void register(IEventBus bus) {
        ColliderShell.register();
        Wildlife.item(DATA,()->new Item(new Item.Properties()));
        for (String id:IDS) {
            var holder=Miststar.BLOCKS.register(id,()->id.equals(MAGNETIC) || id.equals(GRAVITY)?new Pipe(id):new Part(id));
            BLOCKS.put(id,holder);
            Wildlife.item(id,()->new Piece(holder.get(),id));
        }
        bus.addListener((RegisterCapabilitiesEvent event)->{
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,NODE.get(),ResearchNode::energy);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,NODE.get(),ResearchNode::gas);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,NODE.get(),ResearchNode::items);
        });
        MENUS.register(bus);
        NeoForge.EVENT_BUS.addListener(ResearchCore::finish);
        NeoForge.EVENT_BUS.addListener(ResearchAwards::login);
        if (FMLEnvironment.dist==Dist.CLIENT) {
            ResearchRenderer.register(bus);
            ResearchScreen.register(bus);
        }
    }

    static void feather(List<FeatherMachines.Plan> plans) {
        for (String id:List.of(COLLIDER,TRAP,"research_line")) {
            boolean line=id.equals("research_line");
            plans.add(new FeatherMachines.Plan("research",id,get(id.equals(TRAP)?TRAP:COLLIDER),
                    line?"research.miststar.line":"block.miststar."+id,(out,face)->{
                for (boolean tank:new boolean[]{true,false}) {
                    if (!line && tank!=id.equals(TRAP)) continue;
                    int dz=line && !tank?13:0;
                    int size=ResearchPlan.half(tank);
                    for (int x=-size;x<=size;x++) for (int z=0;z<=2*size;z++) {
                        if (!tank && Math.abs(x)<=7 && z>=5 && z<=19) continue;
                        for (int y=0;y<(tank?7:5);y++) out.clear(x,y,z+dz);
                    }
                    for (var part:ResearchPlan.layout(tank))
                        out.put(ResearchPlan.half(tank)-part.x(),part.y(),part.z()+dz,ResearchPlan.state(part,face));
                    out.after((level,origin)->{
                        var pos=ResearchPlan.relative(origin,face,0,0,dz);
                        if (level.getBlockEntity(pos) instanceof ResearchCore core) core.inspect();
                    });
                }
                if (line) for (int z=5;z<=12;z++)
                    out.put(0,1,z,get(MAGNETIC).defaultBlockState().setValue(AXIS,face.getAxis()));
            }));
        }
    }

    private static final class Piece extends BlockItem {
        private final String id;
        Piece(Block block,String id) {
            super(block,new Item.Properties());
            this.id=id;
        }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flags) {
            super.appendHoverText(stack,context,lines,flags);
            switch (id) {
                case COLLIDER -> {
                    lines.add(text("collider_load").withColor(0x92ded9));
                    lines.add(text("collider_ports").withColor(0xc5b6ea));
                    lines.add(text("byproduct").withColor(0xffb768));
                }
                case TRAP -> {
                    lines.add(text("trap_load").withColor(0x92ded9));
                    lines.add(text("hazard").withColor(0xffa05e));
                }
                case MAGNETIC -> lines.add(text("magnetic").withColor(0x42f5e9));
                case GRAVITY -> lines.add(text("prototype").withColor(0xd9b6fc));
                default -> lines.add(text("part").withColor(0x92ded9));
            }
        }
    }

    static final class Part extends Block implements EntityBlock {
        final String id;
        final boolean core;

        Part(String id) {
            super(Properties.of().strength(4,8).noOcclusion().dynamicShape().sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
            this.id=id;
            core=id.equals(COLLIDER) || id.equals(TRAP);
            registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(FORMED,false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            builder.add(FACING,FORMED);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return defaultBlockState().setValue(FACING,ctx.getHorizontalDirection().getOpposite());
        }

        @Override protected RenderShape getRenderShape(BlockState state) {
            return state.getValue(FORMED)?RenderShape.INVISIBLE:RenderShape.MODEL;
        }

        @Override protected VoxelShape getShape(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context) {
            if (state.getValue(FORMED)) {
                var shape=ColliderShell.shape(world,pos,state);
                if (shape!=null) return shape;
            }
            return super.getShape(state,world,pos,context);
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {
            return core?new ResearchCore(pos,state):new ResearchNode(pos,state);
        }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world,BlockState state,BlockEntityType<T> type) {
            return !world.isClientSide && core && type==CORE.get()?(l,p,s,e)->((ResearchCore)e).tick():null;
        }

        @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
            if (level.getBlockEntity(pos) instanceof ResearchNode node) node.check();
        }

        @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
            var entity=params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
            if (entity instanceof ResearchCore machine && machine.chargedTrap()
                    || entity instanceof ResearchNode node && node.chargedTrap()) return List.of();
            return super.getDrops(state,params);
        }

        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            if (!level.isClientSide && !next.is(this)) {
                var entity=level.getBlockEntity(pos);
                var machine=entity instanceof ResearchNode node?node.owner():entity instanceof ResearchCore c?c:null;
                if (machine!=null) {
                    if (entity instanceof ResearchNode node && machine.chargedTrap()) node.rupture();
                    machine.breakPart(pos);
                } else if (entity instanceof ResearchNode node && node.origin()!=null) {
                    var root=node.origin();
                    var face=state.getValue(FACING);
                    if (node.tank() && level instanceof ServerLevel world
                            && ColliderCleanup.get(world).ruptureDetached(world,root,face,pos)) node.rupture();
                    ColliderShell.removed(level,root,face,node.tank());
                }
                // NeoForge 移除方块实体时会穿过相邻导体读取第二格。湮灭时在区块边沿只注销本格实体，避免拉起另一侧
                if (entity instanceof ResearchCore core && core.chargedTrap()
                        || entity instanceof ResearchNode node && node.chargedTrap()) {
                    for (var side:Direction.Plane.HORIZONTAL) if (!VaporCloud.loaded(level,pos.relative(side,2))) {
                        level.getChunkAt(pos).removeBlockEntity(pos);
                        return;
                    }
                }
            }
            super.onRemove(state,level,pos,next,moving);
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                            Player player,InteractionHand hand,BlockHitResult hit) {
            if (state.getValue(FORMED))
                return player.isShiftKeyDown()?ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                        :ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (stack.getItem() instanceof BlockItem)
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (player.isShiftKeyDown() || !core && !state.getValue(FORMED)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer sp) {
                if (!sp.isAlive() || sp.isSpectator() || !sp.mayBuild() || !sp.canInteractWithBlock(pos,0)
                        || !level.mayInteract(sp,pos)) return InteractionResult.FAIL;
                var entity=level.getBlockEntity(pos);
                var machine=entity instanceof ResearchNode node?node.owner():entity instanceof ResearchCore c?c:null;
                if (machine!=null && level.mayInteract(sp,machine.getBlockPos())) machine.open(sp,pos);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    // 独立的真空输运段，不注册物流通道或任何物品、流体能力
    static final class Pipe extends RotatedPillarBlock {
        private static final Direction[] SIDES=Direction.values();
        private static final VoxelShape[] SHAPES=shapes();
        final String id;

        Pipe(String id) {
            super(Properties.of().strength(3,6).noOcclusion().dynamicShape().sound(SoundType.METAL).lightLevel(s->s.getValue(LIT)?10:0));
            this.id=id;
            registerDefaultState(defaultBlockState().setValue(AXIS,Direction.Axis.Z).setValue(LIT,false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(LIT);
        }

        // 区块网格和碰撞共用邻接规则，介质是否能通过由输运时逐段判定
        static int connections(BlockGetter world,BlockPos pos) {
            int mask=0;
            for (var side:SIDES) {
                var next=pos.relative(side);
                if (world instanceof Level level && !VaporCloud.loaded(level,next)) continue;
                var state=world.getBlockState(next);
                if (ParticleRoute.pipe(state) || state.getBlock() instanceof Part && state.getValue(FORMED)
                        && world.getBlockEntity(next) instanceof ResearchNode node && node.particle(side.getOpposite()))
                    mask|=1<<side.ordinal();
            }
            return mask;
        }

        // 孤管保留放置朝向，接上邻居后只让真正的对穿段沿用直管外壳
        static Direction.Axis straight(int mask,BlockState state) {
            if (mask==0) return state.getValue(AXIS);
            var side=SIDES[Integer.numberOfTrailingZeros(mask)];
            return mask==((1<<side.ordinal())|(1<<side.getOpposite().ordinal()))?side.getAxis():null;
        }

        private static VoxelShape[] shapes() {
            var result=new VoxelShape[64];
            var center=box(2,2,2,14,14,14);
            result[0]=center;
            for (int mask=1;mask<64;mask++) {
                var side=SIDES[Integer.numberOfTrailingZeros(mask)];
                var arm=center.move(side.getStepX()*.125,side.getStepY()*.125,side.getStepZ()*.125);
                result[mask]=net.minecraft.world.phys.shapes.Shapes.or(result[mask&(mask-1)],arm);
            }
            return result;
        }

        @Override protected VoxelShape getShape(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context) {
            int mask=connections(world,pos);
            if (mask==0) {
                var end=Direction.get(Direction.AxisDirection.POSITIVE,state.getValue(AXIS));
                mask=(1<<end.ordinal())|(1<<end.getOpposite().ordinal());
            }
            return SHAPES[mask];
        }

        @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
            if (state.getValue(LIT)) level.setBlock(pos,state.setValue(LIT,false),Block.UPDATE_CLIENTS);
        }
    }
}
