package cn.miststar;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Factories {
    private Factories() {}

    record Line(String id,int speed,int saving,int recovery,int fortune,List<Integer> collectors) {
        Line(String id,int speed,int saving,int recovery) { this(id,speed,saving,recovery,0); }

        Line(String id,int speed,int saving,int recovery,int fortune) {
            this(id,speed,saving,recovery,fortune,
                    recovery>0 && OreRecovery.supports(id)?List.of(recovery):List.of());
        }

        String recoveryText() {
            return collectors.isEmpty()?recovery+"%":collectors.stream().map(n->n+"%").collect(Collectors.joining(" / "));
        }

        Component readout(String key,Component name) {
            var text=Component.translatable(key,name,speed,saving,recoveryText());
            if (fortune>0) text.append(Component.translatable("factory.miststar.fortune_level",fortune));
            return text;
        }
    }
    static final Line NONE=new Line("",0,0,0);
    private static final List<String> COLUMN=List.of("bed","duct","coil","prism","mast");
    static final List<String> OPTIONS=List.of("drive","return","catch","enrich");
    private static final List<DeferredHolder<Block,Module>> HEADS=new ArrayList<>();
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"miststar");
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Anchor>> TYPE=TYPES.register("factory_head",()->
            BlockEntityType.Builder.of(Anchor::new,HEADS.stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));

    // 正对核心 X，横坐标向右，纵深向后。A 是左侧的同代单机，H 是右侧专件。
    static final List<Plan> PLANS=List.of(
            plan("wash","mill",3,"@sifter","AXH","+D*"),
            plan("wash","mill",3,"@sifter","+AXH*"),
            plan("sorting","sifter",3,"@mill","AXH","+D*","+D*"),
            plan("etch","squeezer",2,"@press","AXH","+B*"),
            plan("lathe","roller",2,"@press","+AXH*"),
            plan("flotation","mill",4,"@sifter","AXH","+C*","+D*"),
            plan("flotation","mill",4,"@sifter","+AXH*","+DCD*"),
            plan("vacuum","alloy",3,"@pump","AXH","+D*","+D*"),
            plan("optics","wiremill",3,"@roller","+AXH*","+DDD*"),
            plan("fraction","sifter",4,"@mill","+AXH*","DCCCD","+DDD*"),
            plan("cryo","freezer",4,"@pump","+AXH*","DCCCD","DCDCD","+DDD*"),
            plan("resonance","melter",5,"@alloy","+AXH*","DCCCD","DPPPD","DCCCD","+DDD*"),
            plan("turbine","generator",3,"@pump","+AXH*","DDDDD","+DDD*"),
            plan("combined_cycle","generator",4,"@pump","+AXH*","DCCCD","DCDCD","+DDD*"),
            plan("fusion","generator",5,"@freezer","+AXH*","DCPCD","DPPPD","DCPCD","+DDD*"),
            plan("wind","generator",2,"@cell","AXH","+B*"),
            plan("hydro","generator",2,"@cell","AXH","+B*"),
            plan("geothermal","geothermal_generator",3,"@pump","+AXH*","DDDDD","+DDD*"),
            plan("biomass","biomass_generator",3,"@squeezer","+AXH*","DDDDD","+DDD*"),
            plan("solar","solar_generator",3,"@pump","BB+AXH*BB","MBMDMDMBM","BBDDDDDBB","MBMDMDMBM","+BBDDDBB*",
                    "MBMDTDMBM","BBBBBBBBB","MBMBMBMBM","BBBBBBBBB","MBMBMBMBM"),
            plan("fission","generator",4,"@pump","+AXH*","DCCCD","DCCCD","DCCCD","+DDD*"),
            plan("evaporation","melter",3,"@pump","AXH","+D*","+D*"),
            plan("micronizer","mill",3,"@sifter","+AXH*","+DDD*"),
            plan("coating","squeezer",3,"@pump","AXH","+D*","+D*"),
            plan("lithography","fitter",3,"@wiremill","+AXH*","+DDD*"),
            plan("annealing","melter",3,"@freezer","+AXH*","DCCCD","+DDD*"),
            plan("deposition","squeezer",5,"@alloy","+AXH*","DCPCD","+DDD*"),
            plan("distillation","squeezer",3,"@pump","+AXH*","DDTDD","+DDD*"),
            plan("cracking","melter",3,"@pump","+AXH*","DDDDD","+DDD*"),
            plan("polymerization","squeezer",3,"@fitter","+AXH*","DDDDD","+DDD*"),
            plan("gas_turbine","generator",4,"@pump","+AXH*","DCCCD","+DDD*"),
            plan("compression","squeezer",3,"@pump","+AXH*","DDDDD","+DDD*"),
            plan("liquefaction","melter",4,"@freezer","+AXH*","DCCCD","+DDD*"),
            plan("drilling","pump",3,"@mill","+AXH*","DDTDD","+DDD*"));

    // 保留原有可工作档的注册名，前代摆件和更高档另加材质前缀。
    private static final Map<String,Integer> MINIMUM=minimums();
    private static final List<String> PARTS=List.copyOf(MINIMUM.keySet());
    private static final Direction[] HORIZONTAL=Direction.Plane.HORIZONTAL.stream().toArray(Direction[]::new);
    private static final Map<String,List<Plan>> LAYOUTS=PLANS.stream()
            .collect(Collectors.groupingBy(Plan::id,Collectors.toUnmodifiableList()));
    private static final Map<String,String> AUXILIARY_KIND=PLANS.stream().flatMap(plan->plan.members.stream())
            .map(Cell::part).filter(part->part.startsWith("@")).distinct()
            .collect(Collectors.toUnmodifiableMap(part->part,part->part.substring(1)));
    private static final Set<String> AUXILIARIES=Set.copyOf(AUXILIARY_KIND.values());
    private static final List<Cell> SOCKETS=PLANS.stream().flatMap(plan->plan.sockets.stream()).distinct().toList();
    private static final Map<Plan,Scan[]> SCANS=scans();

    private static Map<String,Integer> minimums() {
        var grades=new LinkedHashMap<String,Integer>();
        for (var plan:PLANS) grades.put(plan.id,plan.tier);
        for (String part:COLUMN) grades.put(part,switch (part) {
            case "duct","coil" -> 3;
            case "prism" -> 5;
            default -> 2;
        });
        for (String part:OPTIONS) grades.put(part,4);
        return java.util.Collections.unmodifiableMap(grades);
    }

    static List<String> parts() { return PARTS; }

    static Module incompatibleOption(BlockState state,boolean ice) {
        return state!=null && state.getBlock() instanceof Module m && m.ice!=ice && m.option()?m:null;
    }

    static int minimum(String part) {
        if (part.startsWith("@")) return Machines.minimum(part.substring(1));
        return MINIMUM.getOrDefault(part,0);
    }

    private static String machineId(String kind,int tier) {
        return (tier==6?"ice":MachineGuide.TIERS.get(tier))+"_"+kind;
    }

    static String id(String part,int tier) {
        if (part.startsWith("@")) return machineId(part.substring(1),tier);
        String grade=tier==6?"ice":MachineGuide.TIERS.get(tier);
        // 两款原有超导部件沿用无前缀注册名，数控档启用后仍使用 cnc_ 前缀。
        int base=part.equals("annealing") || part.equals("coil") ? 4 : minimum(part);
        return (tier==base?"":grade+"_")+"factory_"+part;
    }

    static List<String> variants(String part) {
        var names=new ArrayList<String>(7);
        for (int tier=0;tier<=6;tier++) names.add(id(part,tier));
        return List.copyOf(names);
    }

    // 单机仍由自身方块实体保存物品和介质，组成工厂时只检查机型、档位，不镜像库存。
    private static boolean unit(BlockState state,String kind,int tier) {
        if (state==null) return false;
        var block=state.getBlock();
        if (block instanceof Machines.Processor machine) return machine.tier==tier && machine.kind.equals(kind);
        if (block instanceof GridPower.Unit power) return power.tier==tier && power.kind.equals(kind);
        return block instanceof Machines.Housing housing && housing.tier==tier
                && state.is(BuiltInRegistries.BLOCK.get(Cocoon.id(machineId(kind,tier))));
    }

    record Cell(int x,int y,int z,String part) {
        BlockPos.MutableBlockPos locate(BlockPos.MutableBlockPos pos,BlockPos origin,Direction face) {
            // 装配图的横轴沿面朝向逆时针转九十度，纵深与面朝向相反
            int dx=face.getStepX(),dz=face.getStepZ();
            return pos.set(origin.getX()+dz*x-dx*z,origin.getY()+y,origin.getZ()-dx*x-dz*z);
        }

        int bonus(String option) {
            return bonus(option,4);
        }

        int bonus(String option,int tier) { return MachineTuning.bonus(option,part.equals("+"),tier); }
    }

    record Link(int x,int y,int z,boolean cross,String kind,float rise) {}

    enum ModuleState {
        EMPTY, ACTIVE, LOCKED, DISPLAY, UNSUPPORTED, LOW_TIER, LOCKED_LOW_TIER, OVERRIDDEN, EXCESS;

        Component warning(Module module,int index) {
            String key=switch (this) {
                case LOCKED -> "factory.miststar.module_locked";
                case DISPLAY -> "factory.miststar.module_display";
                case UNSUPPORTED -> "factory.miststar.module_unsupported";
                case LOW_TIER -> "factory.miststar.module_low_tier";
                case LOCKED_LOW_TIER -> "factory.miststar.module_locked_low_tier";
                case OVERRIDDEN -> "factory.miststar.module_overridden";
                case EXCESS -> "factory.miststar.module_excess";
                case EMPTY, ACTIVE -> null;
            };
            return key==null?null:Component.translatable(key,module.getName(),index+1).withColor(0xffb458);
        }
    }

    // 只展开图纸中的格子、朝向和待查的相邻机组位置，不保存任何世界、区块或方块状态。
    private record Check(Cell cell,int x,int y,int z,String auxiliary) {}
    private record Shared(Cell cell,Direction face,int x,int z) {}
    private record Scan(Check[] checks,int members,int socketEnd,Shared[] shared) {
        static Scan of(Plan plan,Direction face) {
            var checks=new ArrayList<Check>();
            var shared=new ArrayList<Shared>();
            var offset=new BlockPos.MutableBlockPos();
            for (var group:List.of(plan.members,plan.sockets,plan.border)) for (var cell:group) {
                cell.locate(offset,BlockPos.ZERO,face);
                checks.add(new Check(cell,offset.getX(),offset.getY(),offset.getZ(),AUXILIARY_KIND.get(cell.part)));
            }
            for (var cell:plan.members) {
                if (cell.y!=0 || cell.z!=0) break;
                if (cell.x>=0 || cell.x==-2 && !plan.singleRow()) continue;
                for (var other:HORIZONTAL) if (other!=face) {
                    cell.locate(offset,BlockPos.ZERO,face).move(other.getCounterClockWise(),-cell.x);
                    shared.add(new Shared(cell,other,offset.getX(),offset.getZ()));
                }
            }
            return new Scan(checks.toArray(Check[]::new),plan.members.size(),plan.members.size()+plan.sockets.size(),
                    shared.toArray(Shared[]::new));
        }
    }

    private static Map<Plan,Scan[]> scans() {
        var map=new IdentityHashMap<Plan,Scan[]>();
        for (var plan:PLANS) {
            var turns=new Scan[HORIZONTAL.length];
            for (var face:HORIZONTAL) turns[face.get2DDataValue()]=Scan.of(plan,face);
            map.put(plan,turns);
        }
        return map;
    }

    record Plan(String id,String kind,int tier,List<Cell> members,List<Cell> border,List<Cell> sockets,List<Link> links) {
        String core(boolean ice) { return core(ice?6:tier); }
        String core(int grade) { return Factories.id("@"+kind,grade); }
        boolean supportsFortune() { return OreRecovery.supports(id); }
        boolean power() { return kind.equals("generator") || kind.endsWith("_generator"); }
        private boolean singleRow() { return sockets.getLast().z==0; }

        // 按装配图顺序开放固定位置，前面的空槽不把名额顺延给后面的插件
        int unlocked(int coreTier) {
            if (coreTier<tier) return 0;
            return switch (coreTier) {
                case 4 -> Math.min(2,sockets.size());
                case 5,6 -> sockets.size();
                default -> 0;
            };
        }

        boolean accepts(BlockState state,boolean ice) {
            return state!=null && state.getBlock() instanceof Machines.Housing h && (h.tier==6)==ice && accepts(state,h.tier);
        }

        boolean accepts(BlockState state,int grade) { return unit(state,kind,grade); }

        // 底座及专件在同层四向连通，立柱逐格承重，两套独立设备不能共用同一个底座或上方的插件
        Cell problem(Level level,BlockPos origin,Direction face,boolean ice,BlockPos.MutableBlockPos pos) {
            var core=loaded(level,origin);
            int grade=ice?6:core!=null && core.getBlock() instanceof Machines.Housing h?h.tier:tier;
            return problem(level,origin,face,grade,pos);
        }

        Cell problem(Level level,BlockPos origin,Direction face,int grade,BlockPos.MutableBlockPos pos) {
            return problem(level,origin,face,grade,pos,true);
        }

        private Cell problem(Level level,BlockPos origin,Direction face,int grade,BlockPos.MutableBlockPos pos,boolean exclusive) {
            var turns=SCANS.get(this);
            int turn=face.get2DDataValue();
            var scan=turns==null || turn<0?Scan.of(this,face):turns[turn];
            // 按原顺序读取，跨缝往返时复用本次检查最近的两个区块。
            LevelChunk chunk=null,previous=null;
            for (int i=0;i<scan.checks.length;i++) {
                var check=scan.checks[i];
                var cell=check.cell;
                pos.setWithOffset(origin,check.x,check.y,check.z);
                if (!contains(chunk,pos)) {
                    var next=chunkAt(level,pos,previous);
                    previous=chunk;
                    chunk=next;
                }
                if (i<scan.members) {
                    if (chunk==null) return cell;
                    var state=chunk.getBlockState(pos);
                    if (check.auxiliary!=null) {
                        if (!unit(state,check.auxiliary,grade)) return cell;
                    } else {
                        if (!(state.getBlock() instanceof Module m) || m.tier!=grade || !m.part.equals(cell.part)) return cell;
                        if (m instanceof Head && state.getValue(Machines.FACING)!=face) return cell;
                    }
                } else if (i<scan.socketEnd) {
                    var option=chunk==null?null:incompatibleOption(chunk.getBlockState(pos),grade==6);
                    if (option!=null) return new Cell(cell.x,cell.y,cell.z,option.part);
                } else if (chunk!=null && chunk.getBlockState(pos).getBlock() instanceof Module m && m.ice==(grade==6)
                        && (m instanceof Head || m.part.equals("bed"))) return cell;
            }
            if (exclusive && scan.shared.length!=0) {
                for (var other:scan.shared) {
                    pos.setWithOffset(origin,other.x,0,other.z);
                    var cell=other.cell;
                    if (owner(level,pos,other.face,-cell.x,grade,false,chunk,previous)) {
                        cell.locate(pos,origin,face);
                        return new Cell(cell.x,0,0,"");
                    }
                }
                scan.shared[scan.shared.length-1].cell.locate(pos,origin,face);
            }
            return null;
        }

        Module installed(Level level,BlockPos origin,Direction face,boolean ice,Cell slot,BlockPos.MutableBlockPos pos) {
            var state=loaded(level,slot.locate(pos,origin,face));
            return state!=null && state.getBlock() instanceof Module m && ice==m.ice && m.option()?m:null;
        }

        ModuleState moduleState(int coreTier,int slotIndex,Module module) {
            if (module==null) return ModuleState.EMPTY;
            if (module.ice || module.tier<4 || coreTier<tier || coreTier==6) return ModuleState.DISPLAY;
            boolean locked=slotIndex>=unlocked(coreTier);
            if (module.tier>coreTier) return locked?ModuleState.LOCKED_LOW_TIER:ModuleState.LOW_TIER;
            if (locked) return ModuleState.LOCKED;
            if (module.part.equals("enrich") && !supportsFortune()) return ModuleState.UNSUPPORTED;
            return ModuleState.ACTIVE;
        }

        String plugin(Level level,BlockPos origin,Direction face,boolean ice,Cell slot,BlockPos.MutableBlockPos pos) {
            var module=installed(level,origin,face,ice,slot,pos);
            return module==null?"":module.part;
        }

        Module[] modules(Level level,BlockPos origin,Direction face) {
            var parts=new Module[sockets.size()];
            var pos=new BlockPos.MutableBlockPos();
            for (int i=0;i<parts.length;i++) parts[i]=installed(level,origin,face,false,sockets.get(i),pos);
            return parts;
        }

        // 只在能工作的同档谐振器中取前两件，后遇到高档件时清空低档候选
        Upgrades evaluate(int coreTier,Module[] parts) {
            int first=-1,second=-1;
            for (int i=0;i<parts.length;i++) {
                var m=parts[i];
                if (m==null || !m.part.equals("enrich") || moduleState(coreTier,i,m)!=ModuleState.ACTIVE) continue;
                if (first<0 || m.tier>parts[first].tier) {
                    first=i;
                    second=-1;
                } else if (second<0 && m.tier==parts[first].tier) second=i;
            }
            return new Upgrades(this,coreTier,parts,first,second);
        }

        Line performance(Level level,BlockPos origin,Direction face,int coreTier) {
            if (coreTier<tier || coreTier>5) return NONE;
            if (unlocked(coreTier)==0) return new Line(id,0,0,0);
            return evaluate(coreTier,modules(level,origin,face)).line();
        }
    }

    // 实机结算、试装、安装提示和菜单共用一份插槽判定
    record Upgrades(Plan plan,int tier,Module[] parts,int first,int second) {
        ModuleState state(int i) {
            var m=parts[i];
            var status=plan.moduleState(tier,i,m);
            if (status!=ModuleState.ACTIVE || !m.part.equals("enrich") || i==first || i==second) return status;
            return m.tier<parts[first].tier?ModuleState.OVERRIDDEN:ModuleState.EXCESS;
        }

        int bonus(int i) {
            return state(i)==ModuleState.ACTIVE?contribution(i):0;
        }

        private int contribution(int i) {
            if (i==second) return 1;
            return plan.sockets.get(i).bonus(parts[i].part,parts[i].tier);
        }

        Component warning(int i) { return state(i).warning(parts[i],i); }

        Line line() {
            int speed=0,saving=0,recovery=0,fortune=0;
            List<Integer> collectors=null;
            for (int i=0;i<parts.length;i++) {
                if (state(i)!=ModuleState.ACTIVE) continue;
                int bonus=contribution(i);
                switch (parts[i].part) {
                    case "drive"->speed+=bonus;
                    case "return"->saving+=bonus;
                    case "enrich"->fortune+=bonus;
                    case "catch"->{
                        recovery+=bonus;
                        if (plan.supportsFortune()) {
                            if (collectors==null) collectors=new ArrayList<>();
                            collectors.add(bonus);
                        }
                    }
                }
            }
            return new Line(plan.id,speed,saving,recovery,fortune,collectors==null?List.of():List.copyOf(collectors));
        }
    }

    private static Plan plan(String id,String kind,int tier,String assistant,String... rows) {
        var members=new ArrayList<Cell>();
        var sockets=new ArrayList<Cell>();
        var border=new LinkedHashSet<Cell>();
        int radius=rows[0].length()/2;
        for (int y=0;y<5;y++) for (int z=0;z<rows.length;z++) for (int x=-radius;x<=radius;x++) {
            char column=rows[z].charAt(x+radius);
            // 风轮桁架直接竖在专件上。M 是定日镜座，T 是接入密封管路的集热塔
            String part=switch (column) {
                case 'H' -> y==0?id:id.equals("wind")?"mast":null;
                case 'A' -> y==0?assistant:null;
                case 'M' -> y==0?"bed":y==1?"mast":null;
                case 'T' -> y<2?COLUMN.get(y):"mast";
                case 'B','+','*' -> y==0?"bed":null;
                case 'D','C','P' -> y<=" DCP".indexOf(column)?COLUMN.get(y):null;
                default -> null;
            };
            if (part==null && !(column=='X' && y==0)) continue;
            if (column=='H' && y==0) members.addFirst(new Cell(x,y,z,part));
            else if (part!=null) members.add(new Cell(x,y,z,part));
            if (y!=0) continue;
            if (column=='+' || column=='*') sockets.add(new Cell(x,1,z,String.valueOf(column)));
            for (var side:Direction.Plane.HORIZONTAL)
                border.add(new Cell(x+side.getStepX(),0,z+side.getStepZ(),""));
        }
        border.remove(new Cell(0,0,0,""));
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
    private static boolean contains(LevelChunk chunk,BlockPos pos) {
        return chunk!=null && chunk.getPos().x==(pos.getX()>>4) && chunk.getPos().z==(pos.getZ()>>4);
    }

    private static LevelChunk chunkAt(Level level,BlockPos pos,LevelChunk last) {
        return contains(last,pos)?last:level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
    }

    static BlockState loaded(Level level,BlockPos pos) {
        var chunk=chunkAt(level,pos,null);
        return chunk==null?null:chunk.getBlockState(pos);
    }

    static Plan formed(Level level,BlockPos origin,Direction face,Head head) {
        var state=loaded(level,origin);
        if (!head.plan.accepts(state,head.tier) || state.getValue(Machines.FACING)!=face) return null;
        var pos=new BlockPos.MutableBlockPos();
        for (int i=0;i<head.layouts.size();i++) {
            var plan=head.layouts.get(i);
            if (plan.problem(level,origin,face,head.tier,pos)==null) return plan;
        }
        return null;
    }

    private record Socket(Plan plan,int tier,int index,BlockPos origin,Direction face) {
        void notifyInstaller(Level level,ServerPlayer player) {
            var parts=plan.modules(level,origin,face);
            var current=plan.evaluate(tier,parts);
            var warning=current.warning(index);
            if (warning!=null) player.displayClientMessage(warning,true);
            if (current.first!=index && current.second!=index) return;
            // 新件可能让已经工作的谐振器停用，只提醒本次发生变化的槽
            var previous=parts.clone();
            previous[index]=null;
            var before=plan.evaluate(tier,previous);
            for (int i=0;i<parts.length;i++) {
                if (before.state(i)!=ModuleState.ACTIVE) continue;
                var displaced=current.warning(i);
                if (displaced!=null) player.displayClientMessage(displaced,false);
            }
        }
    }

    // 按底座材质反查已成型机组，独立摆设不占用插槽
    private static Socket socket(Level level,BlockPos pos,boolean ice) {
        var bed=loaded(level,pos.below());
        if (bed==null || !(bed.getBlock() instanceof Module base) || base.ice!=ice || !base.part.equals("bed")) return null;
        var origin=new BlockPos.MutableBlockPos();
        for (var face:Direction.Plane.HORIZONTAL) for (var slot:SOCKETS) {
            origin.set(pos).move(Direction.DOWN,slot.y).move(face.getClockWise(),slot.x).move(face,slot.z);
            var state=loaded(level,origin);
            if (state==null || !(state.getBlock() instanceof Machines.Housing unit) || unit instanceof Module
                    || unit.tier!=base.tier || state.getValue(Machines.FACING)!=face) continue;
            var cap=loaded(level,origin.relative(face.getCounterClockWise()));
            if (cap==null || !(cap.getBlock() instanceof Head head) || head.tier!=base.tier) continue;
            var plan=formed(level,origin,face,head);
            if (plan==null) continue;
            int index=plan.sockets.indexOf(slot);
            if (index>=0) return new Socket(plan,base.tier,index,origin.immutable(),face);
        }
        return null;
    }

    // 另一套结构的完整性只查一层，避免两台机互相递归检查。未加载的区块不会被强载。
    private static boolean owner(Level level,BlockPos origin,Direction face,int distance,int tier,boolean exclusive,
                                 LevelChunk chunk,LevelChunk previous) {
        var right=face.getCounterClockWise();
        if (!contains(chunk,origin)) chunk=chunkAt(level,origin,previous);
        var state=chunk==null?null:chunk.getBlockState(origin);
        if (state==null || !(state.getBlock() instanceof Machines.Housing h) || h instanceof Module
                || h.tier!=tier || state.getValue(Machines.FACING)!=face) return false;
        var pos=new BlockPos.MutableBlockPos().set(origin).move(right);
        var cap=contains(chunk,pos)?chunk.getBlockState(pos):loaded(level,pos);
        if (cap==null || !(cap.getBlock() instanceof Head head) || head.tier!=tier || !head.plan.accepts(state,tier)) return false;
        for (int i=0;i<head.layouts.size();i++) {
            var plan=head.layouts.get(i);
            if ((distance==1 || plan.singleRow()) && plan.problem(level,origin,face,tier,pos,exclusive)==null) return true;
        }
        return false;
    }

    static boolean auxiliary(BlockEntity machine) {
        if (machine==null || machine.isRemoved() || machine.getLevel()==null
                || !(machine.getBlockState().getBlock() instanceof Machines.Housing h) || h instanceof Module) return false;
        if (h instanceof Machines.Processor processor && !AUXILIARIES.contains(processor.kind)
                || h instanceof GridPower.Unit grid && !AUXILIARIES.contains(grid.kind)) return false;
        var candidate=new BlockPos.MutableBlockPos();
        for (var face:HORIZONTAL) {
            candidate.set(machine.getBlockPos()).move(face.getCounterClockWise());
            if (owner(machine.getLevel(),candidate,face,1,h.tier,true,null,null)) return true;
        }
        return false;
    }

    private static Plan selected(BlockEntity machine,boolean display) {
        if (machine.isRemoved() || machine.getLevel()==null) return null;
        var origin=machine.getBlockPos();
        var face=machine.getBlockState().getValue(Machines.FACING);
        var level=machine.getLevel();
        var state=loaded(level,origin.relative(face.getCounterClockWise()));
        if (state==null || !(state.getBlock() instanceof Head head) || head.ice || (head.tier<head.plan.tier)!=display) return null;
        return formed(level,origin,face,head);
    }

    static Plan workingPlan(BlockEntity machine) { return selected(machine,false); }

    static boolean displayOnly(BlockEntity machine) { return selected(machine,true)!=null; }

    private static Line inspect(BlockEntity machine,int tier) {
        var plan=selected(machine,false);
        return plan==null?NONE:plan.performance(machine.getLevel(),machine.getBlockPos(),
                machine.getBlockState().getValue(Machines.FACING),tier);
    }

    static Line inspect(MachineEntity machine) { return machine.tier<2?NONE:inspect(machine,machine.tier); }
    static Line inspect(GridPowerEntity machine) {
        return machine.generator && machine.tier>=2?inspect(machine,machine.tier):NONE;
    }

    static int lineIndex(BlockEntity machine) {
        var plan=selected(machine,false);
        return plan==null?0:PLANS.indexOf(plan)+1;
    }

    static List<String> ids() {
        return PARTS.stream().flatMap(part->variants(part).stream()).toList();
    }

    static void register(IEventBus bus) {
        for (String part:PARTS) {
            var plan=PLANS.stream().filter(p->p.id.equals(part)).findFirst().orElse(null);
            for (int i=0;i<=6;i++) {
                int tier=i;
                String id=id(part,tier);
                DeferredHolder<Block,Module> block=Miststar.BLOCKS.register(id,()->plan==null?new Module(part,tier):new Head(plan,tier));
                if (plan!=null) HEADS.add(block);
                Wildlife.item(id,()->new ModuleItem(block.get()));
            }
        }
        TYPES.register(bus);
    }

    private static final class ModuleItem extends BlockItem {
        ModuleItem(Module block) { super(block,new Item.Properties()); }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            var module=(Module)getBlock();
            if (module instanceof Head head) {
                lines.add(Component.translatable("factory.miststar.place",Machines.item(head.plan.core(head.tier)).getDescription()));
                if (head.tier<head.plan.tier) lines.add(head.displayHint());
                int load=ComputeLoad.demand(head.part,head.tier);
                if (load>0) lines.add(Component.translatable("factory.miststar.compute",load).withColor(0xc993ff));
            } else if (!module.ice) lines.add(module.hint());
            if (module.ice) lines.add(Component.translatable("machine.miststar.ice_joke"));
        }
    }

    static class Module extends Machines.Housing {
        final String part;
        final boolean ice;
        Module(String part,boolean ice) { this(part,ice?6:minimum(part)); }

        Module(String part,int tier) {
            super(tier);
            this.part=part;
            this.ice=tier==6;
        }

        int toolTier() { return ice?minimum(part):tier; }
        boolean option() { return OPTIONS.contains(part); }

        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            if (option() && socket(ctx.getLevel(),ctx.getClickedPos(),!ice)!=null) {
                if (ctx.getPlayer() instanceof ServerPlayer player)
                    player.displayClientMessage(Component.translatable("factory.miststar.plan.module_match"),true);
                return null;
            }
            return super.getStateForPlacement(ctx);
        }

        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
            super.setPlacedBy(level,pos,state,placer,stack);
            if (ice || !option() || !(placer instanceof ServerPlayer player)) return;
            var installed=socket(level,pos,false);
            if (installed!=null) installed.notifyInstaller(level,player);
        }

        private Component hint() {
            if (ice) return Component.translatable("machine.miststar.ice_joke");
            int minimum=minimum(part);
            if (tier<minimum) return Component.translatable("factory.miststar.display_part",Machines.item(Factories.id(part,minimum)).getDescription());
            return MachineTuning.module(part,tier);
        }

        @Override public boolean canConnectRedstone(BlockState state,net.minecraft.world.level.BlockGetter world,
                                                    BlockPos pos,Direction direction) {
            if (tier<3 || ice || direction==null || !(world instanceof Level level)) return false;
            var port=FactoryPorts.port(level,pos,direction.getOpposite());
            return port!=null && port.mode()==MachinePortState.REDSTONE;
        }

        // 只在可用的物料口将手持容器操作转交核心。
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                            Player player,InteractionHand hand,BlockHitResult hit) {
            if (!stack.isEmpty() && (GeothermalTank.container(stack)
                    || stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM)!=null)) {
                var port=FactoryPorts.port(level,pos,hit.getDirection());
                if (port!=null && (port.core() instanceof GridPowerEntity?MachinePortState.gridBase(port.mode())==1
                        || MachinePortState.gridBase(port.mode())==3:MachinePortState.material(port.mode())!=0)
                        && port.core().getBlockState().getBlock() instanceof Machines.Housing) {
                    var held=player.getItemInHand(hand);
                    var origin=port.core().getBlockPos();
                    if (!level.isClientSide && (player.level()!=level || !player.isAlive() || player.isSpectator()
                            || !player.mayBuild() || !player.canInteractWithBlock(pos,0) || !level.mayInteract(player,pos)
                            || !level.mayInteract(player,origin) || !ItemStack.matches(held,stack)
                            || !player.mayUseItemAt(pos,hit.getDirection(),held))) return ItemInteractionResult.CONSUME;
                    // 距离按命中的外壳计算。核心仍检查自身权限和本次装配的端口版本。
                    var result=port.core() instanceof MachineEntity machine
                            ?machine.fluids.interact(held,player,hand,port.side(),port)
                            :GridPower.interact((GridPowerEntity)port.core(),held,player,hand,new GridPowerEntity.Access(port));
                    if (result!=ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) return result;
                }
            }
            return stack.getItem() instanceof BlockItem?ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                    :ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (player instanceof ServerPlayer sp) {
                if (this instanceof Head head) head.explain(sp,pos,state.getValue(Machines.FACING));
                else sp.displayClientMessage(hint(),true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    static final class Anchor extends BlockEntity {
        static Consumer<Anchor> track=anchor->{};
        FactoryPorts.Binding ports;
        boolean portsChanged;
        FactoryPorts.Binding previousPorts;
        int[] panelPorts=new int[0],customPorts=new int[0];

        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.saveAdditional(tag,lookup);
            if (panelPorts.length==5) tag.putIntArray("PanelPorts",panelPorts.clone());
            if (customPorts.length>0) tag.putIntArray("ShellPorts",customPorts);
        }

        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.loadAdditional(tag,lookup);
            panelPorts=tag.getIntArray("PanelPorts").clone();
            customPorts=tag.getIntArray("ShellPorts");
            FactoryPorts.readExtra(this);
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
            var tag=new CompoundTag();
            tag.putIntArray("ShellPorts",customPorts);
            return tag;
        }

        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        Anchor(BlockPos pos,BlockState state) { super(TYPE.get(),pos,state); }
        @Override public void onLoad() {
            super.onLoad();
            if (level!=null && level.isClientSide) track.accept(this);
        }

        @Override public void setBlockState(BlockState state) {
            if (ports!=null && state!=getBlockState()) {
                FactoryPorts.detach(this);
            }
            super.setBlockState(state);
        }

        @Override public void onChunkUnloaded() {
            FactoryPorts.detach(this);
            super.onChunkUnloaded();
        }

        @Override public void setRemoved() {
            FactoryPorts.detach(this);
            super.setRemoved();
            FactoryPorts.flush(this);
        }
    }

    static final class Head extends Module implements EntityBlock {
        final Plan plan;
        private final List<Plan> layouts;
        Head(Plan plan,boolean ice) { this(plan,ice?6:plan.tier); }
        Head(Plan plan,int tier) {
            super(plan.id,tier);
            this.plan=plan;
            layouts=LAYOUTS.get(plan.id);
        }

        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            super.onRemove(state,level,pos,next,moving);
            if (!level.isClientSide && !next.is(this) && tier>=3 && !ice)
                FactoryPorts.refreshWires(level,pos,state.getValue(Machines.FACING));
        }

        private Component displayHint() {
            return Component.translatable("factory.miststar.display",getName(),Machines.item(plan.core(plan.tier)).getDescription());
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Anchor(pos,state); }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            if (level.isClientSide || ice || tier<plan.tier || type!=TYPE.get()) return null;
            return (world,pos,block,entity)->FactoryPorts.tick((Anchor)entity);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            var pos=ctx.getClickedPos();
            for (var face:Direction.Plane.HORIZONTAL) {
                var core=loaded(ctx.getLevel(),pos.relative(face.getClockWise()));
                if (plan.accepts(core,tier) && core.getValue(Machines.FACING)==face)
                    return defaultBlockState().setValue(Machines.FACING,face);
            }
            return super.getStateForPlacement(ctx);
        }

        @Override protected BlockState updateShape(BlockState state,Direction side,BlockState other,
                                                   LevelAccessor level,BlockPos pos,BlockPos neighbor) {
            if (plan.accepts(other,tier) && other.getValue(Machines.FACING).getClockWise()==side)
                return state.setValue(Machines.FACING,other.getValue(Machines.FACING));
            return state;
        }

        private void explain(ServerPlayer player,BlockPos anchor,Direction face) {
            var level=player.serverLevel();
            var origin=anchor.relative(face.getClockWise());
            var core=loaded(level,origin);
            if (plan.accepts(core,!ice) && core.getValue(Machines.FACING)==face) {
                indicate(player,anchor,Factories.id(part,((Machines.Housing)core.getBlock()).tier));
                return;
            }
            if (!plan.accepts(core,tier) || core.getValue(Machines.FACING)!=face) {
                indicate(player,origin,plan.core(tier));
                return;
            }
            var chosen=formed(level,origin,face,this);
            if (chosen!=null) {
                if (tier<chosen.tier) {
                    player.displayClientMessage(displayHint(),true);
                    return;
                }
                if (!player.isSpectator()) Wildlife.award(player,ice?"line_ice":"line_ready");
                if (ice) player.displayClientMessage(Component.translatable("factory.miststar.sculpture",getName()),true);
                else {
                    var upgrades=chosen.evaluate(tier,chosen.modules(level,origin,face));
                    var line=upgrades.line();
                    var message=chosen.power()?Component.translatable("factory.miststar.power_ready",getName(),
                            PowerStation.production(line,chosen.kind,tier),line.saving+line.recovery)
                            :line.readout("factory.miststar.ready",getName());
                    player.displayClientMessage(message,true);
                    // 插件可能先于主体安装，复查时保留快捷栏的整机读数
                    for (int i=0;i<chosen.sockets.size();i++) {
                        var warning=upgrades.warning(i);
                        if (warning!=null) player.displayClientMessage(warning,false);
                    }
                }
                return;
            }
            // 两种摆法都没接通时，优先指出与现有底座最接近的摆法所缺的第一件
            int best=-1;
            var pos=new BlockPos.MutableBlockPos();
            for (var candidate:PLANS) if (candidate.id.equals(part)) {
                var issue=candidate.problem(level,origin,face,tier,pos);
                int progress=candidate.members.indexOf(issue);
                if (progress<0) progress=candidate.members.size();
                if (progress>best) {
                    best=progress;
                    chosen=candidate;
                }
            }
            var issue=chosen.problem(level,origin,face,tier,pos);
            if (OPTIONS.contains(issue.part))
                indicate(player,pos,Component.translatable("factory.miststar.module_conflict",pos.getX(),pos.getY(),pos.getZ()));
            else indicate(player,pos,issue.part.isEmpty()?"":Factories.id(issue.part,tier));
        }

        private void indicate(ServerPlayer player,BlockPos pos,String item) {
            int x=pos.getX(),y=pos.getY(),z=pos.getZ();
            indicate(player,pos,item.isEmpty()?Component.translatable("factory.miststar.separate",x,y,z)
                    :Component.translatable("factory.miststar.missing",Machines.item(item).getDescription(),x,y,z));
        }

        private void indicate(ServerPlayer player,BlockPos pos,Component text) {
            var world=player.serverLevel();
            int x=pos.getX(),y=pos.getY(),z=pos.getZ();
            player.displayClientMessage(text,true);
            for (int i=0;i<8;i++) world.sendParticles(player,ParticleTypes.END_ROD,false,
                    x+.03+.94*(i&1),y+.03+.94*(i>>1&1),z+.03+.94*(i>>2),1,0,0,0,0);
        }
    }
}
