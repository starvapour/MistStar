package cn.miststar;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class SacredSun {
    private static final int Y=CityGrid.Kind.SEA.base+44;
    private static final int RANGE=192;
    private static final Set<BlockPos> CENTERS=new HashSet<>();
    private static WeakReference<ClientLevel> world=new WeakReference<>(null);
    private static ShaderInstance shader;
    private static VertexBuffer sphere,streams;

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent public static void shaders(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),Cocoon.id("sacred_sun"),
                    DefaultVertexFormat.POSITION),loaded->shader=loaded);
        }
    }

    @SubscribeEvent public static void load(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ClientLevel level)) return;
        if (world.get()!=level) {
            CENTERS.clear();
            world=new WeakReference<>(level);
        }
        // 城心在区块交点，旋转后缆顶只可能落在四个角之一
        var chunk=event.getChunk();
        var pos=chunk.getPos();
        for (int x=0;x<16;x+=15) for (int z=0;z<16;z+=15) {
            var center=pos.getBlockAt(x,Y,z);
            if (chunk.getBlockState(center.below(8)).is(CityBlocks.sun())
                    && chunk.getBlockState(center).is(CityBlocks.sun())) CENTERS.add(center);
        }
    }

    @SubscribeEvent public static void unload(ChunkEvent.Unload event) {
        if (event.getLevel()!=world.get() || CENTERS.isEmpty()) return;
        var pos=event.getChunk().getPos();
        CENTERS.removeIf(p->pos.equals(new ChunkPos(p)));
    }

    // 核对旧灯球的中心、缆接点、上下白玻璃和横向内壳，单放装饰方块不触发
    private static boolean shell(ClientLevel level,BlockPos c) {
        var sun=CityBlocks.sun();
        return level.hasChunksAt(c.offset(-7,0,-7),c.offset(7,0,7))
                && level.getBlockState(c).is(sun) && level.getBlockState(c.below(8)).is(sun)
                && level.getBlockState(c.above(7)).is(Blocks.WHITE_STAINED_GLASS)
                && level.getBlockState(c.below(7)).is(Blocks.WHITE_STAINED_GLASS)
                && level.getBlockState(c.east(6)).is(sun) && level.getBlockState(c.west(6)).is(sun)
                && level.getBlockState(c.north(6)).is(sun) && level.getBlockState(c.south(6)).is(sun);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || CENTERS.isEmpty()) return;
        var level=Minecraft.getInstance().level;
        if (level==null || world.get()!=level) return;
        var eye=event.getCamera().getPosition();
        for (var c:CENTERS) {
            var offset=Vec3.atCenterOf(c).subtract(eye);
            if (offset.lengthSqr()>RANGE*RANGE || offset.lengthSqr()<8.31*8.31
                    || !event.getFrustum().isVisible(new AABB(c).inflate(13)) || !shell(level,c)) continue;
            draw(offset,(level.getGameTime()%120000+event.getPartialTick().getGameTimeDeltaPartialTick(false))*.05f);
        }
    }

    // 静态参数网格只上传一次，弧线、法向和流速交由着色器计算
    private static void grid(BufferBuilder b,int columns,int rows,int id) {
        for (int i=0;i<columns;i++) for (int j=0;j<rows;j++) {
            float u=i/(float)columns,v=j/(float)rows,du=(i+1)/(float)columns,dv=(j+1)/(float)rows;
            b.addVertex(u,v,id);
            b.addVertex(u,dv,id);
            b.addVertex(du,dv,id);
            b.addVertex(du,v,id);
        }
    }

    private static VertexBuffer mesh(boolean arcs) {
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
        if (arcs) {
            for (int i=0;i<72;i++) grid(b,28,5,i);
            for (int i=0;i<3;i++) grid(b,192,6,72+i);
        } else grid(b,96,56,0);
        var buffer=new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(b.buildOrThrow());
        return buffer;
    }

    private static void pass(VertexBuffer mesh,int layer) {
        shader.safeGetUniform("Layer").set((float)layer);
        mesh.bind();
        mesh.drawWithShader(RenderSystem.getModelViewMatrix(),RenderSystem.getProjectionMatrix(),shader);
    }

    // 当前场景的透视矩阵与相机旋转已经就绪，传入球心减相机的世界向量
    public static void draw(Vec3 offset,float seconds) {
        if (shader==null) return;
        var previous=RenderSystem.getShader();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        try {
            if (sphere==null) sphere=mesh(false);
            if (streams==null) streams=mesh(true);
            shader.safeGetUniform("Origin").set((float)offset.x,(float)offset.y,(float)offset.z);
            shader.safeGetUniform("Age").set(seconds);
            RenderSystem.setShader(()->shader);
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            pass(sphere,0);
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,GlStateManager.DestFactor.ONE);
            pass(sphere,1);
            pass(streams,2);
        } finally {
            VertexBuffer.unbind();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.setShader(()->previous);
        }
    }
}
