package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class PlayerLetterScreen extends AbstractContainerScreen<PlayerLetterMenu> {
    private MultiLineEditBox body;
    private Button send;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(Miststar.PLAYER_LETTER_MENU.get(),PlayerLetterScreen::new);
    }

    PlayerLetterScreen(PlayerLetterMenu menu,Inventory inv,Component title) {
        super(menu,inv,title);
        imageWidth=216;
        imageHeight=216;
    }

    @Override protected void init() {
        super.init();
        String draft=body==null?"":body.getValue();
        var hint=Component.translatable("mail.miststar.player.body");
        body=addRenderableWidget(new MultiLineEditBox(font,leftPos+10,topPos+24,190,53,hint,hint) {
            @Override protected void renderBackground(GuiGraphics g) {
                g.fill(getX()-1,getY()-1,getRight()+1,getBottom()+1,isFocused()?0xff57d6cb:0xff3b6073);
                g.fill(getX(),getY(),getRight(),getBottom(),0xff071721);
            }
        });
        body.setCharacterLimit(PlayerLetterMenu.LIMIT);
        body.setValue(draft);
        setInitialFocus(body);
        addRenderableWidget(new Action(leftPos+106,topPos+95,CommonComponents.GUI_CANCEL,false,
                b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0)));
        send=addRenderableWidget(new Action(leftPos+158,topPos+95,Component.translatable("mail.miststar.player.send"),true,
                b->PlayerMail.send(menu.containerId,body.getValue())));
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        send.active=!body.getValue().isBlank() || !menu.empty();
        super.render(g,mx,my,partial);
        renderTooltip(g,mx,my);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        int l=leftPos,t=topPos;
        g.fill(l,t,l+imageWidth,t+imageHeight,0xff446a7c);
        g.fillGradient(l+1,t+1,l+215,t+215,0xff132f42,0xff0b1c29);
        g.fill(l+1,t+1,l+215,t+19,0xff214356);
        g.fill(l+9,t+5,l+12,t+15,0xff6ce3ce);
        g.drawString(font,title,l+17,t+6,0xffeefafa,false);
        g.drawString(font,Component.translatable("mail.miststar.player.attachments"),l+10,t+81,0xffffcf89,false);
        g.drawString(font,playerInventoryTitle,l+28,t+120,0xffb7d0d9,false);
        for (var slot:menu.slots) {
            int x=l+slot.x,y=t+slot.y;
            g.fill(x-1,y-1,x+17,y+17,slot.index<PlayerLetterMenu.COUNT ? 0xff589b99 : 0xff355265);
            g.fill(x,y,x+16,y+16,0xff091923);
        }
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {}

    // 输入时屏蔽物品栏、丢弃和数字换位按键
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (body.isFocused() && key!=GLFW.GLFW_KEY_ESCAPE && key!=GLFW.GLFW_KEY_TAB) {
            body.keyPressed(key,scan,mods);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (body.isFocused() && !body.isMouseOver(x,y)) setFocused(null);
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (button==0 && isDragging() && getFocused()==body) return body.mouseDragged(x,y,button,dx,dy);
        return super.mouseDragged(x,y,button,dx,dy);
    }

    private final class Action extends Button {
        private final boolean primary;
        Action(int x,int y,Component label,boolean primary,OnPress action) {
            super(x,y,48,20,label,action,DEFAULT_NARRATION);
            this.primary=primary;
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY();
            boolean hot=active && isHoveredOrFocused();
            g.fill(x,y,getRight(),getBottom(),hot?0xff436679:primary && active?0xff185453:0xff213d4d);
            int ink=!active?0xff809aa4:hot?0xffffca7b:primary?0xff7cf5dc:0xffddebf2;
            g.drawCenteredString(font,getMessage(),x+24,y+6,ink);
            if (hot) g.fill(x,getBottom()-2,getRight(),getBottom(),ink);
        }
    }
}
