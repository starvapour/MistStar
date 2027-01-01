package cn.miststar;

import java.util.Optional;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.gui.handlers.IScreenHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import net.minecraft.client.gui.screens.Screen;

// 只由 JEI 插件调用。按键、改键和返回路径全部使用 JEI 自身的屏幕处理。
final class PdaJei {
    private PdaJei() {}

    private record Bounds(Class<? extends Screen> screenClass,int screenWidth,int screenHeight) implements IGuiProperties {
        @Override public int guiLeft() { return 0; }
        @Override public int guiTop() { return 0; }
        @Override public int guiXSize() { return screenWidth; }
        @Override public int guiYSize() { return screenHeight; }
    }

    private interface Lookup<T> { PdaIcons.Hit find(T screen,double x,double y); }

    static void register(IGuiHandlerRegistration registration) {
        PdaIcons.enabled=true;
        // 仓库使用容器处理器，保留 JEI 侧栏、原版背包格和仓库搜索框的键盘焦点。
        registration.addGuiContainerHandler(StorageScreen.class,new IGuiContainerHandler<StorageScreen>() {
            @Override public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
                    IClickableIngredientFactory factory,StorageScreen screen,double x,double y) {
                var hit=screen.ingredientAt(x,y);
                if (hit==null) return Optional.empty();
                return factory.createBuilder(hit.stack().copy()).buildWithArea(hit.area());
            }
        });
        register(registration,PdaScreen.class,PdaScreen::ingredientAt);
        register(registration,FactoryPlansScreen.class,(s,x,y)->s.ingredients.at(x,y));
        register(registration,StoragePlanScreen.class,(s,x,y)->s.ingredients.at(x,y));
        register(registration,ServerPlanScreen.class,(s,x,y)->s.ingredients.at(x,y));
        register(registration,ExpeditionPlanScreen.class,(s,x,y)->s.ingredients.at(x,y));
    }

    private static <T extends Screen> void register(IGuiHandlerRegistration registration,Class<T> type,Lookup<T> lookup) {
        registration.addGuiScreenHandler(type,new IScreenHandler<T>() {
            @Override public IGuiProperties apply(T screen) {
                // 整页保留给图鉴及装配图，避免物品侧栏覆盖缩放后的节点和文字。
                return screen.width<=1 || screen.height<=1?null:new Bounds(type,screen.width,screen.height);
            }

            @Override public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
                    IClickableIngredientFactory factory,T screen,double x,double y) {
                var hit=lookup.find(screen,x,y);
                if (hit==null) return Optional.empty();
                return factory.createBuilder(hit.stack().copy()).buildWithArea(hit.area());
            }
        });
    }
}
