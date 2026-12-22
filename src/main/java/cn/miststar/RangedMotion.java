package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class RangedMotion implements IClientItemExtensions {
    private static final int STEPS=26;
    private static final float GRIP_YAW=.45f;
    public static final EnumProxy<HumanoidModel.ArmPose> DRAW=new EnumProxy<>(
            HumanoidModel.ArmPose.class,true,(IArmPoseTransformer)(model,user,arm)->{
        boolean right=arm==HumanoidArm.RIGHT;
        var grip=right?model.rightArm:model.leftArm;
        var pull=right?model.leftArm:model.rightArm;
        float sign=right?1:-1;
        float t=charge(user);
        grip.yRot=model.head.yRot-sign*GRIP_YAW;
        grip.xRot=model.head.xRot-Mth.HALF_PI;
        pull.yRot=model.head.yRot+sign*(.79f+.27f*t);
        pull.xRot=model.head.xRot-Mth.HALF_PI-.37f-.06f*t;
    });
    public static final EnumProxy<HumanoidModel.ArmPose> BLOW=new EnumProxy<>(
            HumanoidModel.ArmPose.class,true,(IArmPoseTransformer)(model,user,arm)->{
        boolean right=arm==HumanoidArm.RIGHT;
        var grip=right?model.rightArm:model.leftArm;
        var brace=right?model.leftArm:model.rightArm;
        float sign=right?1:-1;
        float lift=1-charge(user);
        grip.yRot=model.head.yRot-sign*GRIP_YAW;
        grip.xRot=model.head.xRot-Mth.HALF_PI+.18f*lift;
        brace.yRot=model.head.yRot+sign*(.50f-.09f*lift);
        brace.xRot=model.head.xRot-Mth.HALF_PI-.27f+.22f*lift;
    });

    private static float charge(LivingEntity user) {
        var stack=user.getUseItem();
        float partial=Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return Math.min(1,(user.getTicksUsingItem()+partial)/((RangedGear)stack.getItem()).drawTicks(stack));
    }

    @SubscribeEvent public static void register(RegisterClientExtensionsEvent event) {
        event.registerItem(new RangedMotion(),Wildlife.get(RangedGear.SLING),Wildlife.get(RangedGear.PIPE));
    }

    @Override public HumanoidModel.ArmPose getArmPose(LivingEntity user,InteractionHand hand,ItemStack stack) {
        if (user.getUseItem()!=stack) return null;
        return stack.is(Wildlife.get(RangedGear.PIPE))?BLOW.getValue():DRAW.getValue();
    }

    @Override public boolean applyForgeHandTransform(PoseStack pose,LocalPlayer player,HumanoidArm arm,
                                                     ItemStack stack,float partial,float equip,float swing) {
        return player.getUseItem()==stack;
    }

    @SubscribeEvent public static void hand(RenderHandEvent event) {
        var user=Minecraft.getInstance().player;
        var active=user.getUseItem();
        if (user.getUsedItemHand()!=event.getHand()
                && (active.is(Wildlife.get(RangedGear.SLING)) || active.is(Wildlife.get(RangedGear.PIPE))))
            event.setCanceled(true);
    }

    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event) {
        for (String id:new String[]{RangedGear.SLING,RangedGear.PIPE})
            event.getModels().computeIfPresent(new ModelResourceLocation(Cocoon.id(id),"inventory"),
                    (key,icon)->new HeldModel(icon,id.equals(RangedGear.PIPE)));
    }

    private static final class HeldModel extends BakedModelWrapper<BakedModel> {
        private final Frame[] frames=new Frame[STEPS+1];
        private final ItemOverrides variants=new ItemOverrides() {
            @Override public BakedModel resolve(BakedModel model,ItemStack stack,ClientLevel level,LivingEntity user,int seed) {
                if (user==null || user.getUseItem()!=stack) return originalModel;
                return frames[(int)(charge(user)*STEPS)];
            }
        };

        HeldModel(BakedModel icon,boolean pipe) {
            super(icon);
            // 吹筒全程共用刚性管身，弹弓随拉距分别烘焙
            var sprite=icon.getParticleIcon();
            var barrel=pipe?new Shape(sprite).blowpipe():null;
            for (int i=0;i<=STEPS;i++) {
                float t=(float)i/STEPS;
                frames[i]=new Frame(icon,pipe?barrel:new Shape(sprite).sling(t),pipe,t);
            }
        }

        @Override public ItemOverrides getOverrides() { return variants; }
    }

    private static final class Frame extends BakedModelWrapper<BakedModel> {
        private final BakedModel held;
        private final boolean pipe;
        private final float draw;

        Frame(BakedModel icon,BakedModel held,boolean pipe,float draw) {
            super(icon);
            this.held=held;
            this.pipe=pipe;
            this.draw=draw;
        }

        @Override public BakedModel applyTransform(ItemDisplayContext view,PoseStack pose,boolean left) {
            int sign=left?-1:1;
            if (view.firstPerson()) {
                if (pipe) {
                    // 吹口向嘴边收拢，瞄准时在准星下方留出视野
                    float lift=1-draw;
                    pose.translate(sign*(.056f+.135f*lift),-.10f-.14f*lift,-.48f-.06f*lift);
                    pose.mulPose(Axis.YP.rotation(sign*.09f));
                    pose.mulPose(Axis.XP.rotation(.055f-.22f*lift));
                    pose.scale(.60f,.60f,.60f);
                } else {
                    pose.translate(sign*(.16f-.09f*draw),-.31f+.075f*draw,-.68f-.10f*draw);
                    pose.scale(.47f,.47f,.47f);
                }
            } else if (view==ItemDisplayContext.THIRD_PERSON_LEFT_HAND || view==ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
                // 握柄跟着前伸的手，抵消手臂内收角使弹道朝前
                pose.mulPose(Axis.YP.rotation(-sign*GRIP_YAW));
                if (pipe) {
                    pose.translate(-sign*.095f,.035f,0);
                    pose.scale(.58f,.58f,.58f);
                } else pose.scale(.52f,.52f,.39f);
            } else return super.applyTransform(view,pose,left);
            return held;
        }
    }

    private static final class Shape {
        private final FaceBakery faces=new FaceBakery();
        private final TextureAtlasSprite sprite;
        private final SimpleBakedModel.Builder model;

        Shape(TextureAtlasSprite sprite) {
            this.sprite=sprite;
            model=new SimpleBakedModel.Builder(false,true,true,ItemTransforms.NO_TRANSFORMS,ItemOverrides.EMPTY).particle(sprite);
        }

        // 直接取各自图标上的材质色块，模型坐标以原版像素为单位
        private void box(float x,float y,float z,float w,float h,float d,int u,int v,int du,int dv,
                         Direction.Axis axis,float degrees) {
            var lo=new Vector3f(x-w/2,y-h/2,z-d/2);
            var hi=new Vector3f(x+w/2,y+h/2,z+d/2);
            var rotation=degrees==0?null:new BlockElementRotation(new Vector3f(x,y,z).div(16),axis,degrees,false);
            var face=new BlockElementFace(null,-1,"#layer0",new BlockFaceUV(new float[]{u,v,u+du,v+dv},0));
            for (var side:Direction.values())
                model.addUnculledFace(faces.bakeQuad(lo,hi,face,sprite,side,BlockModelRotation.X0_Y0,rotation,true));
        }

        private void box(float x,float y,float z,float w,float h,float d,int u,int v,int du,int dv) {
            box(x,y,z,w,h,d,u,v,du,dv,Direction.Axis.Y,0);
        }

        // 四壁沿前后轴拼合，保留贯通的吹口和筒口
        private void tube(float start,float end,float width,int u,int v,int du,int dv) {
            float wall=(width-.82f)/2,offset=(width-wall)/2;
            float z=(start+end)/2,len=end-start;
            for (int side:new int[]{-1,1}) {
                box(8,8+side*offset,z,width,wall,len,u,v,du,dv);
                box(8+side*offset,8,z,wall,.82f,len,u,v,du,dv);
            }
        }

        BakedModel blowpipe() {
            tube(-3.25f,-2.6f,2.36f,11,1,3,1);
            tube(-2.6f,-1,1.96f,8,5,2,2);
            tube(1.5f,9.5f,1.96f,7,5,3,2);
            tube(12,15.5f,1.96f,4,10,2,2);
            for (float z:new float[]{-1,9.5f}) {
                tube(z,z+.55f,2.4f,6,7,2,1);
                tube(z+.55f,z+1.95f,2.25f,9,4,2,2);
                tube(z+1.95f,z+2.5f,2.4f,6,7,2,1);
                box(9.13f,7.48f,z+1.25f,.44f,.78f,.83f,5,8,2,1);
            }
            tube(15.5f,16.25f,2.14f,2,10,2,2);
            tube(16.25f,17.5f,1.55f,3,11,2,1);
            return model.build(RenderTypeGroup.EMPTY);
        }

        BakedModel sling(float t) {
            box(8,4.5f,8,2.1f,7,1.95f,6,5,2,3);
            box(8,1.5f,8,2.4f,1.2f,2.2f,8,9,3,2);
            box(8,3.9f,8,2.24f,3.5f,2.12f,6,3,2,2);
            box(8,6.8f,8,3.2f,1.6f,2.2f,6,2,3,1);
            float depth=2+8*t;
            for (int side:new int[]{-1,1}) {
                float x=8+side*4.25f;
                box(8+side*2.25f,8.9f,8,1.9f,5.8f,1.8f,6,5,2,3,Direction.Axis.Z,-side*45);
                box(x,12.1f,8,1.8f,4.5f,1.9f,6,5,2,3);
                box(x,14.25f,8,1.84f,.75f,1.94f,6,2,3,1);
                box(x,13,8,2.15f,1.8f,2.24f,6,3,2,2);
                box(x,13,9.07f,1.1f,1.1f,.5f,9,3,2,1);
                // 绕弹带中点旋转，随皮兜后移保持两端分别贴住叉尖与兜耳
                float length=Mth.sqrt(depth*depth+2.9f*2.9f);
                float angle=(float)Math.toDegrees(Math.atan2(-side*2.9f,depth));
                box(8+side*2.8f,13,9+depth/2,.55f,.88f-.26f*t,length+.3f,9,3,2,1,Direction.Axis.Y,angle);
                box(8+side*1.35f,13,9+depth,.65f,1.35f,1.3f,6,3,2,2);
            }
            box(8,12.46f,9+depth,2.85f,.75f,1.9f,8,9,3,2);
            box(8,13.33f,8.75f+depth,2.15f,1.72f,1.7f,10,5,2,2);
            box(8,14.18f,8.75f+depth,1.35f,.38f,1.12f,10,5,2,1);
            box(8,12.87f,9.84f+depth,2.48f,1.14f,.55f,8,9,3,2);
            return model.build(RenderTypeGroup.EMPTY);
        }
    }
}
