package cn.miststar;

import com.mojang.authlib.GameProfile;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import static cn.miststar.PdaScreen.MAIL_CARD_H;

/** 玩家通讯录和双向信件记录 */
final class PlayerInbox {
    static final int TINT=0xFF7CE4C0;
    private static final int WHITE=0xFFEAF2F1,DIM=0xFFA5BDC7,BLUE=0xFF85D8FF;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private record Bubble(PlayerMail.Letter letter,List<FormattedCharSequence> lines,int y,int height,int width) {}
    private record Claim(int x,int y,long id,int slot) {}

    private final Map<UUID,CompletableFuture<PlayerSkin>> skins=new HashMap<>();
    private final List<Bubble> bubbles=new ArrayList<>();
    private final List<Claim> claims=new ArrayList<>();
    private List<PlayerMail.Letter> layout;
    private List<PlayerMail.Contact> source,filtered;
    private UUID selected;
    private EditBox search;
    private int scroll,maxScroll,layoutWidth,contentHeight,topEdge,bottomEdge,right;
    private boolean previous;
    private Component tip;

    private static Component text(String key) {
        return Component.translatable("mail.miststar.player."+key);
    }

    void init(Runnable resetList) {
        String old=search==null?"":search.getValue();
        search=new EditBox(Minecraft.getInstance().font,0,0,90,12,text("search"));
        search.setBordered(false);
        search.setHint(text("search"));
        search.setValue(old);
        search.setResponder(value->{
            source=null;
            resetList.run();
        });
        layout=null;
    }

    void reset() {
        search.setValue("");
        search.setFocused(false);
        selected=null;
        layout=null;
        claims.clear();
    }

    void select(UUID id) {
        selected=id;
        layout=null;
        claims.clear();
        PlayerMail.read(id,0);
    }

    List<PlayerMail.Contact> contacts() {
        if (source!=PlayerMail.contacts()) {
            source=PlayerMail.contacts();
            String query=search.getValue().strip().toLowerCase(Locale.ROOT);
            filtered=query.isEmpty()?source:source.stream()
                    .filter(c->c.profile().getName().toLowerCase(Locale.ROOT).contains(query)).toList();
        }
        return filtered;
    }

    Component empty() { return text(search.getValue().isBlank()?"empty":"missing"); }
    Component hint() { return tip; }
    boolean searching() { return search.isFocused(); }
    boolean type(char ch,int mods) { return search.charTyped(ch,mods); }

    void key(int key,int scan,int mods) {
        if (key==GLFW.GLFW_KEY_ESCAPE || key==GLFW.GLFW_KEY_ENTER) search.setFocused(false);
        else search.keyPressed(key,scan,mods);
    }

    void drawSearch(GuiGraphics g,int x,int end,int top,int mx,int my) {
        g.fill(x+2,top+38,end-2,top+54,searching()?TINT:0xFF325266);
        g.fill(x+3,top+39,end-3,top+53,0xFF08151F);
        search.setPosition(x+6,top+42);
        search.setWidth(end-x-22);
        search.render(g,mx,my,0);
        if (!search.getValue().isEmpty()) g.drawString(Minecraft.getInstance().font,"×",end-12,top+42,TINT,false);
    }

    void scroll(double dy) {
        scroll=Math.clamp(scroll-(int)Math.signum(dy)*20,0,maxScroll);
    }

    boolean click(double x,double y,int button,int left,int end,int top) {
        boolean focus=x>=left+2 && x<end-2 && y>=top+38 && y<top+54;
        search.setFocused(focus);
        if (focus) {
            if (button==1 || x>=end-14) search.setValue("");
            else search.mouseClicked(x,y,button);
            return true;
        }
        if (button!=0 || selected==null || x<end+4 || x>=right) return false;
        if (x>=right-68 && x<right-3 && y>=top+2 && y<top+20) {
            PlayerMail.compose(selected);
            return true;
        }
        if (y<topEdge || y>=bottomEdge) return false;
        if (previous && y<topEdge+18-scroll && !bubbles.isEmpty()) {
            PlayerMail.read(selected,bubbles.getFirst().letter.id());
            return true;
        }
        for (var claim:claims) {
            if (x>=claim.x && x<claim.x+18 && y>=claim.y && y<claim.y+18) {
                PlayerMail.claim(selected,claim.id,claim.slot);
                return true;
            }
        }
        return false;
    }

    // 在线玩家沿用 Tab 列表皮肤，离线头像由存档中的档案异步加载
    private void face(GuiGraphics g,GameProfile profile,int x,int y) {
        var mc=Minecraft.getInstance();
        var info=mc.getConnection().getPlayerInfo(profile.getId());
        var skin=info!=null?info.getSkin():skins.computeIfAbsent(profile.getId(),id->
                mc.getSkinManager().getOrLoad(profile).exceptionally(e->DefaultPlayerSkin.get(profile)))
                .getNow(DefaultPlayerSkin.get(profile));
        PlayerFaceRenderer.draw(g,skin,x,y,16);
    }

    private static void label(GuiGraphics g,Component title,int x,int y,int width,int color) {
        var font=Minecraft.getInstance().font;
        float scale=Math.min(1f,(float)width/Math.max(1,font.width(title)));
        g.pose().pushPose();
        g.pose().translate(x,y+(1-scale)*4,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,title,0,0,color,false);
        g.pose().popPose();
    }

    void drawContact(GuiGraphics g,PlayerMail.Contact contact,int x,int y,int end,boolean hot) {
        var profile=contact.profile();
        boolean active=profile.getId().equals(selected);
        boolean online=Minecraft.getInstance().getConnection().getPlayerInfo(profile.getId())!=null;
        g.fill(x,y,end,y+MAIL_CARD_H,active?TINT:hot?0xFF579A98:0xFF304653);
        g.fill(x+1,y+1,end-1,y+MAIL_CARD_H-1,active?0xFF194043:hot?0xFF203B46:0xFF102431);
        face(g,profile,x+4,y+9);
        if (contact.unread()) PdaScreen.drawUnreadDot(g,x+15,y+6);
        label(g,Component.literal(profile.getName()),x+24,y+7,end-x-27,WHITE);
        label(g,text(contact.unread()?"unread":online?"online":"offline"),x+24,y+19,end-x-27,
                contact.unread()?0xFFFF8892:online?TINT:DIM);
    }

    // 加载更早的信件时固定原先阅读位置，只有原本在末尾才跟随新信滚动
    private void arrange(int width,int viewHeight) {
        var letters=PlayerMail.letters(selected);
        if (layout==letters && layoutWidth==width) return;
        boolean latest=layout==null || scroll==maxScroll;
        long anchor=bubbles.isEmpty()?-1:bubbles.getFirst().letter.id();
        int offset=bubbles.isEmpty()?0:scroll-bubbles.getFirst().y;
        var font=Minecraft.getInstance().font;
        layout=letters;
        layoutWidth=width;
        bubbles.clear();
        previous=PlayerMail.more(selected);
        contentHeight=previous?18:0;
        for (var letter:letters) {
            List<FormattedCharSequence> lines=letter.text().isBlank()?List.of():font.split(Component.literal(letter.text()),width-14);
            int items=(int)letter.items().stream().filter(s->!s.isEmpty()).count();
            int w=Math.max(items*20,lines.stream().mapToInt(font::width).max().orElse(0))+14;
            int h=(letter.showTime()?15:0)+lines.size()*10+(items>0?21:0)+16;
            if (letter.id()==anchor && !letters.isEmpty() && letters.getFirst().id()!=anchor) {
                latest=false;
                scroll=contentHeight+offset;
            }
            bubbles.add(new Bubble(letter,lines,contentHeight,h,w));
            contentHeight+=h;
        }
        maxScroll=Math.max(0,contentHeight-viewHeight);
        scroll=latest?maxScroll:Math.clamp(scroll,0,maxScroll);
    }

    ItemStack drawConversation(GuiGraphics g,int mx,int my,int ox,int oy,int x,int top,int end,int bottom) {
        right=end;
        topEdge=top+23;
        bottomEdge=bottom-3;
        var mc=Minecraft.getInstance();
        var font=mc.font;
        var contact=PlayerMail.contacts().stream().filter(c->c.profile().getId().equals(selected)).findFirst().orElse(null);
        claims.clear();
        tip=text("hint");
        if (contact==null) {
            previous=false;
            g.drawWordWrap(font,text("pick"),x+10,top+35,end-x-20,DIM);
            return ItemStack.EMPTY;
        }
        if (contact.unread()) PlayerMail.read(selected,0);
        face(g,contact.profile(),x+4,top+3);
        label(g,Component.literal(contact.profile().getName()),x+24,top+7,end-x-96,TINT);
        boolean hot=mx>=end-68 && mx<end-3 && my>=top+2 && my<top+20;
        g.fill(end-68,top+2,end-3,top+20,TINT);
        g.fill(end-67,top+3,end-4,top+19,hot?0xFF326560:0xFF193F41);
        g.drawCenteredString(font,text("write"),end-36,top+7,hot?WHITE:TINT);

        int viewH=bottomEdge-topEdge;
        arrange(end-x-40,viewH);
        g.enableScissor(ox+x+1,oy+topEdge,ox+end-1,oy+bottomEdge);
        if (bubbles.isEmpty()) g.drawWordWrap(font,text("first"),x+10,topEdge+12,end-x-20,DIM);
        if (previous) g.drawCenteredString(font,text("older"),(x+end)/2,topEdge+4-scroll,BLUE);
        ItemStack hover=ItemStack.EMPTY;
        for (var b:bubbles) {
            int y=topEdge+b.y-scroll;
            if (y>=bottomEdge || y+b.height<=topEdge) continue;
            var letter=b.letter;
            boolean mine=letter.mine();
            if (letter.showTime()) {
                g.drawCenteredString(font,DATE.format(Instant.ofEpochMilli(letter.time())),(x+end)/2,y+3,DIM);
                y+=15;
            }
            face(g,mine?mc.player.getGameProfile():contact.profile(),mine?end-25:x+5,y+2);
            int left=mine?end-29-b.width:x+25;
            int base=topEdge+b.y-scroll+b.height-6;
            g.fill(left,y,left+b.width,base,mine?0xFF194043:0xFF172F3F);
            int accent=mine?left+b.width-2:left;
            g.fill(accent,y,accent+2,base,mine?TINT:BLUE);
            y+=5;
            for (var line:b.lines) {
                g.drawString(font,line,left+7,y,WHITE,false);
                y+=10;
            }
            int pos=left+7;
            for (int slot=0;slot<letter.items().size();slot++) {
                var stack=letter.items().get(slot);
                if (stack.isEmpty()) continue;
                boolean taken=(letter.claimedMask()&(1<<slot))!=0;
                boolean over=mx>=pos && mx<pos+18 && my>=y && my<y+18 && my>=topEdge && my<bottomEdge;
                if (!taken && !mine) claims.add(new Claim(pos,y,letter.id(),slot));
                g.fill(pos,y,pos+18,y+18,over?WHITE:taken?DIM:mine?TINT:BLUE);
                g.fill(pos+1,y+1,pos+17,y+17,0xFF08151F);
                g.renderItem(stack,pos+1,y+1);
                g.renderItemDecorations(font,stack,pos+1,y+1);
                if (taken) {
                    g.pose().pushPose();
                    g.pose().translate(0,0,300);
                    g.fill(pos,y,pos+18,y+18,0xA402141B);
                    g.drawString(font,"✓",pos+5,y+5,TINT,false);
                    g.pose().popPose();
                }
                if (over) {
                    hover=stack;
                    tip=text(taken?"taken":mine?"sent":"claim");
                }
                pos+=20;
            }
        }
        g.disableScissor();
        if (maxScroll>0) {
            int h=Math.max(12,viewH*viewH/contentHeight);
            int at=topEdge+scroll*(viewH-h)/maxScroll;
            g.fill(end-5,topEdge,end-3,bottomEdge,0xFF1A3444);
            g.fill(end-5,at,end-3,at+h,TINT);
        }
        return hover;
    }
}
