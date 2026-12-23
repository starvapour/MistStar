package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="miststar", value=Dist.CLIENT)
public final class WalletScreen extends AbstractContainerScreen<WalletMenu> {
    private static final ResourceLocation PANEL = Cocoon.id("textures/gui/furball_wallet.png");
    private static final ResourceLocation INVENTORY = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final int[] INK = {0xffeff6fc, 0xff77d7ff, 0xffe5a2ff, 0xffff9283};
    private final ItemStack[] coins = new ItemStack[Wallet.TYPES];
    private boolean buttonDown, draggingCoins;

    @SubscribeEvent public static void setup(RegisterMenuScreensEvent event) {
        event.register(Wallet.MENU.get(), WalletScreen::new);
    }

    private WalletScreen(WalletMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 173;
        inventoryLabelY = imageHeight - 94;
        for (int i = 0; i < coins.length; i++) coins[i] = new ItemStack(Wallet.coin(i));
    }

    private int pocket(double x, double y) {
        int rx = (int)x - leftPos - 9;
        int ry = (int)y - topPos;
        return rx >= 0 && rx < 160 && rx % 40 < 38 && ry >= 17 && ry < 61 ? rx / 40 : -1;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        int index = pocket(x, y);
        if (index >= 0 && (button == 0 || button == 1)) {
            buttonDown = true;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, WalletMenu.action(index, button == 1, hasShiftDown()));
            return true;
        }
        draggingCoins = button == 0 && menu.getCarried().isEmpty() && !hasShiftDown();
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (buttonDown) {
            buttonDown = false;
            return true;
        }
        int index = pocket(x, y);
        if (draggingCoins && index >= 0 && menu.getCarried().is(Wallet.coin(index)))
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, WalletMenu.action(index, false, false));
        draggingCoins = false;
        return super.mouseReleased(x, y, button);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int x, int y) {
        g.blit(PANEL, leftPos, topPos, 0F, 0F, imageWidth, 77, imageWidth, 77);
        g.blit(INVENTORY, leftPos, topPos + 77, 0, 126, imageWidth, 96);
        int hover = pocket(x, y);
        for (int i = 0; i < coins.length; i++) {
            int cx = leftPos + 28 + 40 * i;
            if (i == hover) g.fill(cx-17, topPos+19, cx+17, topPos+59, 0x34fff1cb);
            g.renderItem(coins[i], cx-8, topPos+22);
            int quantity = menu.balance(i);
            g.drawCenteredString(font, Integer.toString(quantity), cx, topPos+42, INK[i]);
            if (quantity > 0) {
                int width = Math.max(1, 28 * quantity / Wallet.CAPACITY);
                g.fill(cx-14, topPos+54, cx-14+width, topPos+56, INK[i]);
            }
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        var capacity = Component.translatable("menu.miststar.furball_wallet.capacity", Wallet.CAPACITY);
        int right = imageWidth - 9 - font.width(capacity);
        g.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(title, right - 12)), 9, 6, 0xfff8df);
        g.drawString(font, capacity, right, 6, 0xffdb95);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404050, false);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        int index = pocket(x, y);
        if (index >= 0 && menu.getCarried().isEmpty()) {
            g.renderTooltip(font, Component.translatable("tooltip.miststar.furball_wallet." + index,
                    menu.balance(index), Wallet.CAPACITY), x, y);
        } else renderTooltip(g, x, y);
    }
}
