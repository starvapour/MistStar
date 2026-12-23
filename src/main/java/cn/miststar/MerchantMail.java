package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import static cn.miststar.PdaScreen.MAIL_CARD_H;

/** 职业会话与货单筛选，交易和已读记录由服务端结算。 */
final class MerchantMail {
    private static final int GOLD=0xFFFFD596, DIM=0xFFA5BDC7, WHITE=0xFFEAF2F1;
    private static final int OPEN_W=68;
    private static final String[] FILTERS={"all","buy","sell","latest"};
    private record Bubble(RemoteTrade.Letter letter,List<String> lines,int y,int height) {}

    private boolean expanded;
    private String key;
    private int filter,scroll,maxScroll,jumpTo;
    private final List<Bubble> bubbles=new ArrayList<>();
    private RemoteTrade.Contact layout;
    private int layoutWidth,contentHeight;

    private static Component text(String id,Object... args) {
        return Component.translatable("mail.miststar.merchant."+id,args);
    }

    void reset() {
        clear();
        expanded=RemoteTrade.hasUnread() || StarMail.senders().isEmpty();
    }

    void clear() {
        key=null;
        bubbles.clear();
        layout=null;
    }

    void toggle() {
        expanded=!expanded;
        if (!expanded) clear();
    }

    int listTop(int top) { return top+(RemoteTrade.contacts().isEmpty()?20:38); }
    int rows() { return expanded?RemoteTrade.contacts().size():0; }

    RemoteTrade.Contact active() {
        if (key!=null) for (var contact:RemoteTrade.contacts()) if (contact.key().equals(key)) return contact;
        return null;
    }

    void select(RemoteTrade.Contact contact) {
        key=contact.key();
        filter=scroll=maxScroll=0;
        jumpTo=Math.min(contact.read(),contact.letters().size()-1);
        layout=null;
        if (contact.read()<contact.letters().size()) RemoteTrade.read(key,contact.letters().size());
    }

    void scroll(double dy) {
        scroll=Math.clamp(scroll-(int)Math.signum(dy)*20,0,maxScroll);
    }

    private static int count(RemoteTrade.Contact contact,int mode) {
        return switch (mode) {
            case 1 -> contact.buying();
            case 2 -> contact.selling();
            case 3 -> contact.letters().getLast().items().size();
            default -> contact.letters().stream().mapToInt(letter -> letter.items().size()).sum();
        };
    }

    Component hint(RemoteTrade.Contact contact) {
        return text("hint",text(FILTERS[filter]),count(contact,filter));
    }

    private static int filterX(int left,int right,int i) {
        return left+3+i*(right-left-6)/FILTERS.length;
    }

    boolean click(double x,double y,int left,int top,int right,int bottom) {
        var contact=active();
        if (contact==null || x<left || x>=right || y<top || y>=bottom) return false;
        if (x>=right-OPEN_W && x<right-3 && y>=top+2 && y<top+20) {
            RemoteTrade.open(key,filter);
            return true;
        }
        if (y>=bottom-20 && y<bottom-3) {
            for (int i=0;i<FILTERS.length;i++) {
                if (x>=filterX(left,right,i) && x<filterX(left,right,i+1)-1 && count(contact,i)>0) {
                    filter=i;
                    return true;
                }
            }
        }
        return false;
    }

    private static Item local(String id) { return BuiltInRegistries.ITEM.get(Cocoon.id(id)); }

    private static ItemStack icon(String role) {
        Item item=switch (role) {
            case "qiyue_priest" -> local("qiyue_lunar_mirror");
            case "qiyue_forager" -> local("bubble_cap");
            case "qiyue_scout" -> Items.COMPASS;
            case "qiyue_sentinel" -> local("sunback_winter_cloak");
            case "qiyue_apprentice" -> Items.GLASS_BOTTLE;
            case "hunter" -> local("arcbamboo_bow");
            case "xihai_wanderer" -> local("sea_boat");
            case "xihai_mechanic" -> local("living_timewheel");
            case "xihai_convoy" -> Miststar.TORCH.get().asItem();
            case "xihai_attendant" -> Items.PAPER;
            case "xinyu_resident" -> Items.LIGHTNING_ROD;
            case "xinyu_field" -> Items.BRUSH;
            case "xinyu_host" -> Miststar.PELT.get();
            case "xinyu_voyager" -> Items.SPYGLASS;
            case "hengguang_traveler" -> local("dish_bloom_stone_basin");
            case "hengguang_physician" -> Items.BREWING_STAND;
            case "hengguang_guide" -> local("forgewire_arcbamboo_raft");
            case "hengguang_child" -> local("honey_crisp");
            case "city_teacher" -> Items.WRITABLE_BOOK;
            case "city_engineer" -> Items.COPPER_BULB;
            case "city_scholar" -> Miststar.SEA_LAMP.get().asItem();
            case "city_pilgrim" -> local("common_moonprayer_tree_seed");
            case "city_tailor" -> Items.SHEARS;
            case "city_innkeeper" -> local("leaf_soup");
            case "city_shipwright" -> local("stripe_boat");
            case "city_fisher" -> Items.FISHING_ROD;
            case "city_researcher" -> Items.BOOK;
            case "city_hunter" -> local("qiyue_longbow");
            case "city_machinist" -> Items.REPEATER;
            case "city_botanist" -> local("cloud_bloom_indigo_planter");
            default -> Miststar.WHITE_COIN.get();
        };
        return new ItemStack(item);
    }

    private static void label(GuiGraphics g,Component title,int x,int y,int width,float maxScale,int color) {
        var font=Minecraft.getInstance().font;
        float scale=Math.min(maxScale,(float)width/Math.max(1,font.width(title)));
        g.pose().pushPose();
        g.pose().translate(x,y+(1-scale)*4,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,title,0,0,color,false);
        g.pose().popPose();
    }

    void drawHeader(GuiGraphics g,int mx,int my,int left,int top,int right) {
        if (RemoteTrade.contacts().isEmpty()) return;
        int y=top+20;
        boolean hot=mx>=left && mx<right && my>=y && my<y+18;
        g.fill(left+2,y,right-2,y+17,hot?0xFF3C4140:0xFF263337);
        g.hLine(left+7,left+13,y+8,GOLD);
        if (!expanded) g.vLine(left+10,y+4,y+12,GOLD);
        label(g,text("group",RemoteTrade.contacts().size()),left+18,y+4,right-left-33,1,GOLD);
        if (RemoteTrade.hasUnread()) PdaScreen.drawUnreadDot(g,right-12,y+5);
    }

    void drawContact(GuiGraphics g,PdaScreen pda,RemoteTrade.Contact contact,int x,int y,int right,boolean hot) {
        boolean active=contact.key().equals(key);
        int unread=contact.letters().size()-contact.read();
        int border=active?GOLD:hot?0xFF92784E:0xFF304653;
        g.fill(x,y,right,y+MAIL_CARD_H,border);
        g.fill(x+1,y+1,right-1,y+MAIL_CARD_H-1,active?0xFF393839:hot?0xFF253640:0xFF102431);
        g.fill(x+3,y+8,x+21,y+26,0xFF0B1924);
        g.renderItem(icon(contact.key()),x+4,y+9);
        if (unread>0) PdaScreen.drawUnreadDot(g,x+15,y+6);
        int width=right-x-27;
        var title=NpcSpecialty.title(contact.key());
        var lines=pda.wrapText(title.getString(),width);
        if (lines.size()==1) label(g,title,x+24,y+7,width,1,WHITE);
        else {
            label(g,Component.literal(lines.getFirst()),x+24,y+3,width,1,WHITE);
            label(g,Component.literal(String.join(" ",lines.subList(1,lines.size()))),x+24,y+13,width,1,WHITE);
        }
        var sub=unread>0?text("unread",unread):text("stock",count(contact,0));
        label(g,sub,x+24,y+23,width,.82F,unread>0?0xFFFF8892:DIM);
    }

    // 同一位商人重复来信只列出新货，按每封信的实际高度定位第一封未读
    private void arrange(PdaScreen pda,RemoteTrade.Contact contact,int width) {
        if (layout==contact && layoutWidth==width) return;
        layout=contact;
        layoutWidth=width;
        bubbles.clear();
        contentHeight=0;
        for (var letter:contact.letters()) {
            boolean first=bubbles.isEmpty();
            var message=text((first?"invite.":"more.")+contact.key());
            var lines=pda.wrapText(message.getString(),width-14);
            int height=15+6+lines.size()*10+17+(first?0:letter.items().size()*19)+6;
            bubbles.add(new Bubble(letter,lines,contentHeight,height));
            if (bubbles.size()-1==jumpTo) scroll=contentHeight;
            contentHeight+=height;
        }
        jumpTo=-1;
    }

    ItemStack drawConversation(GuiGraphics g,PdaScreen pda,RemoteTrade.Contact contact,int mx,int my,
                               int ox,int oy,int left,int top,int right,int bottom) {
        var font=Minecraft.getInstance().font;
        g.renderItem(icon(contact.key()),left+4,top+3);
        int open=right-OPEN_W;
        label(g,NpcSpecialty.title(contact.key()),left+24,top+7,open-left-28,1,GOLD);
        boolean over=mx>=open && mx<right-3 && my>=top+2 && my<top+20;
        g.fill(open,top+2,right-3,top+20,over?0xFFFFDDA0:0xFFCB9D62);
        g.fill(open+1,top+3,right-4,top+19,over?0xFF6E5439:0xFF463C35);
        g.drawCenteredString(font,text("open"),(open+right-3)/2,top+7,over?WHITE:GOLD);
        int y=bottom-20;
        for (int i=0;i<FILTERS.length;i++) {
            int x=filterX(left,right,i),end=filterX(left,right,i+1)-1;
            boolean enabled=count(contact,i)>0;
            boolean hot=enabled && mx>=x && mx<end && my>=y && my<bottom-3;
            g.fill(x,y,end,bottom-3,filter==i?0xFF375653:hot?0xFF234350:0xFF142D3C);
            if (filter==i) g.fill(x,bottom-5,end,bottom-3,GOLD);
            g.drawCenteredString(font,text(FILTERS[i]),(x+end)/2,y+4,!enabled?0xFF647885:filter==i?GOLD:hot?WHITE:DIM);
        }

        int x=left+5,end=right-9,start=top+23,limit=bottom-22;
        arrange(pda,contact,end-x);
        int viewH=limit-start;
        maxScroll=Math.max(0,contentHeight-viewH);
        scroll=Math.clamp(scroll,0,maxScroll);
        ItemStack hover=ItemStack.EMPTY;
        g.enableScissor(ox+left+1,oy+start,ox+right-1,oy+limit);
        for (var bubble:bubbles) {
            int by=start+bubble.y-scroll;
            if (by>=limit || by+bubble.height<=start) continue;
            String stamp=bubble.letter.time();
            g.drawCenteredString(font,stamp,(x+end)/2,by+3,0xFF8DA6B5);
            int by2=by+bubble.height-6;
            by+=15;
            g.fill(x,by,end,by2,0xFF172F3F);
            g.fill(x,by,x+2,by2,GOLD);
            by+=6;
            for (var line:bubble.lines) {
                g.drawString(font,line,x+7,by,WHITE,false);
                by+=10;
            }
            boolean first=bubble.y==0;
            var items=bubble.letter.items();
            label(g,text(first?"stock":"added",items.size()),x+7,by+3,end-x-14,.9F,GOLD);
            if (first) continue;
            by+=13;
            for (var item:items) {
                if (by+17>=start && by<limit) {
                    g.renderItem(item,x+6,by);
                    var name=Component.empty().append(item.getHoverName());
                    if (item.getCount()>1) name.append(" ×"+item.getCount());
                    label(g,name,x+26,by+4,end-x-31,1,WHITE);
                    if (mx>=x+5 && mx<end && my>=by && my<by+18 && my>=start && my<limit) hover=item;
                }
                by+=19;
            }
        }
        g.disableScissor();
        if (maxScroll>0) {
            int thumb=Math.max(12,viewH*viewH/contentHeight);
            int handle=start+scroll*(viewH-thumb)/maxScroll;
            g.fill(right-5,start,right-3,limit,0xFF1A3444);
            g.fill(right-5,handle,right-3,handle+thumb,GOLD);
        }
        return hover;
    }
}
