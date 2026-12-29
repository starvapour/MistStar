package cn.miststar;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** 同页切换整机物品模型，保留静止方块模型中省去的曲柄和传动件。 */
final class PdaMachinePreview {
    private static final int WHITE=0xffeaf2f1, DIM=0xffaac2c9;
    private static final int PLANS=180,PLAN_END=290;
    private static final java.util.Map<String,String> DRAWINGS=drawings();
    private static final class Bundles {
        static final java.util.List<ItemStack> SAMPLES=java.util.stream.IntStream.range(0,7)
                .mapToObj(BundleParts::example).toList();
    }

    static ItemStack sample(String page,int tier) {
        return page.equals("machine_bundle_pipe")?Bundles.SAMPLES.get(tier):
                MachineGuide.item(MachineGuide.models(page).get(tier)).getDefaultInstance();
    }

    // 专件直接定位到对应装配图，主机则列出整类机型能带动的产线
    private static java.util.Map<String,String> drawings() {
        var result=new java.util.HashMap<String,String>();
        for (var plan:Factories.PLANS) {
            result.put("factory_"+plan.id(),plan.id());
            result.put("machine_"+plan.kind(),plan.kind());
        }
        return java.util.Map.copyOf(result);
    }

    static String plan(String page) { return DRAWINGS.getOrDefault(page,""); }
    // 通用构件从一套适用的装配图打开，玩家可在图内切换对应的仓储结构。
    static Storage.Kind storagePlan(String page) {
        return switch (page) {
            case "storage_power" -> Storage.Kind.POWER;
            case "storage_liquid","storage_port" -> Storage.Kind.LIQUID;
            case "storage_gas" -> Storage.Kind.GAS;
            case "storage_item","storage_shell" -> Storage.Kind.ITEM;
            default -> null;
        };
    }
    private static boolean hasPlans(String page) {
        return MachineGuide.serverPlan(page) || storagePlan(page)!=null || !plan(page).isEmpty();
    }
    private float yaw,pitch,zoom;

    PdaMachinePreview() { reset(); }

    void reset() {
        yaw=31;
        pitch=25;
        zoom=1;
    }

    void drag(double dx,double dy) {
        yaw+=dx*1.6f;
        pitch=Math.clamp(pitch+(float)dy*1.4f,-88f,88f);
    }

    void zoom(double dy) {
        zoom=Math.clamp(zoom*(float)Math.pow(1.15,dy),.55f,2.6f);
    }

    static boolean tank(String page) {
        return page.equals(PhaseTank.GAS) || page.equals(PhaseTank.LIQUID);
    }

    static boolean visible(String page,boolean pinned) {
        return MachineGuide.AGES.contains(page) || MachineGuide.machine(page) && pinned==tank(page);
    }

    static boolean structure(String page,double x,double y) {
        return x>=PLANS && x<PLAN_END && y>=168 && y<185 && hasPlans(page);
    }

    private static final int ROW=149;
    private static int start(int count) { return 235-9*count; }

    static boolean viewport(String page,double x,double y) {
        return x>=172 && x<298 && y>=75 && y<(MachineGuide.AGES.contains(page)?181:ROW-2);
    }

    static int partAt(String page,double x,double y) {
        int count=MachineGuide.models(page).size(),x0=start(count);
        if (x<x0 || x>=x0+18*count || y<ROW || y>=ROW+18) return -1;
        return (int)(x-x0)/18;
    }

    private static void caption(GuiGraphics g,Font font,Component label,int centerY,int color) {
        caption(g,font,label,172,298,centerY,color);
    }

    private static void caption(GuiGraphics g,Font font,Component label,int x,int end,int centerY,int color) {
        float size=Math.min(1f,(end-x-6f)/Math.max(1,font.width(label)));
        var pose=g.pose();
        pose.pushPose();
        pose.translate((x+end)*.5,centerY-4*size,0);
        pose.scale(size,size,1);
        g.drawCenteredString(font,label,0,0,color);
        pose.popPose();
    }

    // 模型与工作台配方共享同一排型号，切换视图不重置已选机型
    static void controls(GuiGraphics g,Font font,String page,int part,boolean pinned,int mx,int my,int accent,PdaIcons areas) {
        var variants=MachineGuide.models(page);
        int hover=partAt(page,mx,my);
        int first=start(variants.size());
        boolean model=visible(page,pinned);
        var label=MachineGuide.item(variants.get(hover<0?part:hover)).getDescription();
        caption(g,font,label,model?67:62,hover<0?DIM:WHITE);
        for (int i=0;i<variants.size();i++) {
            int x=first+i*18;
            g.fill(x,ROW,x+18,ROW+18,i==hover?WHITE:i==part?accent:0xff294757);
            g.fill(x+1,ROW+1,x+17,ROW+17,i==part?0xff234858:0xff081923);
            areas.draw(g,sample(page,i),x+1,ROW+1);
        }
        if (hasPlans(page)) {
            boolean hoverPlan=structure(page,mx,my);
            g.fill(PLANS,168,PLAN_END,185,hoverPlan?0xff346581:0xff204259);
            caption(g,font,Component.translatable("pda.miststar.multiblock"),PLANS,PLAN_END,176,hoverPlan?WHITE:0xffa1e1ff);
        } else caption(g,font,Component.translatable("pda.miststar.repeat_variant"),176,DIM);
    }

    void draw(GuiGraphics g,String page,int part,int left,int top,PdaIcons areas) {
        var mc=Minecraft.getInstance();
        var variants=MachineGuide.models(page);
        int count=variants.size();
        int age=MachineGuide.AGES.indexOf(page);
        boolean fixed=age>=0;
        var sample=fixed?sample("machine_mill",age):sample(page,Math.clamp(part,0,count-1));
        int bottom=fixed?181:ROW-2;
        g.fill(172,59,298,bottom,0xff081923);
        if (fixed) caption(g,mc.font,sample.getHoverName(),67,DIM);
        g.enableScissor(left+172,top+75,left+298,top+bottom);
        int radius=(int)Math.ceil((bottom-75)*.44f*zoom);
        areas.clip(left+172,top+75,left+298,top+bottom);
        areas.mark(g,sample,235-radius,(75+bottom)/2-radius,radius*2,radius*2);
        areas.unclip();
        var pose=g.pose();
        pose.pushPose();
        pose.translate(235,(75+bottom)*.5,70);
        float size=(bottom-75)*.56f*zoom;
        pose.scale(size,-size,size);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        mc.getItemRenderer().renderStatic(sample,ItemDisplayContext.NONE,LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,pose,g.bufferSource(),mc.level,0);
        pose.popPose();
        g.flush();
        g.disableScissor();
    }
}
