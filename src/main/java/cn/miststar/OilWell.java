package cn.miststar;

import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

final class OilWell {
    private static final GameProfile PROFILE=new GameProfile(
            UUID.nameUUIDFromBytes("miststar:oil_well".getBytes(StandardCharsets.UTF_8)),"[MistStarRig]");
    private static final Direction[] SIDES=Direction.values();
    private static final int SINKING=1,PUMPING=2,BLOCKED=3,DRY=4,UNLOADED=5;
    private final MachineEntity machine;
    private final int limit,radius;
    private long lastStep=-1,checkAt;
    private int depth,status;
    private boolean tapped,busy;
    private Survey survey;

    OilWell(MachineEntity machine) {
        this.machine=machine;
        limit=machine.tier==5?384:machine.tier==4?192:128;
        radius=machine.tier==5?32:machine.tier==4?16:8;
    }

    int depth() { return depth; }
    int status() { return status; }

    void save(CompoundTag tag) {
        if (depth==0) return;
        tag.putLong("BoreOrigin",machine.getBlockPos().asLong());
        tag.putInt("BoreDepth",depth);
        tag.putBoolean("BoreTapped",tapped);
    }

    void load(CompoundTag tag) {
        survey=null;
        lastStep=-1;
        checkAt=0;
        status=0;
        depth=tag.getLong("BoreOrigin")==machine.getBlockPos().asLong()?Math.clamp(tag.getInt("BoreDepth"),0,limit):0;
        tapped=depth>0 && tag.getBoolean("BoreTapped");
    }

    private boolean active(ServerLevel level) {
        var pos=machine.getBlockPos();
        return !machine.isRemoved() && level.getWorldBorder().isWithinBounds(pos)
                && VaporCloud.loaded(level,pos) && level.getBlockEntity(pos)==machine;
    }

    private static boolean reservoir(BlockState state) {
        return state.is(Oilfield.GAS.get()) || state.is(Oilfield.DEPLETED.get()) || Oilfield.oil(state);
    }

    // 钻杆仅穿过天然地层，不破坏岩柱、矿石与水层，也不穿透容器、人工墙体和基岩
    private static boolean permeable(BlockState s) {
        return !s.hasBlockEntity() && (s.isAir() || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Tags.Blocks.ORES)
                || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.TERRACOTTA)
                || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.GRAVEL)
                || s.is(Blocks.CLAY) || s.is(Blocks.CALCITE) || s.is(Blocks.TUFF) || s.is(Blocks.SNOW_BLOCK)
                || s.is(Blocks.WATER) || s.is(MineralFluids.OIL.block.get()) || reservoir(s));
    }

    private boolean shaft(ServerLevel level) {
        var cursor=machine.getBlockPos().mutable();
        for (int i=0;i<depth;i++) {
            cursor.move(Direction.DOWN);
            if (level.isOutsideBuildHeight(cursor) || !permeable(level.getBlockState(cursor))) return false;
        }
        return true;
    }

    private void waitFor(ServerLevel level,int reason) {
        status=reason;
        survey=null;
        checkAt=level.getGameTime()+(reason==DRY?200:20);
    }

    // 仅从成型机组的实际工作刻调用，菜单与输送预检均不推进井深
    boolean advance() {
        if (busy || !(machine.getLevel() instanceof ServerLevel level) || !active(level)) return false;
        long now=level.getGameTime();
        if (now==lastStep || now<checkAt) return false;
        lastStep=now;
        if (survey!=null) {
            if (!survey.pending.isEmpty()) survey.trace(level);
            return false;
        }
        if ((status!=SINKING || depth%16==0) && !shaft(level)) {
            waitFor(level,BLOCKED);
            return false;
        }
        var origin=machine.getBlockPos();
        if (tapped) {
            var contact=origin.below(depth);
            if (!reservoir(level.getBlockState(contact))) waitFor(level,DRY);
            else {
                survey=new Survey(contact);
                survey.trace(level);
            }
            return false;
        }
        var pos=origin.below(depth+1);
        if (depth>=limit || level.isOutsideBuildHeight(pos)) {
            waitFor(level,DRY);
            return false;
        }
        var state=level.getBlockState(pos);
        if (!permeable(state) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.mayInteract(FakePlayerFactory.get(level,PROFILE),pos)) {
            waitFor(level,BLOCKED);
            return false;
        }
        int cost=machine.energyPerStep();
        if (machine.energy<cost) return false;
        machine.energy-=cost;
        depth++;
        status=SINKING;
        tapped=reservoir(state);
        machine.changed();
        return true;
    }

    private record Path(BlockPos pos,Path previous) {}

    // 从钻头处沿实际连通的孔隙向外找。分刻建立两张由远及近的取样表，消耗近处油源前先采尽其支路
    private final class Survey {
        final BlockPos contact;
        final ArrayDeque<Path> pending=new ArrayDeque<>(),oil=new ArrayDeque<>(),gas=new ArrayDeque<>();
        LongOpenHashSet seen=new LongOpenHashSet();
        boolean partial;

        Survey(BlockPos contact) {
            this.contact=contact;
            pending.add(new Path(contact,null));
            seen.add(contact.asLong());
        }

        void trace(ServerLevel level) {
            for (int budget=128;budget>0 && !pending.isEmpty();budget--) {
                var branch=pending.remove();
                var p=branch.pos;
                if (!VaporCloud.loaded(level,p)) {
                    partial=true;
                    continue;
                }
                var state=level.getBlockState(p);
                if (!reservoir(state)) continue;
                boolean liquid=Oilfield.oil(state),ready=true;
                for (var side:SIDES) {
                    var q=p.relative(side);
                    // 取源更新会触及邻格。略过边缘的源，已加载区内的其余油气仍可抽采
                    if (side.getAxis().isHorizontal() && !VaporCloud.loaded(level,q)) {
                        partial=true;
                        ready=false;
                        continue;
                    }
                    int dx=q.getX()-contact.getX(),dz=q.getZ()-contact.getZ();
                    if (dx*dx+dz*dz>radius*radius || Math.abs(q.getY()-contact.getY())>14
                            || q.getY()>=machine.getBlockPos().getY() || machine.getBlockPos().getY()-q.getY()>limit
                            || level.isOutsideBuildHeight(q) || !level.getWorldBorder().isWithinBounds(q)) continue;
                    var neighbor=level.getBlockState(q);
                    // 油路不能充当气路的唯一支撑，气层抽尽后留下的岩石仍可通往油层
                    if ((liquid?Oilfield.oil(neighbor):reservoir(neighbor)) && seen.add(q.asLong()))
                        pending.add(new Path(q,branch));
                }
                if (!ready) continue;
                if (liquid) oil.push(branch);
                else if (state.is(Oilfield.GAS.get())) gas.push(branch);
            }
            if (!pending.isEmpty()) return;
            seen=null;
            if (oil.isEmpty() && gas.isEmpty()) waitFor(level,partial?UNLOADED:DRY);
            else status=PUMPING;
        }
    }

    private static Fluid medium(boolean gas) {
        return gas?ProcessFluids.get("natural_gas"):MineralFluids.OIL.source.get();
    }

    private Path target(boolean gas) {
        return survey==null || !survey.pending.isEmpty()?null:(gas?survey.gas:survey.oil).peek();
    }

    private static boolean exists(ServerLevel level,Path path,boolean gas) {
        if (!level.getWorldBorder().isWithinBounds(path.pos) || !VaporCloud.loaded(level,path.pos)) return false;
        var s=level.getBlockState(path.pos);
        return gas?s.is(Oilfield.GAS.get()):Oilfield.oil(s);
    }

    FluidStack preview(FluidStack held,boolean gas) {
        var path=target(gas);
        if (busy || path==null || !(machine.getLevel() instanceof ServerLevel level) || !active(level))
            return FluidStack.EMPTY;
        if (!exists(level,path,gas)) {
            waitFor(level,UNLOADED);
            return FluidStack.EMPTY;
        }
        var fluid=medium(gas);
        if (!held.isEmpty() && (!held.is(fluid) || !held.isComponentsPatchEmpty())) return FluidStack.EMPTY;
        return new FluidStack(fluid,FluidType.BUCKET_VOLUME);
    }

    private boolean connected(ServerLevel level,Path path,boolean gas) {
        if (!active(level) || !exists(level,path,gas) || !shaft(level)) return false;
        for (var side:Direction.Plane.HORIZONTAL) if (!VaporCloud.loaded(level,path.pos.relative(side))) return false;
        for (var link=path.previous;link!=null;link=link.previous)
            if (!VaporCloud.loaded(level,link.pos) || !reservoir(level.getBlockState(link.pos))) return false;
        return true;
    }

    boolean collect(FluidStack expected) {
        if (busy || expected.isEmpty() || !(machine.getLevel() instanceof ServerLevel level)) return false;
        boolean gas=expected.is(medium(true));
        var path=target(gas);
        if (path==null || !FluidStack.matches(preview(FluidStack.EMPTY,gas),expected)) return false;
        busy=true;
        try {
            if (!connected(level,path,gas)) {
                waitFor(level,UNLOADED);
                return false;
            }
            var pos=path.pos;
            var state=level.getBlockState(pos);
            var operator=FakePlayerFactory.get(level,PROFILE);
            operator.setPos(machine.getBlockPos().getCenter());
            var item=gas?Items.IRON_PICKAXE:Items.BUCKET;
            var event=new BlockEvent.BreakEvent(level,pos,state,operator);
            if (!level.mayInteract(operator,pos) || !operator.mayUseItemAt(pos,Direction.UP,new ItemStack(item))
                    || NeoForge.EVENT_BUS.post(event).isCanceled() || target(gas)!=path
                    || !connected(level,path,gas) || level.getBlockState(pos)!=state) {
                waitFor(level,BLOCKED);
                return false;
            }
            var after=gas?Oilfield.DEPLETED.get():Blocks.AIR;
            if (!level.setBlock(pos,after.defaultBlockState(),Block.UPDATE_ALL)) return false;
            (gas?survey.gas:survey.oil).pop();
            if (survey.oil.isEmpty() && survey.gas.isEmpty()) waitFor(level,survey.partial?UNLOADED:DRY);
            level.gameEvent(operator,gas?GameEvent.BLOCK_DESTROY:GameEvent.FLUID_PICKUP,pos);
            return true;
        } finally { busy=false; }
    }
}
