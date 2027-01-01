package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumSet;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class SuitGearLayer<T extends LivingEntity,M extends HumanoidModel<T>> extends RenderLayer<T,M> {
    private static final RenderType MATERIAL=RenderType.armorCutoutNoCull(Cocoon.id("textures/models/armor/eva_gear.png"));

    // 位置用原版模型像素，尺寸用半像素。只省去全部埋在外甲内的面
    private static ModelPart.Cube box(int u,int v,float x,float y,float z,int w,int h,int d,Direction buried) {
        var faces=EnumSet.allOf(Direction.class);
        if (buried!=null) faces.remove(buried);
        return new ModelPart.Cube(u,v,2*x,2*y,2*z,w,h,d,0,0,0,false,64,64,faces);
    }

    // 镀金面窗保留原甲层完整开口，铰链和灯座随头盔转动
    private static final ModelPart.Cube[] FRAME={
        box(16,34,-4,-7.5f,-5.84f,16,2,2,Direction.SOUTH),
        box(16,38,-4,-1.5f,-5.76f,16,2,2,Direction.SOUTH),
        box(36,20,-4.75f,-6.75f,-5.67f,2,11,2,Direction.SOUTH),
        box(44,20,3.75f,-6.75f,-5.67f,2,11,2,Direction.SOUTH),
        box(0,34,-5.79f,-5.5f,-1.5f,2,6,6,Direction.EAST),
        box(0,34,4.79f,-5.5f,-1.5f,2,6,6,Direction.WEST),
        box(16,42,-1,-8.25f,-5.66f,4,2,2,Direction.SOUTH)
    };

    // 背部的换热器与稳压组件安装在同一承力板上，颈后只留薄固定带，避免上缘顶住头盔
    private static final ModelPart.Cube[] PACK={
        box(0,0,-4,4.25f,2.84f,16,15,4,Direction.NORTH),
        box(52,20,-3,2.47f,2.88f,2,4,1,Direction.NORTH),
        box(52,20,2,2.47f,2.88f,2,4,1,Direction.NORTH),
        box(40,0,-.25f,5.25f,4.73f,7,10,2,Direction.NORTH),
        box(0,46,-.25f,10.45f,4.77f,7,2,1,Direction.NORTH),
        box(0,20,-3.22f,6.04f,4.68f,4,10,4,Direction.NORTH),
        box(16,26,-2.72f,5.09f,5.17f,2,2,2,null),
        box(24,26,-3.16f,4.58f,4.78f,4,2,2,Direction.NORTH),
        box(16,20,-3.47f,6.76f,4.48f,5,1,5,Direction.NORTH),
        box(16,20,-3.47f,9.83f,4.48f,5,1,5,Direction.NORTH),
        box(52,32,-.88f,5.37f,4.69f,1,9,1,Direction.NORTH),
        box(40,12,-2,3.58f,-3.74f,8,6,2,Direction.SOUTH),
        box(52,26,-3.16f,4.34f,-3.62f,2,3,2,Direction.SOUTH),
        box(52,26,2.16f,4.34f,-3.62f,2,3,2,Direction.SOUTH)
    };

    @SubscribeEvent public static void add(EntityRenderersEvent.AddLayers event) {
        // 两种玩家体型只在手臂宽度上有差异，头部与躯干共用挂点
        for (var skin:event.getSkins()) {
            PlayerRenderer renderer=event.getSkin(skin);
            renderer.addLayer(new SuitGearLayer<>(renderer));
        }
        ArmorStandRenderer stand=event.getRenderer(EntityType.ARMOR_STAND);
        stand.addLayer(new SuitGearLayer<>(stand));
    }

    private SuitGearLayer(RenderLayerParent<T,M> parent) { super(parent); }

    private void draw(PoseStack pose,MultiBufferSource buffers,int light,ItemStack stack,boolean helmet) {
        if (!(stack.getItem() instanceof Suit piece)
                || piece.getType()!=(helmet?ArmorItem.Type.HELMET:ArmorItem.Type.CHESTPLATE)) return;
        var model=getParentModel();
        var out=ItemRenderer.getArmorFoilBuffer(buffers,MATERIAL,stack.hasFoil());
        pose.pushPose();
        // 小型盔甲架沿用原版 HumanoidModel 的两段缩放和枢轴偏移
        if (model.young) {
            float scale=helmet?.75f:.5f;
            pose.scale(scale,scale,scale);
            pose.translate(0,helmet?1f:1.5f,0);
        }
        (helmet?model.head:model.body).translateAndRotate(pose);
        pose.scale(.5f,.5f,.5f);
        for (var cube:helmet?FRAME:PACK) cube.compile(pose.last(),out,light,OverlayTexture.NO_OVERLAY,-1);
        pose.popPose();
    }

    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,T wearer,
            float stride,float speed,float partial,float age,float yaw,float pitch) {
        if (wearer.isSpectator()) return;
        draw(pose,buffers,light,wearer.getItemBySlot(EquipmentSlot.HEAD),true);
        draw(pose,buffers,light,wearer.getItemBySlot(EquipmentSlot.CHEST),false);
    }
}
