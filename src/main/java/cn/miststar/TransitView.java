package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.HashMap;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class TransitView {
    private record Opening(Vec3 direction,boolean truck,long start,Vec3 impactEye) {}
    private static final HashMap<Integer,Opening> active=new HashMap<>();
    private static java.lang.ref.WeakReference<ClientLevel> scene=new java.lang.ref.WeakReference<>(null);

    static void receive(Transit.Signal signal) {
        var level=Minecraft.getInstance().level;
        if (scene.get()!=level) active.clear();
        scene=new java.lang.ref.WeakReference<>(level);
        if (signal.direction().lengthSqr()==0) active.remove(signal.player());
        else active.put(signal.player(),new Opening(signal.direction(),signal.truck(),level.getGameTime(),null));
    }

    @SubscribeEvent
    public static void engulf(RenderHandEvent event) {
        var mc=Minecraft.getInstance();
        if (active.isEmpty() || mc.level!=scene.get() || mc.player==null || !mc.options.getCameraType().isFirstPerson()) return;
        var effect=active.get(mc.player.getId());
        if (effect==null) return;
        float t=(mc.level.getGameTime()-effect.start+event.getPartialTick())/Transit.duration(effect.truck);
        if (t>=(effect.truck ? .93f : .81f) && t<1) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (active.isEmpty()) return;
        boolean vehicles=event.getStage()==RenderLevelStageEvent.Stage.AFTER_PARTICLES;
        if (!vehicles && event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var level=Minecraft.getInstance().level;
        if (scene.get()!=level) {
            active.clear();
            scene.clear();
            return;
        }
        float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var iter=active.entrySet().iterator();
        while (iter.hasNext()) {
            var entry=iter.next();
            var effect=entry.getValue();
            if (effect.truck!=vehicles) continue;
            var owner=level.getEntity(entry.getKey());
            float t=(level.getGameTime()-effect.start+partial)/Transit.duration(effect.truck);
            if (owner==null || t>=1) {
                iter.remove();
                continue;
            }
            float age=level.getGameTime()-effect.start+partial;
            // 以发出请求时的朝向为轴，镜头转动后仍可从侧面观察
            Vec3 d=effect.direction;
            Vec3 eye=effect.impactEye==null ? owner.getEyePosition(partial) : effect.impactEye;
            Vec3 offset=eye.subtract(event.getCamera().getPosition());
            var m=new Matrix4f().translate((float)offset.x,(float)offset.y,(float)offset.z)
                    .rotateY((float)Math.atan2(-d.x,-d.z)).rotateX((float)Math.asin(d.y));
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1,1,1,1);
            if (effect.truck) {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
                var pos=owner.blockPosition().above();
                ambient=.38f+.62f*level.getMaxLocalRawBrightness(pos)/15f;
                truck(b,m,age/APPROACH);
                BufferUploader.drawWithShader(b.buildOrThrow());
                headlights(m);
            } else {
                // 云层、天气及透明合成已结束，恢复世界相机旋转供球面射线与地形深度使用
                var view=RenderSystem.getModelViewStack();
                view.pushMatrix();
                try {
                    view.rotate(event.getCamera().rotation().conjugate(new org.joml.Quaternionf()));
                    RenderSystem.applyModelViewMatrix();
                    wormhole(offset,d,t);
                } finally {
                    view.popMatrix();
                    RenderSystem.applyModelViewMatrix();
                }
            }
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class Lens {
        private static ShaderInstance shader;
        private static int frame=-1,width,height;

        // 复制主场景颜色到独立纹理，避免同时读写同一张附件
        static void capture() {
            var main=Minecraft.getInstance().getMainRenderTarget();
            capture(0,0,main.width,main.height);
        }

        static void capture(int x,int y,int right,int top) {
            var main=Minecraft.getInstance().getMainRenderTarget();
            int w=main.width,h=main.height;
            x=Math.max(x,0);
            y=Math.max(y,0);
            right=Math.min(right,w);
            top=Math.min(top,h);
            if (frame<0 || w!=width || h!=height) {
                if (frame>=0) com.mojang.blaze3d.platform.TextureUtil.releaseTextureId(frame);
                frame=com.mojang.blaze3d.platform.TextureUtil.generateTextureId();
                com.mojang.blaze3d.platform.TextureUtil.prepareImage(frame,w,h);
                org.lwjgl.opengl.GL11.glTexParameteri(3553,10241,9729);
                org.lwjgl.opengl.GL11.glTexParameteri(3553,10240,9729);
                width=w;
                height=h;
            }
            int previous=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER,main.frameBufferId);
            RenderSystem.bindTexture(frame);
            org.lwjgl.opengl.GL11.glCopyTexSubImage2D(3553,0,x,y,x,y,right-x,top-y);
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER,previous);
            RenderSystem.setShaderTexture(0,frame);
        }

        @SubscribeEvent
        public static void register(net.neoforged.neoforge.client.event.RegisterShadersEvent event) throws java.io.IOException {
            var id=ResourceLocation.fromNamespaceAndPath("miststar","wormhole");
            event.registerShader(new ShaderInstance(event.getResourceProvider(),id,DefaultVertexFormat.POSITION),
                    loaded -> shader=loaded);
        }
    }

    private static void wormhole(Vec3 offset,Vec3 axis,float t) {
        var shader=Lens.shader;
        if (shader==null) return;
        Lens.capture();
        shader.safeGetUniform("Progress").set(t);
        shader.safeGetUniform("Origin").set((float)offset.x,(float)offset.y,(float)offset.z);
        shader.safeGetUniform("Axis").set((float)axis.x,(float)axis.y,(float)axis.z);
        RenderSystem.setShader(() -> shader);
        // 由片元求球面交点与遮挡深度，透明光晕不写入深度
        RenderSystem.depthMask(false);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
        b.addVertex(-1,-1,0);
        b.addVertex(1,-1,0);
        b.addVertex(1,1,0);
        b.addVertex(-1,1,0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.depthMask(true);
    }

    private static float smooth(float v) {
        v=Mth.clamp(v,0,1);
        return v*v*(3-2*v);
    }

    // 同一条曲线驱动车头和沿途碎屑，局部正 Z 指向驾驶室前方
    private static float turn(float t) { return 1-smooth((t-.27f)/.59f); }
    private static float progress(float t) { return .30f*t+.70f*t*t; }
    private static Matrix4f chassis(Matrix4f m,float t) {
        float turn=turn(t);
        return m.translate(-5.5f*turn,.026f*Mth.sin(110*t),-13+14*progress(t)-13*turn)
                .rotateY(.83f*turn-.09f).rotateZ(.05f*Mth.sin(turn*Mth.PI));
    }

    private static final int IMPACT=Transit.IMPACT;
    private static final float APPROACH=Transit.duration(true);
    private static float ambient;

    static float breakGain(int age) {
        float t=(float)age/APPROACH;
        return .24f+.56f*t*t;
    }

    @SubscribeEvent
    public static void debris(LevelTickEvent.Post event) {
        if (active.isEmpty() || event.getLevel()!=scene.get()) return;
        var level=(ClientLevel)event.getLevel();
        for (var entry : active.entrySet()) {
            var effect=entry.getValue();
            if (!effect.truck) continue;
            int age=(int)(level.getGameTime()-effect.start);
            var owner=level.getEntity(entry.getKey());
            if (owner==null || age<=0 || age>IMPACT) continue;
            var eye=owner.getEyePosition();
            // 两侧爆点沿保险杠向内收拢，正中留给继续驶近的车头
            int lead=IMPACT-age;
            if (lead>0 && lead<=20 && lead%4==0) {
                var axis=effect.direction;
                var pose=chassis(new Matrix4f().rotateY((float)Math.atan2(-axis.x,-axis.z)).rotateX((float)Math.asin(axis.y)),age/APPROACH);
                for (int side : new int[]{-1,1}) {
                    var point=pose.transformPosition(side*(.94f+lead*.035f),-.92f,.58f,new org.joml.Vector3f());
                    level.addParticle(ParticleTypes.EXPLOSION,true,eye.x+point.x,eye.y+point.y,eye.z+point.z,0,0,0);
                }
            }
            if (age==IMPACT) {
                entry.setValue(new Opening(effect.direction,true,effect.start,eye));
                impact(level,eye.add(effect.direction.scale(.9)));
                continue;
            }

            // 破碎声间隔从十二刻缩到四刻，粒子沿保险杠两端向外抛出
            boolean crunch=switch(age) {
                case 4,16,27,37,46,54,61,67,72,76 -> true;
                default -> false;
            };
            if (!crunch && age%2!=0) continue;
            float t=(float)age/APPROACH;
            Vec3 d=effect.direction;
            var frame=chassis(new Matrix4f().rotateY((float)Math.atan2(-d.x,-d.z)).rotateX((float)Math.asin(d.y)),t);
            var rng=level.random;
            int side=rng.nextBoolean()?1:-1;
            var hit=frame.transformPosition(side*.96f,-1.16f,.48f,new org.joml.Vector3f());
            var point=eye.add(hit.x,hit.y,hit.z);
            var state=level.getBlockState(BlockPos.containing(point));
            if (state.getRenderShape()!=RenderShape.MODEL)
                state=level.getBlockState(BlockPos.containing(point).below());
            if (state.getRenderShape()!=RenderShape.MODEL)
                state=(side>0?Blocks.GRAVEL:Blocks.STONE).defaultBlockState();
            if (crunch) {
                // 远端声像沿来车方向压入可听距离，旁观者仍按实际距离衰减
                var listener=Minecraft.getInstance().getCameraEntity();
                Vec3 sound=listener==owner?eye.lerp(point,.46+.54*t*t):point;
                level.playLocalSound(sound.x,sound.y,sound.z,state.getSoundType().getBreakSound(),
                        SoundSource.PLAYERS,breakGain(age),1.15f-.32f*t,false);
            }
            var debris=new BlockParticleOption(ParticleTypes.BLOCK,state);
            for (int i=0;i<(crunch?7:2)+(int)(5*t);i++) {
                float edge=i%2==0?side:-side;
                var chip=frame.transformPosition(edge*(.67f+rng.nextFloat()*.68f),-1.3f+rng.nextFloat()*.93f,
                        .46f+rng.nextFloat()*.52f,new org.joml.Vector3f());
                var speed=frame.transformDirection(edge*(.12f+rng.nextFloat()*.32f),.18f+rng.nextFloat()*.47f,
                        .18f+t*.38f,new org.joml.Vector3f());
                level.addParticle(debris,eye.x+chip.x,eye.y+chip.y,eye.z+chip.z,speed.x,speed.y,speed.z);
            }
        }
    }

    private static void impact(ClientLevel level,Vec3 at) {
        level.playLocalSound(at.x,at.y,at.z,SoundEvents.GENERIC_EXPLODE.value(),SoundSource.PLAYERS,.88f,.83f,false);
        level.addParticle(ParticleTypes.EXPLOSION,true,at.x,at.y,at.z,0,0,0);
        for (int i=0;i<32;i++) {
            double angle=i*Math.PI/16;
            double x=Math.cos(angle),z=Math.sin(angle);
            level.addParticle(i%3==0?ParticleTypes.POOF:ParticleTypes.CRIT,
                    at.x+x*.46,at.y-.28+level.random.nextDouble()*.55,at.z+z*.46,
                    x*.62,level.random.nextDouble()*.52,z*.62);
        }
    }

    static void flash(GuiGraphics g) {
        var mc=Minecraft.getInstance();
        if (active.isEmpty() || mc.level!=scene.get() || mc.player==null || !mc.options.getCameraType().isFirstPerson()) return;
        var effect=active.get(mc.player.getId());
        if (effect==null || !effect.truck) return;
        float age=mc.level.getGameTime()-effect.start-IMPACT+mc.getTimer().getGameTimeDeltaPartialTick(false);
        if (age<0 || age>=6) return;
        int alpha=(int)(96*(1-age/6)*(1-age/6));
        g.fill(0,0,g.guiWidth(),g.guiHeight(),alpha<<24|0xffdfaa);
    }

    private static void truck(BufferBuilder b,Matrix4f m,float t) {
        // 先从斜侧驶入，随急转向摆正驾驶室，车厢稍迟跟进
        float turn=turn(t),progress=progress(t);
        chassis(m,t);
        var cargo=new Matrix4f(m).translate(0,0,-2).rotateY(.22f*Mth.sin(turn*Mth.PI)).translate(0,0,2);
        box(b,cargo,0,-.87f,-4.55f,1.14f,.18f,2.5f,0xff303745);
        box(b,cargo,0,.49f,-4.65f,1.28f,1.18f,2.45f,0xff556e80);
        // 固定车身像素格上的漆面色差，转向时纹理跟随车体
        for (int s : new int[]{-1,1}) {
            for (int j=0;j<18;j++) for (int i=0;i<39;i++) {
                int tone=192+(i*17+j*23+i*j*7)%31+(j>14 ? -26 : j*2);
                patch(b,cargo,s*1.282f,-.65f+j*.125f,-7.1f+i*.125f,0,.125f,shade(0xff627e92,tone));
            }
            for (int j=0;j<9;j++) for (int i=0;i<16;i++)
                patch(b,m,s*1.232f,-1.14f+j*.125f,-1.94f+i*.125f,0,.125f,paint(i,j));
        }
        for (int j=0;j<9;j++) for (int i=0;i<19;i++)
            patch(b,m,-1.1875f+i*.125f,-1.1f+j*.125f,.062f,.125f,0,paint(i,j));
        for (int s : new int[]{-1,1}) {
            for (int j=0;j<14;j++) for (int i=0;i<16;i++) {
                int streak=(i+j/2)%13;
                int tint=172+(i*7+j*11)%22+(streak<3?35:0);
                patch(b,m,s*.56f-.50f+i*.0625f,.158f+j*.0625f,j<8?-.048f:-.031f,.0625f,0,
                        shade(j<8?0xff2c4860:0xff4a697b,tint));
            }
        }
        for (int i=0;i<40;i++) {
            int steel=shade(0xffacb8bf,180+i*19%64);
            patch(b,m,-1.25f+i*.0625f,-1.212f,.322f,.0625f,0,steel);
        }
        box(b,cargo,0,1.68f,-4.65f,1.32f,.055f,2.5f,0xffc9d5de);
        box(b,m,0,-.55f,-.94f,1.23f,.60f,1,0xffb83019);
        box(b,m,0,.67f,-1.10f,1.20f,.64f,.88f,0xffa53827);
        box(b,m,0,1.37f,-1.04f,1.24f,.115f,1.04f,0xffb84832);
        box(b,m,0,1.18f,-.03f,1.21f,.075f,.18f,0xff852217);
        box(b,m,0,.59f,-.14f,1.13f,.54f,.045f,0xff111d27);
        box(b,m,0,-.52f,.08f,.77f,.45f,.09f,0xff131d26);
        for (int i=0;i<5;i++) {
            box(b,m,0,-.19f-i*.16f,.19f,.73f-.034f*i,.03f,.065f,0xff7992a2);
            for (int j=-10+i/2;j<10-i/2;j++)
                patch(b,m,j*.0625f,-.22f-i*.16f,.256f,.0625f,0,shade(0xff91a4ad,182+Math.floorMod(j*23+i*31,65)));
            box(b,m,0,-.17f-i*.16f,.26f,.72f-.034f*i,.009f,.01f,0xffd4e3eb);
        }
        box(b,m,0,-1.09f,.13f,1.28f,.13f,.19f,0xff8899a6);
        box(b,m,0,-1.08f,.34f,.27f,.09f,.025f,0xffeead32);
        for (int s : new int[]{-1,1}) {
            // 窗下折边、门缝和踏板
            box(b,m,s*.96f,-.06f,.075f,.23f,.038f,.02f,0xff73241b);
            box(b,m,s*1.206f,.61f,-1.67f,.018f,.57f,.023f,0xff68231d);
            box(b,m,s*1.235f,-.94f,-1.78f,.085f,.065f,.32f,0xff505359);
            for (int j=0;j<3;j++) box(b,m,s*.99f,-.185f-j*.073f,.071f,.168f,.02f,.02f,0xff542421);
            box(b,m,s*.56f,.61f,-.074f,.515f,.46f,.024f,0xff25435d);
            box(b,m,s*.56f,.87f,-.044f,.51f,.18f,.012f,0xff395464);
            box(b,m,s*.56f,.20f,-.012f,.42f,.027f,.03f,0xff181f2a);
            for (int i=0;i<4;i++)
                box(b,m,s*.56f-.24f+.085f*i,.96f-i*.095f,-.02f,.08f,.047f,.01f,0xff57717e);
            box(b,m,s*1.21f,.63f,-.93f,.02f,.42f,.52f,0xff203747);
            box(b,m,s*1.24f,.77f,-.93f,.016f,.23f,.47f,0xff487492);
            box(b,m,s*1.25f,-.08f,-1.29f,.03f,.04f,.135f,0xff382d32);
            box(b,m,s*1.38f,.96f,-.28f,.2f,.04f,.05f,0xff27323b);
            box(b,m,s*1.49f,.68f,-.28f,.105f,.25f,.09f,0xff172230);
            box(b,m,s*1.49f,.67f,-.18f,.088f,.2f,.015f,0xff586879);
            box(b,m,s*.99f,-.69f,.11f,.212f,.24f,.10f,0xff461b19);
            box(b,m,s*.99f,-.51f,.23f,.185f,.042f,.032f,0xffff9126);
            box(b,m,s*.99f,-.73f,.23f,.178f,.122f,.046f,0xfffff5be);
            box(b,m,s*.99f,-.73f,.28f,.119f,.07f,.01f,0xffffffff);
            for (int k=-2;k<=2;k++)
                box(b,m,s*.99f+k*.0625f,-.73f,.292f,.009f,.11f,.006f,0xffffe6ae);
            box(b,m,s*.91f,1.5f,-.29f,.13f,.047f,.1f,0xffffb33e);
            for (int i=0;i<=12;i++) {
                float z=-2.25f-i*.4f;
                box(b,cargo,s*1.29f,.48f,z,.05f,1.15f,.047f,0xff8da6b7);
                box(b,cargo,s*1.31f,-.63f,z,.045f,.05f,.2f,i%2==0 ? 0xffe3e1cb : 0xffbd3523);
            }
            box(b,cargo,s*.94f,-1.06f,-3.05f,.25f,.29f,.72f,0xffb0bac3);
            for (float z : new float[]{-1,-4.98f,-6.24f}) {
                var axle=new Matrix4f(z==-1 ? m : cargo).translate(s*1.13f,-1.13f,z).rotateX(progress*28);
                for (int k=0;k<12;k++) {
                    var tread=new Matrix4f(axle).rotateX(k*Mth.TWO_PI/12);
                    box(b,tread,0,.40f,0,.205f,.104f,.132f,0xff21212b);
                    box(b,tread,s*.21f,.237f,0,.012f,.073f,.076f,0xff98acbc);
                }
                box(b,axle,0,0,0,.21f,.297f,.297f,0xff353b44);
                box(b,axle,s*.225f,0,0,.035f,.143f,.143f,0xffc7d4da);
            }
        }
    }

    private static void headlights(Matrix4f m) {
        RenderSystem.depthMask(false);
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        // 近灯芯最亮，外圈和远端渐隐
        for (int s : new int[]{-1,1}) for (int layer=0;layer<3;layer++) {
            float x=s*.99f,r=.14f+.06f*layer;
            int c=(int)((1.42f-ambient)*(84-layer*20))<<24|0xffedbe;
            for (int i=0;i<8;i++) {
                float a=i*Mth.PI/4,d=a+Mth.PI/4;
                b.addVertex(m,x+r*Mth.cos(a),-.73f+r*Mth.sin(a),.31f).setColor(c);
                b.addVertex(m,x+r*Mth.cos(d),-.73f+r*Mth.sin(d),.31f).setColor(c);
                b.addVertex(m,x+5*r*Mth.cos(d),-.98f+3*r*Mth.sin(d),5).setColor(0xffedbe);
                b.addVertex(m,x+5*r*Mth.cos(a),-.98f+3*r*Mth.sin(a),5).setColor(0xffedbe);
            }
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
    }

    private static int paint(int i,int j) {
        int grain=(i*31+j*19+i*j*11)%29;
        if (j==0 && grain<8) return 0xff675452;
        return shade(0xffc34b36,158+j*8+grain);
    }

    private static void patch(BufferBuilder b,Matrix4f m,float x,float y,float z,float dx,float dz,int color) {
        int c=shade(color,dx==0 ? light(m.m00(),m.m01(),m.m02(),x<0?-1:1,ambient) : light(m.m20(),m.m21(),m.m22(),1,ambient));
        float h=dx+dz;
        b.addVertex(m,x,y,z).setColor(c);
        b.addVertex(m,x+dx,y,z+dz).setColor(c);
        b.addVertex(m,x+dx,y+h,z+dz).setColor(c);
        b.addVertex(m,x,y+h,z).setColor(c);
    }

    private static int light(float x,float y,float z,int sign,float gain) {
        return (int)(gain*(151+104*Math.max(0,sign*(.48f*x+.79f*y-.37f*z))));
    }

    private static int shade(int color,int light) {
        int rb=(((color&0xff00ff)*light)>>>8)&0xff00ff;
        int g=(((color&0xff00)*light)>>>8)&0xff00;
        return 0xff000000|rb|g;
    }

    private static void box(BufferBuilder b,Matrix4f m,float x,float y,float z,float w,float h,float d,int color) {
        // 按旋转后的面法线计算斜上方光照，灯芯保留亮度
        float gain=color==0xffffffff || color==0xfffff5be ? 1 : ambient;
        for (int s : new int[]{-1,1}) {
            int front=shade(color,light(m.m20(),m.m21(),m.m22(),s,gain));
            int side=shade(color,light(m.m00(),m.m01(),m.m02(),s,gain));
            int top=shade(color,light(m.m10(),m.m11(),m.m12(),s,gain));
            for (int i : new int[]{0,1,3,2}) {
                float a=(i&1)==0 ? -1 : 1,c=i<2 ? -1 : 1;
                b.addVertex(m,x+w*a,y+h*c,z+s*d).setColor(front);
            }
            for (int i : new int[]{0,1,3,2})
                b.addVertex(m,x+w*s,y+(i<2 ? -h : h),z+((i&1)==0 ? -d : d)).setColor(side);
            for (int i : new int[]{0,1,3,2})
                b.addVertex(m,x+((i&1)==0 ? -w : w),y+s*h,z+(i<2 ? -d : d)).setColor(top);
        }
    }
}
