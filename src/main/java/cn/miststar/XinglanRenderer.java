package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.WeakHashMap;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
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

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Xinglan.TYPE.get(),XinglanRenderer::new);
    }

    private XinglanRenderer(EntityRendererProvider.Context context) {
        super(context,new Body(),.23f);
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
    }

    static final class Body extends EntityModel<Xinglan> {
        private final XinglanRig[] outfits=new XinglanRig[KEYS.length];
        private final WeakHashMap<Xinglan,XinglanRig.Motion> motions=new WeakHashMap<>();
        private XinglanRig active;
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
