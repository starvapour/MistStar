package cn.miststar;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class AccessoryScreen extends EffectRenderingInventoryScreen<AccessoryMenu> implements RecipeUpdateListener {
    private static final Component TITLE=Component.translatable("menu.miststar.accessories");
    private static final Component BACK=Component.translatable("accessories.miststar.back_to_inventory");
    private static final Component CRAFT=Component.translatable("container.crafting");
    private static final Component SHOW=Component.translatable("accessories.miststar.show");
    private static final Component HIDE=Component.translatable("accessories.miststar.hide");
    private static final int FIRST=AccessoryMenu.FIRST, SIDE=51, SIDE_HEIGHT=122;
    private static KeyMapping open;
    private final RecipeBookComponent book=new RecipeBookComponent();
    private final Eye[] eyes=new Eye[AccessoryMenu.COUNT];
    private ImageButton recipes;
    private IconButton back;
    private boolean narrow,buttonClicked;

    @SubscribeEvent public static void setup(RegisterMenuScreensEvent event) {
        event.register(AccessoryMenu.menu(),AccessoryScreen::new);
    }

    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) {
        if (!Accessories.builtin()) return;
        open=new KeyMapping("key.miststar.accessories",GLFW.GLFW_KEY_G,"key.categories.gameplay");
        event.register(open);
    }

    private static boolean available() {
        var player=Minecraft.getInstance().player;
        return player!=null && !player.isSpectator() && Accessories.builtin() && Accessories.available(player);
    }

    private static boolean request() {
        var mc=Minecraft.getInstance();
        if (!available() || !mc.player.inventoryMenu.getCarried().isEmpty()) return false;
        if (mc.screen instanceof CreativeModeInventoryScreen creative) {
            if (!creative.isInventoryOpen() || mc.player.containerMenu!=creative.getMenu()) return false;
        } else if (mc.player.containerMenu!=mc.player.inventoryMenu) return false;
        Accessories.requestOpen();
        return true;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (open==null) return;
        while (open.consumeClick()) {
            if (Minecraft.getInstance().screen==null) request();
        }
    }

    private static boolean inventory(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen;
    }

    // 配方书和创造搜索框优先响应按键
    @SubscribeEvent public static void key(ScreenEvent.KeyPressed.Post event) {
        if (open!=null && inventory(event.getScreen())
                && open.isActiveAndMatches(InputConstants.getKey(event.getKeyCode(),event.getScanCode())) && request())
            event.setCanceled(true);
    }

    @SubscribeEvent public static void entry(ScreenEvent.Init.Post event) {
        if (open==null || !inventory(event.getScreen())) return;
        var screen=(AbstractContainerScreen<?>)event.getScreen();
        var button=new IconButton(screen instanceof CreativeModeInventoryScreen?8:10,TITLE,b->request());
        if (!open.isUnbound()) button.setTooltip(Tooltip.create(TITLE.copy().append(" [").append(open.getTranslatedKeyMessage()).append("]")));
        button.place(screen);
        event.addListener(button);
    }

    @SubscribeEvent public static void position(ScreenEvent.Render.Pre event) {
        if (open==null || !inventory(event.getScreen())) return;
        var screen=(AbstractContainerScreen<?>)event.getScreen();
        for (var child:screen.children()) if (child instanceof IconButton button) button.place(screen);
    }

    private static final class IconButton extends Button {
        private final ItemStack icon=new ItemStack(Wildlife.get(RiftRing.ID));

        IconButton(int size,Component label,OnPress action) {
            super(0,0,size,size,label,action,DEFAULT_NARRATION);
            setTooltip(Tooltip.create(label));
        }

        void place(AbstractContainerScreen<?> screen) {
            visible=available();
            if (screen instanceof CreativeModeInventoryScreen creative) {
                visible&=creative.isInventoryOpen();
                setPosition(screen.getGuiLeft()+75,screen.getGuiTop()+8);
            } else {
                visible&=screen.width>=379 || !((InventoryScreen)screen).getRecipeBookComponent().isVisible();
                setPosition(screen.getGuiLeft()+28,screen.getGuiTop()+10);
            }
            active=screen.getMenu().getCarried().isEmpty();
        }

        @Override protected void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial) {
            int x=getX(),y=getY(),size=getWidth(),r=x+size,b=y+size;
            boolean lit=active && isHoveredOrFocused();
            int edge=lit?0xffffffff:0xff141414;
            g.fill(x+1,y,r-1,b,edge);
            g.fill(x,y+1,r,b-1,edge);
            g.fill(x+1,y+1,r-1,b-1,0xff555555);
            g.fill(x+1,y+1,r-2,b-2,0xffffffff);
            g.fill(x+2,y+2,r-1,b-1,!active?0xff999999:lit?0xffa4c7e5:0xffc6c6c6);
            g.pose().pushPose();
            g.pose().translate(x+2,y+2,0);
            float scale=(size-4)/16f;
            g.pose().scale(scale,scale,1);
            g.renderItem(icon,0,0);
            g.pose().popPose();
        }
    }

    AccessoryScreen(AccessoryMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
    }

    @Override protected void init() {
        super.init();
        narrow=width<379+SIDE;
        book.init(narrow?width:width-SIDE,height,minecraft,narrow,menu);
        recipes=addRenderableWidget(new ImageButton(0,0,20,18,RecipeBookComponent.RECIPE_BUTTON_SPRITES,b->{
            book.toggleVisibility();
            buttonClicked=true;
            layout();
        }));
        back=addRenderableWidget(new IconButton(10,BACK,b->{
            if (!menu.getCarried().isEmpty()) return;
            onClose();
            minecraft.setScreen(new InventoryScreen(minecraft.player));
        }));
        for (int i=0;i<eyes.length;i++) eyes[i]=addWidget(new Eye(i));
        addWidget(book);
        layout();
    }

    private boolean covered() { return narrow && book.isVisible(); }

    // 宽屏在配方书和背包之间留出饰品栏，窄屏沿用原版整页显示配方书
    private void layout() {
        leftPos=book.isVisible() && !narrow ? SIDE+book.updateScreenPosition(width-SIDE,imageWidth)
                : Math.max(Math.min(SIDE,width-imageWidth),(width-imageWidth)/2);
        recipes.setPosition(leftPos+104,topPos+61);
        back.setPosition(leftPos+28,topPos+10);
        back.visible=recipes.visible=!covered();
        back.active=menu.getCarried().isEmpty();
        for (var eye:eyes) eye.place();
    }

    private void toggle(int i) {
        if (!menu.getCarried().isEmpty()) return;
        buttonClicked=true;
        if (menu.clickMenuButton(minecraft.player,i))
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,i);
    }

    private final class Eye extends Button {
        private final int index;

        Eye(int index) {
            super(0,0,8,8,Component.empty(),b->AccessoryScreen.this.toggle(index),DEFAULT_NARRATION);
            this.index=index;
        }

        void place() {
            var slot=menu.getSlot(FIRST+index);
            setPosition(leftPos+slot.x+12,topPos+slot.y-1);
            visible=!covered() && menu.getCarried().isEmpty();
            Component label=menu.visible(index)?HIDE:SHOW;
            if (getMessage()!=label) {
                setMessage(label);
                setTooltip(Tooltip.create(label));
            }
        }

        @Override protected void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial) {
            int x=getX()+1,y=getY()+1;
            boolean shown=menu.visible(index);
            // 保留 8 × 8 的点击范围，常态只画 6 × 6 的灰阶浮雕，避免遮住槽内物品
            int edge=isHoveredOrFocused()?0xffffffff:0xff252525;
            g.fill(x+1,y,x+5,y+6,edge);
            g.fill(x,y+1,x+6,y+5,edge);
            g.fill(x+1,y+1,x+5,y+5,shown?0xff606060:0xffb8b8b8);
            g.fill(x+1,y+1,x+4,y+4,shown?0xffffffff:0xff383838);
            g.fill(x+2,y+2,x+4,y+4,shown?0xffcecece:0xff636363);
        }
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY) {
        int l=leftPos,t=topPos;
        g.blit(INVENTORY_LOCATION,l,t,0,0,imageWidth,imageHeight);
        InventoryScreen.renderEntityInInventoryFollowsMouse(g,l+26,t+8,l+75,t+78,30,.0625f,mouseX,mouseY,minecraft.player);
        // 用原版背包四角及空格边框拼出双列小面板
        int x=l-SIDE;
        g.fill(x+4,t+4,x+46,t+SIDE_HEIGHT-4,0xffc6c6c6);
        for (int a=0;a<2;a++) for (int b=0;b<2;b++) {
            g.blit(INVENTORY_LOCATION,x+25*a,t+(SIDE_HEIGHT-4)*b,151*a,162*b,25,4);
            g.blit(INVENTORY_LOCATION,x+46*a,t+4+(SIDE_HEIGHT/2-4)*b,172*a,4,4,SIDE_HEIGHT/2-4);
        }
        var carried=menu.getCarried();
        for (int i=0;i<eyes.length;i++) {
            var slot=menu.getSlot(FIRST+i);
            int sx=l+slot.x,sy=t+slot.y;
            g.blit(INVENTORY_LOCATION,sx-1,sy-1,7,83,18,18);
            if (slot.hasItem()) continue;
            boolean accepts=!carried.isEmpty() && slot.mayPlace(carried);
            if (accepts) {
                g.fill(sx,sy,sx+16,sy+16,0xff4d7778);
                g.renderOutline(sx,sy,16,16,0xffb6ffff);
            }
            AccessoryIcons.draw(g,AccessoryMenu.type(i),sx,sy,accepts?0xffe0ffff:0xff555555);
        }
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {
        g.drawString(font,CRAFT,97,6,0x404040,false);
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        layout();
        if (covered()) {
            hoveredSlot=null;
            renderBackground(g,x,y,partial);
            book.render(g,x,y,partial);
        } else {
            super.render(g,x,y,partial);
            for (var eye:eyes) eye.render(g,x,y,partial);
            book.render(g,x,y,partial);
            book.renderGhostRecipe(g,leftPos,topPos,false,partial);
            renderTooltip(g,x,y);
            if (hoveredSlot!=null && hoveredSlot.index>=FIRST && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
                String type=AccessoryMenu.type(hoveredSlot.index-FIRST);
                g.renderTooltip(font,Component.translatable("accessories.miststar."+type),x,y);
            }
        }
        book.renderTooltip(g,leftPos,topPos,x,y);
    }

    @Override protected boolean isHovering(int x,int y,int w,int h,double mx,double my) {
        if (covered() || !super.isHovering(x,y,w,h,mx,my)) return false;
        if (x<0) for (var eye:eyes) if (eye.isMouseOver(mx,my)) return false;
        return true;
    }

    @Override protected boolean hasClickedOutside(double x,double y,int l,int t,int button) {
        if (x>=l-SIDE && x<l && y>=t && y<t+imageHeight) return false;
        return super.hasClickedOutside(x,y,l,t,button)
                && book.hasClickedOutside(x,y,l-SIDE,t,imageWidth+SIDE,imageHeight,button);
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (book.mouseClicked(x,y,button)) {
            setFocused(book);
            buttonClicked=true;
            return true;
        }
        return !covered() && super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (buttonClicked) {
            buttonClicked=false;
            return true;
        }
        return !covered() && super.mouseReleased(x,y,button);
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (book.keyPressed(key,scan,modifiers)) return true;
        if (open!=null && open.isActiveAndMatches(InputConstants.getKey(key,scan))) {
            onClose();
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }

    @Override public boolean charTyped(char ch,int modifiers) {
        return book.charTyped(ch,modifiers) || super.charTyped(ch,modifiers);
    }

    @Override protected void slotClicked(Slot slot,int index,int button,ClickType type) {
        super.slotClicked(slot,index,button,type);
        book.slotClicked(slot);
    }

    @Override protected void containerTick() { book.tick(); }
    @Override public void recipesUpdated() { book.recipesUpdated(); }
    @Override public RecipeBookComponent getRecipeBookComponent() { return book; }
}
