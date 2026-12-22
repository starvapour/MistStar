package cn.miststar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class CityAtlasPortrait {
    private Changming actor;
    private float yaw,pitch,scale;

    CityAtlasPortrait() { reset(); }

    void reset() {
        yaw=180;
        pitch=-4;
        scale=1;
    }

    void drag(double dx,double dy) {
        yaw+=dx*2;
        pitch=Math.clamp(pitch+(float)dy,-75f,75f);
    }

    void zoom(double dy) { scale=Math.clamp(scale+(float)dy*.1f,.6f,2.4f); }

    void draw(GuiGraphics g,int left,int top) {
        var mc=Minecraft.getInstance();
        if (actor==null || actor.level()!=mc.level) {
            actor=Changming.TYPE.get().create(mc.level);
            actor.setSilent(true);
            actor.previous=actor.opened=1;
        }
        actor.tickCount=mc.player.tickCount;
        actor.yBodyRot=actor.yBodyRotO=actor.yHeadRot=actor.yHeadRotO=0;
        g.fill(178,59,297,167,0xff0a1f2e);
        g.enableScissor(left+178,top+59,left+297,top+167);
        var rotation=new Quaternionf().rotateZ((float)Math.PI).rotateX((float)Math.toRadians(pitch))
                .rotateY((float)Math.toRadians(yaw));
        // 白发向后展开五格，默认正视展示整个扇面，缩放后仍以人物为轴。
        var offset=rotation.transform(new Vector3f(0,-actor.getBbHeight()*.5f,0));
        InventoryScreen.renderEntityInInventory(g,237,115,scale*30,offset,rotation,null,actor);
        g.disableScissor();
    }
}
