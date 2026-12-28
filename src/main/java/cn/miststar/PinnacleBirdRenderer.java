package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class PinnacleBirdRenderer extends EntityRenderer<PinnacleBird> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/pinnacle_bird.png");
    private final ModelPart model=PinnacleBirdParts.bake();

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PinnacleBird.TYPE.get(),PinnacleBirdRenderer::new);
    }

    private PinnacleBirdRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=1.5f*PinnacleBird.SIZE;
    }

    @Override public ResourceLocation getTextureLocation(PinnacleBird mob) { return SKIN; }

    private static float smooth(float v) {
        v=Mth.clamp(v,0,1);
        return v*v*(3-2*v);
    }

    @Override public void render(PinnacleBird mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        float glide=mob.spread(partial);
        float bank=Mth.clamp(Mth.wrapDegrees(mob.getYRot()-mob.yRotO)*.12f,-1,1);
        float ground=mob.grounded(partial);
        float flare=mob.braking(partial);
        float lift=mob.liftAngle(partial);
        float launch=mob.preparing()?glide:mob.climbing()?1-smooth(lift/85):0;
        float contact=mob.feeding() || mob.preparing()?1:flare;
        float landing=mob.feeding()?1-smooth(ground/10):flare;
        float squat=mob.feeding()?Mth.sin(Mth.PI*smooth(ground/13)):0;
        float peck=mob.feeding() && ground>=31 ? (float)Math.pow(Math.max(0,Mth.cos((ground-40)*Mth.TWO_PI/90)),3):0;
        // 接矿、咽下、歪头，认主后才伏低躯干。用同一组落脚补偿，避免和自行啄食叠加。
        float meal=mob.mealAge(partial),look=0;
        if (meal>=0) {
            float release=1-smooth((meal-16)/4);
            float bite=smooth(meal/3)*(1-smooth((meal-5)/4));
            look=mob.mealSide()*smooth((meal-6)/5)*release;
            float bow=mob.bows()?smooth((meal-10)/5)*release:0;
            squat=Mth.lerp(smooth(meal/3)*release,squat,bow);
            peck=peck*(1-smooth(meal/3)*release)+.8f*bite+.42f*bow;
        }
        float legs=glide*(1-contact);
        PinnacleBirdParts.animate(model,age,glide,glide,bank*(1-contact));
        var body=model.getChild("body");
        var head=body.getChild("head");
        var tail=body.getChild("tail");
        // 接地后躯干下沉，双足抵消身体位移。头颈向前探出，配合啄食声俯身。
        float sink=3.1f*squat+3.6f*peck;
        body.y+=3*(4*glide*contact+sink);
        body.xRot=body.xRot*(1-contact)-.12f*landing*(1-contact)+.43f*peck;
        body.zRot*=1-contact;
        // 前座第一人称让鸟颈略俯，给准星留出视线，不挪动骑手视点和交互射线
        var camera=entityRenderDispatcher.camera;
        if (!camera.isDetached() && camera.getEntity() instanceof net.minecraft.client.player.LocalPlayer rider
                && mob.getFirstPassenger()==rider) {
            head.y+=15;
            head.xRot+=.32f;
        } else head.xRot+=.17f*landing+.76f*peck-.68f*launch;
        head.yRot+=.33f*look;
        head.zRot+=.24f*look;
        head.z-=6*peck;
        head.y+=9*peck;
        tail.xRot+=.38f*landing-.28f*launch;
        tail.xScale=1+.42f*landing;
        for (int side:new int[]{-1,1}) {
            String suffix=side<0?"_n":"_p";
            var arm=body.getChild("arm"+suffix);
            var fore=arm.getChild("fore"+suffix);
            var hand=fore.getChild("hand"+suffix);
            var foot=body.getChild("foot"+suffix);
            float beat=Mth.sin(age*.46f)*.13f*landing;
            arm.yScale=1+.044f*glide*Mth.sin(age*.32f);
            arm.zRot-=side*(.38f*landing+beat+.23f*launch);
            fore.zRot+=side*(.14f*landing-beat*.55f);
            hand.xRot-=.46f*landing;
            hand.yRot+=side*.24f*landing;
            foot.xRot=-.89f*legs-body.xRot;
            // 用躯干俯仰的逆旋转固定落地脚踝，避免啄食时双脚滑动。
            float ankleY=14.9f-6.35f*legs-sink;
            float ankleZ=-.85f+4.35f*legs-2*landing*(1-contact);
            float tilt=body.xRot*contact;
            foot.y=3*(ankleY*Mth.cos(tilt)+ankleZ*Mth.sin(tilt));
            foot.z=3*(ankleZ*Mth.cos(tilt)-ankleY*Mth.sin(tilt));
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(PinnacleBird.SIZE,PinnacleBird.SIZE,PinnacleBird.SIZE);
        pose.translate(0,1.5,0);
        pose.mulPose(Axis.XP.rotationDegrees(lift));
        if (mob.deathTime>0) pose.mulPose(Axis.ZP.rotationDegrees(Math.min(90,5*(mob.deathTime+partial))));
        pose.translate(0,-1.5,0);
        pose.scale(1,-1,1);
        model.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        PinnacleBirdTrail.render(mob,yaw,partial,pose,buffers,entityRenderDispatcher.camera.getPosition());
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
