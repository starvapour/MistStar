package cn.miststar;

import java.util.ArrayList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.ItemStack;

// 和图标一起记录当帧实际物品、缩放与裁剪区域，不从词条反推物品或轮播进度。
final class PdaIcons {
    record Hit(ItemStack stack,Rect2i area) {}
    private final ArrayList<Hit> hits=new ArrayList<>();
    private int left,top,right,bottom;
    static boolean enabled;

    void begin() {
        hits.clear();
        unclip();
    }

    void clip(int x,int y,int x2,int y2) {
        left=x;
        top=y;
        right=x2;
        bottom=y2;
    }
    void unclip() { clip(0,0,Integer.MAX_VALUE,Integer.MAX_VALUE); }

    void draw(GuiGraphics g,ItemStack stack,int x,int y) {
        g.renderItem(stack,x,y);
        mark(g,stack,x,y,16,16);
    }

    void mark(GuiGraphics g,ItemStack stack,int x,int y,int width,int height) {
        if (!enabled) return;
        // 二维布局只用平移和缩放。立体预览在旋转之前传入裁切后的屏幕矩形。
        var pose=g.pose().last().pose();
        int x1=Math.max(left,(int)Math.floor(pose.m30()+x*pose.m00()));
        int y1=Math.max(top,(int)Math.floor(pose.m31()+y*pose.m11()));
        int x2=Math.min(right,(int)Math.ceil(pose.m30()+(x+width)*pose.m00()));
        int y2=Math.min(bottom,(int)Math.ceil(pose.m31()+(y+height)*pose.m11()));
        if (x2>x1 && y2>y1) hits.add(new Hit(stack,new Rect2i(x1,y1,x2-x1,y2-y1)));
    }

    Hit at(double x,double y) {
        for (int i=hits.size()-1;i>=0;i--) {
            var hit=hits.get(i);
            if (hit.area.contains((int)Math.floor(x),(int)Math.floor(y)))
                return hit.stack.isEmpty()?null:hit;
        }
        return null;
    }
}
