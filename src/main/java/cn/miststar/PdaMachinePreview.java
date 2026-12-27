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
        return MachineGuide.AGES.contains(page) || MachineGuide.machine(page) && (pinned || !tank(page));
    }

    static boolean toggle(String page,double x,double y) {
        return tank(page) && x>=172 && x<298 && y>=168 && y<185;
    }

    private static int row(String page) { return tank(page)?144:162; }
    private static int start(int count) { return 235-9*count; }

    static boolean viewport(String page,double x,double y) {
        return x>=172 && x<298 && y>=75 && y<row(page)-1;
    }

    static int partAt(String page,double x,double y) {
        int count=MachineGuide.models(page).size(),x0=start(count);
        if (x<x0 || x>=x0+18*count || y<row(page) || y>=row(page)+18) return -1;
        return (int)(x-x0)/18;
    }

    private static void caption(GuiGraphics g,Font font,Component label,int centerY,int color) {
        float size=Math.min(1f,120f/Math.max(1,font.width(label)));
        var pose=g.pose();
        pose.pushPose();
        pose.translate(235,centerY-4*size,0);
        pose.scale(size,size,1);
        g.drawCenteredString(font,label,0,0,color);
        pose.popPose();
    }

    static void tankButton(GuiGraphics g,Font font,String page,boolean pinned,int x,int y,int accent) {
        boolean hot=toggle(page,x,y);
        g.fill(172,168,298,185,hot?0xff28616c:0xff164248);
        caption(g,font,Component.translatable(pinned?"pda.miststar.wood_tank_recipe":"pda.miststar.machine_models"),176,hot?WHITE:accent);
    }

    void draw(GuiGraphics g,String page,int part,int left,int top,int mx,int my,int accent) {
        var mc=Minecraft.getInstance();
        var variants=MachineGuide.models(page);
        int count=variants.size();
        int age=MachineGuide.AGES.indexOf(page);
        boolean fixed=age>=0;
        String id=fixed?MachineGuide.models("machine_mill").get(age):variants.get(Math.clamp(part,0,count-1));
        var sample=new ItemStack(MachineGuide.item(id));
        int first=start(count),row=row(page),bottom=fixed?181:row-2;
        int hover=partAt(page,mx,my);
        g.fill(172,59,298,bottom,0xff081923);
        var label=hover<0?sample.getHoverName():MachineGuide.item(variants.get(hover)).getDescription();
        caption(g,mc.font,label,67,hover<0?DIM:WHITE);
        g.enableScissor(left+172,top+75,left+298,top+bottom);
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
        for (int i=0;i<count;i++) {
            int x=first+i*18;
            g.fill(x,row,x+18,row+18,i==hover?WHITE:i==part?accent:0xff294757);
            g.fill(x+1,row+1,x+17,row+17,i==part?0xff234858:0xff081923);
            g.renderItem(MachineGuide.item(variants.get(i)).getDefaultInstance(),x+1,row+1);
        }
    }
}
