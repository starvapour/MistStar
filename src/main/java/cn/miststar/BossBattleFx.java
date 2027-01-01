package cn.miststar;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

// 基于 512x512 软边特效图集与动态 UV 滚动的三维首领战视觉系统
final class BossBattleFx {
    private static final ResourceLocation ATLAS=Cocoon.id("textures/entity/boss_vfx.png");
    private static final ResourceLocation WORMHOLE_LENS=Cocoon.id("textures/entity/wormhole_lensing.png");
    private static final ResourceLocation WORMHOLE_DISK=Cocoon.id("textures/entity/wormhole_disk.png");
    // 4x4 图集坐标索引：gx + gy*4
    private static final int T_FROST_RUNE=0, T_ASTROLABE=1, T_FLAME_SHEET=2, T_PLASMA=3;
    private static final int T_SOFT_LANE=4, T_CRESCENT=5, T_STARBURST=6, T_LOTUS=7;
    private static final int T_FEATHER=8, T_WARN_RING=9, T_BEAM=10, T_GLOW=11;
    private static final int T_NANOCLOUD=12, T_WORMHOLE=13, T_HEX_SHIELD=14, T_NEEDLE=15;

    // 长明特效类型
    static final byte CM_WARN_HAIR=1, CM_STRIKE_HAIR=2, CM_PHASE=7, CM_SWARM=8,
            CM_NEEDLE_WARN=9, CM_NEEDLE_FLY=10, CM_BOULDER_SUMMON=11, CM_BOULDER_SLAM=12,
            CM_CLONE_SUMMON=13, CM_CLONE_BREAK=14, CM_BOMBER_BOOM=15, CM_SMOKE=16;

    // 星岚特效类型
    static final byte XL_PISTOL_AIM=21, XL_PISTOL_BEAM=22, XL_LATTICE_DASH=23, XL_LATTICE_BOLT=24,
            XL_NANO_DRIFT=25, XL_NANO_CLOUD=26, XL_BOMB_ARC=27, XL_BOMB_TICK=28, XL_BOMB_BOOM=29,
            XL_LIGHTNING_WARN=30, XL_LIGHTNING_STRIKE=31, XL_FEATHER_SHIELD=32, XL_FEATHER_BURST=33,
            XL_WORMHOLE=34, XL_WORMHOLE_WARP=35, XL_ILLUSION=36, XL_OVERLOAD=37, XL_PHASE=38;

    static final byte BLINK=40, CLEAR_BOSS=99;

    record Cue(int bossId,byte kind,Vec3 from,Vec3 to,float radius,int durationTicks,byte phase) implements CustomPacketPayload {
        static final Type<Cue> TYPE=MiststarPayloads.type("boss_fx");
        @Override public Type<Cue> type() {return TYPE;}
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Cue.TYPE,StreamCodec.ofMember(
                (s,b)->{
                    b.writeVarInt(s.bossId);
                    b.writeByte(s.kind);
                    b.writeVec3(s.from);
                    b.writeVec3(s.to);
                    b.writeFloat(s.radius);
                    b.writeVarInt(s.durationTicks);
                    b.writeByte(s.phase);
                },
                b->new Cue(b.readVarInt(),b.readByte(),b.readVec3(),b.readVec3(),b.readFloat(),b.readVarInt(),b.readByte())),
                (s,ctx)->View.receive(s));
    }

    static void sendPlayer(ServerPlayer p,Entity boss,byte kind,Vec3 from,Vec3 to,float radius,int ticks,int phase) {
        PacketDistributor.sendToPlayer(p,new Cue(boss.getId(),kind,from,to,radius,ticks,(byte)phase));
    }

    static void sendArena(Entity boss,byte kind,Vec3 from,Vec3 to,float radius,int ticks,int phase) {
        PacketDistributor.sendToPlayersTrackingEntity(boss,new Cue(boss.getId(),kind,from,to,radius,ticks,(byte)phase));
    }

    static void clearBoss(Entity boss) {
        PacketDistributor.sendToPlayersTrackingEntity(boss,new Cue(boss.getId(),CLEAR_BOSS,Vec3.ZERO,Vec3.ZERO,0,0,(byte)0));
    }

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class View {
        private static final ResourceLocation NEEDLE_TEX=Cocoon.id("textures/entity/abyssal_needle_swimmer.png");
        private static ModelPart needleModel;
        private static ShaderInstance wormholeLens;
        private record Fx(Cue cue,long startMs,long durationMs,int seed) {}
        private static final List<Fx> active=new ArrayList<>();
        private static int seedSeq;

        @SubscribeEvent public static void registerShaders(RegisterShadersEvent event) throws java.io.IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),Cocoon.id("wormhole_lens"),
                    DefaultVertexFormat.POSITION),s->wormholeLens=s);
        }

        static void receive(Cue cue) {
            if (cue.kind()==CLEAR_BOSS) {
                active.removeIf(f->f.cue().bossId()==cue.bossId());
                return;
            }
            if (active.size()>=160) active.removeFirst();
            long dur=Math.max(120L,cue.durationTicks()*50L);
            active.add(new Fx(cue,Util.getMillis(),dur,++seedSeq));
        }

        @SubscribeEvent public static void unload(LevelEvent.Unload event) {
            if (event.getLevel().isClientSide()) active.clear();
        }

        @SubscribeEvent public static void render(RenderLevelStageEvent event) {
            if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
            var mc=Minecraft.getInstance();
            var level=mc.level;
            if (level==null) return;
            long now=Util.getMillis();
            active.removeIf(f->now-f.startMs()>=f.durationMs());

            var eye=event.getCamera().getPosition();
            float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
            float time=(level.getGameTime()%24000+partial)*.05f;
            var camRot=event.getCamera().rotation();
            var right=new Vector3f(1,0,0).rotate(camRot);
            var up=new Vector3f(0,1,0).rotate(camRot);

            List<Xinglan> xinglans=new ArrayList<>();
            for (var entity:level.entitiesForRendering()) {
                if (entity.distanceToSqr(eye)>88*88 || !entity.isAlive()) continue;
                if (entity instanceof Xinglan xl && xl.battlePhase()>0) xinglans.add(xl);
            }
            if (active.isEmpty() && xinglans.isEmpty()) return;

            var m=new Matrix4f();
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.disableCull();
            RenderSystem.depthMask(false);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0,ATLAS);

            // 第一遍（常规透明混合）：绘制微机械暗雾基底与长明大范围浓烟幕
            boolean hasDark=false;
            for (var fx:active) {
                byte k=fx.cue().kind();
                if (k==XL_NANO_CLOUD || k==CM_SMOKE) { hasDark=true; break; }
            }
            if (hasDark) {
                RenderSystem.defaultBlendFunc();
                var dark=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                for (var fx:active) {
                    float p=Mth.clamp((now-fx.startMs())/(float)fx.durationMs(),0,1);
                    var c=fx.cue();
                    if (c.kind()==XL_NANO_CLOUD) {
                        var pos=c.from().subtract(eye);
                        float fade=Math.min(1,Math.min(p*8f,(1-p)*6f));
                        float r=c.radius();
                        float cx=(float)pos.x,cy=(float)pos.y,cz=(float)pos.z;
                        for (int i=0;i<3;i++) {
                            float ang=time*.35f+fx.seed()+i*2.094f;
                            float ox=Mth.cos(ang)*r*.34f,oz=Mth.sin(ang)*r*.34f;
                            billboard(dark,m,right,up,T_NANOCLOUD,cx+ox,cy+1.22f+(i%2)*.42f,cz+oz,
                                    r*.90f,r*.66f,time*(i%2==0?.25f:-.2f)+i,0x141824,.46f*fade);
                        }
                    } else if (c.kind()==CM_SMOKE) {
                        var pos=c.from().subtract(eye);
                        float fade=Math.min(1,Math.min(p*7f,(1-p)*5f));
                        float r=c.radius();
                        float cx=(float)pos.x,cy=(float)pos.y,cz=(float)pos.z;
                        for (int i=0;i<10;i++) {
                            float ang=time*(.14f+(i%3)*.05f)+fx.seed()+i*.628f;
                            float dist=r*(.18f+(i%4)*.21f);
                            float ox=Mth.cos(ang)*dist,oz=Mth.sin(ang)*dist;
                            float oy=1.1f+(i%3)*.95f+.25f*Mth.sin(time*.8f+i);
                            billboard(dark,m,right,up,T_NANOCLOUD,cx+ox,cy+oy,cz+oz,
                                    4.4f+(i%3)*.9f,3.4f+(i%2)*.7f,time*(i%2==0?.18f:-.15f)+i,0x162230,.56f*fade);
                        }
                    }
                }
                var dm=dark.build();
                if (dm!=null) BufferUploader.drawWithShader(dm);
            }

            // 第二遍（加色发光混合）：仅绘制星岚聚位子护盾与实际技能三维特效（无任何脚下玄幻魔法阵）
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE);
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            for (var xl:xinglans) drawXinglanShield(b,m,right,up,xl,eye,partial,time);
            for (var fx:active) {
                float p=Mth.clamp((now-fx.startMs())/(float)fx.durationMs(),0,1);
                drawCue(b,m,right,up,fx,eye,p,time);
            }
            var mesh=b.build();
            if (mesh!=null) BufferUploader.drawWithShader(mesh);

            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();

            // 第二遍半：专用 512x512 真·3D 卡冈图雅（星际穿越风格）虫洞渲染管线（含屏幕空间引力透镜扭曲）
            drawWormholes(m,event.getProjectionMatrix(),event.getModelViewMatrix(),eye,right,up,now,time);

            // 第三遍：为飞行中的长明投掷冥刺绘制真实 3D 冥刺生物模型（AbyssalNeedleSwimmerParts）
            drawFlyingNeedles(event.getPoseStack(),mc.renderBuffers().bufferSource(),eye,now,time);
        }

        // 参照析空光戒（RingLens）的实时屏幕空间引力透镜折射，让虫洞后方的方块与星穹真实弯曲拉伸
        private static void drawWormholeLens(float cx,float cy,float cz,float rCore,float fade,
                                             Matrix4f proj,Matrix4f modelView,float phase) {
            if (wormholeLens==null || fade<.05f) return;
            var mc=Minecraft.getInstance();
            var target=mc.getMainRenderTarget();
            int w=target.width,h=target.height;
            if (w<=0 || h<=0) return;
            var viewPos=new Vector4f(cx,cy,cz,1f).mul(modelView);
            var clip=new Vector4f(viewPos).mul(proj);
            if (clip.w<.25f) return;
            float ndcX=clip.x/clip.w,ndcY=clip.y/clip.w,ndcZ=clip.z/clip.w;
            if (ndcZ<-1f || ndcZ>1f) return;
            float ry=Math.min(.58f,(rCore*2.95f)*proj.m11()/clip.w);
            float rx=ry*h/w;
            if (ry<=.004f || Math.abs(ndcX)>1f+rx || Math.abs(ndcY)>1f+ry) return;
            int x0=(int)((1f+ndcX-rx)*w*.5f)-2,y0=(int)((1f+ndcY-ry)*h*.5f)-2;
            int x1=(int)((1f+ndcX+rx)*w*.5f)+3,y1=(int)((1f+ndcY+ry)*h*.5f)+3;
            x0=Math.max(0,x0); y0=Math.max(0,y0); x1=Math.min(w,x1); y1=Math.min(h,y1);
            if (x1<=x0 || y1<=y0) return;
            TransitView.Lens.capture(x0,y0,x1,y1);
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShader(()->wormholeLens);
            wormholeLens.safeGetUniform("Area").set(ndcX,ndcY,rx,ry);
            wormholeLens.safeGetUniform("Phase").set(phase);
            var lb=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
            lb.addVertex(-1,-1,ndcZ);
            lb.addVertex(1,-1,ndcZ);
            lb.addVertex(1,1,ndcZ);
            lb.addVertex(-1,1,ndcZ);
            BufferUploader.drawWithShader(lb.buildOrThrow());
        }

        // 真实 3D 卡冈图雅虫洞：屏幕空间引力透镜扭曲 + 上下拱环 + 深度遮挡纯黑视界球 + 倾斜开普勒旋转吸积盘
        private static void drawWormholes(Matrix4f m,Matrix4f proj,Matrix4f modelView,Vec3 eye,
                                          Vector3f camRight,Vector3f camUp,long now,float time) {
            boolean any=false;
            for (var fx:active) {
                byte k=fx.cue().kind();
                if (k==XL_WORMHOLE || k==XL_WORMHOLE_WARP) { any=true; break; }
            }
            if (!any) return;

            RenderSystem.enableDepthTest();
            RenderSystem.disableCull();

            for (var fx:active) {
                var c=fx.cue();
                float p=Mth.clamp((now-fx.startMs())/(float)fx.durationMs(),0,1);
                var rel=c.from().subtract(eye);
                float cx=(float)rel.x,cy=(float)rel.y,cz=(float)rel.z;
                float dist=Mth.sqrt(cx*cx+cy*cy+cz*cz);
                if (dist<.15f) continue;

                if (c.kind()==XL_WORMHOLE_WARP) {
                    float fade=1f-p;
                    float sz=c.radius()*(.55f+p*1.45f);
                    RenderSystem.enableBlend();
                    RenderSystem.depthMask(false);
                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE);
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    RenderSystem.setShaderTexture(0,WORMHOLE_LENS);
                    var wb=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                    fullQuad(wb,m,camRight,camUp,cx,cy,cz,sz,sz,argb(0xfff2d6,.95f*fade));
                    var wm=wb.build();
                    if (wm!=null) BufferUploader.drawWithShader(wm);
                    continue;
                }
                if (c.kind()!=XL_WORMHOLE) continue;

                float fade=Math.min(1f,Math.min(p*10f,(1f-p)*8f));
                float scale=fade*fade*(3f-2f*fade);
                float rCore=c.radius()*.48f*scale;
                if (rCore<.04f) continue;

                // 每个虫洞固定一根略微倾斜约 14° 的世界自转轴 N，令吸积盘呈现经典斜切姿态与真实 3D 视差
                float tiltYaw=fx.seed()*1.73f;
                float tiltSin=.24f,tiltCos=.9708f;
                Vector3f axisN=new Vector3f(Mth.cos(tiltYaw)*tiltSin,tiltCos,Mth.sin(tiltYaw)*tiltSin).normalize();
                Vector3f toCam=new Vector3f(-cx/dist,-cy/dist,-cz/dist);

                // 令引力透镜光环的赤道轴严格与 3D 吸积盘的屏幕投影方向对齐
                Vector3f haloRight=new Vector3f(axisN).cross(toCam);
                if (haloRight.lengthSquared()<1e-4f) haloRight.set(camRight);
                else haloRight.normalize();
                Vector3f haloUp=new Vector3f(toCam).cross(haloRight).normalize();

                // 精确透视轮廓半径，确保光子环无论远近都亚像素级紧贴 3D 纯黑视界球边缘
                float ratio=Math.min(.82f,rCore/Math.max(dist,rCore*1.06f));
                float rSil=rCore/Mth.sqrt(1f-ratio*ratio);
                float qHalf=rSil/.340f;

                // 0) 实时屏幕空间引力透镜扭曲（参照析空光戒，弯曲虫洞后方的真实世界场景）
                drawWormholeLens(cx,cy,cz,rCore,fade,proj,modelView,time*1.35f+fx.seed()*1.1f);

                // 1) 引力透镜上下拱环 + 炽白光子环（加色混合，内部全透明）
                RenderSystem.enableBlend();
                RenderSystem.depthMask(false);
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE);
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0,WORMHOLE_LENS);
                var lb=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                fullQuad(lb,m,haloRight,haloUp,cx,cy,cz,qHalf,qHalf,argb(0xffffff,.98f*fade));
                fullQuad(lb,m,haloRight,haloUp,cx,cy,cz,qHalf*1.02f,qHalf*1.02f,argb(0xffe0b2,.28f*fade));
                var lm=lb.build();
                if (lm!=null) BufferUploader.drawWithShader(lm);

                // 2) 真实 3D 纯黑视界球（写入深度缓冲，自动将吸积盘背面精确遮挡、正面完整穿插在黑球前方）
                RenderSystem.disableBlend();
                RenderSystem.depthMask(true);
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                var sb=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
                drawBlackSphere(sb,m,cx,cy,cz,rCore,28,16);
                var sm=sb.build();
                if (sm!=null) BufferUploader.drawWithShader(sm);

                // 3) 真实 3D 倾斜开普勒旋转吸积盘（双层：常规混合熔金暗尘纹理 + 加色混合炽白内缘辉光）
                Vector3f ref=Math.abs(axisN.y)<.95f?new Vector3f(0,1,0):new Vector3f(1,0,0);
                Vector3f diskU=new Vector3f(axisN).cross(ref).normalize();
                Vector3f diskV=new Vector3f(axisN).cross(diskU).normalize();
                float rIn=rCore*.99f,rOut=rCore*3.25f,rHotOut=rCore*2.15f;
                float uOuter=time*.22f+fx.seed()*.37f;
                float uInner=time*.46f+fx.seed()*.19f;

                RenderSystem.enableBlend();
                RenderSystem.depthMask(false);
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0,WORMHOLE_DISK);

                // 3a: 常规透明混合，保留深暗尘埃带与熔金橙火纹的真实高对比质感
                RenderSystem.defaultBlendFunc();
                var db1=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                drawAccretionDisk(db1,m,cx,cy,cz,diskU,diskV,rIn,rOut,64,uOuter,argb(0xffffff,.88f*fade));
                var dm1=db1.build();
                if (dm1!=null) BufferUploader.drawWithShader(dm1);

                // 3b: 加色混合叠加内圈炽热白金等离子体流，呈现横贯黑球前方的刺目光带
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE);
                var db2=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                drawAccretionDisk(db2,m,cx,cy,cz,diskU,diskV,rIn,rHotOut,64,uInner,argb(0xfff4df,.62f*fade));
                drawAccretionDisk(db2,m,cx,cy,cz,diskU,diskV,rIn,rOut,64,uOuter+.15f,argb(0xffc988,.34f*fade));
                var dm2=db2.build();
                if (dm2!=null) BufferUploader.drawWithShader(dm2);
            }

            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }

        private static void fullQuad(BufferBuilder b,Matrix4f m,Vector3f right,Vector3f up,
                                     float cx,float cy,float cz,float hw,float hh,int col) {
            b.addVertex(m,cx-hw*right.x-hh*up.x,cy-hw*right.y-hh*up.y,cz-hw*right.z-hh*up.z).setUv(0,1).setColor(col);
            b.addVertex(m,cx+hw*right.x-hh*up.x,cy+hw*right.y-hh*up.y,cz+hw*right.z-hh*up.z).setUv(1,1).setColor(col);
            b.addVertex(m,cx+hw*right.x+hh*up.x,cy+hw*right.y+hh*up.y,cz+hw*right.z+hh*up.z).setUv(1,0).setColor(col);
            b.addVertex(m,cx-hw*right.x+hh*up.x,cy-hw*right.y+hh*up.y,cz-hw*right.z+hh*up.z).setUv(0,0).setColor(col);
        }

        private static void drawBlackSphere(BufferBuilder b,Matrix4f m,float cx,float cy,float cz,float r,int segU,int segV) {
            int col=0xFF020205;
            for (int iv=0;iv<segV;iv++) {
                float t0=iv*Mth.PI/segV,t1=(iv+1)*Mth.PI/segV;
                float y0=Mth.cos(t0)*r,sr0=Mth.sin(t0)*r;
                float y1=Mth.cos(t1)*r,sr1=Mth.sin(t1)*r;
                for (int iu=0;iu<segU;iu++) {
                    float p0=iu*Mth.TWO_PI/segU,p1=(iu+1)*Mth.TWO_PI/segU;
                    float c0=Mth.cos(p0),s0=Mth.sin(p0),c1=Mth.cos(p1),s1=Mth.sin(p1);
                    b.addVertex(m,cx+sr0*c0,cy+y0,cz+sr0*s0).setColor(col);
                    b.addVertex(m,cx+sr1*c0,cy+y1,cz+sr1*s0).setColor(col);
                    b.addVertex(m,cx+sr1*c1,cy+y1,cz+sr1*s1).setColor(col);
                    b.addVertex(m,cx+sr0*c1,cy+y0,cz+sr0*s1).setColor(col);
                }
            }
        }

        private static void drawAccretionDisk(BufferBuilder b,Matrix4f m,float cx,float cy,float cz,
                                              Vector3f dU,Vector3f dV,float rIn,float rOut,int segs,float uScroll,int col) {
            for (int i=0;i<segs;i++) {
                float a0=i*Mth.TWO_PI/segs,a1=(i+1)*Mth.TWO_PI/segs;
                float c0=Mth.cos(a0),s0=Mth.sin(a0),c1=Mth.cos(a1),s1=Mth.sin(a1);
                float u0=i/(float)segs+uScroll,u1=(i+1)/(float)segs+uScroll;
                float ux0=c0*dU.x+s0*dV.x,uy0=c0*dU.y+s0*dV.y,uz0=c0*dU.z+s0*dV.z;
                float ux1=c1*dU.x+s1*dV.x,uy1=c1*dU.y+s1*dV.y,uz1=c1*dU.z+s1*dV.z;
                b.addVertex(m,cx+ux0*rIn,cy+uy0*rIn,cz+uz0*rIn).setUv(u0,0f).setColor(col);
                b.addVertex(m,cx+ux0*rOut,cy+uy0*rOut,cz+uz0*rOut).setUv(u0,1f).setColor(col);
                b.addVertex(m,cx+ux1*rOut,cy+uy1*rOut,cz+uz1*rOut).setUv(u1,1f).setColor(col);
                b.addVertex(m,cx+ux1*rIn,cy+uy1*rIn,cz+uz1*rIn).setUv(u1,0f).setColor(col);
            }
        }

        private static void drawFlyingNeedles(PoseStack pose,MultiBufferSource.BufferSource buffers,Vec3 eye,long now,float time) {
            boolean any=false;
            for (var fx:active) if (fx.cue().kind()==CM_NEEDLE_FLY) { any=true; break; }
            if (!any) return;
            if (needleModel==null) needleModel=AbyssalNeedleSwimmerParts.bake();
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(NEEDLE_TEX));
            for (var fx:active) {
                var c=fx.cue();
                if (c.kind()!=CM_NEEDLE_FLY) continue;
                float p=Mth.clamp((now-fx.startMs())/(float)fx.durationMs(),0,1);
                var from=c.from().subtract(eye);
                var to=c.to().subtract(eye);
                double x=Mth.lerp(p,from.x,to.x),y=Mth.lerp(p,from.y,to.y),z=Mth.lerp(p,from.z,to.z);
                double dx=to.x-from.x,dy=to.y-from.y,dz=to.z-from.z;
                float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
                float pitch=(float)Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz)));
                pose.pushPose();
                pose.translate(x,y,z);
                pose.mulPose(Axis.YP.rotationDegrees(180f-yaw));
                pose.mulPose(Axis.XP.rotationDegrees(-pitch));
                pose.mulPose(Axis.ZP.rotation(time*14f+fx.seed()));
                pose.scale(2.5f,-2.5f,2.5f);
                needleModel.render(pose,out,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            buffers.endBatch(RenderType.entityCutoutNoCull(NEEDLE_TEX));
        }

        // ==================== 星岚聚位子护盾力场（仅全视者之羽读条时展开，无常驻脚下魔法阵） ====================

        private static void drawXinglanShield(BufferBuilder b,Matrix4f m,Vector3f right,Vector3f up,
                                              Xinglan xl,Vec3 eye,float partial,float time) {
            if (xl.action()!=5) return;
            var pos=xl.getPosition(partial).subtract(eye);
            float px=(float)pos.x,py=(float)pos.y,pz=(float)pos.z;
            float sp=.85f+.15f*Mth.sin(time*4.2f);
            scrollCylinder(b,m,T_HEX_SHIELD,px,py-.15f,pz,2.15f,1.65f,2.75f,24,time*.8f,0x5ee6ff,.72f*sp);
            scrollCylinder(b,m,T_HEX_SHIELD,px,py+.05f,pz,1.95f,2.15f,2.35f,24,-time*.6f,0xffe082,.44f*sp);
            billboard(b,m,right,up,T_GLOW,px,py+1.25f,pz,2.6f*sp,2.6f*sp,0,0x4ce0ff,.32f);
        }

        // ==================== 全部技能三维特效绘制 ====================

        private static void drawCue(BufferBuilder b,Matrix4f m,Vector3f right,Vector3f up,
                                    Fx fx,Vec3 eye,float p,float time) {
            var c=fx.cue();
            var from=c.from().subtract(eye);
            var to=c.to().subtract(eye);
            float fx0=(float)from.x,fy0=(float)from.y,fz0=(float)from.z;
            float tx0=(float)to.x,ty0=(float)to.y,tz0=(float)to.z;
            float fade=1-p;
            float power=fade*fade;
            switch (c.kind()) {
                // ---- 长明技能 ----
                case CM_WARN_HAIR -> {
                    var dir=horizontal(to.subtract(from));
                    double len=Math.max(3,to.subtract(from).horizontalDistance()*1.12);
                    float ex=(float)(from.x+dir.x*len),ez=(float)(from.z+dir.z*len);
                    float y=ty0+.09f,a=.28f+.64f*p;
                    softLane(b,m,T_SOFT_LANE,fx0,fz0,ex,ez,y,1.35f,0x48ccff,a*.75f);
                    softLane(b,m,T_SOFT_LANE,fx0,fz0,ex,ez,y+.02f,1.35f*(1-.82f*p),0xe8ffff,a*.92f);
                }
                case CM_STRIKE_HAIR -> {
                    var dir=horizontal(to.subtract(from));
                    double len=Math.max(3,to.subtract(from).horizontalDistance()*1.15);
                    float ex=(float)(from.x+dir.x*len),ez=(float)(from.z+dir.z*len);
                    softLane(b,m,T_SOFT_LANE,fx0,fz0,ex,ez,ty0+.10f,1.5f,0x3cc4ff,.62f*power);
                    softBeam(b,m,T_BEAM,fx0,fy0+1.1f,fz0,ex,ty0+.95f,ez,.75f*(1-.4f*p),0x6ae6ff,.88f*power);
                    softBeam(b,m,T_BEAM,fx0,fy0+1.1f,fz0,ex,ty0+.95f,ez,.26f,0xffffff,.98f*power);
                    double head=len*Math.min(1,p*1.75f);
                    float hx=(float)(from.x+dir.x*head),hz=(float)(from.z+dir.z*head);
                    // 月牙凸刃指向贴图上沿，flatDisc 将这一方向映射为 (sin θ, -cos θ)
                    float rotation=(float)Math.atan2(dir.x,-dir.z);
                    flatDisc(b,m,T_CRESCENT,hx,ty0+.75f,hz,2.1f+p*.9f,rotation,0xd8fbff,.95f*fade);
                    flatDisc(b,m,T_CRESCENT,hx,ty0+.55f,hz,2.5f+p*1.1f,rotation,0x38b8ff,.65f*fade);
                }
                case CM_SWARM -> {
                    flatDisc(b,m,T_FROST_RUNE,fx0,fy0,fz0,.4f+p*1.6f,p*3f,0x42d2ff,.88f*fade);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+.3f,fz0,1.2f*fade,1.2f*fade,p*2f,0xd8fbff,.90f*fade);
                }
                case CM_NEEDLE_WARN -> {
                    float a=.34f+.62f*p;
                    billboard(b,m,right,up,T_GLOW,fx0,fy0+1.2f,fz0,1.4f*p,1.4f*p,0,0x9e38ff,.65f*a);
                    softBeam(b,m,T_BEAM,fx0,fy0+1.2f,fz0,tx0,ty0+.9f,tz0,.14f,0xc068ff,.65f*a);
                }
                case CM_NEEDLE_FLY -> {
                    // 仅绘制纤细紫光冥毒尾迹，主体由第三遍真实 3D 冥刺生物模型呈现
                    float x=Mth.lerp(p,fx0,tx0),y=Mth.lerp(p,fy0,ty0),z=Mth.lerp(p,fz0,tz0);
                    softBeam(b,m,T_BEAM,fx0,fy0,fz0,x,y,z,.12f,0x9838ff,.70f);
                    billboard(b,m,right,up,T_GLOW,x,y,z,.38f,.38f,0,0xa84cff,.42f);
                }
                case CM_BOULDER_SUMMON -> {
                    float r=2.6f;
                    flatDisc(b,m,T_FROST_RUNE,fx0,fy0+.12f,fz0,r*(.4f+p*.9f),p*2.6f,0x34b8ff,.92f*fade);
                    scrollCylinder(b,m,T_FLAME_SHEET,fx0,fy0,fz0,r*.9f,r*.6f,4.5f*fade,22,time*2.8f,0x2896ff,.82f*fade);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+1.3f,fz0,3.2f*fade,3.2f*fade,p*2f,0xc6f6ff,.90f*fade);
                }
                case CM_BOULDER_SLAM -> {
                    float r=c.radius()*(.3f+p*1.15f);
                    texturedRing(b,m,T_WARN_RING,fx0,fy0+.12f,fz0,Math.max(.2f,r-1.2f),r,44,time*2f,0x42ccff,.90f*power);
                    flatDisc(b,m,T_FROST_RUNE,fx0,fy0+.10f,fz0,r,p*2f,0x94eeff,.75f*power);
                    billboard(b,m,right,up,T_GLOW,fx0,fy0+.9f,fz0,r*.9f*fade,r*.7f*fade,0,0x36aaff,.58f*fade);
                }
                case CM_CLONE_SUMMON -> {
                    flatDisc(b,m,T_LOTUS,fx0,fy0+.10f,fz0,1.6f*(.5f+p*.8f),p*3f,0x64dcff,.88f*fade);
                    scrollCylinder(b,m,T_FLAME_SHEET,fx0,fy0,fz0,1.0f,.65f,2.6f*fade,18,time*3f,0x88ecff,.80f*fade);
                }
                case CM_CLONE_BREAK -> {
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+1.0f,fz0,2.8f*fade,2.8f*fade,p*3.5f,0xd8fbff,.98f*fade);
                    flatDisc(b,m,T_LOTUS,fx0,fy0+.15f,fz0,.8f+p*2.6f,-p*3f,0x42ccff,.86f*power);
                }
                case CM_BOMBER_BOOM -> {
                    float r=c.radius();
                    flatDisc(b,m,T_LOTUS,fx0,fy0+.12f,fz0,r*(.45f+p*1.2f),p*3.2f,0x34c6ff,.95f*power);
                    scrollCylinder(b,m,T_FLAME_SHEET,fx0,fy0-.2f,fz0,r*.9f,r*1.3f,6.2f*fade,28,time*3.4f,0x2298ff,.90f*fade);
                    billboard(b,m,right,up,T_GLOW,fx0,fy0+.8f,fz0,r*1.8f*fade,r*1.8f*fade,0,0x4ce0ff,.78f*fade);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+.8f,fz0,r*2.2f*fade,r*2.2f*fade,p*2.8f,0xeaffff,.98f*fade);
                }
                case CM_SMOKE -> {
                    float fadeInOut=Math.min(1,Math.min(p*7f,(1-p)*5f));
                    float r=c.radius();
                    flatDisc(b,m,T_FROST_RUNE,fx0,fy0+.08f,fz0,r,time*.18f,0x348ec8,.24f*fadeInOut);
                    for (int i=0;i<6;i++) {
                        float ang=time*.22f+fx.seed()+i*1.047f;
                        float dist=r*(.22f+(i%3)*.22f);
                        float ox=Mth.cos(ang)*dist,oz=Mth.sin(ang)*dist;
                        billboard(b,m,right,up,T_NANOCLOUD,fx0+ox,fy0+1.5f+(i%2)*.8f,fz0+oz,
                                3.8f,2.9f,-time*.2f+i,0x66b8e8,.26f*fadeInOut);
                    }
                }
                case CM_PHASE -> {
                    int col=c.phase()==3?0xb452ff:0x2cbfff;
                    float r=1.5f+p*18f;
                    flatDisc(b,m,T_LOTUS,fx0,fy0+.15f,fz0,r,p*2f,col,.88f*power);
                    scrollCylinder(b,m,T_FLAME_SHEET,fx0,fy0,fz0,2.6f*(1-.4f*p),1.4f,16f,24,time*3f,col,.82f*fade);
                    softBeam(b,m,T_BEAM,fx0,fy0,fz0,fx0,fy0+20f,fz0,1.4f*fade,0xeaffff,.95f*power);
                }

                // ---- 星岚 8 大硬核科幻技能 ----
                case XL_PISTOL_AIM -> {
                    var dir=horizontal(to.subtract(from));
                    double len=Math.max(8,c.radius());
                    float ex=(float)(from.x+dir.x*len),ez=(float)(from.z+dir.z*len);
                    float y=ty0+.09f,a=.34f+.64f*p;
                    boolean locked=p>.58f;
                    int col=locked?0xff3658:0x36d4ff;
                    softLane(b,m,T_SOFT_LANE,fx0,fz0,ex,ez,y,1.25f,col,a*.62f);
                    softBeam(b,m,T_BEAM,fx0,fy0+1.24f,fz0,ex,ty0+1.05f,ez,locked?.16f:.08f,locked?0xff7690:0x88f4ff,a*.92f);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+1.24f,fz0,.75f+.65f*p,.75f+.65f*p,time*4f,locked?0xffe8ee:0xd4fbff,a*.95f);
                }
                case XL_PISTOL_BEAM -> {
                    var dir=horizontal(to.subtract(from));
                    double len=Math.max(8,c.radius());
                    float ex=(float)(from.x+dir.x*len),ez=(float)(from.z+dir.z*len);
                    softLane(b,m,T_SOFT_LANE,fx0,fz0,ex,ez,ty0+.10f,1.45f,0x38d4ff,.55f*power);
                    // 高能电磁轨道主光束：外层青蓝电浆 + 炽白内核 + 沿途动能冲击环
                    softBeam(b,m,T_BEAM,fx0,fy0+1.24f,fz0,ex,ty0+1.05f,ez,1.15f*(1-.35f*p),0x2ec8ff,.86f*power);
                    softBeam(b,m,T_BEAM,fx0,fy0+1.24f,fz0,ex,ty0+1.05f,ez,.42f*(1-.25f*p),0xffffff,.99f*power);
                    plasmaRibbon(b,m,fx0,fy0+1.24f,fz0,ex,ty0+1.05f,ez,14,.28f*fade,.42f,fx.seed()+(int)(time*26),time*6f,0x92f4ff,.88f*fade);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+1.24f,fz0,2.8f*fade,2.8f*fade,p*4f,0xffffff,.98f*fade);
                    for (int k=1;k<=4;k++) {
                        double d=len*(k*.22);
                        float rx=(float)(from.x+dir.x*d),rz=(float)(from.z+dir.z*d);
                        billboard(b,m,right,up,T_ASTROLABE,rx,ty0+1.05f,rz,(.8f+p*1.6f),(.8f+p*1.6f),time*4+k,0x7ceeff,.72f*power);
                    }
                }
                case XL_LATTICE_DASH -> {
                    flatDisc(b,m,T_ASTROLABE,fx0,fy0+.10f,fz0,.7f+p*2.2f,p*3.5f,0x4ee0ff,.88f*power);
                    flatDisc(b,m,T_ASTROLABE,tx0,ty0+.10f,tz0,2.6f*(1-p)+.5f,-p*3.5f,0xffe49c,.95f*power);
                    plasmaRibbon(b,m,fx0,fy0+1.0f,fz0,tx0,ty0+1.0f,tz0,12,.45f*fade,.36f,fx.seed(),time*6f,0x58e4ff,.90f*fade);
                    softBeam(b,m,T_BEAM,fx0,fy0+1.0f,fz0,tx0,ty0+1.0f,tz0,.28f*fade,0xffffff,.96f*power);
                }
                case XL_LATTICE_BOLT -> {
                    float x=Mth.lerp(p,fx0,tx0),y=Mth.lerp(p,fy0,ty0),z=Mth.lerp(p,fz0,tz0);
                    softBeam(b,m,T_BEAM,fx0,fy0,fz0,x,y,z,.16f,0x48dcff,.72f);
                    billboard(b,m,right,up,T_GLOW,x,y,z,.52f,.52f,0,0x38ceff,.70f);
                    billboard(b,m,right,up,T_NEEDLE,x,y,z,.32f,.72f,time*11f+fx.seed(),0xe8ffff,.98f);
                }
                case XL_NANO_DRIFT -> {
                    float x=Mth.lerp(p,fx0,tx0),y=Mth.lerp(p,fy0+1.1f,ty0+1.0f)+Mth.sin(p*Mth.PI)*1.6f,z=Mth.lerp(p,fz0,tz0);
                    billboard(b,m,right,up,T_NANOCLOUD,x,y,z,1.35f+.9f*p,1.15f+.7f*p,time*1.5f+fx.seed(),0x72d8ff,.76f);
                    softBeam(b,m,T_BEAM,fx0,fy0+1.1f,fz0,x,y,z,.16f*fade,0x9482ff,.45f*fade);
                }
                case XL_NANO_CLOUD -> {
                    float r=c.radius();
                    float fadeInOut=Math.min(1,Math.min(p*8f,(1-p)*6f));
                    texturedRing(b,m,T_WARN_RING,fx0,fy0+.08f,fz0,Math.max(.2f,r-.30f),r,44,time*.5f,0x8268ff,.56f*fadeInOut);
                    flatDisc(b,m,T_GLOW,fx0,fy0+.07f,fz0,r,0,0x5a70ff,.20f*fadeInOut);
                    for (int i=0;i<5;i++) {
                        float ang=time*(.32f+(i%2)*.18f)+fx.seed()+i*1.256f;
                        float rad=r*(.28f+(i%3)*.18f);
                        float ox=Mth.cos(ang)*rad,oz=Mth.sin(ang)*rad;
                        float oy=.98f+(i%3)*.48f+.18f*Mth.sin(time*1.5f+i*1.4f);
                        int col=i%2==0?0x5cc4ff:0xb478ff;
                        billboard(b,m,right,up,T_NANOCLOUD,fx0+ox,fy0+oy,fz0+oz,
                                r*.66f,r*.52f,time*(i%2==0?.4f:-.35f)+i,col,.52f*fadeInOut);
                    }
                    // 纳米粒子闪烁微光
                    for (int i=0;i<4;i++) {
                        float ang=time*1.1f+fx.seed()*3+i*1.57f;
                        float ox=Mth.cos(ang)*r*.58f,oz=Mth.sin(ang)*r*.58f;
                        float oy=.4f+((time*.6f+i*.4f)%1.8f);
                        billboard(b,m,right,up,T_STARBURST,fx0+ox,fy0+oy,fz0+oz,.22f,.22f,time*3f+i,0xc8f4ff,.75f*fadeInOut);
                    }
                }
                case XL_BOMB_ARC -> {
                    float x=Mth.lerp(p,fx0,tx0),z=Mth.lerp(p,fz0,tz0);
                    float y=Mth.lerp(p,fy0+1.1f,ty0+.45f)+Mth.sin(p*Mth.PI)*3.2f;
                    billboard(b,m,right,up,T_GLOW,x,y,z,.95f,.95f,0,0xff2442,.88f);
                    billboard(b,m,right,up,T_STARBURST,x,y,z,.70f,.70f,time*6f,0xffd0d8,.98f);
                }
                case XL_BOMB_TICK -> {
                    // 负向子红光炸弹 5 秒倒计时：心跳频率随剩余时间加快，红圈逐步填满精确提示爆炸范围
                    float r=c.radius();
                    float freq=4.5f+p*18f;
                    float pulse=.55f+.45f*Mth.sin(p*freq*Mth.TWO_PI*.5f);
                    float y=fy0+.09f;
                    texturedRing(b,m,T_WARN_RING,fx0,y,fz0,r-.45f,r,44,time*(.8f+p*2.5f),0xff2244,.72f+.24f*pulse);
                    flatDisc(b,m,T_GLOW,fx0,y+.01f,fz0,r*p,0,0xff1e3c,.28f+.26f*p);
                    float sz=.65f+.35f*pulse+p*.25f;
                    billboard(b,m,right,up,T_GLOW,fx0,fy0+.55f,fz0,sz*1.7f,sz*1.7f,0,0xff1c3a,.78f);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+.55f,fz0,sz*1.05f,sz*1.05f,time*(2.5f+p*8f),0xffccd6,.98f);
                }
                case XL_BOMB_BOOM -> {
                    float r=c.radius();
                    flatDisc(b,m,T_ASTROLABE,fx0,fy0+.15f,fz0,r*(.6f+p*1.1f),p*3f,0xff3458,.92f*power);
                    scrollCylinder(b,m,T_FLAME_SHEET,fx0,fy0,fz0,r*.9f,r*1.25f,5.8f*fade,28,time*3.2f,0xff284c,.88f*fade);
                    billboard(b,m,right,up,T_GLOW,fx0,fy0+1.4f,fz0,r*1.8f*fade,r*1.8f*fade,0,0xff2444,.75f*fade);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+1.4f,fz0,r*2.2f*fade,r*2.2f*fade,p*2.5f,0xffe4ea,.98f*fade);
                }
                case XL_LIGHTNING_WARN -> {
                    float r=c.radius(),y=ty0+.09f,a=.34f+.62f*p;
                    flatDisc(b,m,T_ASTROLABE,tx0,y,tz0,r,time*2.2f,0x6ee6ff,a*.88f);
                    flatDisc(b,m,T_ASTROLABE,tx0,y+.02f,tz0,r*(1-.78f*p),-time*2.6f,0xdc9eff,a*.92f);
                    softBeam(b,m,T_BEAM,tx0,y,tz0,tx0,y+26f,tz0,.18f,0x82d8ff,.36f*a);
                }
                case XL_LIGHTNING_STRIKE -> {
                    // 雷柱主体由 MC 原版 LightningBolt（纯视觉）呈现，此处仅补一层简洁地面电击冲击环
                    float r=c.radius();
                    flatDisc(b,m,T_ASTROLABE,tx0,ty0+.14f,tz0,r*(1+p*1.2f),p*3f,0x7ceeff,.88f*power);
                    billboard(b,m,right,up,T_STARBURST,tx0,ty0+.6f,tz0,r*1.3f*fade,r*1.3f*fade,p*3f,0xffffff,.90f*fade);
                }
                case XL_FEATHER_SHIELD -> {
                    float r=c.radius(),a=.35f+.55f*p;
                    flatDisc(b,m,T_ASTROLABE,fx0,fy0+.10f,fz0,r,time*.6f,0xffd86b,a*.58f);
                    texturedRing(b,m,T_WARN_RING,fx0,fy0+.12f,fz0,r-1.8f,r,64,-time*.8f,0xff345e,a*.62f);
                    softBeam(b,m,T_BEAM,fx0,fy0,fz0,fx0,fy0+24f*p,fz0,.9f*p+.35f,0xffe898,.70f*a);
                }
                case XL_FEATHER_BURST -> {
                    float waveR=2f+p*c.radius();
                    softBeam(b,m,T_BEAM,fx0,fy0,fz0,fx0,fy0+32f,fz0,3.8f*fade,0xffd86b,.88f*fade);
                    softBeam(b,m,T_BEAM,fx0,fy0,fz0,fx0,fy0+34f,fz0,1.6f*fade,0xffffff,.98f*power);
                    scrollCylinder(b,m,T_FLAME_SHEET,fx0,fy0,fz0,waveR,waveR+1.6f,8.0f*fade,64,time*3.2f,0xff4668,.92f*fade);
                    texturedRing(b,m,T_WARN_RING,fx0,fy0+.16f,fz0,Math.max(.5f,waveR-5.5f),waveR,64,time*2f,0xffd86b,.78f*power);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+2.4f,fz0,11f*fade,11f*fade,p*2.2f,0xffffff,.98f*fade);
                }
                case XL_WORMHOLE, XL_WORMHOLE_WARP -> {
                    // 由第二遍半专用 512x512 真·3D 卡冈图雅虫洞管线 drawWormholes 渲染
                }
                case XL_ILLUSION -> {
                    float r=1.2f+p*c.radius();
                    flatDisc(b,m,T_ASTROLABE,fx0,fy0+.16f,fz0,r,p*2.4f,0xb272ff,.86f*power);
                    flatDisc(b,m,T_LOTUS,tx0,ty0+.18f,tz0,2.4f*(1-p*.3f),-p*3.2f,0x7ceeff,.88f*fade);
                    billboard(b,m,right,up,T_STARBURST,tx0,ty0+1.4f,tz0,2.2f*fade,2.2f*fade,p*3f,0xd4b2ff,.85f*fade);
                }
                case XL_OVERLOAD -> {
                    float sz=5.4f;
                    flatDisc(b,m,T_ASTROLABE,fx0,fy0+.2f,fz0,sz*(.4f+p*1.6f),p*3.5f,0xffe49c,.92f*power);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+1.0f,fz0,sz*fade,sz*fade,p*2.5f,0xffffff,.98f*fade);
                    billboard(b,m,right,up,T_GLOW,fx0,fy0+1.0f,fz0,sz*1.3f*fade,sz*1.3f*fade,0,0x5ce4ff,.65f*fade);
                }
                case XL_PHASE -> {
                    int col=c.phase()==4?0xff3c62:c.phase()==3?0xb86cff:0x4ce0ff;
                    float waveR=1.8f+p*20f;
                    flatDisc(b,m,T_ASTROLABE,fx0,fy0+.16f,fz0,waveR,p*1.8f,col,.88f*power);
                    softBeam(b,m,T_BEAM,fx0,fy0,fz0,fx0,fy0+24f,fz0,2.2f*fade,col,.85f*fade);
                    softBeam(b,m,T_BEAM,fx0,fy0,fz0,fx0,fy0+26f,fz0,.9f*fade,0xffffff,.98f*power);
                    billboard(b,m,right,up,T_STARBURST,fx0,fy0+1.8f,fz0,6.5f*fade,6.5f*fade,p*2.2f,0xffffff,.95f*fade);
                }
                case BLINK -> {
                    boolean star=c.phase()>=2;
                    int col=star?0x58e4ff:0x32b8ff;
                    flatDisc(b,m,star?T_ASTROLABE:T_FROST_RUNE,fx0,fy0+.10f,fz0,.6f+p*1.8f,p*3f,col,.82f*power);
                    flatDisc(b,m,star?T_ASTROLABE:T_FROST_RUNE,tx0,ty0+.10f,tz0,2.2f*(1-p)+.4f,-p*3f,0xe8ffff,.92f*power);
                    softBeam(b,m,T_BEAM,fx0,fy0+1.0f,fz0,tx0,ty0+1.0f,tz0,.55f*fade,col,.75f*power);
                    softBeam(b,m,T_BEAM,fx0,fy0+1.0f,fz0,tx0,ty0+1.0f,tz0,.18f*fade,0xffffff,.96f*power);
                }
            }
        }

        // ==================== 高清图集绘制原语 ====================

        private static Vec3 horizontal(Vec3 d) {
            var h=d.multiply(1,0,1);
            return h.lengthSqr()<1e-6?new Vec3(0,0,1):h.normalize();
        }

        private static int argb(int rgb,float alpha) {
            int a=(int)(255*Mth.clamp(alpha,0,1));
            return (a<<24)|(rgb&0x00FFFFFF);
        }

        private static float u0(int tile) {return (tile&3)*.25f+.002f;}
        private static float u1(int tile) {return ((tile&3)+1)*.25f-.002f;}
        private static float v0(int tile) {return (tile>>2)*.25f+.002f;}
        private static float v1(int tile) {return ((tile>>2)+1)*.25f-.002f;}

        private static void flatDisc(BufferBuilder b,Matrix4f m,int tile,float cx,float y,float cz,
                                     float r,float rot,int rgb,float alpha) {
            if (alpha<.015f || r<=.01f) return;
            int col=argb(rgb,alpha);
            float c=Mth.cos(rot)*r,s=Mth.sin(rot)*r;
            float au=u0(tile),bu=u1(tile),av=v0(tile),bv=v1(tile);
            b.addVertex(m,cx-c+s,y,cz-s-c).setUv(au,av).setColor(col);
            b.addVertex(m,cx+c+s,y,cz+s-c).setUv(bu,av).setColor(col);
            b.addVertex(m,cx+c-s,y,cz+s+c).setUv(bu,bv).setColor(col);
            b.addVertex(m,cx-c-s,y,cz-s+c).setUv(au,bv).setColor(col);
        }

        private static void softLane(BufferBuilder b,Matrix4f m,int tile,float x0,float z0,float x1,float z1,
                                     float y,float halfW,int rgb,float alpha) {
            if (alpha<.015f || halfW<=.01f) return;
            float dx=x1-x0,dz=z1-z0;
            float len=Mth.sqrt(dx*dx+dz*dz);
            if (len<1e-4f) return;
            float nx=-dz/len*halfW,nz=dx/len*halfW;
            int col=argb(rgb,alpha);
            float au=u0(tile),bu=u1(tile),av=v0(tile),bv=v1(tile);
            b.addVertex(m,x0+nx,y,z0+nz).setUv(au,av).setColor(col);
            b.addVertex(m,x0-nx,y,z0-nz).setUv(bu,av).setColor(col);
            b.addVertex(m,x1-nx,y,z1-nz).setUv(bu,bv).setColor(col);
            b.addVertex(m,x1+nx,y,z1+nz).setUv(au,bv).setColor(col);
        }

        private static void texturedRing(BufferBuilder b,Matrix4f m,int tile,float cx,float y,float cz,
                                         float rIn,float rOut,int segs,float scroll,int rgb,float alpha) {
            if (alpha<.015f || rOut<=rIn) return;
            int col=argb(rgb,alpha);
            float tu=(tile&3)*.25f,tv=(tile>>2)*.25f;
            float vA=tv+.004f,vB=tv+.246f;
            for (int i=0;i<segs;i++) {
                float a0=i*Mth.TWO_PI/segs,a1=(i+1)*Mth.TWO_PI/segs;
                float uA=tu+((i/(float)segs*4f+scroll)%1f+1f)%1f*.24f+.004f;
                float uB=tu+(((i+1)/(float)segs*4f+scroll)%1f+1f)%1f*.24f+.004f;
                if (uB<uA) uB=tu+.246f;
                float c0=Mth.cos(a0),s0=Mth.sin(a0),c1=Mth.cos(a1),s1=Mth.sin(a1);
                b.addVertex(m,cx+c0*rIn,y,cz+s0*rIn).setUv(uA,vA).setColor(col);
                b.addVertex(m,cx+c0*rOut,y,cz+s0*rOut).setUv(uA,vB).setColor(col);
                b.addVertex(m,cx+c1*rOut,y,cz+s1*rOut).setUv(uB,vB).setColor(col);
                b.addVertex(m,cx+c1*rIn,y,cz+s1*rIn).setUv(uB,vA).setColor(col);
            }
        }

        private static void scrollCylinder(BufferBuilder b,Matrix4f m,int tile,float cx,float y0,float cz,
                                           float rBot,float rTop,float h,int segs,float scroll,int rgb,float alpha) {
            if (alpha<.015f || h<=.05f) return;
            float tu=(tile&3)*.25f,tv=(tile>>2)*.25f;
            int bands=3;
            for (int band=0;band<bands;band++) {
                float f0=band/(float)bands,f1=(band+1)/(float)bands;
                float r0=Mth.lerp(f0,rBot,rTop),r1=Mth.lerp(f1,rBot,rTop);
                float yb0=y0+f0*h,yb1=y0+f1*h;
                int cBot=argb(rgb,alpha*Mth.sin(Math.min(1,f0*1.4f+.25f)*Mth.PI));
                int cTop=argb(rgb,alpha*(1-f1)*Mth.sin(Math.min(1,f1*1.2f+.15f)*Mth.PI));
                float vA=tv+(((f0+scroll)%1f+1f)%1f)*.24f+.004f;
                float vB=tv+(((f1+scroll)%1f+1f)%1f)*.24f+.004f;
                if (vB<vA) vB=tv+.246f;
                for (int i=0;i<segs;i++) {
                    float a0=i*Mth.TWO_PI/segs,a1=(i+1)*Mth.TWO_PI/segs;
                    float uA=tu+(i/(float)segs)*.24f+.004f;
                    float uB=tu+((i+1)/(float)segs)*.24f+.004f;
                    b.addVertex(m,cx+Mth.cos(a0)*r0,yb0,cz+Mth.sin(a0)*r0).setUv(uA,vA).setColor(cBot);
                    b.addVertex(m,cx+Mth.cos(a1)*r0,yb0,cz+Mth.sin(a1)*r0).setUv(uB,vA).setColor(cBot);
                    b.addVertex(m,cx+Mth.cos(a1)*r1,yb1,cz+Mth.sin(a1)*r1).setUv(uB,vB).setColor(cTop);
                    b.addVertex(m,cx+Mth.cos(a0)*r1,yb1,cz+Mth.sin(a0)*r1).setUv(uA,vB).setColor(cTop);
                }
            }
        }

        private static void softBeam(BufferBuilder b,Matrix4f m,int tile,float x0,float y0,float z0,
                                     float x1,float y1,float z1,float r,int rgb,float alpha) {
            if (alpha<.015f || r<=.005f) return;
            float dx=x1-x0,dy=y1-y0,dz=z1-z0;
            float len=Mth.sqrt(dx*dx+dy*dy+dz*dz);
            if (len<1e-4f) return;
            dx/=len; dy/=len; dz/=len;
            float ux=Math.abs(dy)<.95f?-dz:0,uy=0,uz=Math.abs(dy)<.95f?dx:1;
            float ul=Mth.sqrt(ux*ux+uy*uy+uz*uz);
            ux=ux/ul*r; uy=uy/ul*r; uz=uz/ul*r;
            float vx=(dy*uz-dz*uy),vy=(dz*ux-dx*uz),vz=(dx*uy-dy*ux);
            int col=argb(rgb,alpha);
            float au=u0(tile),bu=u1(tile),av=v0(tile),bv=v1(tile);
            b.addVertex(m,x0+ux,y0+uy,z0+uz).setUv(au,av).setColor(col);
            b.addVertex(m,x0-ux,y0-uy,z0-uz).setUv(bu,av).setColor(col);
            b.addVertex(m,x1-ux,y1-uy,z1-uz).setUv(bu,bv).setColor(col);
            b.addVertex(m,x1+ux,y1+uy,z1+uz).setUv(au,bv).setColor(col);

            b.addVertex(m,x0+vx,y0+vy,z0+vz).setUv(au,av).setColor(col);
            b.addVertex(m,x0-vx,y0-vy,z0-vz).setUv(bu,av).setColor(col);
            b.addVertex(m,x1-vx,y1-vy,z1-vz).setUv(bu,bv).setColor(col);
            b.addVertex(m,x1+vx,y1+vy,z1+vz).setUv(au,bv).setColor(col);
        }

        private static void plasmaRibbon(BufferBuilder b,Matrix4f m,float x0,float y0,float z0,
                                         float x1,float y1,float z1,int steps,float thick,float jitter,
                                         int seed,float scroll,int rgb,float alpha) {
            if (alpha<.015f) return;
            float dx=x1-x0,dz=z1-z0;
            float hl=Math.max(1e-4f,Mth.sqrt(dx*dx+dz*dz));
            float sx=-dz/hl,sz=dx/hl;
            float px=x0,py=y0,pz=z0;
            for (int i=1;i<=steps;i++) {
                float f=i/(float)steps;
                float env=i==steps?0f:Mth.sin(f*Mth.PI);
                float jh=(hash(seed+i*197)*2-1)*jitter*env;
                float jv=(hash(seed+i*353+17)*2-1)*jitter*.72f*env;
                float nx=Mth.lerp(f,x0,x1)+sx*jh;
                float ny=Mth.lerp(f,y0,y1)+jv;
                float nz=Mth.lerp(f,z0,z1)+sz*jh;
                softBeam(b,m,T_PLASMA,px,py,pz,nx,ny,nz,thick,rgb,alpha);
                px=nx; py=ny; pz=nz;
            }
        }

        private static float hash(int n) {
            n=(n<<13)^n;
            return ((n*(n*n*15731+789221)+1376312589)&0x7fffffff)/(float)0x7fffffff;
        }

        private static void billboard(BufferBuilder b,Matrix4f m,Vector3f right,Vector3f up,
                                      int tile,float x,float y,float z,float w,float h,float angle,int rgb,float alpha) {
            if (alpha<.015f) return;
            int col=argb(rgb,alpha);
            float cos=Mth.cos(angle),sin=Mth.sin(angle);
            float au=u0(tile),bu=u1(tile),av=v0(tile),bv=v1(tile);
            for (int i=0;i<4;i++) {
                boolean left=i==0 || i==3,bottom=i<2;
                float a=left?-w:w,c=bottom?-h:h;
                float dx=a*cos-c*sin,dy=c*cos+a*sin;
                b.addVertex(m,x+dx*right.x+dy*up.x,y+dx*right.y+dy*up.y,z+dx*right.z+dy*up.z)
                        .setUv(left?au:bu,bottom?bv:av).setColor(col);
            }
        }
    }
}
