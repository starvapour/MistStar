package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.model.BookModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class StarEnchantScreen extends AbstractContainerScreen<StarEnchantMenu> {
    private static final ResourceLocation PANEL=ResourceLocation.withDefaultNamespace("textures/gui/container/enchanting_table.png");
    private static final ResourceLocation BOOK=ResourceLocation.parse("miststar:textures/entity/star_book.png");
    private final ItemStack table=new ItemStack(StarEnchanting.ITEM.get());
    private final ItemStack lapis=new ItemStack(Items.LAPIS_LAZULI);
    private final ItemStack crystal=new ItemStack(Wildlife.get("flowing_crystal_reclaimed_shell"));

    @SubscribeEvent public static void setup(RegisterMenuScreensEvent event) {
        event.register(StarEnchanting.MENU.get(),StarEnchantScreen::new);
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(StarEnchanting.TOME.get(),TomeRenderer::new);
    }

    private static final class TomeRenderer implements BlockEntityRenderer<StarEnchanting.Tome> {
        private final BookModel book;
        TomeRenderer(BlockEntityRendererProvider.Context ctx) { book=new BookModel(ctx.bakeLayer(ModelLayers.BOOK)); }
        private float leaf(float phase) { return Mth.clamp(Mth.frac(phase)*1.6f-.3f,0,1); }

        @Override public void render(StarEnchanting.Tome tome,float delta,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
            float time=tome.ticks+delta;
            float page=Mth.lerp(delta,tome.lastPage,tome.page);
            pose.pushPose();
            pose.translate(.5f,.75f,.5f);
            pose.translate(0,.1f+Mth.sin(time*.1f)*.01f,0);
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(delta,tome.lastYaw,tome.yaw)));
            pose.mulPose(Axis.ZP.rotationDegrees(80));
            book.setupAnim(time,leaf(page+.25f),leaf(page+.75f),Mth.lerp(delta,tome.lastOpen,tome.open));
            book.render(pose,buffers.getBuffer(RenderType.entityCutout(BOOK)),light,overlay,-1);
            pose.popPose();
        }
    }

    private StarEnchantScreen(StarEnchantMenu menu,Inventory inv,Component title) { super(menu,inv,title); }
    @Override protected void init() {
        super.init();
        titleLabelX=(imageWidth-font.width(title))/2;
        titleLabelY=5;
    }
    private Component clue(int row) {
        return minecraft.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(menu.clue[row])
                .map(h->Enchantment.getFullname(h,menu.rank[row])).orElse(Component.empty());
    }
    private boolean over(int row,double x,double y) { return isHovering(60,15+19*row,108,18,x,y); }

    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y) {
        int l=leftPos,t=topPos;
        g.blit(PANEL,l,t,0,0,imageWidth,imageHeight);
        g.renderItem(table,l+25,t+22);
        if (!menu.getSlot(1).hasItem()) {
            g.renderItem((minecraft.level.getGameTime()/35)%2==0?lapis:crystal,l+35,t+47);
            g.fill(l+35,t+47,l+51,t+63,200,0x998b8b8b);
        }
        for (int row=0;row<3;row++) {
            int a=l+60,b=t+15+19*row;
            boolean usable=menu.affordable(minecraft.player,row);
            boolean hover=usable && over(row,x,y);
            g.fill(a,b,a+108,b+18,hover?0xffc9fff8:0xff454557);
            g.fillGradient(a+1,b+1,a+107,b+17,usable?0xff325571:0xff6a6a74,usable?0xff17263e:0xff42424b);
            if (menu.cost[row]==0) continue;
            int color=usable?0xffd7fcfa:0xffb7b7bd;
            var name=clue(row);
            // 长名称按可用宽度缩放，悬停展示原尺寸全名和两类成本
            float scale=Math.min(1f,81f/Math.max(1,font.width(name)));
            g.pose().pushPose();
            g.pose().translate(a+4,b+9-font.lineHeight*scale*.5f,0);
            g.pose().scale(scale,scale,1);
            g.drawString(font,name,0,0,color,false);
            g.pose().popPose();
            String cost=Integer.toString(menu.cost[row]);
            g.drawString(font,cost,a+104-font.width(cost),b+5,usable?0xffbaf577:0xffe4aaaa,false);
        }
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
        if (!menu.getSlot(1).hasItem() && isHovering(35,47,16,16,x,y))
            g.renderTooltip(font,Component.translatable("container.miststar.star_fuel",1),x,y);
        for (int row=0;row<3;row++) if (menu.cost[row]>0 && over(row,x,y)) {
            var lines=new ArrayList<Component>();
            lines.add(Component.translatable("container.enchant.clue",clue(row)));
            if (!minecraft.player.hasInfiniteMaterials()) {
                if (minecraft.player.experienceLevel<menu.cost[row])
                    lines.add(Component.translatable("container.enchant.level.requirement",menu.cost[row]).withStyle(ChatFormatting.RED));
                lines.add(Component.translatable("container.miststar.star_fuel",row+1)
                        .withStyle(menu.getSlot(1).getItem().getCount()>row?ChatFormatting.GRAY:ChatFormatting.RED));
                lines.add(Component.translatable(row==0?"container.enchant.level.one":"container.enchant.level.many",row+1)
                        .withStyle(ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font,lines,x,y);
            break;
        }
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        for (int row=0;row<3;row++) if (over(row,x,y) && menu.clickMenuButton(minecraft.player,row)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,row);
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
}
