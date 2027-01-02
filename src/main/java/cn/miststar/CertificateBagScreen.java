package cn.miststar;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class CertificateBagScreen extends AbstractContainerScreen<CertificateBag.Menu> {
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final String KEY="menu.miststar.angler_wallet.";
    private static final int[] X={8,114,220,8,97,8,97,148};
    private static final int[] W={104,104,72,22,22,22,22,144};
    private static final String[] SORT={"type","time","weight"};
    private ItemStack shown=ItemStack.EMPTY;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent e) {
        e.register(CertificateBag.MENU.get(),CertificateBagScreen::new);
    }

    CertificateBagScreen(CertificateBag.Menu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=300;
        imageHeight=224;
    }

    private int hit(double x,double y) {
        x-=leftPos;
        y-=topPos;
        for (int i : new int[]{0,1,2,3,4,7}) {
            int top=i<3?20:201;
            if (x>=X[i] && x<X[i]+W[i] && y>=top && y<top+16) return i;
        }
        if (x<8 || x>=292 || y<38 || y>=200) return -1;
        int row=(int)(y-38)/18;
        return menu.getSlot(row).hasItem()?row+8:-1;
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    @Override protected void renderBg(GuiGraphics g,float delta,int x,int y) {
        int hover=hit(x,y);
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        g.fill(0,0,300,224,0xff163044);
        g.fill(2,2,298,222,0xff0c1e2c);
        g.drawString(font,font.substrByWidth(title,210).getString(),9,7,0xfff1dda8,false);
        var count=menu.size.get()+"/"+CertificateBag.CAPACITY;
        g.drawString(font,count,291-font.width(count),7,0xff92e3d8,false);
        for (int i : new int[]{0,1,2,3,4,7}) {
            int top=i<3?20:201;
            boolean active=i<3 && menu.sort.get()/2==i;
            g.fill(X[i],top,X[i]+W[i],top+16,hover==i?0xff326079:active?0xff235463:0xff1a3749);
            var caption=switch(i) {
                case 3 -> Component.literal("<");
                case 4 -> Component.literal(">");
                case 7 -> Component.translatable(KEY+"store");
                default -> Component.translatable(KEY+SORT[i]).append(active?(menu.sort.get()%2==0?" ↑":" ↓"):"");
            };
            g.drawCenteredString(font,caption,X[i]+W[i]/2,top+4,active?0xffffce80:0xffd9eef2);
        }
        g.drawCenteredString(font,(menu.page.get()+1)+" / "+(menu.last()+1),63,205,0xffc2dbe0);
        for (int i=0;i<CertificateBag.ROWS;i++) {
            int top=38+i*18;
            g.fill(8,top,292,top+17,hover==8+i?0xff285469:i%2==0?0xff162f42:0xff11293a);
            var stack=menu.getSlot(i).getItem();
            if (stack.isEmpty()) continue;
            var data=CatchCertificate.data(stack);
            var name=CatchCertificate.species(data.getString("Species"));
            var weight=CatchCertificate.weight(data.getInt("Weight"));
            g.drawString(font,font.substrByWidth(name,84).getString(),28,top+5,0xffedf4fa,false);
            g.drawCenteredString(font,CLOCK.format(Instant.ofEpochMilli(data.getLong("Time"))),166,top+5,0xffa2c6db);
            g.drawString(font,weight,289-font.width(weight),top+5,0xff96e2d7,false);
        }
        g.pose().popPose();
    }

    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        super.render(g,x,y,delta);
        if (!shown.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate((width-300)/2,(height-208)/2,400);
            CatchCertificate.Page.draw(g,CatchCertificate.data(shown));
            g.pose().popPose();
        } else if (hit(x,y)>=8)
            g.renderTooltip(font,Component.translatable(KEY+(minecraft.player.getInventory().getFreeSlot()<0?"full":"view")),x,y);
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (!shown.isEmpty()) {
            shown=ItemStack.EMPTY;
            return true;
        }
        int action=hit(x,y);
        if (action>=8 && button==1) shown=menu.getSlot(action-8).getItem().copy();
        else if (action>=0 && button==0) {
            if ((action==3 || action==4) && hasShiftDown()) action+=2;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
        }
        return true;
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (shown.isEmpty() && vertical!=0)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,(vertical>0?3:4)+(hasShiftDown()?2:0));
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (!shown.isEmpty() && key==256) {
            shown=ItemStack.EMPTY;
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }
}
