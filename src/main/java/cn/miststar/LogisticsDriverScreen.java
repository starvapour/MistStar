package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class LogisticsDriverScreen extends MachinePanel<LogisticsDriverMenu> {
    static final int FILTERS=DriverFilter.SLOTS;
    private static final int FILTER_Y=101;
    private static final boolean JEI=ModList.get().isLoaded("jei");
    private final DriverFilter.Mark[] shown=new DriverFilter.Mark[FILTERS];
    private final Sample[] icons=new Sample[FILTERS];
    private ListSwitch listSwitch;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(LogisticsDriverMenu.TYPE.get(),LogisticsDriverScreen::new);
    }

    LogisticsDriverScreen(LogisticsDriverMenu menu,Inventory inv,Component title) {
        super(menu,inv,title,176,218,menu.tier,key->key==16?menu.rate():menu.value(key));
    }

    @Override protected void init() {
        super.init();
        listSwitch=addRenderableWidget(new ListSwitch(leftPos+headerX()-39,topPos+4));
    }

    private Component listName() { return LogisticsDriver.label(menu.blacklist()?"filter_deny":"filter_allow"); }

    private final class ListSwitch extends Button {
        ListSwitch(int x,int y) {
            super(x,y,36,16,listName(),button->menu.toggleFilter(),DEFAULT_NARRATION);
        }

        @Override public boolean mouseClicked(double x,double y,int button) {
            if (!super.mouseClicked(x,y,button)) return false;
            captureControl(button);
            return true;
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY();
            boolean deny=menu.blacklist();
            setMessage(listName());
            g.fill(x,y,x+36,y+16,isHoveredOrFocused()?0xffffffff:DARK);
            g.fill(x+1,y+1,x+35,y+15,deny?0xff632a24:0xff195342);
            int ink=deny?0xffff9a89:0xff92ffb6;
            for(int i=0;i<5;i++) {
                int row=deny?i:4-Math.abs(i-1);
                g.fill(x+3+i,y+5+row,x+4+i,y+7+row,ink);
                if(deny) g.fill(x+3+i,y+9-i,x+4+i,y+11-i,ink);
            }
            fit(g,getMessage(),x+21,y+4,25,0xffffffff,true);
        }
    }

    Rect2i filterArea(int index) { return new Rect2i(leftPos+8+index*18,topPos+FILTER_Y,16,16); }

    private int filterAt(double x,double y) {
        int dx=(int)Math.floor(x)-leftPos-7;
        return dx>=0 && dx<18*FILTERS && y>=topPos+FILTER_Y-1 && y<topPos+FILTER_Y+17?dx/18:-1;
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        int slot=filterAt(x,y);
        if (slot<0 || button<0 || button>2) return super.mouseClicked(x,y,button);
        captureControl(button);
        boolean empty=menu.getCarried().isEmpty();
        if (button==0 && !empty) menu.filter(slot,!hasShiftDown());
        else if (button==1 && empty && menu.mark(slot)!=null) menu.clear(slot);
        return true;
    }

    // 只在 Mek 气体没有本地对应介质时读取原生图标，纯净客户端不解析该类。
    private static final class Chemical {
        static Sample icon(Object value) {
            var gas=(mekanism.api.chemical.ChemicalStack)value;
            return new Sample(ItemStack.EMPTY,gas.getTextComponent(),gas.getChemical().getIcon(),gas.getChemicalTint());
        }
    }

    private record Sample(ItemStack stack,Component name,ResourceLocation texture,int tint) {}

    private static Sample sample(DriverFilter.Mark mark) {
        var item=mark.item();
        if (!item.isEmpty()) return new Sample(item,item.getHoverName(),null,-1);
        var fluid=mark.fluid();
        if (!fluid.isEmpty()) {
            var style=IClientFluidTypeExtensions.of(fluid.getFluid());
            var texture=style.getStillTexture(fluid);
            if (texture==null) texture=style.getFlowingTexture(fluid);
            return new Sample(ItemStack.EMPTY,fluid.getHoverName(),texture,style.getTintColor(fluid));
        }
        var chemical=mark.chemical();
        if (chemical!=null) return Chemical.icon(chemical);
        return new Sample(ItemStack.EMPTY,Component.literal(mark.id().toString()),null,-1);
    }

    private Sample icon(int slot,DriverFilter.Mark mark) {
        if (!mark.equals(shown[slot])) {
            shown[slot]=mark;
            icons[slot]=sample(mark);
        }
        return icons[slot];
    }

    private static int accent(Conduits.Kind kind) {
        return switch (kind) {
            case LIQUID -> 0xff60bfff;
            case GAS -> 0xff76f4df;
            default -> 0xffffcb73;
        };
    }

    private void filters(GuiGraphics g,int mx,int my) {
        int count=0,hover=filterAt(mx,my);
        for(int i=0;i<FILTERS;i++) {
            int x=8+18*i,y=FILTER_Y;
            var mark=menu.mark(i);
            well(g,x,y,0);
            g.fill(x,y,x+16,y+16,mark==null?0xff6c777d:0xff3f4f59);
            if (mark==null) {
                g.fill(x+5,y+7,x+11,y+9,0xff879398);
                g.fill(x+7,y+5,x+9,y+11,0xff879398);
            } else {
                count++;
                var icon=icon(i,mark);
                if (!icon.stack.isEmpty()) g.renderItem(icon.stack,x,y);
                else {
                    if (icon.texture!=null) {
                        var sprite=minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(icon.texture);
                        int c=icon.tint;
                        g.blit(x+1,y+1,0,14,14,sprite,(c>>16&255)/255f,(c>>8&255)/255f,(c&255)/255f,1);
                    } else fit(g,Component.literal("?"),x+8,y+4,14,0xffffffff,true);
                }
                badge(g,x+10,y+10,mark.kind());
            }
            if (i==hover) g.fill(x,y,x+16,y+16,210,0x55ffffff);
        }
        fit(g,LogisticsDriver.label("filter_title").append("  "+count+"/"+FILTERS),8,88,76,DARK,false);
        String state=count==0?"all":menu.blacklist()?"except":"only";
        fit(g,LogisticsDriver.label("filter_"+state),127,88,82,menu.blacklist() && count>0?0xff812c23:0xff165443,true);
    }

    // 标记格没有实际库存，角标用箱、液滴和气流分开贴图相同的样品。
    private static void badge(GuiGraphics g,int x,int y,Conduits.Kind kind) {
        int ink=accent(kind);
        g.fill(x,y,x+6,y+6,205,0xff192328);
        if (kind==Conduits.Kind.LIQUID) {
            g.fill(x+3,y+1,x+4,y+5,206,ink);
            g.fill(x+2,y+2,x+4,y+5,206,ink);
            g.fill(x+1,y+3,x+5,y+4,206,ink);
        } else if (kind==Conduits.Kind.GAS) {
            for(int i=0;i<3;i++) g.fill(x+1+(i&1),y+1+2*i,x+4+(i&1),y+2+2*i,206,ink);
        } else {
            g.fill(x+1,y+1,x+5,y+5,206,ink);
            g.fill(x+2,y+2,x+4,y+4,207,0xff754719);
        }
    }

    private Component filterTip(int i) {
        var mark=menu.mark(i);
        var tip=LogisticsDriver.label("filter_empty");
        if (mark!=null) {
            String key=switch(mark.kind()) { case GAS -> "gas"; case LIQUID -> "liquid"; default -> "item"; };
            tip=icon(i,mark).name.copy().append(" · ").append(LogisticsDriver.label("filter_"+key))
                    .withColor(accent(mark.kind())&0xffffff);
            if (minecraft.options.advancedItemTooltips) tip.append("\n").append(mark.id().toString());
        }
        ItemStack hand=menu.getCarried();
        var content=hand.isEmpty()?null:DriverFilter.content(hand);
        var help=Component.empty();
        if (hand.isEmpty()) {
            help.append(LogisticsDriver.label("filter_hint")).append("\n").append(LogisticsDriver.label("filter_container"));
            if (JEI) help.append("\n").append(LogisticsDriver.label("filter_jei"));
            if (mark!=null) help.append("\n").append(LogisticsDriver.label("filter_clear"));
        } else if (content==null) help.append(LogisticsDriver.label("filter_pick",hand.getHoverName()));
        else help.append(LogisticsDriver.label("filter_pick",sample(content).name)).append("\n")
                .append(LogisticsDriver.label("filter_pick_item",hand.getHoverName()));
        return Component.empty().append(tip).append("\n").append(help.withColor(0xc0c9d2));
    }

    @Override MachinePortState portOptions() { return MachinePortState.DRIVER; }
    @Override boolean transferAvailable(int id) { return false; }
    @Override Component portLabel(int state) {
        return state==1?LogisticsDriver.label("pipe"):super.portLabel(state);
    }
    @Override Component portHint() { return LogisticsDriver.label("automatic"); }

    Component gaugeHint(int x,int y) {
        if (x<160 || x>=160+METER_W || y<21 || y>=21+HEIGHT) return null;
        if (menu.tier==0) return LogisticsDriver.label("wear",8-menu.wear());
        if (menu.tier==1) return label("burn",menu.burnTime());
        return Component.translatable("menu.miststar.grid.stored",menu.energy(),menu.capacity()).append("\n")
                .append(Component.translatable("stats.miststar.transfer",menu.rate()));
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        Component tip=gaugeHint(mx-leftPos,my-topPos);
        int index=filterAt(mx,my);
        if (index>=0) tip=filterTip(index);
        else if (listSwitch.isMouseOver(mx,my) || isHovering(8,87,160,12,mx,my))
            tip=LogisticsDriver.label(menu.blacklist()?"filter_except":"filter_only").append("\n")
                    .append(LogisticsDriver.label("filter_all")).append("\n").append(LogisticsDriver.label("filter_switch"));
        else if (portsOpen() && isHovering(206,45,22,20,mx,my)) tip=label("front_help");
        else if (menu.tier<2 && isHovering(8,21,147,37,mx,my)) {
            if (menu.tier==1 && mx-leftPos<48)
                tip=hoveredSlot!=null && hoveredSlot.hasItem()?null:label("fuel_help");
            else {
                var hint=LogisticsDriver.label("crank");
                if (menu.tier==1) hint.append("\n").append(LogisticsDriver.label("stone"));
                tip=hint.append("\n").append(LogisticsDriver.label("limits",menu.limit(Conduits.Kind.ITEM),
                        menu.limit(Conduits.Kind.LIQUID),menu.limit(Conduits.Kind.GAS)));
            }
        } else if (menu.tier>=2 && (isHovering(8,21,36,13,mx,my) || hoveredSlot==menu.getSlot(0) && !hoveredSlot.hasItem()))
            tip=LogisticsDriver.label("battery_help");
        else if (isHovering(48,21,107,37,mx,my))
            tip=LogisticsDriver.label("batch_help",menu.cost()).append("\n")
                    .append(LogisticsDriver.label("limits",menu.limit(Conduits.Kind.ITEM),
                            menu.limit(Conduits.Kind.LIQUID),menu.limit(Conduits.Kind.GAS)));
        else if (isHovering(8,73,160,12,mx,my))
            tip=LogisticsDriver.label(menu.tier<2?"fixed":"ports").append("\n").append(LogisticsDriver.label("direction"));
        if (tip!=null) g.renderTooltip(font,font.split(tip,180),mx,my);
        else renderTooltip(g,mx,my);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        listSwitch.setX(leftPos+headerX()-39);
        fit(g,title,(headerX()-35)/2,8,headerX()-49,DARK,true);
        boolean electric=menu.tier>=2,stone=menu.tier==1;
        for (var slot:menu.slots) well(g,slot.x,slot.y,menu.tier==0 || slot.index!=0?0:stone?IN:FE);
        if (electric) {
            fit(g,LogisticsDriver.label("battery"),29,24,38,0xff155929,true);
            if (!menu.getSlot(0).hasItem()) bolt(g,21,38);
        } else if (stone) {
            MachineScreen.flame(g,22,20,menu.burnTime(),menu.burnDuration());
        }
        int x=menu.tier==0?8:48;
        g.fill(x,22,155,70,0xffededed);
        g.fill(x,22,154,69,0xff222d36);
        int lamp=menu.active()?0xff8df8df:menu.connected()>0 && menu.energy()<menu.cost()?0xffff917a:0xffc6cccb;
        g.fill(x+5,32,x+11,38,lamp);
        fit(g,LogisticsDriver.status(menu.value(6),menu.connected(),menu.energy(),menu.cost()),(x+163)/2,31,135-x,lamp,true);
        fit(g,electric?LogisticsDriver.label("cost",menu.cost()):label(stone?"stone_drive":"crank"),
                (x+155)/2,49,146-x,0xffffdc7d,true);
        if (electric) meter(g,160,21,menu.energy(),menu.capacity(),CHARGE,FE);
        else if (stone) meter(g,160,21,menu.burnTime(),menu.burnDuration(),0xffd36e24,IN);
        else meter(g,160,21,8-menu.wear(),8,0xffecc05a,0xffb99643);
        fit(g,menu.connected()==0?LogisticsDriver.label(electric?"setup":"fixed"):LogisticsDriver.label("connected",menu.connected()),
                88,75,160,0xff00567a,true);
        g.fill(8,85,168,86,0xff999999);
        filters(g,mx,my);
        g.drawString(font,playerInventoryTitle,8,123,DARK,false);
        g.pose().popPose();
    }
}
