package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class MoltenCore extends Block {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"miststar");
    static final DeferredHolder<Block,MoltenCore> BLOCK=BLOCKS.register("molten_core",MoltenCore::new);
    static final ResourceKey<DamageType> RADIATION=ResourceKey.create(Registries.DAMAGE_TYPE,Cocoon.id("core_radiation"));
    static final ResourceKey<DamageType> BLAST=ResourceKey.create(Registries.DAMAGE_TYPE,Cocoon.id("reactor_blast"));
    static final IntegerProperty LINKS=IntegerProperty.create("links",0,15);
    private static final Direction[] SIDES={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
    private static final VoxelShape[] SHAPES=shapes();
    private static final int LETHAL=50,WAVE=64,NEAR=5;
    private record Dig(Level level,BlockPos pos,ItemStack tool) {
        boolean matches(Level world,BlockPos at) { return level==world && pos.equals(at); }
    }
    private static final Map<ServerPlayer,Dig> SHOVELS=new WeakHashMap<>();
    private static final ThreadLocal<Dig> CLEARING=new ThreadLocal<>();

    private MoltenCore() {
        super(Properties.of().mapColor(MapColor.DEEPSLATE).sound(SoundType.NETHERITE_BLOCK).strength(-1,3600000).requiresCorrectToolForDrops()
                .pushReaction(PushReaction.BLOCK).noLootTable().noOcclusion().lightLevel(state->9));
        registerDefaultState(defaultBlockState().setValue(LINKS,0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(LINKS);
    }

    // 北、东、南、西依次用低四位表示，图鉴预览与现场共用这组状态。
    static BlockState connected(int mask) { return BLOCK.get().defaultBlockState().setValue(LINKS,mask); }

    private static VoxelShape[] shapes() {
        var shapes=new VoxelShape[16];
        shapes[0]=Shapes.or(box(0,0,0,16,8,16),box(2,8,2,14,13,14),box(4,13,4,12,15,12));
        var ridges=new VoxelShape[]{
                Shapes.or(box(2,8,0,14,12,2),box(5,12,0,11,14,4)),
                Shapes.or(box(14,8,2,16,12,14),box(12,12,5,16,14,11)),
                Shapes.or(box(2,8,14,14,12,16),box(5,12,12,11,14,16)),
                Shapes.or(box(0,8,2,2,12,14),box(0,12,5,4,14,11))};
        for (int i=1;i<shapes.length;i++) shapes[i]=Shapes.or(shapes[i&(i-1)],ridges[Integer.numberOfTrailingZeros(i)]);
        return shapes;
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        Wildlife.item("core_relic",()->new Item(new Item.Properties()) {
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
                lines.add(Component.translatable("item.miststar.core_relic.desc").withColor(0xababab));
            }
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event)->{
            if (event.getState().is(BLOCK.get()) && !shovel(event.getPlayer())) event.setCanceled(true);
        });
    }

    private static boolean shovel(Player player) {
        if (player.isFakePlayer() || player.isSpectator()) return false;
        var tool=player.getMainHandItem();
        return tool.is(ItemTags.SHOVELS) || tool.canPerformAction(ItemAbilities.SHOVEL_DIG);
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return SHAPES[state.getValue(LINKS)];
    }

    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
        if (!(level instanceof ServerLevel server) || old.is(this)) return;
        level.scheduleTick(pos,this,1);
        connect(server,pos,state,true);
    }

    // 事故不会触发邻格形状更新，只改动已加载的同种残骸。改轮廓始终保留方块本身。
    private void connect(ServerLevel level,BlockPos pos,BlockState state,boolean notify) {
        int mask=state.getValue(LINKS);
        for (int i=0;i<SIDES.length;i++) {
            var at=pos.relative(SIDES[i]);
            var neighbor=Factories.loaded(level,at);
            if (neighbor==null) continue;
            if (neighbor.is(this)) {
                mask|=1<<i;
                if (notify) refresh(level,at,neighbor,neighbor.getValue(LINKS)|1<<(i^2));
            } else mask&=~(1<<i);
        }
        refresh(level,pos,state,mask);
    }

    private static void refresh(ServerLevel level,BlockPos pos,BlockState old,int mask) {
        if (old.getValue(LINKS)!=mask)
            level.setBlock(pos,connected(mask),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
    }

    // 多块残骸共用短效标记和同一结算时刻，原有银羽或事故辐射优先
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        long now=level.getGameTime();
        // 相邻区块卸载期间可能发生拆除，借原有方块刻错峰补齐边界，不强载邻块。
        if (((now/10+pos.getX()+pos.getZ())&7)==0) connect(level,pos,state,false);
        var center=pos.getCenter();
        for (var p:level.players()) {
            if (!p.isAlive() || p.isSpectator() || p.isCreative() || p.distanceToSqr(center)>NEAR*NEAR || SiphonArmor.complete(p)) continue;
            var active=p.getEffect(Radiation.EFFECT);
            if (active!=null && !active.isAmbient() && (active.getAmplifier()>0 || active.getDuration()>=12)) continue;
            Radiation.clear(p);
            if (p.addEffect(new MobEffectInstance(Radiation.EFFECT,12,0,false,true,true)) && now%60==0) irradiate(p,1,0);
        }
        level.scheduleTick(pos,this,10-Math.floorMod(now,10));
    }

    @Override protected float getDestroyProgress(BlockState state,Player player,BlockGetter level,BlockPos pos) {
        // 外部破坏器看到不可挖的硬度，手动铲除仍按硬度 3 和实际采掘效率计算
        if (!shovel(player)) return 0;
        int divisor=EventHooks.doPlayerHarvestCheck(player,state,level,pos)?30:100;
        return player.getDigSpeed(state,pos)/3.0f/divisor;
    }

    @Override public boolean canEntityDestroy(BlockState state,BlockGetter level,BlockPos pos,Entity entity) {
        return entity instanceof Player player && shovel(player);
    }

    @Override public void onBlockExploded(BlockState state,Level level,BlockPos pos,Explosion explosion) {}

    @Override public ItemStack getCloneItemStack(LevelReader level,BlockPos pos,BlockState state) { return ItemStack.EMPTY; }

    @Override public ItemStack getCloneItemStack(BlockState state,HitResult target,LevelReader level,BlockPos pos,Player player) {
        return ItemStack.EMPTY;
    }

    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player) {
        // 采掘扣耐久发生在拆除前，最后一次使用时只认刚通过检查的那把铲
        if (player instanceof ServerPlayer p && shovel(p)) SHOVELS.put(p,new Dig(level,pos.immutable(),p.getMainHandItem()));
        return super.playerWillDestroy(level,pos,state,player);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,
                                                  boolean harvest,FluidState fluid) {
        var original=player instanceof ServerPlayer p?SHOVELS.remove(p):null;
        if (!shovel(player) && !(harvest && original!=null && original.matches(level,pos)
                && original.tool==player.getMainHandItem() && original.tool.isEmpty())) return false;
        if (!level.getBlockState(pos).is(this)) return false;
        var previous=CLEARING.get();
        CLEARING.set(new Dig(level,pos.immutable(),player.getMainHandItem()));
        try {
            if (!super.onDestroyedByPlayer(state,level,pos,player,harvest,fluid)) return false;
        } finally {
            if (previous==null) CLEARING.remove();
            else CLEARING.set(previous);
        }
        if (player instanceof ServerPlayer p) {
            if (!p.isCreative()) Block.popResource(level,pos,new ItemStack(Wildlife.get("core_relic")));
            Wildlife.award(p,"core_cleanup");
            irradiate(p,Math.max(1,p.getMaxHealth()-1),p.getAbsorptionAmount());
        }
        return true;
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving) {
        super.onRemove(state,level,pos,replacement,moving);
        if (!(level instanceof ServerLevel server) || replacement.is(this)) return;
        for (int i=0;i<SIDES.length;i++) {
            var at=pos.relative(SIDES[i]);
            var neighbor=Factories.loaded(level,at);
            if (neighbor!=null && neighbor.is(this))
                refresh(server,at,neighbor,neighbor.getValue(LINKS)&~(1<<(i^2)));
        }
        // 只豁免正在铲除的同一维度、同一位置，邻格连带破坏仍会触发
        var clearing=CLEARING.get();
        if (clearing!=null && clearing.matches(level,pos)) return;
        irradiate(server,pos,LETHAL);
        AccidentEffects.burst(server,pos);
    }

    private static DamageSource source(ServerLevel level,ResourceKey<DamageType> key) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key));
    }

    // 每次事故只由机头调用一次，先记录在场玩家，再按球形距离结算
    static void irradiate(ServerLevel level,BlockPos pos) { irradiate(level,pos,WAVE); }

    private static void irradiate(ServerLevel level,BlockPos pos,int radius) {
        var center=pos.getCenter();
        for (var p:level.getPlayers(player->player.isAlive() && !player.isSpectator()
                && player.distanceToSqr(center)<=radius*radius)) {
            if (p.distanceToSqr(center)<=LETHAL*LETHAL) {
                AccidentGuide.expose(p);
                AccidentGuide.witness(p);
                if (!p.isCreative() && !SiphonArmor.complete(p)) p.hurt(source(level,BLAST),Float.MAX_VALUE);
            } else if (!p.isCreative() && !SiphonArmor.complete(p)) {
                Radiation.clear(p);
                if (p.addEffect(new MobEffectInstance(Radiation.EFFECT,600,1,false,true,true))) AccidentGuide.expose(p);
            }
        }
    }

    static void irradiate(ServerPlayer p,float damage,float absorption) {
        if (!p.isAlive() || p.isCreative() || p.isSpectator() || SiphonArmor.complete(p)) return;
        if (LeadArmor.complete(p)) {
            damage*=.5f;
            for (var type:SiphonArmor.PIECES) p.getItemBySlot(type.getSlot()).hurtAndBreak(1,p,type.getSlot());
        }
        p.hurt(source(p.serverLevel(),RADIATION),damage+absorption);
    }
}
