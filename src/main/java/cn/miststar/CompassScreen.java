package cn.miststar;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class CompassScreen extends Screen {
    private final InteractionHand hand;
    private final String selected;
    private final ResourceLocation world;
    private final List<String> keys;
    private int page;
    private static final int PAGE=18;

    private CompassScreen(InteractionHand hand,ResourceLocation world,List<String> keys,String selected) {
        super(Component.translatable("item.miststar.myriad_of_beyond"));
        this.hand=hand;
        this.world=world;
        this.keys=keys;
        this.selected=selected;
        page=Math.max(0,keys.indexOf(selected))/PAGE;
    }

    static void open(InteractionHand hand,ResourceLocation world,List<String> keys) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || !mc.level.dimension().location().equals(world)) return;
        var stack=mc.player.getItemInHand(hand);
        if (stack.is(Miststar.COMPASS.get())) mc.setScreen(new CompassScreen(hand,world,keys,BiomeCompass.data(stack).getString("biome")));
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(()->{
            var prism=ResourceLocation.fromNamespaceAndPath("miststar","prism_cut");
            for (var color:ValleyCrystal.COLORS) {
                var block=Shore.block("tianming_crystal_"+color);
                ItemProperties.register(block.asItem(),prism,(stack,world,holder,seed)->{
                    var state=block.defaultBlockState();
                    var cut=stack.get(net.minecraft.core.component.DataComponents.BLOCK_STATE);
                    if (cut!=null) state=cut.apply(state);
                    return (state.getValue(ValleyCrystal.FORM)*8+state.getValue(ValleyCrystal.SECTION))/32f;
                });
            }
            ItemProperties.register(Wildlife.get(Timewheel.LIVE),ResourceLocation.fromNamespaceAndPath("miststar","day_phase"),
                    (stack,world,holder,seed)->{
                        var level=world==null?Minecraft.getInstance().level:world;
                        return level==null?0:Timewheel.phase(level.getDayTime())/24000f;
                    });
            ItemProperties.register(Miststar.COMPASS.get(),ResourceLocation.fromNamespaceAndPath("miststar","bearing"),
                (stack,world,holder,seed)->{
                    if (holder==null) return 0;
                    int frame=BiomeCompass.dialFrame(stack,holder.level(),holder,false);
                    return frame==CompassDial.IDLE?0:(frame+1)/33f;
                });
        });
    }

    @Override protected void init() {
        int cell=Math.min(136,(width-12)/3);
        int count=Math.min(PAGE,keys.size()-page*PAGE);
        int columns=Math.min(count,3);
        int top=height/2-77+(6-(count+2)/3)*11;
        for (int i=0;i<count;i++) {
            int index=page*PAGE+i;
            String key=keys.get(index);
            var name=BiomeCompass.name(key);
            if (selected.equals(key)) name.withStyle(net.minecraft.ChatFormatting.AQUA);
            addRenderableWidget(Button.builder(name,b->{
                Survey.selectBiome(hand,world,index);
                onClose();
            }).bounds((width-columns*cell)/2+i%3*cell+2,top+i/3*23,cell-4,20).build());
        }
        if (keys.size()>PAGE) {
            for (int direction:new int[]{-1,1}) {
                var nav=Button.builder(Component.literal(direction<0?"<":">"),b->{
                    page+=direction;
                    rebuildWidgets();
                }).bounds(width/2+direction*(cell/2+20)-14,height/2+64,28,20).build();
                nav.active=page+direction>=0 && (page+direction)*PAGE<keys.size();
                addRenderableWidget(nav);
            }
        }
        var clear=Button.builder(Component.translatable("compass.miststar.clear"),b->{
            Survey.selectBiome(hand,world,BiomeCompass.CLEAR);
            onClose();
        }).bounds((width-cell)/2+2,height/2+64,cell-4,20).build();
        clear.active=!selected.isEmpty();
        addRenderableWidget(clear);
    }

    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        super.render(g,x,y,delta);
        var header=title.copy();
        if (keys.size()>PAGE) header.append("  "+(page+1)+" / "+((keys.size()+PAGE-1)/PAGE));
        g.drawCenteredString(font,header,width/2,height/2-99,0xa3f4ed);
        g.drawCenteredString(font,Component.translatable("compass.miststar.hint"),width/2,height/2+94,0xd0e6ef);
    }
}
