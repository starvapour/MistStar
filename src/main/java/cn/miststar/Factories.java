package cn.miststar;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Factories {
    private Factories() {}

    record Line(String id,int speed,int saving,int recovery) {}
    static final Line NONE=new Line("",0,0,0);
    private static final List<String> COLUMN=List.of("bed","duct","coil","prism","mast");
    private static final List<String> OPTIONS=List.of("drive","return","catch");
    private static final List<DeferredHolder<Block,Module>> HEADS=new ArrayList<>();
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Anchor>> TYPE=TYPES.register("factory_head",()->
            BlockEntityType.Builder.of(Anchor::new,HEADS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    // 正对核心，横坐标向右，纵深向后，首列是核心右侧的工艺专件
    static final List<Plan> PLANS=List.of(
            plan("wash","mill",3,"H+","*"),
            plan("wash","mill",3,"H++"),
            plan("etch","squeezer",2,"H","+","*"),
            plan("lathe","roller",2,"H+*"),
            plan("flotation","mill",4,"H+D","*D*"," D"),
            plan("flotation","mill",4,"H++D"," D+D"),
            plan("vacuum","alloy",3,"H++","D D","DD*"),
            plan("optics","wiremill",3,"H+D*"," D+D"),
            plan("fraction","sifter",4,"H+*D","DC C","*CDC"," +D"),
            plan("cryo","freezer",4,"H+D+","DCC*"," C D"," DC*"),
            plan("resonance","melter",5,"H+DC+","*P CP","C PCP","DCC *"," +PD"),
            plan("turbine","generator",3,"H+D*","DDDD","*DD+"),
            plan("combined_cycle","generator",4,"H+D*D","DCCCD","*CDCD","DDCD+"),
            plan("fusion","generator",5,"H+D*D","DCPCD","*PPPD","DCPCD","D+DD*"),
            plan("wind","generator",2,"H+*","+++"),
            plan("hydro","generator",2,"H++","*++"),
            plan("geothermal","geothermal_generator",3,"H+D*","DDDD","D+DD"),
            plan("biomass","biomass_generator",3,"H+D*","DD+D","*DDD"),
            plan("solar","solar_generator",3,"H+DD*","MDMDM"," D D ","MDTDM"," D D ","M+M*M"),
            plan("fission","generator",4,"H+D*D","DCCCD","DC*CD","DCCCD","D+DD*"));

    record Cell(int x,int y,int z,String part) {
        BlockPos.MutableBlockPos locate(BlockPos.MutableBlockPos pos,BlockPos origin,Direction face) {
            return pos.set(origin).move(face.getCounterClockWise(),x).move(Direction.UP,y).move(face,-z);
        }

        int bonus(String option) {
            return MachineTuning.bonus(option,part.equals("+"));
        }
    }

    record Link(int x,int y,int z,boolean cross,String kind,float rise) {}

    record Plan(String id,String kind,int tier,List<Cell> members,List<Cell> border,List<Cell> sockets,List<Link> links) {
        String core(boolean ice) { return (ice?"ice":MachineGuide.TIERS.get(tier))+"_"+kind; }
        boolean power() { return kind.equals("generator") || kind.endsWith("_generator"); }

        // 按装配图顺序开放固定位置，前面的空槽不把名额顺延给后面的插件
        int unlocked(int coreTier) {
            return switch (coreTier) {
                case 4 -> Math.min(2,sockets.size()-1);
                case 5,6 -> sockets.size();
                default -> 0;
            };
        }

        boolean accepts(BlockState state,boolean ice) {
            if (state==null) return false;
            if (ice) return state.is(BuiltInRegistries.BLOCK.get(Cocoon.id(core(true))));
            if (power()) return state.getBlock() instanceof GridPower.Unit unit && unit.kind.equals(kind) && unit.tier>=tier;
            return state.getBlock() instanceof Machines.Processor machine && machine.tier>=tier && machine.kind.equals(kind);
        }

        // 底座及专件在同层四向连通，立柱逐格承重，两套独立设备不能共用同一个底座或上方的插件
        Cell problem(Level level,BlockPos origin,Direction face,boolean ice,BlockPos.MutableBlockPos pos) {
            LevelChunk chunk=null;
            for (var cell:members) {
                chunk=chunkAt(level,cell.locate(pos,origin,face),chunk);
                if (chunk==null) return cell;
                var state=chunk.getBlockState(pos);
                if (!(state.getBlock() instanceof Module m) || ice!=m.ice || !m.part.equals(cell.part)) return cell;
                if (m instanceof Head && state.getValue(Machines.FACING)!=face) return cell;
            }
            for (var cell:border) {
                chunk=chunkAt(level,cell.locate(pos,origin,face),chunk);
                if (chunk!=null && chunk.getBlockState(pos).getBlock() instanceof Module m && m.ice==ice
                        && (m instanceof Head || m.part.equals("bed"))) return cell;
            }
            return null;
        }

        String plugin(Level level,BlockPos origin,Direction face,boolean ice,Cell slot,BlockPos.MutableBlockPos pos) {
            var state=loaded(level,slot.locate(pos,origin,face));
            if (state!=null && state.getBlock() instanceof Module m && ice==m.ice && OPTIONS.contains(m.part)) return m.part;
            return "";
        }

        Line performance(Level level,BlockPos origin,Direction face,int coreTier) {
            int count=unlocked(coreTier);
            if (count==0) return new Line(id,0,0,0);
            var pos=new BlockPos.MutableBlockPos();
            int speed=0,saving=0,recovery=0;
            for (int i=0;i<count;i++) {
                var slot=sockets.get(i);
                String option=plugin(level,origin,face,false,slot,pos);
                switch (option) {
                    case "drive"->speed+=slot.bonus(option);
                    case "return"->saving+=slot.bonus(option);
                    case "catch"->recovery+=slot.bonus(option);
                }
            }
            return new Line(id,speed,saving,recovery);
        }
    }

    private static Plan plan(String id,String kind,int tier,String... rows) {
        var members=new ArrayList<Cell>();
        var sockets=new ArrayList<Cell>();
        var border=new LinkedHashSet<Cell>();
        for (int y=0;y<5;y++) for (int z=0;z<rows.length;z++) for (int x=1;x<=rows[z].length();x++) {
            char column=rows[z].charAt(x-1);
            // 风轮桁架直接竖在专件上。M 是定日镜座，T 是接入密封管路的集热塔
            String part=switch (column) {
                case 'H' -> y==0?id:id.equals("wind")?"mast":null;
                case 'M' -> y==0?"bed":y==1?"mast":null;
                case 'T' -> y<2?COLUMN.get(y):"mast";
                case '+','*' -> y==0?"bed":null;
                case 'D','C','P' -> y<=" DCP".indexOf(column)?COLUMN.get(y):null;
                default -> null;
            };
            if (part==null) continue;
            members.add(new Cell(x,y,z,part));
            if (y!=0) continue;
            if (column=='+' || column=='*') sockets.add(new Cell(x,1,z,String.valueOf(column)));
            for (var side:Direction.Plane.HORIZONTAL)
                border.add(new Cell(x+side.getStepX(),0,z+side.getStepZ(),""));
        }
        for (var cell:members) if (cell.y==0) border.remove(new Cell(cell.x,0,cell.z,""));
        return new Plan(id,kind,tier,List.copyOf(members),List.copyOf(border),List.copyOf(sockets),links(members));
    }

    // 每条相邻接缝只从左边或前面建一次，主轴、管桥和磁轨各自保留真实对接高度
    private static List<Link> links(List<Cell> cells) {
        var links=new ArrayList<Link>();
        for (var a:cells) for (var b:cells) {
            if (a.y!=b.y || b.x<a.x || b.z<a.z || b.x+b.z-a.x-a.z!=1) continue;
            boolean cross=a.z!=b.z;
            if (a.y==0) {
                links.add(new Link(a.x,0,a.z,cross,"band",9f/32));
                if (a.part.equals("bed") && b.part.equals("bed"))
                    links.add(new Link(a.x,0,a.z,cross,"shaft",12f/32));
            } else if (a.part.equals("duct") && b.part.equals("duct"))
                links.add(new Link(a.x,1,a.z,cross,"conduit",26f/32));
            else if (a.part.equals("coil") && b.part.equals("coil"))
                links.add(new Link(a.x,2,a.z,cross,"magnetic",13f/32));
        }
        return List.copyOf(links);
    }

    // 每次查询只读已驻留的区块，不保留跨刻机器归属，也不创建辅助方块或第二份库存
    private static LevelChunk chunkAt(Level level,BlockPos pos,LevelChunk last) {
        int x=pos.getX()>>4,z=pos.getZ()>>4;
        if (last!=null && last.getPos().x==x && last.getPos().z==z) return last;
        return level.getChunkSource().getChunkNow(x,z);
    }

    private static BlockState loaded(Level level,BlockPos pos) {
        var chunk=chunkAt(level,pos,null);
        return chunk==null?null:chunk.getBlockState(pos);
    }

    static Plan formed(Level level,BlockPos origin,Direction face,Head head) {
        var state=loaded(level,origin);
        if (!head.plan.accepts(state,head.ice) || state.getValue(Machines.FACING)!=face) return null;
        var pos=new BlockPos.MutableBlockPos();
        for (var plan:PLANS) if (plan.id.equals(head.part) && plan.problem(level,origin,face,head.ice,pos)==null) return plan;
        return null;
    }

    private static Plan selected(BlockEntity machine) {
        if (machine.isRemoved() || machine.getLevel()==null) return null;
        var origin=machine.getBlockPos();
        var face=machine.getBlockState().getValue(Machines.FACING);
        var level=machine.getLevel();
        var state=loaded(level,origin.relative(face.getCounterClockWise()));
        if (state==null || !(state.getBlock() instanceof Head head) || head.ice) return null;
        return formed(level,origin,face,head);
    }

    private static Line inspect(BlockEntity machine,int tier) {
        var plan=selected(machine);
        return plan==null?NONE:plan.performance(machine.getLevel(),machine.getBlockPos(),
                machine.getBlockState().getValue(Machines.FACING),tier);
    }

    static Line inspect(MachineEntity machine) { return machine.tier<2?NONE:inspect(machine,machine.tier); }
    static Line inspect(GridPowerEntity machine) {
        return machine.generator && machine.tier>=2?inspect(machine,machine.tier):NONE;
    }

    static int lineIndex(BlockEntity machine) {
        var plan=selected(machine);
        return plan==null?0:PLANS.indexOf(plan)+1;
    }

    static List<String> ids() {
        var parts=new LinkedHashSet<String>();
        for (var plan:PLANS) parts.add(plan.id);
        parts.addAll(COLUMN);
        parts.addAll(OPTIONS);
        var result=new ArrayList<String>();
        for (String part:parts) {
            result.add("factory_"+part);
            result.add("ice_factory_"+part);
        }
        return List.copyOf(result);
    }

    static void register(IEventBus bus) {
        for (String id:ids()) {
            boolean ice=id.startsWith("ice_");
            String part=id.substring(id.indexOf("factory_")+8);
            var plan=PLANS.stream().filter(p->p.id.equals(part)).findFirst().orElse(null);
            DeferredHolder<Block,Module> block=Miststar.BLOCKS.register(id,()->plan==null?new Module(part,ice):new Head(plan,ice));
            if (plan!=null) HEADS.add(block);
            Wildlife.item(id,()->new ModuleItem(block.get()));
        }
        TYPES.register(bus);
    }

    private static final class ModuleItem extends BlockItem {
        ModuleItem(Module block) { super(block,new Item.Properties()); }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            var module=(Module)getBlock();
            if (module instanceof Head head)
                lines.add(Component.translatable("factory.miststar.place",Machines.item(head.plan.core(head.ice)).getDescription()));
            else if (!module.ice) lines.add(MachineTuning.module(module.part));
            if (module.ice) lines.add(Component.translatable("machine.miststar.ice_joke"));
        }
    }

    static class Module extends Machines.Housing {
        final String part;
        final boolean ice;
        private final int materialTier;

        Module(String part,boolean ice) {
            this(part,ice,switch (part) {
                case "duct" -> 3;
                case "coil","drive","return","catch" -> 4;
                case "prism" -> 5;
                default -> 2;
            });
        }

        private Module(String part,boolean ice,int tier) {
            super(ice?6:tier);
            this.part=part;
            this.ice=ice;
            materialTier=tier;
        }

        int toolTier() { return materialTier; }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                            Player player,InteractionHand hand,BlockHitResult hit) {
            return stack.getItem() instanceof BlockItem?ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                    :ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (player instanceof ServerPlayer sp) {
                if (this instanceof Head head) head.explain(sp,pos,state.getValue(Machines.FACING));
                else sp.displayClientMessage(ice?Component.translatable("machine.miststar.ice_joke"):MachineTuning.module(part),true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    static final class Anchor extends BlockEntity {
        Anchor(BlockPos pos,BlockState state) { super(TYPE.get(),pos,state); }
    }

    static final class Head extends Module implements EntityBlock {
        final Plan plan;
        Head(Plan plan,boolean ice) {
            super(plan.id,ice,plan.tier);
            this.plan=plan;
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Anchor(pos,state); }

        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            var pos=ctx.getClickedPos();
            for (var face:Direction.Plane.HORIZONTAL) {
                var core=loaded(ctx.getLevel(),pos.relative(face.getClockWise()));
                if (plan.accepts(core,ice) && core.getValue(Machines.FACING)==face)
                    return defaultBlockState().setValue(Machines.FACING,face);
            }
            return super.getStateForPlacement(ctx);
        }

        @Override protected BlockState updateShape(BlockState state,Direction side,BlockState other,
                                                   LevelAccessor level,BlockPos pos,BlockPos neighbor) {
            if (plan.accepts(other,ice) && other.getValue(Machines.FACING).getClockWise()==side)
                return state.setValue(Machines.FACING,other.getValue(Machines.FACING));
            return state;
        }

        private void explain(ServerPlayer player,BlockPos anchor,Direction face) {
            var level=player.serverLevel();
            var origin=anchor.relative(face.getClockWise());
            var core=loaded(level,origin);
            if (!plan.accepts(core,ice) || core.getValue(Machines.FACING)!=face) {
                indicate(player,origin,plan.core(ice));
                return;
            }
            var chosen=formed(level,origin,face,this);
            if (chosen!=null) {
                if (!player.isSpectator()) Wildlife.award(player,ice?"line_ice":"line_ready");
                if (ice) player.displayClientMessage(Component.translatable("factory.miststar.sculpture",getName()),true);
                else {
                    int tier=((Machines.Housing)core.getBlock()).tier;
                    var line=chosen.performance(level,origin,face,tier);
                    var message=chosen.power()?Component.translatable("factory.miststar.power_ready",getName(),
                            PowerStation.production(line,chosen.kind,tier),line.saving+line.recovery)
                            :Component.translatable("factory.miststar.ready",getName(),line.speed,line.saving,line.recovery);
                    player.displayClientMessage(message,true);
                }
                return;
            }
            // 两种摆法都没接通时，优先指出与现有底座最接近的摆法所缺的第一件
            int best=-1;
            var pos=new BlockPos.MutableBlockPos();
            for (var candidate:PLANS) if (candidate.id.equals(part)) {
                var issue=candidate.problem(level,origin,face,ice,pos);
                int progress=issue.part.isEmpty()?candidate.members.size():candidate.members.indexOf(issue);
                if (progress>best) {
                    best=progress;
                    chosen=candidate;
                }
            }
            var issue=chosen.problem(level,origin,face,ice,pos);
            indicate(player,pos,issue.part.isEmpty()?"":(ice?"ice_":"")+"factory_"+issue.part);
        }

        private void indicate(ServerPlayer player,BlockPos pos,String item) {
            var world=player.serverLevel();
            int x=pos.getX(),y=pos.getY(),z=pos.getZ();
            var text=item.isEmpty()?Component.translatable("factory.miststar.separate",x,y,z)
                    :Component.translatable("factory.miststar.missing",Machines.item(item).getDescription(),x,y,z);
            player.displayClientMessage(text,true);
            for (int i=0;i<8;i++) world.sendParticles(player,ParticleTypes.END_ROD,false,
                    x+.03+.94*(i&1),y+.03+.94*(i>>1&1),z+.03+.94*(i>>2),1,0,0,0,0);
        }
    }
}
