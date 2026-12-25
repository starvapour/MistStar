package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class XinglanRenderer extends MobRenderer<Xinglan,XinglanRenderer.Body> {
    private static final String[] KEYS={"xinglan","xinglan_unhooded"};
    private static final ResourceLocation[] SKINS={
            Cocoon.id("textures/gui/portraits/xinglan.png"),
            Cocoon.id("textures/entity/xinglan_unhooded.png")
    };
    private static final ResourceLocation PISTOL_TEX=Cocoon.id("textures/entity/xinglan_pistol.png");
    private final ModelPart pistol;

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Xinglan.TYPE.get(),XinglanRenderer::new);
    }

    private XinglanRenderer(EntityRendererProvider.Context context) {
        super(context,new Body(),.23f);
        pistol=buildPistol();
    }

    // 精细雕塑版银白色电磁手枪（22 块立体像素构件：斜角握把与超微型电池窗、护弓扳机、分层滑套、散热凹槽、双叉电磁导轨、分段电感线圈与红点全息镜）
    private static ModelPart buildPistol() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        // 1. 倾斜人体工学深钛握把 + 侧窗超微型电池核心 + 底部银色弹匣托
        var grip=root.addOrReplaceChild("grip",CubeListBuilder.create()
                .texOffs(32,0).addBox(-1.15f,-.2f,-1.45f,2.3f,4.4f,2.6f)
                .texOffs(0,32).addBox(-1.26f,.7f,-.85f,2.52f,2.1f,1.2f)
                .texOffs(0,0).addBox(-1.35f,3.95f,-1.65f,2.7f,.65f,3.0f),
                PartPose.rotation(.24f,0,0));
        grip.addOrReplaceChild("beavertail",CubeListBuilder.create().texOffs(32,0).addBox(-.95f,-1.1f,.45f,1.9f,1.2f,1.25f),PartPose.ZERO);
        // 2. 扳机护弓与细巧银色扳机
        root.addOrReplaceChild("guard_bot",CubeListBuilder.create().texOffs(32,0).addBox(-.55f,1.45f,-3.95f,1.1f,.45f,2.75f),PartPose.ZERO);
        root.addOrReplaceChild("guard_front",CubeListBuilder.create().texOffs(32,0).addBox(-.55f,-.25f,-3.95f,1.1f,1.95f,.45f),PartPose.ZERO);
        root.addOrReplaceChild("trigger",CubeListBuilder.create().texOffs(0,0).addBox(-.22f,.15f,-2.55f,.44f,1.05f,.35f),PartPose.rotation(.24f,0,0));
        // 3. 深钛下机匣与下挂电容模块
        root.addOrReplaceChild("lower_frame",CubeListBuilder.create()
                .texOffs(32,0).addBox(-1.25f,-1.25f,-7.4f,2.5f,1.35f,8.6f)
                .texOffs(0,16).addBox(-1.0f,-.25f,-8.1f,2.0f,1.05f,4.1f),PartPose.ZERO);
        // 4. 分层拉丝银白上滑套 + 尾部斜切电容盖 + 星岚绯红状态指示灯
        root.addOrReplaceChild("upper_slide",CubeListBuilder.create()
                .texOffs(0,0).addBox(-1.45f,-3.1f,-6.2f,2.9f,1.95f,7.5f)
                .texOffs(0,0).addBox(-1.15f,-3.65f,-5.6f,2.3f,.65f,6.6f),PartPose.ZERO);
        root.addOrReplaceChild("rear_cap",CubeListBuilder.create()
                .texOffs(32,0).addBox(-1.25f,-2.85f,1.1f,2.5f,1.65f,.85f)
                .texOffs(32,32).addBox(-.65f,-2.55f,1.85f,1.3f,.55f,.25f),PartPose.ZERO);
        // 5. 前伸双叉电磁轨道护罩（上下分离，中露青蓝加速核）+ 三道分段银白加速线圈环 + 枪口制退发射环
        root.addOrReplaceChild("rail_top",CubeListBuilder.create().texOffs(0,0).addBox(-1.2f,-3.45f,-11.4f,2.4f,.95f,5.4f),PartPose.ZERO);
        root.addOrReplaceChild("rail_bot",CubeListBuilder.create().texOffs(0,16).addBox(-1.1f,-1.45f,-10.9f,2.2f,.95f,4.9f),PartPose.ZERO);
        root.addOrReplaceChild("plasma_core",CubeListBuilder.create()
                .texOffs(0,32).addBox(-.68f,-2.65f,-11.6f,1.36f,1.35f,6.0f),PartPose.ZERO);
        root.addOrReplaceChild("coils",CubeListBuilder.create()
                .texOffs(0,0).addBox(-1.42f,-2.9f,-7.3f,2.84f,1.85f,.55f)
                .texOffs(0,0).addBox(-1.42f,-2.9f,-9.0f,2.84f,1.85f,.55f)
                .texOffs(0,0).addBox(-1.42f,-2.9f,-10.5f,2.84f,1.85f,.55f),PartPose.ZERO);
        root.addOrReplaceChild("muzzle",CubeListBuilder.create()
                .texOffs(32,0).addBox(-1.3f,-3.15f,-11.9f,2.6f,2.35f,.55f)
                .texOffs(0,32).addBox(-.55f,-2.45f,-12.05f,1.1f,1.05f,.25f),PartPose.ZERO);
        // 6. 低矮开放式全息红点瞄准镜（左右银钛镜框 + 透明青镀膜绯红准星）
        root.addOrReplaceChild("optic",CubeListBuilder.create()
                .texOffs(32,0).addBox(-1.05f,-4.0f,-3.4f,2.1f,.45f,2.4f)
                .texOffs(0,0).addBox(-1.05f,-5.1f,-3.2f,.32f,1.15f,2.0f)
                .texOffs(0,0).addBox(.73f,-5.1f,-3.2f,.32f,1.15f,2.0f)
                .texOffs(0,0).addBox(-1.05f,-5.25f,-3.2f,2.1f,.28f,2.0f)
                .texOffs(48,32).addBox(-.7f,-4.95f,-2.35f,1.4f,.95f,.18f),PartPose.ZERO);
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }

    private static int look(Xinglan actor) {
        int id=actor.skin();
        return id>=0 && id<KEYS.length?id:0;
    }

    @Override public ResourceLocation getTextureLocation(Xinglan actor) { return SKINS[look(actor)]; }

    @Override protected int getBlockLightLevel(Xinglan actor,BlockPos pos) {
        return Math.max(7,super.getBlockLightLevel(actor,pos));
    }

    @Override public void render(Xinglan actor,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        model.distance=actor.isAddedToLevel()?entityRenderDispatcher.distanceToSqr(actor):0;
        if (actor.deathTime>0) {
            BossDissolve.render(actor,model,getTextureLocation(actor),partial,pose,buffers,model.distance);
            return;
        }
        super.render(actor,yaw,partial,pose,buffers,light);
        if (!actor.isInvisible() && actor.isAlive() && (actor.action()==2 || actor.action()==5)) {
            renderHeldProp(actor,partial,pose,buffers,light);
        }
    }

    // 掏枪射击时在星岚右手渲染银白电磁手枪，读条全视者之羽时高举真实全视者之羽
    private void renderHeldProp(Xinglan actor,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (model.active==null) return;
        pose.pushPose();
        float bodyYaw=Mth.rotLerp(partial,actor.yBodyRotO,actor.yBodyRot);
        pose.mulPose(Axis.YP.rotationDegrees(180f-bodyYaw));
        float sc=actor.getScale();
        pose.scale(sc,sc,sc);
        pose.scale(-1f,-1f,1f);
        pose.translate(0,-1.501f,0);
        model.active.transformRightHand(pose);
        if (actor.action()==2) {
            // 抬臂绕 X 轴旋转 -90° 朝向前方，此处绕 X 轴转回 +90° 使枪口水平笔直对准前方、瞄具朝上、握把贴合掌心
            pose.translate(0,.12f,.02f);
            pose.mulPose(Axis.XP.rotationDegrees(90f));
            pose.scale(.30f,.30f,.30f);
            pistol.render(pose,buffers.getBuffer(RenderType.entityTranslucent(PISTOL_TEX)),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
        } else {
            pose.translate(0,.22f,-.02f);
            pose.mulPose(Axis.XP.rotationDegrees(180f));
            pose.mulPose(Axis.ZP.rotationDegrees(-25f+6f*Mth.sin((actor.tickCount+partial)*.18f)));
            pose.scale(1.15f,1.15f,1.15f);
            var opt=BuiltInRegistries.ITEM.getOptional(Cocoon.id("admin_feather"));
            if (opt.isPresent()) {
                Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(opt.get()),
                        ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,
                        pose,buffers,actor.level(),actor.getId());
            } else {
                pose.translate(-.5,-.5,-.5);
                AdminFeatherRenderer.render3D(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,pose,buffers,OverlayTexture.NO_OVERLAY);
            }
        }
        pose.popPose();
    }

    static final class Body extends EntityModel<Xinglan> {
        private final XinglanRig[] outfits=new XinglanRig[KEYS.length];
        private final WeakHashMap<Xinglan,XinglanRig.Motion> motions=new WeakHashMap<>();
        XinglanRig active;
        private double distance;

        @Override public void setupAnim(Xinglan actor,float walk,float speed,float age,float yaw,float pitch) {
            int index=look(actor);
            if (outfits[index]==null) outfits[index]=new XinglanRig(KEYS[index],SKINS[index]);
            active=outfits[index];
            active.detail(distance);
            var motion=motions.computeIfAbsent(actor,a->new XinglanRig.Motion());
            active.pose(actor,motion,walk,speed,age,yaw,pitch);
        }

        @Override public void renderToBuffer(PoseStack pose,VertexConsumer out,int light,int overlay,int tint) {
            active.draw(pose,out,light,overlay,tint);
        }
    }
}
