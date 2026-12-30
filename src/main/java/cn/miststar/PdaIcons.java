package cn.miststar;

import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

// 和图标一起记录当帧实际物品、缩放与裁剪区域，不从词条反推物品或轮播进度。
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class PdaIcons {
    // 仅预热本包的小图，保留独立采样、资源包优先级与原版重载流程。
    @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new SimplePreparableReloadListener<ArrayList<ResourceLocation>>() {
            @Override protected ArrayList<ResourceLocation> prepare(ResourceManager resources,ProfilerFiller profiler) {
                var icons=new ArrayList<ResourceLocation>();
                for (var e:resources.listResources("textures/gui",id->id.getNamespace().equals("miststar")
                        && id.getPath().endsWith(".png") && id.getPath().lastIndexOf('/')=="textures/gui".length()).entrySet()) {
                    if (e.getValue().sourcePackId().equals("mod/miststar")) icons.add(e.getKey());
                }
                return icons;
            }

            @Override protected void apply(ArrayList<ResourceLocation> icons,ResourceManager resources,ProfilerFiller profiler) {
                PdaScreen.SearchCache.clear();
                var mc=Minecraft.getInstance();
                if (mc.level!=null) return;
                var textures=mc.getTextureManager();
                for (var id:icons) textures.getTexture(id);
            }
        });
    }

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
