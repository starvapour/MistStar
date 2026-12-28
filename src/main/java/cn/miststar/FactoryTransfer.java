package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.fluids.FluidStack;

// 滑台只读客户端已同步的本批样品和相位。坐标以工艺专件为原点，每格 32 单位
final class FactoryTransfer {
    private static final Map<Factories.Plan,Stop[]> ROUTES=new IdentityHashMap<>();
    private static final Map<MachineEntity,Handoff> TRANSFERS=new WeakHashMap<>();
    private static final int CORE=-10;
    private static final RenderType FRAME=RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS);
    private static final Block DARK=Blocks.POLISHED_BLACKSTONE,RAIL=Blocks.IRON_BLOCK,CLAMP=Blocks.CUT_COPPER;

    private FactoryTransfer() {}

    private record Deck(int height,String part) {}

    private record Stop(int x,int z,Deck deck,boolean socket) {
        float u() { return x*32+16; }
        float v() { return 16-z*32; }
        BlockPos column(BlockPos anchor,Direction front) {
            return anchor.relative(front.getCounterClockWise(),x).relative(front.getOpposite(),z);
        }
    }

    // 十位是向右的距离，个位是向后的距离。经必需模块的正交相邻接缝送入，再回到机头
    private static Stop[] route(Factories.Plan plan) {
        int[] path=switch (plan.id()) {
            case "wash" -> plan.members().getLast().z()==0
                    ?new int[]{CORE,0,10,20,10,0}:new int[]{CORE,0,10,0,1,0};
            case "etch" -> new int[]{CORE,0,1,2,1,0};
            case "lathe" -> new int[]{CORE,0,10,20,10,0};
            case "flotation" -> plan.members().stream().anyMatch(c->c.x()==4)
                    ?new int[]{CORE,0,10,20,30,31,21,11,10,0}
                    :new int[]{CORE,0,10,20,21,11,12,11,1,0};
            case "vacuum" -> new int[]{CORE,0,10,20,21,22,12,2,1,0};
            case "optics" -> new int[]{CORE,0,10,20,30,31,21,11,10,0};
            case "fraction" -> new int[]{CORE,0,10,11,12,22,32,31,30,20,10,0};
            case "cryo" -> new int[]{CORE,0,10,20,21,11,12,13,12,11,1,0};
            case "resonance" -> new int[]{CORE,0,10,20,30,31,32,22,23,13,3,2,1,0};
            default -> new int[0];
        };
        var stops=new Stop[path.length];
        for (int i=0;i<path.length;i++) {
            int x=path[i]/10,z=path[i]%10;
            Deck deck=path[i]==CORE?new Deck(1,"core"):null;
            boolean socket=false;
            for (var c:plan.members()) if (c.x()==x+1 && c.z()==z && (deck==null || c.y()>=deck.height))
                deck=new Deck(c.y()+1,c.part());
            for (var s:plan.sockets()) if (s.x()==x+1 && s.z()==z) socket=true;
            if (deck==null) return new Stop[0];
            stops[i]=new Stop(x,z,deck,socket);
        }
        return stops;
    }

    private static Deck deck(Level level,BlockPos pos,Stop stop) {
        if (!stop.socket) return stop.deck;
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk==null) return null;
        if (chunk.getBlockState(pos.above()).getBlock() instanceof Factories.Module m && !m.ice)
            return switch (m.part) {
                case "drive","catch","return" -> new Deck(2,m.part);
                default -> null;
            };
        return stop.deck;
    }

    private static boolean clearance(Level level,BlockPos pos,int low,int high) {
        if (level.isOutsideBuildHeight(pos.above(high))) return false;
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk==null) return false;
        for (int y=low;y<=high;y++) if (!chunk.getBlockState(pos.above(y)).isAir()) return false;
        return true;
    }

    private static float ease(float t) {
        t=Mth.clamp(t,0,1);
        return t*t*(3-2*t);
    }

    private static final class Handoff {
        private int serial=-1;
        private float feed,returned;

        float position(MachineDisplay display,boolean delivery,float partial) {
            if (serial!=display.serial()) {
                serial=display.serial();
                feed=returned=0;
            }
            float progress=display.progress(partial);
            if (delivery) {
                // 这一趟回收期间，新工单已经可以在核心内进料。交接后才从核心推出新料
                feed=progress;
                returned=Math.max(returned,1-display.flash(partial));
                return returned;
            }
            // 已交接的滑台不再为同一次产出重新发车。取消后从头开工也须重置进料点
            returned=1;
            if (progress<feed) feed=0;
            return (progress-feed)/(1-feed);
        }
    }

    static void draw(Factories.Anchor anchor,Factories.Plan plan,MachineEntity machine,Direction front,float partial,
                     PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var display=machine.display;
        boolean finished=display.finished(partial) && plan.id().equals(display.lastLineId());
        if (!finished && (!display.working() || !plan.id().equals(display.lineId()))) return;
        float progress=TRANSFERS.computeIfAbsent(machine,m->new Handoff()).position(display,finished,partial);
        if (finished && progress>=1) return;
        // 一刻一批的工单只有完成回执，在这一刻的前后半段分别提交原料和成品
        boolean instant=finished && display.instant();
        boolean returnTrip=finished && (!instant || progress>=.5f);
        if (instant) progress=progress*2-(returnTrip?1:0);
        var item=returnTrip?display.product():instant?display.lastFirst():display.first();
        var second=returnTrip?ItemStack.EMPTY:instant?display.lastSecond():display.second();
        var liquid=returnTrip?display.outputFluid():instant?display.lastInputFluid():display.workFluid();
        if (item.isEmpty() && second.isEmpty() && liquid.isEmpty()) return;
        var level=anchor.getLevel();
        var stops=ROUTES.computeIfAbsent(plan,FactoryTransfer::route);
        if (level==null || stops.length<2) return;
        float step=returnTrip?progress:Mth.clamp(progress,0,.99999f)*(stops.length-1);
        int index=returnTrip?0:(int)step;
        var a=stops[returnTrip?1:index];
        var b=stops[returnTrip?0:index+1];
        var from=a.column(anchor.getBlockPos(),front);
        var to=b.column(anchor.getBlockPos(),front);
        var left=deck(level,from,a);
        var right=deck(level,to,b);
        if (left==null || right==null) return;
        int ah=left.height,bh=right.height,highest=Math.max(ah,bh);
        if (!clearance(level,from,ah,highest) || !clearance(level,to,bh,highest)) return;
        // 先在本柱提升，跨过相邻边界后才下降，避免沿斜线穿过高出的管桥与插件
        float t=step-index;
        float lift=bh>ah?.38f:0,lower=bh<ah?.38f:0;
        float advance=ease((t-lift)/(1-lift-lower));
        float x=Mth.lerp(advance,a.u(),b.u()),z=Mth.lerp(advance,a.v(),b.v());
        float y=32*(lift>0?Mth.lerp(ease(t/lift),ah,bh)
                :lower>0?Mth.lerp(ease((t-1+lower)/lower),ah,bh):highest);
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        pose.translate(-.5,0,-.5);
        pose.scale(1/32f,1/32f,1/32f);
        var tray=new Tray(pose,buffers,light,overlay);
        tray.bridge(a,b,x,y,z,advance,left,right);
        pose.translate(x,y+2,z);
        tray.carrier(returnTrip);
        float press=(float)Math.sin(Math.PI*t);
        boolean wet=!liquid.isEmpty();
        boolean pair=!second.isEmpty();
        float size=pair?7:10;
        // 机头啮合与末端收口都由工单进度控制。浸洗工序使用本批实际介质
        float reveal=returnTrip?1-ease((progress-.82f)/.18f):ease(progress*15)*(1-ease((progress-.955f)/.045f));
        if (wet) {
            float fill=returnTrip?reveal:reveal*(.55f+.42f*press);
            MachineMaterials.fluid(liquid,fill,pose,buffers,light,overlay,-8,1, -5,16,3,10);
        }
        float height=wet?2.8f-press*1.6f:1.1f;
        float spacing=pair?4.4f-.4f*press:0;
        tray.sample(item,front,-spacing,height,size*reveal,progress,plan.id());
        if (pair) tray.sample(second,front,spacing,height,7*reveal,1-progress,plan.id());
        pose.popPose();
    }

    private record Tray(PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        void box(Block block,float x,float y,float z,float X,float Y,float Z) {
            if (X-x<.01f || Y-y<.01f || Z-z<.01f) return;
            pose.pushPose();
            pose.translate(x,y,z);
            pose.scale(X-x,Y-y,Z-z);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block.defaultBlockState(),pose,buffers,
                    light,overlay,ModelData.EMPTY,FRAME);
            pose.popPose();
        }

        void bridge(Stop a,Stop b,float x,float y,float z,float advance,Deck left,Deck right) {
            // 两侧伸缩导轨跟随滑台拉出，从中点开始收回送出端，肩座留在机顶
            boolean alongX=a.x!=b.x;
            float tail=ease(advance*2-1),tip=ease(advance*2);
            float u=Mth.lerp(tail,a.u(),b.u()),v=Mth.lerp(tail,a.v(),b.v());
            float U=Mth.lerp(tip,a.u(),b.u()),V=Mth.lerp(tip,a.v(),b.v());
            support(a,left,y,1-ease((advance-.5f)*4));
            support(b,right,y,ease((advance-.25f)*4));
            for (int sign=-1;sign<=1;sign+=2) {
                float dx=alongX?0:3*sign,dz=alongX?3*sign:0;
                box(RAIL,Math.min(u,U)+dx-1,y+1,Math.min(v,V)+dz-1,
                        Math.max(u,U)+dx+1,y+2,Math.max(v,V)+dz+1);
            }
            box(CLAMP,x-2,y+1.25f,z-2,x+2,y+2,z+2);
        }

        void support(Stop stop,Deck deck,float y,float amount) {
            if (amount<=0) return;
            float x=stop.u(),z=stop.v(),base=deck.height*32;
            // 机头中央常有转轴，横担落在两侧轴承或背板。插件支脚按实际顶板高度补足
            switch (deck.part) {
                case "wash","etch" -> {
                    box(DARK,x-3,base,z-13,x+3,base+amount,z+4);
                    box(RAIL,x-2,base-(deck.part.equals("wash")?6:3)*amount,z-13,x+2,base,z-10);
                }
                case "lathe","optics","catch" -> {
                    box(DARK,x-13,base,z-3,x+13,base+amount,z+3);
                    int drop=deck.part.equals("lathe")?6:deck.part.equals("optics")?5:7;
                    float offset=deck.part.equals("catch")?12:11;
                    for (int sign=-1;sign<=1;sign+=2) {
                        float leg=x+sign*offset;
                        box(RAIL,leg-1,base-drop*amount,z-2,leg+1,base,z+2);
                    }
                }
                case "fraction","resonance","cryo" ->
                    box(DARK,x-9,base-(deck.part.equals("cryo")?amount:0),z-3,x+9,base+amount,z+3);
                case "bed" -> box(DARK,x-7,base,z-7,x+7,base+amount,z+7);
                case "core" -> box(DARK,x-8,base,z-4,x+8,base+amount,z+4);
                default -> {
                    int drop=switch (deck.part) {case "coil" -> 4; case "drive" -> 11; case "return" -> 1; default -> 0;};
                    box(DARK,x-4,base,z-4,x+4,base+amount,z+4);
                    if (drop>0) box(RAIL,x-2,base-drop*amount,z-2,x+2,base,z+2);
                }
            }
            box(RAIL,x-2,base+amount,z-2,x+2,base+amount*(y-base+1),z+2);
        }

        void carrier(boolean done) {
            box(DARK,-10,0,-6,10,1,6);
            for (int i=-1;i<=1;i+=2) {
                float x=9*i,z=5.5f*i;
                box(RAIL,x-1,1,-6,x+1,3,6);
                box(CLAMP,-8,1,z-.5f,8,2,z+.5f);
                box(done?Blocks.GOLD_BLOCK:Blocks.OXIDIZED_COPPER,-3,1,z-.55f,3,2.4f,z+.55f);
            }
        }

        void sample(ItemStack stack,Direction front,float x,float y,float size,float phase,String kind) {
            if (stack.isEmpty() || size<.1f) return;
            var mc=Minecraft.getInstance();
            var items=mc.getItemRenderer();
            var model=items.getModel(stack,mc.level,null,0);
            pose.pushPose();
            pose.translate(x,y,0);
            if (stack.getItem() instanceof BlockItem || model.isGui3d()) {
                int revolutions=switch (kind) {
                    case "fraction","lathe","optics" -> 3;
                    case "cryo","etch" -> 0;
                    default -> 1;
                };
                pose.mulPose(Axis.YP.rotationDegrees(phase*360*revolutions));
                // 旋转时保留方块对角线所需的宽度，双料也不擦过左右挡板
                MachineMaterials.item(stack,pose,buffers,light,overlay,0,0,0,size*(revolutions==0?.96f:.7f));
            } else {
                pose.translate(0,size*.48f,0);
                pose.mulPose(Axis.YP.rotationDegrees(front.toYRot()));
                pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                if (kind.equals("lathe") || kind.equals("optics"))
                    pose.mulPose(Axis.ZP.rotationDegrees(phase*720));
                pose.scale(size,size,size);
                items.render(stack,ItemDisplayContext.NONE,false,pose,buffers,light,overlay,model);
            }
            pose.popPose();
        }
    }
}
