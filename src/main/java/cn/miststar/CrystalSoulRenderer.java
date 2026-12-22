package cn.miststar;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class CrystalSoulRenderer extends EntityRenderer<CrystalSoul> {
    private static final ResourceLocation ATLAS=Cocoon.id("textures/entity/stellar_plasma_folk.png");
    private static final ResourceLocation MESH=Cocoon.id("assembly/stellar_plasma_folk.json");
    private static final String MODEL_HASH="f26d3d2b2ac0bf41bebfa035cbb85b3b8954cdbc2fc9d3a4d43ba41364a6c861";
    private static final String ATLAS_HASH="bb896a9fc9926d41b089b30ad4ab67908c342ad7e5e5a0747c6c5fabd3042265";
    private final Map<String,float[][]> parts=new HashMap<>();
    private final boolean exact;
    private long frame=Long.MIN_VALUE;
    private int nearest=-1;
    private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> scene;

    CrystalSoulRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=0;
        boolean verified=false;
        try (var stream=CrystalSoulRenderer.class.getResourceAsStream("/assets/miststar/"+MESH.getPath())) {
            if(stream==null) throw new EOFException();
            var source=stream.readAllBytes();
            var data=JsonParser.parseString(new String(source,StandardCharsets.UTF_8)).getAsJsonObject();
            var gson=new Gson();
            for (var e:data.entrySet())parts.put(e.getKey(),gson.fromJson(e.getValue(),float[][].class));
            try (var atlas=Minecraft.getInstance().getResourceManager().open(ATLAS)) {
                verified=MODEL_HASH.equals(digest(source)) && ATLAS_HASH.equals(digest(atlas.readAllBytes()));
            } catch(IOException | NoSuchAlgorithmException ignored) {verified=false;}
        } catch(IOException e){throw new UncheckedIOException(e);}
        exact=verified;
    }
    private static String digest(byte[] data) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
    @Override public ResourceLocation getTextureLocation(CrystalSoul m){return ATLAS;}
    @Override public boolean shouldRender(CrystalSoul m,Frustum f,double x,double y,double z) {
        return m.distanceToSqr(x,y,z)<64*64;
    }
    private boolean selected(CrystalSoul m) {
        var player=Minecraft.getInstance().player;
        if(player==null || player.level()!=m.level())return false;
        long t=m.level().getGameTime();
        if(t!=frame || scene!=m.level().dimension()){
            frame=t;
            scene=m.level().dimension();
            nearest=-1;
            double best=40*40;
            for(var link:player.level().getEntitiesOfClass(CrystalSoul.class,player.getBoundingBox().inflate(40))) {
                if(!link.isAlive() || link.isInvisibleTo(player))continue;
                double cost=link.owner()==player.getId()?-1:player.distanceToSqr(link);
                if(cost<best || cost==best && link.getId()<nearest) {nearest=link.getId();best=cost;}
            }
        }
        return nearest==m.getId();
    }

    private void draw(PoseStack.Pose pose,VertexConsumer out,String name,int light,int opacity) {
        for(float[] q:parts.get(name)) {
            for(int i=0;i<20;i+=5)out.addVertex(pose,q[i],q[i+1],q[i+2]).setColor(255,255,255,opacity)
                    .setUv(q[i+3],q[i+4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,q[20],q[21],q[22]);
        }
    }
    private void ring(CrystalSoul m,PoseStack s,MultiBufferSource buffers,int light,float time) {
        s.pushPose();
        s.translate(0,m.getBbHeight()*.5,0);
        s.mulPose(Axis.YP.rotation((float)m.heading()));
        float scale=m.getScale();
        s.scale(scale,scale,scale);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(ATLAS));
        draw(s.last(),out,"rim",light,255);
        draw(s.last(),out,"pointer",light,255);
        s.mulPose(Axis.ZP.rotationDegrees((m.owner()>=0?2.1f:.36f)*time));
        draw(s.last(),out,"dial",light,255);
        s.popPose();
    }
    @Override public void render(CrystalSoul m,float yaw,float partial,PoseStack s,MultiBufferSource buffers,int light) {
        if(m.isInvisible() || !m.isAlive())return;
        int study=m.study();
        boolean detail=study>0;
        if(!detail)ring(m,s,buffers,light,m.tickCount+partial);
        if(detail || study<0 && selected(m)) {
            s.pushPose();
            if(!detail) {
                var delta=m.view().subtract(m.position());
                s.translate(delta.x,delta.y,delta.z);
                s.mulPose(Axis.YP.rotation((float)(m.heading()+Math.PI)));
                float a=(float)(CrystalSoul.IMAGE_WIDTH*16/14);
                s.scale(a,a,a);
            }
            int ambient=detail?LightTexture.pack(3,3):light;
            draw(s.last(),buffers.getBuffer(RenderType.entityCutoutNoCull(ATLAS)),"body",ambient,255);
            // Alpha is carried on the vertex: the vanilla material discards low-alpha texture samples.
            // Only the prevalidated outward unit tiles exist in these two masks. Preserve depth testing.
            if(exact && m.replying() && (detail || m.level().getMaxLocalRawBrightness(m.blockPosition())<11)) {
                var out=buffers.getBuffer(RenderType.entityTranslucent(ATLAS));
                int recovery=LightTexture.pack(15,15);
                draw(s.last(),out,"peak",recovery,28);
                draw(s.last(),out,"shoulder",recovery,12);
            }
            s.popPose();
        }
        super.render(m,yaw,partial,s,buffers,light);
    }
}
