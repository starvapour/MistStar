package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

import static cn.miststar.FigurineAlbumMenu.AUTO;
import static cn.miststar.FigurineAlbumMenu.PLAYER;
import static cn.miststar.FigurineAlbumMenu.SIZE;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class FigurineAlbumScreen extends AbstractContainerScreen<FigurineAlbumMenu> {
    private static final int COLS=8, ROWS=3, PER_PAGE=COLS*ROWS, HEADER_H=46;
    private static final int TEXT=0xFFF0F8FA, MUTED=0xFF8EA9B8, DIM=0xFF567082;
    private static final int ACCENT=0xFF64D9DD, GOLD=0xFFFFCE7B, GOLD_SOFT=0xFFD6AE64;
    private static final int PEOPLE=5;
    private static final int[] TINT={ACCENT,0xFFAEE276,0xFF64D9DD,0xFFA6C6FF,0xFFE2A8FF,GOLD,0xFF97B9FF};
    private final PdaScreen pda=PdaScreen.forAlbum();
    private final PdaScreen.AlbumEntry[] entries=new PdaScreen.AlbumEntry[SIZE];
    private final List<PdaScreen.AlbumEntry> branches=new ArrayList<>();
    private final List<String> choices=new ArrayList<>();
    private final Component[] names=new Component[SIZE];
    private final AtlasSearch.Index[] searchIndex=new AtlasSearch.Index[SIZE];
    private final int[] matching=new int[SIZE],listed=new int[SIZE];
    private int tab=-1,cardW,cardH,gapX,gapY,gridW,gridH,gridLeft,gridTop,headerTop,panelLeft,panelRight,panelTop;
    private int searchL,searchR,animL,branchL;
    private int page,matches,collected,revision;
    private String branch="";
    private Component progress,pageNumber;
    private boolean dropdown,ownClick;
    private EditBox search;

    @SubscribeEvent public static void setup(RegisterMenuScreensEvent e) {
        e.register(FigurineAlbumMenu.type(),FigurineAlbumScreen::new);
    }

    FigurineAlbumScreen(FigurineAlbumMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=308;
        imageHeight=230;
        var mapping=pda.albumEntries();
        // 具名角色在手办图鉴单列，不修改调查终端的归属和解锁条件
        for (String key:Figurines.CHARACTERS) mapping.put(key,new PdaScreen.AlbumEntry(PEOPLE,"characters",key));
        var present=new HashSet<>(Figurines.KEYS);
        var seen=new HashSet<String>();
        for (var e:mapping.entrySet()) {
            var group=e.getValue();
            if (present.contains(e.getKey()) && seen.add(group.branch())) branches.add(group);
        }
        for (int i=0;i<SIZE;i++) {
            String id=Figurines.KEYS.get(i);
            var e=mapping.get(id);
            entries[i]=e;
            names[i]=e==null ? Component.translatable(Figurines.item(i).getDescriptionId()) : atlas(e.key());
        }
        updateChoices();
    }

    // 图鉴跨出背包面板，向 JEI 等侧栏报告无可挂接的标准容器区域
    @Override public int getXSize() {return 0;}

    @Override protected void init() {
        super.init();
        int maxW=Math.min(604,Math.max(324,width-24));
        int maxGridW=maxW-24;
        gapX=maxGridW>=450 ? 5 : 3;
        cardW=Math.clamp((maxGridW-(COLS-1)*gapX)/COLS,34,68);
        int maxH=Math.min(378,Math.max(230,height-14));
        int availGridH=maxH-92-HEADER_H-6;
        gapY=availGridH>=150 ? 5 : 3;
        cardH=Math.clamp((availGridH-(ROWS-1)*gapY)/ROWS,32,68);
        cardH=Math.min(cardH,cardW+8);
        cardW=Math.min(cardW,cardH+22);
        gridW=COLS*cardW+(COLS-1)*gapX;
        gridH=ROWS*cardH+(ROWS-1)*gapY;
        gridLeft=154-gridW/2;
        gridTop=136-gridH;
        headerTop=gridTop-HEADER_H;
        panelLeft=Math.min(-2,gridLeft-11);
        panelRight=Math.max(310,gridLeft+gridW+11);
        panelTop=headerTop-5;
        int totalH=230-panelTop;
        topPos=(height-totalH)/2-panelTop;
        int innerR=gridLeft+gridW;
        int animW=78;
        animL=innerR-animW;
        int searchW=Math.clamp(gridW-190,88,176);
        searchR=animL-6;
        searchL=searchR-searchW;
        int branchW=Math.clamp(gridW/4,86,132);
        branchL=innerR-branchW;
        String old=search==null ? "" : search.getValue();
        search=new EditBox(font,leftPos+searchL+7,topPos+headerTop+7,Math.max(40,searchW-22),11,atlas("search_hint"));
        search.setBordered(false);
        search.setMaxLength(48);
        search.setTextColor(TEXT);
        search.setTextColorUneditable(MUTED);
        search.setHint(atlas("search_hint"));
        search.setValue(old);
        search.setResponder(value->{page=0;filter();});
        filter();
    }

    private static Component album(String key) {return Component.translatable("album.miststar."+key);}
    private static Component atlas(String key) {return Component.translatable("atlas.miststar."+key);}
    private static Component branchName(String key) {return key.equals("characters") ? album(key) : atlas(key);}
    private int gridRight() {return gridLeft+gridW;}
    private int pages() {return Math.max(1,(matches+PER_PAGE-1)/PER_PAGE);}

    private void updateChoices() {
        choices.clear();
        choices.add("");
        for (var b:branches) if (tab<0 || b.tab()==tab) choices.add(b.branch());
    }

    // 仅在搜索或分类变化时匹配词条，首次输入时才创建拼音索引
    private void filter() {
        String raw=search.getValue().trim().toLowerCase(Locale.ROOT);
        String query=AtlasSearch.normalize(raw);
        matches=0;
        for (int i=0;i<SIZE;i++) {
            var e=entries[i];
            if (tab>=0 && (e==null || tab!=e.tab())) continue;
            if (!branch.isEmpty() && (e==null || !branch.equals(e.branch()))) continue;
            if (!query.isEmpty()) {
                if (searchIndex[i]==null) searchIndex[i]=new AtlasSearch.Index(names[i].getString());
                if (searchIndex[i].match(raw,query)==0 && !Figurines.KEYS.get(i).contains(raw)) continue;
            }
            matching[matches++]=i;
        }
        sortSlots();
    }

    // 只移动显示索引，物品始终留在服务器原槽并按收录状态稳定分组
    private void sortSlots() {
        revision=menu.occupancyRevision();
        int full=0,empty=matches;
        for (int j=0;j<matches;j++) {
            int i=matching[j];
            if (menu.getSlot(i).hasItem()) listed[full++]=i;
            else listed[--empty]=i;
        }
        for (int l=empty,r=matches-1;l<r;l++,r--) {
            int temp=listed[l]; listed[l]=listed[r]; listed[r]=temp;
        }
        collected=full;
        progress=Component.literal(collected+" / "+matches);
        turn(page);
    }

    private void turn(int to) {
        page=Math.clamp(to,0,pages()-1);
        pageNumber=Component.literal((page+1)+" / "+pages());
    }

    private int indexAt(double x,double y) {
        if (dropdown || x<gridLeft || x>=gridRight() || y<gridTop || y>=gridTop+gridH) return -1;
        int stepX=cardW+gapX,stepY=cardH+gapY;
        int dx=(int)(x-gridLeft),dy=(int)(y-gridTop);
        int col=dx/stepX,row=dy/stepY;
        if (col>=COLS || row>=ROWS || dx%stepX>=cardW || dy%stepY>=cardH) return -1;
        int pos=page*PER_PAGE+row*COLS+col;
        return pos<matches ? listed[pos] : -1;
    }

    private int branchColumns() {return Math.max(1,(choices.size()+7)/8);}
    private int branchRows() {return (choices.size()+branchColumns()-1)/branchColumns();}
    private int branchWidth() {return (gridW-8)/branchColumns();}
    private int branchHeight() {return Math.min(18,(gridH-8)/branchRows());}
    private int choiceAt(double x,double y) {
        int bx=gridLeft+4,by=gridTop+4,bw=branchWidth(),bh=branchHeight();
        if (x<bx || x>=bx+bw*branchColumns() || y<by || y>=by+bh*branchRows()) return -1;
        int i=(int)(x-bx)/bw*branchRows()+(int)(y-by)/bh;
        return i<choices.size() ? i : -1;
    }

    private boolean inside(double x,double y,int x0,int y0,int x1,int y1) {
        return x>=x0 && x<x1 && y>=y0 && y<y1;
    }

    private int tabAt(double x,double y) {
        int l=gridLeft,r=branchL-6,y0=headerTop+24,y1=headerTop+42;
        if (!inside(x,y,l,y0,r,y1)) return -1;
        for (int i=0;i<TINT.length;i++) if (x<l+(r-l)*(i+1)/TINT.length) return i;
        return -1;
    }

    private void focusSearch(boolean active) {
        search.setFocused(active);
        if (active) dropdown=false;
    }

    private void changeAnimation() {
        var option=Miststar.DISABLE_ALBUM_ANIMATIONS;
        option.set(!option.get());
        option.save();
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        double mx=x-leftPos,my=y-topPos;
        int r1=headerTop+2,r2=headerTop+24,innerR=gridRight();
        ownClick=true;
        if (inside(mx,my,searchL,r1,searchR,r1+18) && button==0) {
            focusSearch(true);
            if (mx>=searchR-15 && !search.getValue().isEmpty()) search.setValue("");
            else search.mouseClicked(x,y,button);
            return true;
        }
        focusSearch(false);
        if (button==0 && inside(mx,my,animL,r1,innerR,r1+18)) {
            changeAnimation();
            return true;
        }
        int target=tabAt(mx,my);
        if (button==0 && target>=0) {
            tab=target-1;
            branch="";
            dropdown=false;
            page=0;
            updateChoices();
            filter();
            return true;
        }
        if (button==0 && inside(mx,my,branchL,r2,innerR,r2+18)) {
            dropdown=!dropdown;
            return true;
        }
        if (dropdown) {
            int i=choiceAt(mx,my);
            dropdown=false;
            if (button==0 && i>=0) {
                branch=choices.get(i);
                page=0;
                filter();
            }
            return true;
        }
        if (button==0 && inside(mx,my,242,205,302,224)) {
            onClose();
            if (minecraft.player!=null && minecraft.player.isAlive() &&
                    minecraft.player.isHolding(Miststar.PDA.get())) minecraft.setScreen(pda);
            return true;
        }
        if (button==0 && inside(mx,my,242,181,302,200)) {
            turn(page+(mx<272 ? -1 : 1));
            return true;
        }
        int slot=indexAt(mx,my);
        if (inside(mx,my,20,160,52,192)) slot=AUTO;
        if (slot>=0 && (button==0 || button==1)) {
            ClickType action=hasShiftDown() && menu.getCarried().isEmpty() ? ClickType.QUICK_MOVE : ClickType.PICKUP;
            slotClicked(menu.getSlot(slot),slot,button,action);
            return true;
        }
        if (!inside(mx,my,73,148,235,224)) return true;
        ownClick=false;
        return super.mouseClicked(x,y,button);
    }

    @Override protected boolean hasClickedOutside(double x,double y,int left,int top,int button) {
        // 翻页、切换分支或点击面板外时保留光标上的物品
        return false;
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        return ownClick || super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (ownClick) {ownClick=false;return true;}
        return super.mouseReleased(x,y,button);
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (!dropdown && dy!=0) turn(page-(int)Math.signum(dy));
        return true;
    }

    @Override public boolean charTyped(char c,int mods) {
        if (!search.isFocused()) return super.charTyped(c,mods);
        search.charTyped(c,mods);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (dropdown && key==GLFW.GLFW_KEY_ESCAPE) {dropdown=false;return true;}
        if (key==GLFW.GLFW_KEY_F && (mods&GLFW.GLFW_MOD_CONTROL)!=0) {focusSearch(true);return true;}
        if (search.isFocused()) {
            if (key==GLFW.GLFW_KEY_ESCAPE || key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER)
                focusSearch(false);
            else search.keyPressed(key,scan,mods);
            return true;
        }
        if (key==GLFW.GLFW_KEY_PAGE_UP || key==GLFW.GLFW_KEY_PAGE_DOWN) {
            turn(page+(key==GLFW.GLFW_KEY_PAGE_UP ? -1 : 1));
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }

    @Override protected void renderSlot(GuiGraphics g,Slot slot) {
        if (slot.index>=PLAYER) super.renderSlot(g,slot);
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    private void label(GuiGraphics g,Component text,int left,int right,int middle,int color,float maxScale) {
        int w=font.width(text);
        float scale=Math.min(maxScale,(right-left-4f)/Math.max(1,w));
        g.pose().pushPose();
        g.pose().translate((left+right-w*scale)/2,middle-4*scale,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,text,0,0,color,false);
        g.pose().popPose();
    }

    private void nameplate(GuiGraphics g,Component text,int left,int right,int middle,int color) {
        float minScale=0.62f,maxScale=cardW>=58 ? 0.80f : 0.72f;
        int avail=Math.max(12,right-left-4);
        String raw=text.getString();
        int w=font.width(raw);
        float scale=Math.min(maxScale,avail/(float)Math.max(1,w));
        String shown=raw;
        if (scale<minScale) {
            scale=minScale;
            int maxPx=(int)(avail/scale);
            String trimmed=font.plainSubstrByWidth(raw,Math.max(4,maxPx-font.width("…")));
            shown=trimmed.length()<raw.length() ? trimmed+"…" : raw;
            w=font.width(shown);
        }
        g.pose().pushPose();
        g.pose().translate((left+right-w*scale)/2,middle-4*scale,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,shown,0,0,color,false);
        g.pose().popPose();
    }

    private static void frame(GuiGraphics g,int x0,int y0,int x1,int y1,int color) {
        g.hLine(x0,x1-1,y0,color);
        g.hLine(x0,x1-1,y1-1,color);
        g.vLine(x0,y0,y1-1,color);
        g.vLine(x1-1,y0,y1-1,color);
    }

    private static void corners(GuiGraphics g,int x0,int y0,int x1,int y1,int len,int color) {
        g.hLine(x0,x0+len-1,y0,color);
        g.vLine(x0,y0,y0+len-1,color);
        g.hLine(x1-len,x1-1,y0,color);
        g.vLine(x1-1,y0,y0+len-1,color);
        g.hLine(x0,x0+len-1,y1-1,color);
        g.vLine(x0,y1-len,y1-1,color);
        g.hLine(x1-len,x1-1,y1-1,color);
        g.vLine(x1-1,y1-len,y1-1,color);
    }

    private void drawCabinet(GuiGraphics g) {
        int l=panelLeft,t=panelTop,r=panelRight,b=230;
        g.fill(l-2,t-2,r+2,b+2,0x88030910);
        g.fillGradient(l,t,r,b,0xFF0C1C2B,0xFF07121C);
        frame(g,l,t,r,b,0xFF2B5268);
        frame(g,l+1,t+1,r-1,b-1,0xFF122839);
        corners(g,l,t,r,b,6,GOLD_SOFT);
        g.fill(l+8,t+1,r-8,t+2,0x4464D9DD);
        // 面板边缘点缀微弱星点，呼应调查终端夜空质感
        int span=Math.max(1,r-l-16);
        for (int i=0;i<18;i++) {
            int sx=l+8+(i*73+29)%span;
            int sy=t+4+(i*41+13)%(b-t-8);
            if (sx>=gridLeft-2 && sx<gridRight()+2 && sy>=gridTop-2 && sy<140) continue;
            g.fill(sx,sy,sx+1,sy+1,(i%3==0) ? 0x44FFCE7B : 0x3888DCE6);
        }
    }

    private void drawHeader(GuiGraphics g,int x,int y,boolean animate) {
        int r1=headerTop+2,r2=headerTop+24,l=gridLeft,r=gridRight();
        // 标题与星徽
        g.fill(l+2,r1+7,l+5,r1+10,GOLD);
        g.fill(l+3,r1+6,l+4,r1+11,GOLD);
        g.fill(l+1,r1+8,l+6,r1+9,GOLD);
        int titleX=l+10;
        int titleW=font.width(title);
        g.drawString(font,title,titleX,r1+5,TEXT,false);
        int badgeL=titleX+titleW+8;
        if (badgeL+42<searchL) {
            int badgeW=Math.min(54,searchL-badgeL-6);
            boolean complete=matches>0 && collected==matches;
            g.fill(badgeL,r1+3,badgeL+badgeW,r1+15,0xFF10283A);
            frame(g,badgeL,r1+3,badgeL+badgeW,r1+15,complete ? GOLD_SOFT : 0xFF285368);
            label(g,progress,badgeL,badgeL+badgeW,r1+9,complete ? GOLD : ACCENT,0.78f);
        }
        // 搜索栏
        boolean searchHot=search.isFocused() || inside(x,y,searchL,r1,searchR,r1+18);
        g.fillGradient(searchL,r1,searchR,r1+18,0xFF0A1D2B,0xFF0E2638);
        frame(g,searchL,r1,searchR,r1+18,search.isFocused() ? ACCENT : searchHot ? 0xFF3E758C : 0xFF214256);
        if (search.isFocused()) g.fill(searchL+2,r1+16,searchR-2,r1+17,ACCENT);
        if (!search.getValue().isEmpty()) {
            boolean clearHot=inside(x,y,searchR-15,r1,searchR,r1+18);
            label(g,Component.literal("×"),searchR-15,searchR-1,r1+9,clearHot ? GOLD : MUTED,0.9f);
        }
        // 动画开关
        boolean animHot=inside(x,y,animL,r1,r,r1+18);
        int animColor=animate ? ACCENT : MUTED;
        g.fillGradient(animL,r1,r,r1+18,animHot ? 0xFF193C50 : 0xFF102738,animHot ? 0xFF133041 : 0xFF0C1E2C);
        frame(g,animL,r1,r,r1+18,animHot ? ACCENT : 0xFF23485D);
        label(g,album("animation"),animL+2,r-25,r1+9,animHot ? TEXT : animColor,0.82f);
        int trackL=r-23,trackR=r-4;
        g.fill(trackL,r1+5,trackR,r1+13,animate ? 0xFF1D6B73 : 0xFF091722);
        frame(g,trackL,r1+5,trackR,r1+13,animate ? 0xFF44B4BC : 0xFF264254);
        int knob=animate ? trackR-8 : trackL+2;
        g.fill(knob,r1+7,knob+6,r1+11,animate ? 0xFFE6FCFD : MUTED);
        // 全部、生态五类和具名人物
        int tabR=branchL-6,hovered=tabAt(x,y);
        for (int i=0;i<TINT.length;i++) {
            int x0=l+(tabR-l)*i/TINT.length;
            int x1=l+(tabR-l)*(i+1)/TINT.length-2;
            boolean active=tab==i-1,over=hovered==i;
            int topC=active ? 0xFF1B3F54 : over ? 0xFF163446 : 0xFF0E2130;
            int botC=active ? 0xFF132E3F : over ? 0xFF112938 : 0xFF0B1A26;
            g.fillGradient(x0,r2,x1,r2+18,topC,botC);
            frame(g,x0,r2,x1,r2+18,active ? TINT[i] : over ? 0xFF346278 : 0xFF1B3648);
            if (active) {
                g.fill(x0+1,r2+15,x1-1,r2+17,TINT[i]);
                g.fill(x0+1,r2+1,x1-1,r2+2,(TINT[i]&0x00FFFFFF)|0x55000000);
            }
            var caption=i==0 ? album("all") : i==PEOPLE+1 ? album("characters") : atlas("subtab"+(i-1));
            label(g,caption,x0,x1,r2+9,active ? TINT[i] : over ? TEXT : MUTED,0.88f);
        }
        // 分支下拉按钮
        boolean brHot=inside(x,y,branchL,r2,r,r2+18);
        boolean filtered=!branch.isEmpty();
        g.fillGradient(branchL,r2,r,r2+18,dropdown || brHot ? 0xFF1B3F54 : 0xFF0F2433,0xFF0B1C29);
        frame(g,branchL,r2,r,r2+18,dropdown ? GOLD : filtered || brHot ? ACCENT : 0xFF214256);
        label(g,filtered ? branchName(branch) : album("branches"),branchL+2,r-13,r2+9,filtered ? GOLD : brHot ? TEXT : ACCENT,0.84f);
        int arrowColor=dropdown ? GOLD : ACCENT;
        for (int i=0;i<3;i++) {
            int py=r2+(dropdown ? 10-i : 8+i);
            g.fill(r-10+i,py,r-5-i,py+1,arrowColor);
        }
    }

    private void drawChoices(GuiGraphics g,int mx,int my) {
        g.fill(gridLeft,gridTop,gridRight(),gridTop+gridH,0xF2081724);
        frame(g,gridLeft,gridTop,gridRight(),gridTop+gridH,0xFF39768D);
        corners(g,gridLeft,gridTop,gridRight(),gridTop+gridH,5,GOLD_SOFT);
        int bx=gridLeft+4,by=gridTop+4,rows=branchRows(),w=branchWidth(),h=branchHeight(),hover=choiceAt(mx,my);
        for (int i=0;i<choices.size();i++) {
            int cx=bx+i/rows*w,cy=by+i%rows*h;
            String key=choices.get(i);
            boolean selected=branch.equals(key);
            int bgTop=hover==i ? 0xFF1F5D6B : selected ? 0xFF194256 : 0xFF0F2535;
            int bgBot=hover==i ? 0xFF174954 : selected ? 0xFF123242 : 0xFF0B1C29;
            g.fillGradient(cx+1,cy+1,cx+w-1,cy+h-1,bgTop,bgBot);
            frame(g,cx+1,cy+1,cx+w-1,cy+h-1,selected ? GOLD_SOFT : hover==i ? ACCENT : 0xFF1C3A4C);
            if (selected) g.fill(cx+3,cy+4,cx+5,cy+h-4,GOLD);
            label(g,key.isEmpty() ? album("branches") : branchName(key),cx+3,cx+w-2,cy+h/2,selected ? GOLD : TEXT,0.84f);
        }
    }

    private void drawGrid(GuiGraphics g,int mx,int my,boolean animate) {
        if (dropdown) {drawChoices(g,mx,my);return;}
        if (matches==0) {
            g.fillGradient(gridLeft,gridTop,gridRight(),gridTop+gridH,0xFF0A1A28,0xFF08141F);
            frame(g,gridLeft,gridTop,gridRight(),gridTop+gridH,0xFF1C384B);
            label(g,atlas("search_empty"),gridLeft,gridRight(),gridTop+gridH/2,MUTED,0.95f);
            return;
        }
        int focus=indexAt(mx,my);
        int carried=Figurines.index(menu.getCarried().getItem());
        int start=page*PER_PAGE,end=Math.min(start+PER_PAGE,matches);
        int nameH=cardH>=48 ? 13 : 11;
        int stageH=cardH-nameH;
        int iconSize=Math.max(18,Math.min(cardW-8,stageH-4));
        float pulse=0.5f+0.5f*Mth.sin(Util.getMillis()*0.006f);
        for (int pos=start;pos<end;pos++) {
            int i=listed[pos];
            int x=gridLeft+(pos-start)%COLS*(cardW+gapX);
            int y=gridTop+(pos-start)/COLS*(cardH+gapY);
            boolean filled=pos<collected,hovered=focus==i,match=carried==i;
            var entry=entries[i];
            int catColor=entry==null ? ACCENT : TINT[Math.clamp(entry.tab()+1,0,TINT.length-1)];
            // 卡片柔和投影
            g.fill(x+1,y+1,x+cardW+1,y+cardH+1,0x5502080E);
            if (filled) {
                // 已收藏：深海琉璃展柜 + 顶部类目色带 + 底部底座微光
                g.fillGradient(x+1,y+1,x+cardW-1,y+stageH,0xFF173B50,0xFF0C2334);
                g.fillGradient(x+2,y+stageH-6,x+cardW-2,y+stageH,0x002B7E8C,0x55369FAD);
                g.fill(x+4,y+stageH-2,x+cardW-4,y+stageH-1,0xAA5AD0D8);
                g.fill(x+2,y+1,x+cardW-2,y+2,(catColor&0x00FFFFFF)|0xCC000000);
                // 铭牌底栏
                g.fill(x+1,y+stageH,x+cardW-1,y+cardH-1,hovered ? 0xFF133245 : 0xFF0A1B29);
                g.hLine(x+1,x+cardW-2,y+stageH,hovered ? ACCENT : 0xFF27586D);
            } else {
                // 未收藏：磨砂星蓝展柜，柔和衬托深色剪影而不刺眼
                g.fillGradient(x+1,y+1,x+cardW-1,y+stageH,0xFF122637,0xFF1D384D);
                g.fillGradient(x+3,y+3,x+cardW-3,y+stageH-2,0xFF1E3B52,0xFF2B4E68);
                g.fill(x+1,y+stageH,x+cardW-1,y+cardH-1,hovered ? 0xFF112638 : 0xFF091622);
                g.hLine(x+1,x+cardW-2,y+stageH,hovered ? 0xFF3E6F85 : 0xFF1C3547);
            }
            if (match && !filled) {
                int glow=(int)(44+36*pulse)<<24|(ACCENT&0x00FFFFFF);
                g.fill(x+1,y+1,x+cardW-1,y+stageH,glow);
            }
            int border=match ? (filled ? GOLD : ACCENT) : hovered ? 0xFFE2F9FC : filled ? 0xFF2F6C80 : 0xFF1E3A4D;
            frame(g,x,y,x+cardW,y+cardH,border);
            if (filled && !hovered && !match) {
                g.fill(x+1,y+1,x+3,y+3,0xAAD9B468);
                g.fill(x+cardW-3,y+1,x+cardW-1,y+3,0xAAD9B468);
            }
            // 物种名铭牌
            int nameColor=match ? (filled ? GOLD : ACCENT) : hovered ? (filled ? GOLD : TEXT) : filled ? TEXT : MUTED;
            nameplate(g,names[i],x+1,x+cardW-1,y+stageH+nameH/2+1,nameColor);
        }
        // 仅绘制当前页模型或剪影，避免跨页加载动画图集
        for (int pos=start;pos<end;pos++) {
            int i=listed[pos];
            int cx=gridLeft+(pos-start)%COLS*(cardW+gapX)+cardW/2;
            int cy=gridTop+(pos-start)/COLS*(cardH+gapY)+stageH/2;
            if (pos<collected) {
                FigurineRenderer.album(g,i,cx,cy,iconSize,animate);
            } else {
                RenderSystem.enableBlend();
                RenderSystem.setShaderColor(1f,1f,1f,0.62f);
                FigurineRenderer.silhouette(g,i,cx,cy,iconSize);
                RenderSystem.setShaderColor(1f,1f,1f,1f);
            }
        }
    }

    private void drawSlotBevel(GuiGraphics g,int sx,int sy) {
        g.fill(sx-1,sy-1,sx+17,sy+17,0xFF112636);
        g.hLine(sx-1,sx+16,sy-1,0xFF07131D);
        g.vLine(sx-1,sy-1,sy+16,0xFF07131D);
        g.hLine(sx-1,sx+16,sy+16,0xFF294C62);
        g.vLine(sx+16,sy-1,sy+16,0xFF294C62);
    }

    private void drawInventory(GuiGraphics g,int x,int y) {
        int l=panelLeft+8,r=panelRight-8;
        // 展区与背包分隔装饰线
        g.hLine(l,r,141,0xFF1D3B4F);
        g.hLine(112,196,141,0xFF39768E);
        g.fill(152,140,156,143,GOLD_SOFT);
        // 中央玩家背包与快捷栏托盘
        g.fillGradient(70,145,238,226,0xFF0B1B29,0xFF08141F);
        frame(g,70,145,238,226,0xFF1E3E53);
        g.hLine(74,233,204,0xFF183346);
        for (int i=PLAYER;i<menu.slots.size();i++) {
            var slot=menu.getSlot(i);
            drawSlotBevel(g,slot.x,slot.y);
        }
        // 左侧自动归位台
        int target=Figurines.index(menu.getCarried().getItem());
        boolean validNew=target>=0 && !menu.getSlot(target).hasItem();
        boolean duplicate=target>=0 && menu.getSlot(target).hasItem();
        int tint=duplicate ? GOLD : ACCENT;
        boolean autoHot=inside(x,y,20,160,52,192);
        g.fillGradient(6,145,66,226,0xFF0B1C2B,0xFF08141F);
        frame(g,6,145,66,226,validNew ? ACCENT : duplicate ? GOLD_SOFT : 0xFF1E3E53);
        label(g,album("auto"),8,64,153,tint,0.82f);
        g.fillGradient(20,160,52,192,autoHot || validNew ? 0xFF1A475B : 0xFF0F2636,0xFF0B1B28);
        frame(g,20,160,52,192,autoHot ? TEXT : tint);
        corners(g,20,160,52,192,4,autoHot ? GOLD : tint);
        g.fill(35,170,37,182,autoHot ? TEXT : tint);
        g.fill(30,175,42,177,autoHot ? TEXT : tint);
        if (duplicate) label(g,album("duplicate"),8,64,205,GOLD,0.74f);
        else if (validNew) label(g,album("empty"),8,64,205,ACCENT,0.74f);
        // 右侧典藏进度、翻页与返回
        g.fillGradient(242,145,302,177,0xFF0B1C2B,0xFF08141F);
        frame(g,242,145,302,177,0xFF1E3E53);
        boolean full=matches>0 && collected==matches;
        label(g,progress,244,300,153,full ? GOLD : ACCENT,0.88f);
        g.fill(246,160,298,164,0xFF0A1824);
        frame(g,246,160,298,164,0xFF204155);
        if (matches>0 && collected>0) {
            int barW=Math.max(2,50*collected/matches);
            g.fillGradient(247,161,247+barW,163,full ? GOLD : 0xFF39B9C4,full ? 0xFFFFE5A6 : ACCENT);
        }
        label(g,pageNumber,244,300,171,TEXT,0.82f);
        for (int i=0;i<2;i++) {
            int bx=242+i*31;
            boolean hot=inside(x,y,bx,181,bx+29,200);
            boolean available=i==0 ? page>0 : page+1<pages();
            g.fillGradient(bx,181,bx+29,200,hot && available ? 0xFF1F5D6B : 0xFF10283A,0xFF0B1C2A);
            frame(g,bx,181,bx+29,200,hot && available ? ACCENT : available ? 0xFF28556C : 0xFF183142);
            label(g,Component.literal(i==0 ? "‹" : "›"),bx,bx+29,190,available ? (hot ? GOLD : TEXT) : DIM,1.0f);
        }
        boolean backHot=inside(x,y,242,205,302,224);
        g.fillGradient(242,205,302,224,backHot ? 0xFF1F5D6B : 0xFF10283A,0xFF0B1C2A);
        frame(g,242,205,302,224,backHot ? ACCENT : 0xFF29566D);
        label(g,Component.translatable("gui.back"),242,302,214,backHot ? TEXT : ACCENT,0.88f);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY) {
        if (revision!=menu.occupancyRevision()) sortSlots();
        int x=mouseX-leftPos,y=mouseY-topPos;
        boolean animate=!Miststar.DISABLE_ALBUM_ANIMATIONS.get();
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        drawCabinet(g);
        drawHeader(g,x,y,animate);
        drawGrid(g,x,y,animate);
        drawInventory(g,x,y);
        g.pose().popPose();
        search.render(g,mouseX,mouseY,partial);
    }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial) {
        super.render(g,mouseX,mouseY,partial);
        int x=mouseX-leftPos,y=mouseY-topPos;
        if (inside(x,y,20,160,52,192)) {
            g.renderTooltip(font,album("auto_hint"),mouseX,mouseY);
            return;
        }
        if (!menu.getCarried().isEmpty()) return;
        int i=indexAt(x,y);
        if (i>=0) {
            var e=entries[i];
            boolean has=menu.getSlot(i).hasItem();
            var titleLine=names[i].copy().withStyle(has ? ChatFormatting.GOLD : ChatFormatting.WHITE);
            var hint=album(has ? "occupied" : "empty").copy().withStyle(has ? ChatFormatting.AQUA : ChatFormatting.GRAY);
            List<Component> tip=e==null ? List.of(titleLine,hint)
                    : List.of(titleLine,branchName(e.branch()).copy().withStyle(ChatFormatting.DARK_AQUA),hint);
            g.renderComponentTooltip(font,tip,mouseX,mouseY);
        } else if (inside(x,y,animL,headerTop+2,gridRight(),headerTop+20)) {
            var state=Component.translatable(Miststar.DISABLE_ALBUM_ANIMATIONS.get() ? "options.off" : "options.on");
            g.renderTooltip(font,album("animation").copy().append("  ").append(state),mouseX,mouseY);
        } else renderTooltip(g,mouseX,mouseY);
    }
}
