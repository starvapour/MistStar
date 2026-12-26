package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumSet;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ArmorItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class RingAppearanceClient {
    private static final RenderType MATERIAL=RenderType.entityCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/misc/white.png"));

    @SubscribeEvent public static void add(EntityRenderersEvent.AddLayers event) {
        for (var skin:event.getSkins()) {
            PlayerRenderer renderer=event.getSkin(skin);
            if (renderer!=null) renderer.addLayer(new Band(renderer,skin==PlayerSkin.Model.SLIM));
        }
    }

    private record Facet(ModelPart.Cube cube,int empty,int socketed,boolean glow) {
        Facet(float x,float y,float z,float w,float h,float d,int color) {
            this(x,y,z,w,h,d,color,color,false);
        }

        Facet(float x,float y,float z,float w,float h,float d,int empty,int socketed,boolean glow) {
            this(new ModelPart.Cube(0,0,x-w/2,y-h/2,z-d/2,w,h,d,0,0,0,false,32,32,
                    EnumSet.allOf(Direction.class)),empty|0xff000000,socketed|0xff000000,glow);
        }
    }

    private static final class Band extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> {
        private final Facet[] left,right,armoredLeft,armoredRight;

        Band(PlayerRenderer renderer,boolean slim) {
            super(renderer);
            left=shape(1,slim,false);
            right=shape(-1,slim,false);
            armoredLeft=shape(1,false,true);
            armoredRight=shape(-1,false,true);
        }

        // 细臂和普通臂的内侧边都在距枢轴一像素处，盔甲使用普通臂外扩一像素
        private static Facet[] shape(int side,boolean slim,boolean armor) {
            float x=side*(slim?.5f:1f);
            float h=7.65f;
            float depth=armor?3.10f:2.34f;
            float width=slim?depth-.5f:depth;
            float outer=x+side*width;
            // 色阶沿用光戒贴图，外侧戒台在镶嵌后由青色转为紫色
            return new Facet[]{
                new Facet(x,h,-depth,width*2,1.04f,.26f,0xffb955),
                new Facet(x,h,depth,width*2,1.04f,.26f,0xce823e),
                new Facet(x-side*width,h,0,.26f,1.04f,depth*2,0x975235),
                new Facet(outer,h,0,.26f,1.04f,depth*2,0xffb955),
                new Facet(x,h+.36f,-depth-.14f,width*2,.32f,.08f,0x975235),
                new Facet(outer+side*.14f,h+.36f,0,.08f,.32f,depth*2,0xce823e),
                new Facet(x-side*.28f,h-.22f,-depth-.15f,1.36f,.41f,.10f,0xfff0a4),
                new Facet(outer+side*.16f,h,-.45f,.51f,1.70f,2.03f,0x58333a),
                new Facet(outer+side*.40f,h,-.45f,.27f,1.45f,1.81f,0xfff0a4),
                new Facet(outer+side*.59f,h,-.45f,.24f,1.09f,1.26f,0x1bbccf,0x7948ba,true),
                new Facet(outer+side*.73f,h-.15f,-.62f,.18f,.54f,.65f,0x7cfcf7,0xca8eff,true),
                new Facet(outer+side*.83f,h-.27f,-.74f,.08f,.23f,.24f,0xffffff,0xfce1ff,true)
            };
        }

        @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,AbstractClientPlayer player,
                float stride,float speed,float partial,float age,float yaw,float pitch) {
            if (player.isInvisible() || player.isSpectator()) return;
            byte look=RingAppearance.look(player);
            if (look==RingAppearance.HIDDEN) return;
            boolean onLeft=player.getMainArm()==HumanoidArm.RIGHT;
            ModelPart arm=onLeft?getParentModel().leftArm:getParentModel().rightArm;
            if (!arm.visible || arm.skipDraw) return;
            boolean armor=player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmorItem;
            var facets=armor?(onLeft?armoredLeft:armoredRight):(onLeft?left:right);
            var vertices=buffers.getBuffer(MATERIAL);
            pose.pushPose();
            arm.translateAndRotate(pose);
            for (var part:facets) {
                int color=look==RingAppearance.SOCKETED?part.socketed:part.empty;
                part.cube.compile(pose.last(),vertices,part.glow?LightTexture.FULL_BRIGHT:light,OverlayTexture.NO_OVERLAY,color);
            }
            pose.popPose();
        }
    }
}
