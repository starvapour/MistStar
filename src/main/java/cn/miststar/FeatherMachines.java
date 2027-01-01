package cn.miststar;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

// 调试页和服务端命令共用装配目录。客户端只选机型和档位，位置、朝向与覆盖范围均由服务端计算
final class FeatherMachines {
    private FeatherMachines() {}

    static final int AUTO=-1,ICE=6;
    static final List<Plan> PLANS=catalog();

    record Plan(String group,String id,IntFunction<ItemLike> icon,String title,BiConsumer<Layout,Direction> draw,
                int minimum,int variant) {
        Plan(String group,String id,ItemLike icon,String title,BiConsumer<Layout,Direction> draw) {
            this(group,id,tier->icon,title,draw,AUTO,0);
        }

        String action() { return "build_"+id; }
        int grade(int choice) { return choice==AUTO || minimum==AUTO?minimum:choice; }
        boolean display(int choice) {
            int tier=grade(choice);
            return tier==ICE || tier<minimum;
        }

        Component label() {
            var name=Component.translatable(title);
            if (variant!=0) name.append(" "+variant);
            return name;
        }

        Component description(int choice) {
            int tier=grade(choice);
            if (tier==AUTO) return label();
            var text=Component.translatable("admin.miststar.machine_grade",gradeName(tier),label());
            if (display(tier)) text.append(Component.translatable("admin.miststar.machine_display"));
            return text;
        }

        Layout layout(BlockPos origin,Direction front,int choice) {
            var out=new Layout(origin,front,grade(choice));
            draw.accept(out,front);
            return out;
        }
    }

    static Component gradeName(int tier) {
        return Component.translatable(tier==AUTO?"projection.miststar.machine_auto":tier==ICE?"factory.miststar.plan.ice"
                :"atlas.miststar."+MachineGuide.AGES.get(tier));
    }

    private static List<Plan> catalog() {
        var plans=new ArrayList<Plan>();
        var layouts=new HashMap<String,Integer>();
        for (var plan:Factories.PLANS) layouts.merge(plan.id(),1,Integer::sum);
        var indexes=new HashMap<String,Integer>();
        for (var plan:Factories.PLANS) {
            String id=plan.id();
            int index=layouts.get(id)>1?indexes.merge(id,1,Integer::sum):0;
            plans.add(new Plan(plan.power()?"power":"factory",index==0?id:id+"_"+index,
                    tier->Machines.item(Factories.id(id,tier)),"factory.miststar.plan."+id,
                    (out,front)->factory(out,front,plan),plan.tier(),index));
        }
        for (var shape:ComputeServer.Shape.values()) if (shape!=ComputeServer.Shape.SINGLE)
            plans.add(new Plan("compute",shape.id,tier->Machines.item(ComputeServer.ids().get(tier)),
                    "menu.miststar."+shape.id,(out,front)->servers(out,front,shape),3,0));
        for (var kind:Storage.Kind.values()) {
            var part=Storage.Part.valueOf(kind.name());
            String id=MachineGuide.storagePage(kind);
            plans.add(new Plan("storage",id,tier->Machines.item(Storage.id(part,tier)),
                    "atlas.miststar."+id,(out,front)->storage(out,front,kind),2,0));
        }
        RocketPlan.feather(plans);
        Research.feather(plans);
        return List.copyOf(plans);
    }

    static void commands(LiteralArgumentBuilder<CommandSourceStack> parent) {
        for (var plan:PLANS) {
            var action=Commands.literal(plan.action()).executes(c->place(c.getSource().getPlayerOrException(),plan,AUTO));
            if (plan.minimum!=AUTO) action.then(Commands.argument("tier",IntegerArgumentType.integer(0,ICE))
                    .executes(c->place(c.getSource().getPlayerOrException(),plan,IntegerArgumentType.getInteger(c,"tier"))));
            parent.then(action);
        }
    }

    private static int place(ServerPlayer player,Plan plan,int choice) {
        if (!player.isAlive() || !player.mayBuild() || player.isSpectator() || Transit.active(player)) return 0;
        var hit=player.pick(player.blockInteractionRange(),1,false);
        if (!(hit instanceof BlockHitResult target) || hit.getType()!=HitResult.Type.BLOCK)
            return AdminFeather.fail(player,"aim_block");
        var origin=target.getBlockPos().above();
        var out=plan.layout(origin,player.getDirection().getOpposite(),choice);
        if (!out.place(player)) return 0;
        player.displayClientMessage(Component.translatable("admin.miststar.machine_placed",
                plan.description(choice),origin.toShortString()),true);
        return 1;
    }

    // 图纸从正面最低层起算，横向沿玩家右手，深度背离玩家
    static final class Layout {
        final int tier;
        final BlockPos origin;
        private final Direction front;
        final LinkedHashMap<BlockPos,BlockState> blocks=new LinkedHashMap<>();
        private final List<BiConsumer<ServerLevel,BlockPos>> complete=new ArrayList<>();
        private final LinkedHashMap<BlockPos,Predicate<BlockState>> border=new LinkedHashMap<>();

        Layout(BlockPos origin,Direction front,int tier) {
            this.origin=origin;
            this.front=front;
            this.tier=tier;
        }

        BlockPos at(int x,int y,int z) {
            return origin.relative(front.getCounterClockWise(),x).relative(front,-z).above(y);
        }

        void put(int x,int y,int z,BlockState state) { blocks.put(at(x,y,z),state); }
        void clear(int x,int y,int z) { put(x,y,z,Blocks.AIR.defaultBlockState()); }
        void after(BiConsumer<ServerLevel,BlockPos> action) { complete.add(action); }

        boolean place(ServerPlayer player) {
            var level=player.serverLevel();
            // 只清走与蓝图互斥的相邻构件，普通墙面、地板与外接线缆均可紧贴机器
            border.forEach((pos,conflict)->{
                if (VaporCloud.loaded(level,pos) && conflict.test(level.getBlockState(pos)))
                    blocks.putIfAbsent(pos,Blocks.AIR.defaultBlockState());
            });
            // 在第一次移动方块前查完整张图，跨越保护区、未加载区块或高度边界时不留半座机器
            for (var pos:blocks.keySet()) {
                if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player,pos)) {
                    AdminFeather.fail(player,"protected_fail",pos.toShortString());
                    return false;
                }
                if (!VaporCloud.loaded(level,pos)) {
                    AdminFeather.fail(player,"chunk_fail",pos.toShortString());
                    return false;
                }
            }
            // 即使原方块恰为同款也清掉旧实体，避免旧库存、运行状态和端口穿入调试机
            for (var pos:blocks.keySet()) if (!level.isEmptyBlock(pos))
                level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            blocks.forEach((pos,state)->{
                if (!state.isAir()) level.setBlockAndUpdate(pos,state);
            });
            for (var action:complete) action.accept(level,origin);
            return true;
        }
    }

    private static BlockState facing(String id,Direction front) {
        return BuiltInRegistries.BLOCK.getOptional(Cocoon.id(id)).orElseThrow().defaultBlockState().setValue(Machines.FACING,front);
    }

    private static void factory(Layout out,Direction front,Factories.Plan plan) {
        out.put(0,0,0,facing(plan.core(out.tier),front));
        for (var cell:plan.members())
            out.put(cell.x(),cell.y(),cell.z(),facing(Factories.id(cell.part(),out.tier),front));
        for (var socket:plan.sockets()) out.clear(socket.x(),socket.y(),socket.z());
        Predicate<BlockState> conflict=s->s.getBlock() instanceof Factories.Module m && m.ice==(out.tier==ICE)
                && (m instanceof Factories.Head || m.part.equals("bed"));
        for (var cell:plan.border()) out.border.put(out.at(cell.x(),cell.y(),cell.z()),conflict);
        if (out.tier<plan.tier() || out.tier==ICE) return;
        switch (plan.id()) {
            case "wind" -> {
                out.clear(1,5,0);
                for (int x=-1;x<=3;x++) for (int y=3;y<=7;y++) out.clear(x,y,-1);
            }
            case "hydro" -> {
                int channel=plan.members().stream().mapToInt(Factories.Cell::x).max().orElseThrow()+1;
                for (int z=0;z<2;z++) {
                    out.clear(channel,1,z);
                    out.border.put(out.at(channel,0,z),s->!s.is(Blocks.WATER) && !s.isAir());
                }
            }
            case "solar" -> {
                for (var cell:plan.members()) if (cell.y()==0)
                    for (int y=1;y<=4;y++) out.blocks.putIfAbsent(out.at(cell.x(),y,cell.z()),Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static void servers(Layout out,Direction front,ComputeServer.Shape shape) {
        // 机柜种类一律从世界西北角排起，只有柜门与端口跟随玩家方向
        int n=shape.width;
        var a=out.at(-n/2,0,0);
        var b=out.at(n-1-n/2,0,n-1);
        var corner=new BlockPos(Math.min(a.getX(),b.getX()),out.origin.getY(),Math.min(a.getZ(),b.getZ()));
        var directions=Direction.values();
        Predicate<BlockState> conflict=s->s.getBlock() instanceof ComputeServer.Unit unit && unit.tier==out.tier;
        for (int x=0;x<n;x++) for (int y=0;y<shape.height;y++) for (int z=0;z<n;z++) {
            var p=corner.offset(x,y,z);
            out.blocks.put(p,facing(shape.id(out.tier,x,y,z),front));
            for (var side:directions) if (shape.outside(corner,p,side))
                out.border.put(p.relative(side),conflict);
        }
    }

    private static void storage(Layout out,Direction front,Storage.Kind kind) {
        var plan=new StoragePlan(kind,out.tier);
        for (var slot:plan.slots) {
            var p=slot.local();
            int x=p.getX()-plan.width/2;
            var state=plan.state(slot);
            if (slot.part()==plan.unit) state=state.setValue(Storage.FACING,front);
            if (slot.part()==Storage.Part.PORT) state=state.setValue(Storage.NORMAL,front.getCounterClockWise())
                    .setValue(Storage.MODE,p.getY()==1?1:2);
            out.put(x,p.getY(),p.getZ(),state);
        }
        out.put(0,1,0,plan.blocks.get(Storage.Part.PORT).defaultBlockState()
                .setValue(Storage.NORMAL,front).setValue(Storage.MODE,3));
    }
}
