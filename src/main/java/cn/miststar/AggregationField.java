package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class AggregationField {
    private static final ResourceLocation SKIN=Cocoon.id("textures/block/aggregation_tank.png");
    private static final float DEG=(float)(Math.PI/180);
    private static ShaderInstance shader;
    private static Rig rig;

    // 每行是四个顶点、外法线、纹理矩形和独立灯带标记
    private record Rig(float[][] base,float[][] outer,float[][] middle,float[][] inner) {}

    @SubscribeEvent public static void register(RegisterShadersEvent event) throws IOException {
        var resources=event.getResourceProvider();
        try (var reader=resources.openAsReader(Cocoon.id("geometry/aggregation_tank.json"))) {
            rig=new Gson().fromJson(reader,Rig.class);
        }
        event.registerShader(new ShaderInstance(resources,Cocoon.id("aggregation_field"),DefaultVertexFormat.POSITION),
                loaded->shader=loaded);
    }

    static void render(String id,int amount,float partial,PoseStack stack,int light,ItemDisplayContext context) {
        if (rig==null || shader==null) return;
        var level=Minecraft.getInstance().level;
        boolean gui=context==ItemDisplayContext.GUI;
        float t=((level==null?0:level.getGameTime()%240)+partial)*(float)(Math.PI/120);
        var model=new Matrix4f(stack.last().pose()).translate(.5f,8.5f/16,.5f).scale(1f/16);
        var view=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(model);
        var projection=RenderSystem.getProjectionMatrix();
        var clip=new Matrix4f(projection).mul(view);
        if (clip.m33()<=0) return;
        float x=clip.m30()/clip.m33(),y=clip.m31()/clip.m33(),z=clip.m32()/clip.m33();
        float unit=(float)Math.sqrt(view.m00()*view.m00()+view.m01()*view.m01()+view.m02()*view.m02());
        float sx=Math.abs(projection.m00())*unit/clip.m33(),sy=Math.abs(projection.m11())*unit/clip.m33();
        if (Math.abs(x)>1+13*sx || Math.abs(y)>1+13*sy) return;
        // 三条轨道分别进动，内外环的锁扣沿相反方向经过
        float a=(float)Math.sin(t),b=(float)Math.cos(t);
        // 小图标固定交叉角度并保留环的自转，避免三环侧向重合
        var axis=gui?new Matrix4f(model).rotateY(-32*DEG).rotateX(-18*DEG):model;
        var outer=orbit(axis,gui?61:23*b-6,gui?33:17+7*a,t);
        var middle=orbit(axis,gui?-56:-46+19*a,gui?41:29+10*b,-2*t);
        var inner=orbit(axis,gui?4:61+14*(float)Math.cos(t+.6),gui?27:37-13*a,3*t);
        int lamp=HyperParticles.color(id)|0xff000000;
        float ambient=gui?1:.54f+.46f*Math.max(LightTexture.block(light),LightTexture.sky(light))/15f;
        int texture=RenderSystem.getShaderTexture(0);
        var previous=RenderSystem.getShader();
        boolean cull=GL11.glIsEnabled(GL11.GL_CULL_FACE),blend=GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),write=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(true);
        try {
            // 先写后环和底座，再采样其后景，前环始终由自己的深度遮住光场
            var mesh=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            faces(mesh,rig.base,model,lamp,ambient,context==null,0);
            int side=amount==0?0:-1;
            faces(mesh,rig.outer,outer,lamp,ambient,false,side);
            faces(mesh,rig.middle,middle,lamp,ambient,false,side);
            faces(mesh,rig.inner,inner,lamp,ambient,false,side);
            finish(mesh);
            if (amount==0) return;
            float fill=(float)Math.cbrt(Math.min(1.,(double)amount/HyperParticles.capacity()));
            float size=4.48f*(gui?.61f+.39f*fill:.32f+.68f*fill);
            int kind=HyperParticles.ids().indexOf(id)+1;
            field(kind,t,x,y,z,sx*size,sy*size,context==null);
            if (kind==3) {
                var plane=new Matrix4f(RenderSystem.getModelViewMatrix()).invert()
                        .translate(view.m30(),view.m31(),view.m32())
                        .scale(size*unit,-Math.copySign(size*unit,projection.m11()),1);
                CohesionCrystal.draw(plane,t,gui);
            }
            RenderSystem.depthMask(true);
            mesh=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            faces(mesh,rig.outer,outer,lamp,ambient,false,1);
            faces(mesh,rig.middle,middle,lamp,ambient,false,1);
            faces(mesh,rig.inner,inner,lamp,ambient,false,1);
            finish(mesh);
        } finally {
            RenderSystem.depthMask(write);
            if (cull) RenderSystem.enableCull();
            if (!depth) RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend();
            else RenderSystem.disableBlend();
            RenderSystem.setShaderTexture(0,texture);
            RenderSystem.setShader(()->previous);
        }
    }

    private static Matrix4f orbit(Matrix4f axis,float roll,float tilt,float phase) {
        return new Matrix4f(axis).rotateZ(roll*DEG).rotateX(tilt*DEG).rotateY(phase);
    }

    private static void finish(BufferBuilder mesh) {
        RenderSystem.disableBlend();
        RenderSystem.setShaderTexture(0,SKIN);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        BufferUploader.drawWithShader(mesh.buildOrThrow());
    }

    private static void faces(BufferBuilder mesh,float[][] quads,Matrix4f pose,int lamp,float ambient,boolean lightsOnly,int side) {
        var m=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose);
        float scale=1/(float)Math.sqrt(m.m00()*m.m00()+m.m01()*m.m01()+m.m02()*m.m02());
        float nx=(-.52f*m.m00()+.76f*m.m01()+.39f*m.m02())*scale;
        float ny=(-.52f*m.m10()+.76f*m.m11()+.39f*m.m12())*scale;
        float nz=(-.52f*m.m20()+.76f*m.m21()+.39f*m.m22())*scale;
        for (float[] q:quads) {
            if (lightsOnly && q[19]==0) continue;
            if (side!=0) {
                float distance=(q[0]+q[6])*m.m02()+(q[1]+q[7])*m.m12()+(q[2]+q[8])*m.m22();
                if ((distance>=0)!=(side>0)) continue;
            }
            int color=lamp;
            if (q[19]==0) {
                float diffuse=Math.max(0,nx*q[12]+ny*q[13]+nz*q[14]);
                int shade=Math.min(255,(int)((171+125*diffuse)*ambient));
                color=0xff000000|shade*0x010101;
            }
            mesh.addVertex(pose,q[0],q[1],q[2]).setUv(q[15],q[16]).setColor(color);
            mesh.addVertex(pose,q[3],q[4],q[5]).setUv(q[17],q[16]).setColor(color);
            mesh.addVertex(pose,q[6],q[7],q[8]).setUv(q[17],q[18]).setColor(color);
            mesh.addVertex(pose,q[9],q[10],q[11]).setUv(q[15],q[18]).setColor(color);
        }
    }

    private static void field(int kind,float phase,float x,float y,float z,float rx,float ry,boolean world) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        var target=Minecraft.getInstance().getMainRenderTarget();
        float w=target.width*.5f,h=target.height*.5f;
        // 只复制有折射的局部区域，物品视图和远景使用透明混合
        boolean capture=world && kind>=2 && kind<=4 && rx*w>=6 && Math.abs(x)<1+rx && Math.abs(y)<1+ry;
        if (capture) {
            float dx=rx*1.5f,dy=ry*1.5f;
            TransitView.Lens.capture((int)((1+x-dx)*w)-2,(int)((1+y-dy)*h)-2,
                    (int)((1+x+dx)*w)+3,(int)((1+y+dy)*h)+3);
        }
        shader.safeGetUniform("Area").set(x,y,rx,ry);
        shader.safeGetUniform("Radius").set(rx*.5f,ry*.5f);
        shader.safeGetUniform("Phase").set(phase);
        shader.safeGetUniform("Kind").set(kind);
        shader.safeGetUniform("Capture").set(capture?1:0);
        RenderSystem.setShader(()->shader);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
        b.addVertex(-1,-1,z);
        b.addVertex(1,-1,z);
        b.addVertex(1,1,z);
        b.addVertex(-1,1,z);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
