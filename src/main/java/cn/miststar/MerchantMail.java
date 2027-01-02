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

/** 商人页的职业会话和远程交易入口 */
final class MerchantMail {
    private static final int GOLD=0xFFFFD596, DIM=0xFFA5BDC7, WHITE=0xFFEAF2F1;
    private static final int OPEN_W=68;
    private record Bubble(RemoteTrade.Letter letter,List<String> lines,int y,int height) {}

    private String key;
    private int scroll,maxScroll,jumpTo;
    private final List<Bubble> bubbles=new ArrayList<>();
    private RemoteTrade.Contact layout;
    private int layoutWidth,contentHeight;

    private static Component text(String id,Object... args) {
        return Component.translatable("mail.miststar.merchant."+id,args);
    }

    void reset() {
        key=null;
        bubbles.clear();
        layout=null;
    }

    RemoteTrade.Contact active() {
        if (key!=null) for (var contact:RemoteTrade.contacts()) if (contact.key().equals(key)) return contact;
        return null;
    }

    void select(RemoteTrade.Contact contact) {
        key=contact.key();
        scroll=maxScroll=0;
        jumpTo=Math.min(contact.read(),contact.letters().size()-1);
        layout=null;
        if (contact.read()<contact.letters().size()) RemoteTrade.read(key,contact.letters().size());
    }

    void scroll(double dy) {
        scroll=Math.clamp(scroll-(int)Math.signum(dy)*20,0,maxScroll);
    }

    private static int count(RemoteTrade.Contact contact) {
        return contact.letters().stream().mapToInt(letter->letter.items().size()).sum();
    }

    Component hint(RemoteTrade.Contact contact) {
        if (Bank.KEY.equals(contact.key())) return text("bank_note",Bank.title(),count(contact));
        return text("hint",count(contact));
    }

    private static boolean overOpen(double x,double y,int right,int top) {
        return x>=right-OPEN_W && x<right-3 && y>=top+2 && y<top+20;
    }

    boolean click(double x,double y,int right,int top) {
        if (!overOpen(x,y,right,top) || active()==null) return false;
        RemoteTrade.open(key,0);
        return true;
    }

    private static Item local(String id) { return BuiltInRegistries.ITEM.get(Cocoon.id(id)); }

    private static ItemStack icon(String role) {
        Item item=switch (role) {
            case Bank.KEY -> Miststar.PURPLE_COIN.get();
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
            case "city_chef_xihai" -> local("feast_shore_broth");
            case "city_chef_qiyue" -> local("feast_cream_caps");
            case "city_chef_xinyu" -> local("feast_striped_parcels");
            case "city_chef_hengguang" -> local("feast_honey_gourd");
            case "city_teacher" -> Items.WRITABLE_BOOK;
            case "city_engineer" -> Items.COPPER_BULB;
            case "city_scholar" -> Miststar.SEA_LAMP.get().asItem();
            case "city_pilgrim" -> local("common_moonprayer_tree_seed");
            case "city_tailor" -> Items.SHEARS;
            case "city_innkeeper" -> local("leaf_soup");
            case "city_shipwright" -> local("stripe_boat");
            case "city_fisher", "city_angler_qiyue", "city_angler_xinyu", "city_angler_hengguang" -> Items.FISHING_ROD;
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
        boolean bank=Bank.KEY.equals(contact.key());
        var title=bank?Bank.title():NpcSpecialty.title(contact.key());
        var lines=pda.wrapText(title.getString(),width);
        if (lines.size()==1) label(g,title,x+24,y+7,width,1,WHITE);
        else {
            label(g,Component.literal(lines.getFirst()),x+24,y+3,width,1,WHITE);
            label(g,Component.literal(String.join(" ",lines.subList(1,lines.size()))),x+24,y+13,width,1,WHITE);
        }
        var sub=unread>0?text("unread",unread):text(bank?"bank_stock":"stock",count(contact));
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
        boolean bank=Bank.KEY.equals(contact.key());
        label(g,bank?Bank.title():NpcSpecialty.title(contact.key()),left+24,top+7,open-left-28,1,GOLD);
        boolean over=overOpen(mx,my,right,top);
        g.fill(open,top+2,right-3,top+20,over?0xFFFFDDA0:0xFFCB9D62);
        g.fill(open+1,top+3,right-4,top+19,over?0xFF6E5439:0xFF463C35);
        g.drawCenteredString(font,text(bank?"exchange":"open"),(open+right-3)/2,top+7,over?WHITE:GOLD);
        int x=left+5,end=right-9,start=top+23,limit=bottom-3;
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
            label(g,text(bank?"bank_stock":first?"stock":"added",items.size()),x+7,by+3,end-x-14,.9F,GOLD);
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
