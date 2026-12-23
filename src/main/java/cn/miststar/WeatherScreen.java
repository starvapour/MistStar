package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class WeatherScreen extends Screen {
    private final Screen parent;
    WeatherScreen(Screen parent) {
        super(Component.translatable("projection.miststar.weather"));
        this.parent=parent;
    }
    @Override protected void init() {
        var options=WeatherControl.options(minecraft.level);
        int cell=Math.min(118,(width-12)/3),left=(width-cell*3)/2;
        int y=height/2-((options.size()+2)/3)*11;
        for (int i=0;i<options.size();i++) {
            var option=options.get(i);
            var label=Component.translatable("weather.miststar."+option);
            if (option.equals("auto")) label.withStyle(net.minecraft.ChatFormatting.AQUA);
            addRenderableWidget(Button.builder(label,b->{
                minecraft.player.connection.sendCommand(AdminFeather.COMMAND+" weather "+option);
                minecraft.setScreen(null);
            }).bounds(left+i%3*cell+2,y+i/3*23,cell-4,20).build());
        }
        addRenderableWidget(Button.builder(net.minecraft.network.chat.CommonComponents.GUI_BACK,b->onClose())
                .bounds(width/2-45,height/2+75,90,20).build());
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        super.render(g,x,y,delta);
        var current=BiomeHud.weather(minecraft.level,minecraft.player.blockPosition());
        var info=Component.translatable("weather.miststar.now",Component.translatable("weather.miststar."+current));
        g.drawCenteredString(font,title,width/2,height/2-96,0x8fece7);
        g.drawCenteredString(font,info,width/2,height/2-79,0xe0faf9);
        var note=WeatherControl.options(minecraft.level).isEmpty()?Component.translatable("admin.miststar.weather_unavailable")
                :Component.translatable("weather.miststar.range",WeatherControl.RADIUS,WeatherControl.SECONDS);
        g.drawCenteredString(font,note,width/2,height/2+60,0xb6e6ef);
    }
}
