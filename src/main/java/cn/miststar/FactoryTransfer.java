package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.fluids.FluidStack;

// 成型机床的双轨从辅机伸向专件。坐标以核心左前下角为原点，每格 32 单位。
final class FactoryTransfer {
    private static final float FAST_HANDOFF=2f/3;
    private static final RenderType FRAME=RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS);
    private static final Block DARK=Blocks.POLISHED_BLACKSTONE,RAIL=Blocks.IRON_BLOCK,CLAMP=Blocks.CUT_COPPER;

    private FactoryTransfer() {}

    private static float ease(float t) {
        t=Mth.clamp(t,0,1);
        return t*t*(3-2*t);
    }

    private static float feed(String kind,float p) {
        // 车刀走完整根轴，排线轮反复换向。其余工单在中间的加工头下停留一段。
        return switch (kind) {
            case "lathe" -> -18+60*ease(p);
            case "optics" -> -18+34*ease(p/.30f)+26*ease((p-.70f)/.30f)
                    -8*Mth.sin(Mth.TWO_PI*p)*ease(p/.30f)*ease((1-p)/.30f);
            default -> -18+34*ease(p/.36f)+26*ease((p-.64f)/.36f);
        };
    }

    private static float clearance(String kind,float phase) {
        // 与加工头余弦行程同步。留出工装底盘、料面和压头接触间隙。
        int stroke=switch (kind) {
            case "etch","cryo","deposition" -> 4;
            case "flotation","vacuum","resonance","coating" -> 3;
            case "wash","fraction","micronizer","annealing" -> 2;
            default -> 0;
        };
        if (kind.equals("lathe")) return 8.9f;
        if (kind.equals("optics")) return 9.9f;
        return 10.9f-stroke*(.5f-.5f*Mth.cos(Mth.TWO_PI*phase));
    }

    static void draw(Factories.Anchor anchor,Factories.Plan plan,MachineEntity machine,Direction front,float partial,
                     PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var display=machine.display;
        String kind=plan.id();
        boolean done=display.finished(partial) && kind.equals(display.lastLineId());
        boolean work=display.working() && kind.equals(display.lineId());
        if (anchor.getLevel()==null || !done && !work) return;
        float out=done?1-display.flash(partial):0;
        boolean instant=done && display.instant();
        // 一刻内完成的批次仅收到成功回执，直接复用整机的这一刻动画时钟。
        float phase=instant?out:work?display.progress(partial):0;
        float progress=instant?Math.min(1,phase/FAST_HANDOFF):phase;
        float x=feed(kind,progress);
        boolean showInput=instant?out<FAST_HANDOFF:work;
        boolean showOutput=done && (instant?out>=FAST_HANDOFF:!work || x<=23);
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        pose.translate(-.5,0,-.5);
        pose.scale(1/32f,1/32f,1/32f);
        // 专件在核心右边一格，双轨轴线在模型前缘向内九单位，支承面为 Y=12。
        pose.translate(-32,12,32-9);
        var tray=new Tray(pose,buffers,light,overlay);
        if (showInput) {
            tray.draw(kind,x,phase,false,1,instant?display.lastFirst():display.first(),
                    instant?display.lastSecond():display.second(),instant?display.lastInputFluid():display.workFluid());
        }
        // 实际出料单独沿右端滑出。后续批次可同时进料，不能让上一批的回收窗口推迟下一次压合。
        if (showOutput) {
            float t=instant?(out-FAST_HANDOFF)/(1-FAST_HANDOFF):out;
            tray.draw(kind,42+8*ease(t),phase,true,1-ease((t-.82f)/.18f),
                    display.product(),ItemStack.EMPTY,display.outputFluid());
        }
        pose.popPose();
    }

    private record Tray(PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        void box(Block block,float x,float y,float z,float X,float Y,float Z) {
            pose.pushPose();
            pose.translate(x,y,z);
            pose.scale(X-x,Y-y,Z-z);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block.defaultBlockState(),pose,buffers,
                    light,overlay,ModelData.EMPTY,FRAME);
            pose.popPose();
        }

        void draw(String kind,float x,float phase,boolean product,float reveal,ItemStack a,ItemStack b,FluidStack fluid) {
            if (a.isEmpty() && b.isEmpty() && fluid.isEmpty()) return;
            pose.pushPose();
            pose.translate(x,0,0);
            box(DARK,-9,0,-6,9,1,6);
            for (int sign=-1;sign<=1;sign+=2) {
                float side=sign*8.5f;
                box(RAIL,side-.5f,1,-6,side+.5f,2.5f,6);
            }
            box(CLAMP,-8,1,-6,8,2,-5);
            box(product?Blocks.GOLD_BLOCK:Blocks.OXIDIZED_COPPER,-8,1,5,8,2,6);
            boolean wet=!fluid.isEmpty();
            boolean pair=!a.isEmpty() && !b.isEmpty();
            float level=wet?(product?reveal:.45f+.55f*Mth.sin((float)Math.PI*phase)):0;
            float y=1.05f+(wet?level*.75f:0);
            float size=(pair?7.3f:9.5f)*reveal;
            float gap=pair?3.95f:0;
            float depth=(product?9.8f:clearance(kind,phase))-(y-1);
            item(a,-gap,y,size,depth);
            item(b,gap,y,size,depth);
            if (wet) MachineMaterials.fluid(fluid,level,pose,buffers,light,overlay,-8,1,-5,16,2.25f,10);
            pose.popPose();
        }

        void item(ItemStack stack,float x,float y,float size,float room) {
            if (stack.isEmpty() || size<.05f) return;
            var mc=Minecraft.getInstance();
            boolean solid=stack.getItem() instanceof BlockItem || mc.getItemRenderer().getModel(stack,mc.level,null,0).isGui3d();
            // 矿石等保留真实方块形状，薄片斜靠托盘，压头靠近时沿竖向收紧。
            MachineMaterials.item(stack,pose,buffers,light,overlay,x,y,0,size,Math.min(size,room),
                    solid?size:Math.min(size,3.5f),size);
        }
    }
}
