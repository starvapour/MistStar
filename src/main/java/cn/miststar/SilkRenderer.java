package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

final class SilkRenderer implements BlockEntityRenderer<SilkAnchor> {
    private static final RenderType STRAND = RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath("miststar", "textures/entity/silver_thread.png"));

    @Override
    public int getViewDistance() { return 32; }

    @Override
    public AABB getRenderBoundingBox(SilkAnchor anchor) {
        return new AABB(anchor.getBlockPos()).expandTowards(0, 3, 0).inflate(1, 0, 1);
    }

    @Override
    public void render(SilkAnchor anchor, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        var level = anchor.getLevel();
        var pos = anchor.getBlockPos();
        if (!anchor.getBlockState().getValue(BlockStateProperties.WATERLOGGED)
                || !level.getBlockState(pos.above()).is(Blocks.WATER)) return;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        float yaw = camera.getYRot()*Mth.DEG_TO_RAD;
        float acrossX = Mth.cos(yaw);
        float acrossZ = Mth.sin(yaw);
        float time = (level.getGameTime()%24000 + partial)*(Mth.TWO_PI/24000);
        float seed = (Mth.getSeed(pos) & 1023)*0.00614F;
        var pose = stack.last();
        var consumer = buffers.getBuffer(STRAND);
        var sample = new BlockPos.MutableBlockPos();
        // 相邻丝囊共享缓流，细丝各自在波峰展开，末梢随水流滞后
        for (int line = -1; line <= 1; line++) {
            float phase = seed + line*2.1F;
            float length = 2.35F + 0.42F*Mth.sin(phase) - 0.36F*Math.abs(line);
            float x = 0.5F + line*0.045F, y = 0.91F, z = 0.5F;
            float w = 0.032F;
            for (int i = 1; i <= 12; i++) {
                float t = i/12F;
                float wave = time*175 - t*5 + phase;
                float nx = 0.5F + line*0.045F + t*(0.42F*Mth.sin(time*63-t*2) + line*0.36F + 0.19F*Mth.sin(wave));
                float nz = 0.5F + t*(0.36F*Mth.cos(time*49-t) + 0.22F*Mth.cos(wave));
                float ny = 0.91F + t*(length + 0.09F*Mth.sin(wave));
                sample.set(pos.getX()+nx, pos.getY()+ny, pos.getZ()+nz);
                if (!level.getBlockState(sample).is(Blocks.WATER)) break;
                float nw = 0.032F - t*0.014F;
                int alpha = 238 - (int)(t*t*82);
                for (int corner = 0; corner < 4; corner++) {
                    boolean end = corner == 1 || corner == 2;
                    float side = corner < 2 ? -1 : 1;
                    float r = side*(end ? nw : w);
                    consumer.addVertex(pose, (end ? nx : x)+acrossX*r, end ? ny : y, (end ? nz : z)+acrossZ*r)
                            .setColor(255,255,255,alpha).setUv(side < 0 ? 0 : 0.25F, end ? t : (i-1)/12F)
                            .setOverlay(overlay).setLight(light).setNormal(pose,0,1,0);
                }
                x = nx;
                y = ny;
                z = nz;
                w = nw;
            }
            // 每根长丝只牵一个小网兜，受阻时不穿过水面或实心方块
            float size = (0.42F + 0.07F*Mth.sin(phase + time*121))*(line == 0 ? 1 : 0.73F);
            float drift = size*0.33F*Mth.sin(time*175 + phase);
            sample.set(pos.getX()+x+drift*acrossX, pos.getY()+y+size, pos.getZ()+z+drift*acrossZ);
            if (y < 1.45F || !level.getBlockState(sample).is(Blocks.WATER)) continue;
            for (int corner = 0; corner < 4; corner++) {
                boolean top = corner == 1 || corner == 2;
                float side = corner < 2 ? -1 : 1;
                float offset = (top ? drift : 0) + side*size*0.375F;
                consumer.addVertex(pose,x+acrossX*offset,top ? y+size : y,z+acrossZ*offset)
                        .setColor(228,248,255,154).setUv(side < 0 ? 0.25F : 1,top ? 0 : 1)
                        .setOverlay(overlay).setLight(light).setNormal(pose,0,1,0);
            }
        }
    }
}
