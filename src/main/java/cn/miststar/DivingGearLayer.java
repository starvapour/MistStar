package cn.miststar;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Map;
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
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class DivingGearLayer<T extends LivingEntity,M extends HumanoidModel<T>> extends RenderLayer<T,M> {
    private static final RenderType MATERIAL=RenderType.armorCutoutNoCull(Cocoon.id("textures/models/armor/diving_gear.png"));
    private final boolean slim;
    private final Rig rig;

    // 本地移动前消除松键后的竖直惯性，上浮和下潜沿用原版输入
    @SubscribeEvent public static void buoyancy(MovementInputUpdateEvent event) {
        var input=event.getInput();
        if (!input.jumping && !input.shiftKeyDown) DiveSuit.holdDepth(event.getEntity());
    }

    @SubscribeEvent public static void add(EntityRenderersEvent.AddLayers event) {
        var rig=new Rig();
        for (var skin:event.getSkins()) {
            PlayerRenderer renderer=event.getSkin(skin);
            renderer.addLayer(new DivingGearLayer<>(renderer,skin==PlayerSkin.Model.SLIM,rig));
        }
        ArmorStandRenderer stand=event.getRenderer(EntityType.ARMOR_STAND);
        stand.addLayer(new DivingGearLayer<>(stand,false,rig));
    }

    private DivingGearLayer(RenderLayerParent<T,M> parent,boolean slim,Rig rig) {
        super(parent);
        this.slim=slim;
        this.rig=rig;
    }

    private static final class Rig {
        private final ModelPart.Cube[] mask,pack,fin,glove,fine;
        private final ModelPart.Cube[][] gauge=new ModelPart.Cube[5][];

        Rig() {
            try (var reader=new InputStreamReader(DivingGearLayer.class.getResourceAsStream("/assets/miststar/diving/gear.json"),StandardCharsets.UTF_8)) {
                var groups=new Gson().fromJson(reader,new TypeToken<Map<String,float[][]>>(){});
                mask=read(groups,"mask");
                pack=read(groups,"pack");
                fin=read(groups,"fin");
                glove=read(groups,"glove");
                fine=read(groups,"slim");
                for (int i=0;i<gauge.length;i++) gauge[i]=read(groups,"air"+i);
            } catch (IOException ex) { throw new UncheckedIOException(ex); }
        }

        private static ModelPart.Cube[] read(Map<String,float[][]> groups,String name) {
            var boxes=groups.get(name);
            var cubes=new ModelPart.Cube[boxes.length];
            for (int i=0;i<boxes.length;i++) {
                var b=boxes[i];
                cubes[i]=new ModelPart.Cube((int)b[6],(int)b[7],b[0]-b[3]/2,b[1]-b[4]/2,b[2]-b[5]/2,
                        b[3],b[4],b[5],0,0,0,false,128,128,EnumSet.allOf(Direction.class));
            }
            return cubes;
        }
    }

    private static void draw(PoseStack pose,VertexConsumer out,int light,ModelPart.Cube[] parts) {
        for (var part:parts) part.compile(pose.last(),out,light,OverlayTexture.NO_OVERLAY,-1);
    }

    private static void bind(PoseStack pose,ModelPart bone) {
        pose.pushPose();
        bone.translateAndRotate(pose);
        pose.scale(.5f,.5f,.5f);
    }

    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,T wearer,
            float stride,float speed,float partial,float age,float yaw,float pitch) {
        if (wearer.isSpectator()) return;
        var model=getParentModel();
        ItemStack mask=wearer.getItemBySlot(EquipmentSlot.HEAD);
        if (mask.is(Wildlife.get("diving_helmet"))) {
            bind(pose,model.head);
            draw(pose,ItemRenderer.getArmorFoilBuffer(buffers,MATERIAL,mask.hasFoil()),light,rig.mask);
            pose.popPose();
        }
        ItemStack tank=wearer.getItemBySlot(EquipmentSlot.CHEST);
        if (tank.is(Wildlife.get("diving_chestplate"))) {
            var out=ItemRenderer.getArmorFoilBuffer(buffers,MATERIAL,tank.hasFoil());
            bind(pose,model.body);
            draw(pose,out,light,rig.pack);
            int air=DiveSuit.oxygen(tank);
            for (int i=0;i<rig.gauge.length && air*rig.gauge.length>i*DiveSuit.CAPACITY;i++)
                draw(pose,out,light,rig.gauge[i]);
            pose.popPose();
        }
        ItemStack fins=wearer.getItemBySlot(EquipmentSlot.FEET);
        if (fins.is(Wildlife.get("diving_boots"))) {
            var out=ItemRenderer.getArmorFoilBuffer(buffers,MATERIAL,fins.hasFoil());
            // 蹼根固定在脚尖，游动时交替屈伸，站立时保持鞋底净空
            float bend=wearer.isVisuallySwimming()?Mth.sin(age*.333f)*.18f:0;
            for (int side=-1;side<=1;side+=2) {
                bind(pose,side==1?model.leftLeg:model.rightLeg);
                pose.translate(0,1.31f,-.375f);
                pose.mulPose(Axis.XP.rotation(side*bend));
                pose.translate(0,-1.31f,.375f);
                draw(pose,out,light,rig.fin);
                pose.popPose();
            }
        }
        if (wearer instanceof Player player && DiveSuit.glovesVisible(player)) {
            var out=buffers.getBuffer(MATERIAL);
            boolean armored=tank.getItem() instanceof ArmorItem;
            boolean narrow=slim && !armored;
            for (int side=-1;side<=1;side+=2) {
                bind(pose,side==1?model.leftArm:model.rightArm);
                pose.translate(side*(narrow?1:2)/16f,0,0);
                if (armored) pose.scale(1.22f,1.1f,1.22f);
                draw(pose,out,light,narrow?rig.fine:rig.glove);
                pose.popPose();
            }
        }
    }
}
