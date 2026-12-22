package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class RingLens extends BakedModelWrapper<BakedModel> {
    private static ShaderInstance lens;

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(()->ItemProperties.register(Wildlife.get(RiftRing.ID),Cocoon.id("cocoon_socket"),
                (stack,world,holder,seed)->RiftRing.anchor(stack).is(Wildlife.get(RiftRing.COCOON))?1f:0f));
    }

    @SubscribeEvent public static void register(RegisterShadersEvent event) throws java.io.IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),Cocoon.id("ring_lens"),
                DefaultVertexFormat.POSITION),s->lens=s);
    }

    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event) {
        event.getModels().computeIfPresent(new ModelResourceLocation(Cocoon.id(RiftRing.ID),"inventory"),
                (key,model)->new RingLens(model));
    }

    private RingLens(BakedModel model) { super(model); }

    // 物品谓词解析后仍让镶嵌形态走同一套手持变换。
    private final ItemOverrides variants=new ItemOverrides() {
        private RingLens socketed;
        @Override public BakedModel resolve(BakedModel model,ItemStack stack,ClientLevel level,LivingEntity owner,int seed) {
            var selected=originalModel.getOverrides().resolve(originalModel,stack,level,owner,seed);
            if (selected==null || selected==originalModel) return RingLens.this;
            if (socketed==null || socketed.originalModel!=selected) socketed=new RingLens(selected);
            return socketed;
        }
    };
    @Override public ItemOverrides getOverrides() { return variants; }

    @Override public BakedModel applyTransform(ItemDisplayContext view,PoseStack pose,boolean left) {
        var result=super.applyTransform(view,pose,left);
        if (lens!=null && view.firstPerson()) draw(pose.last().pose());
        return result;
    }

    // 已应用左右手、挥动、行走和模型姿态。此时物品尚未绘入，折射只影响背景。
    private static void draw(Matrix4f hand) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || !mc.options.getCameraType().isFirstPerson()) return;
        var target=mc.getMainRenderTarget();
        int w=target.width,h=target.height;
        var clip=new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(hand);
        // 戒台位于像素坐标 (11, 3)，沿实际模型局部坐标投影。
        clip.translate(3f/16,5f/16,0);
        if (clip.m33()<.1f) return;
        float x=clip.m30()/clip.m33(),y=clip.m31()/clip.m33();
        float ry=Math.min(.36f,.61f*hand.getColumn(1,new org.joml.Vector4f()).length()
                *RenderSystem.getProjectionMatrix().m11()/clip.m33());
        float rx=ry*h/w;
        if (ry<=0 || Math.abs(x)>1+rx || Math.abs(y)>1+ry) return;
        int texture=RenderSystem.getShaderTexture(0);
        var previous=RenderSystem.getShader();
        TransitView.Lens.capture((int)((1+x-rx)*w*.5f)-2,(int)((1+y-ry)*h*.5f)-2,
                (int)((1+x+rx)*w*.5f)+3,(int)((1+y+ry)*h*.5f)+3);
        RenderSystem.setShader(()->lens);
        lens.safeGetUniform("Area").set(x,y,rx,ry);
        lens.safeGetUniform("Phase").set((Util.getMillis()%4800)*.001308997f);
        RenderSystem.depthMask(false);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
        b.addVertex(-1,-1,0);
        b.addVertex(1,-1,0);
        b.addVertex(1,1,0);
        b.addVertex(-1,1,0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.setShaderTexture(0,texture);
        RenderSystem.setShader(()->previous);
    }
}
