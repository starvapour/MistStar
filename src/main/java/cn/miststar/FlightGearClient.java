package cn.miststar;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class FlightGearClient {
    private static int held;
    private static boolean jumping;

    @SubscribeEvent public static void thrust(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (p==null) { held=0; jumping=false; return; }
        if (mc.isPaused()) return;
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        boolean focused=mc.screen==null && mc.isWindowActive();
        boolean jump=focused && mc.options.keyJump.isDown();
        if (jump && !jumping && !p.onGround() && !p.getAbilities().mayfly && chest.is(Wildlife.get(FlightGear.PULSE))
                && EquipmentEnergy.get(chest)==0)
            p.displayClientMessage(Component.translatable("message.miststar.wings_empty"),true);
        jumping=jump;
        int keys=FlightGear.keys(p,jump,focused,mc.options.keySprint.isDown());
        FlightGear.steer(p,keys);
        if (keys!=held || keys!=0 && p.tickCount%10==0) FlightGear.send(keys);
        held=keys;
    }

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class Layers {
        @SubscribeEvent public static void add(EntityRenderersEvent.AddLayers event) {
            for (var skin:event.getSkins()) {
                PlayerRenderer renderer=event.getSkin(skin);
                renderer.addLayer(new Wings(renderer));
            }
        }
    }

    private static final class Wings extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> {
        private record Motion(FlightGear gear,float last,float open) {}
        private final java.util.Map<AbstractClientPlayer,Motion> poses=new java.util.WeakHashMap<>();
        private final java.util.Map<String,FlightWingModel> rigs=new java.util.HashMap<>();

        Wings(PlayerRenderer renderer) {
            super(renderer);
            rig(FlightGear.GLIDER,new float[]{55,66,78,88},new float[]{-8,5,19,34});
            rig(FlightGear.JET,new float[]{53,65,78,89},new float[]{-7,10,26,44});
            rig(FlightGear.PULSE,new float[]{52,64,77,91},new float[]{-16,-1,20,38});
            rig(FlightGear.STAR,new float[]{45,60,77,93},new float[]{-25,-7,20,48});
        }
        private void rig(String id,float[] folded,float[] open) {
            rigs.put(id,new FlightWingModel(id,folded,open));
        }

        @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,AbstractClientPlayer p,
                float stride,float speed,float partial,float age,float yaw,float pitch) {
            var chest=p.getItemBySlot(EquipmentSlot.CHEST);
            if (!(chest.getItem() instanceof FlightGear gear)) {
                poses.remove(p);
                return;
            }
            boolean active=gear.id.equals(FlightGear.STAR)
                    ? !p.onGround() && !p.isPassenger() && !p.isInWater() && !p.isInLava()
                    : p.isFallFlying() && (!gear.id.equals(FlightGear.PULSE) || EquipmentEnergy.get(chest)>0);
            float target=active?1:0;
            float time=p.tickCount+partial;
            var prior=poses.get(p);
            float spread=target;
            if (prior!=null && prior.gear==gear && time>=prior.last)
                spread=net.minecraft.util.Mth.approach(prior.open,target,(time-prior.last)*.14f);
            poses.put(p,new Motion(gear,time,spread));
            var vertices=ItemRenderer.getArmorFoilBuffer(buffers,RenderType.armorCutoutNoCull(gear.texture),chest.hasFoil());
            pose.pushPose();
            getParentModel().body.translateAndRotate(pose);
            rigs.get(gear.id).render(pose,vertices,buffers,light,p,chest,time,spread);
            pose.popPose();
        }
    }
}
