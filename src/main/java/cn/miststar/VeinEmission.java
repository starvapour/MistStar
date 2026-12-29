package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

// 银白细丝贴着外壳分流。两层曲面扭转方向不同，都只依据机体的法线和切线定位。
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class VeinEmission {
    static final RenderType FILAMENTS=RenderType.create("miststar_vein_filaments",
            DefaultVertexFormat.POSITION_TEX_COLOR,VertexFormat.Mode.QUADS,131072,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new RenderStateShard.TextureStateShard(Cocoon.id("textures/misc/vein_filaments.png"),true,false))
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .createCompositeState(false));

    @SubscribeEvent public static void buffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(FILAMENTS);
    }

    private enum Body { MACHINE, TANK, FACTORY, PIPE }
    private static final float UNIT=1f/32;
    private final PoseStack.Pose pose;
    private final VertexConsumer out;
    private final Body body;
    private final float time,offset,brightness,detail;
    private int index;

    private VeinEmission(PoseStack stack,MultiBufferSource buffers,BlockPos pos,double ticks,
                         float power,float fade,boolean gui,Body body) {
        this.body=body;
        pose=stack.last();
        out=buffers.getBuffer(FILAMENTS);
        time=(float)(ticks%240)/240;
        offset=((pos.getX()*73+pos.getY()*37+pos.getZ()*109)&255)/256f;
        brightness=power*fade;
        detail=gui?0:body==Body.PIPE?fade(stack,2,6):fade(stack,4,11);
    }

    static double ticks(BlockEntity block,float partial) {
        var level=block.getLevel();
        return level==null?0:level.getGameTime()%2400L+(double)partial;
    }

    // 远处逐渐合并细丝，保留较宽的雾束。距离不参与位置、方向或动画时钟。
    private static float fade(PoseStack pose,float near,float far) {
        // 正交物品预览的平移是界面像素，不能当成世界距离。
        if (RenderSystem.getProjectionMatrix().m33()==1) return 1;
        var m=pose.last().pose();
        float d=m.m30()*m.m30()+m.m31()*m.m31()+m.m32()*m.m32();
        return Math.clamp((far*far-d)/(far*far-near*near),0f,1f);
    }

    // 控制点取自各机型的静态构件，单位为半个纹素。开曲线跨过棱角，留出管口、观察窗与运动行程。
    private static final Map<String,Trace[]> ROUTES=Map.ofEntries(
        model("vein_server",
            trace(3.1f, 1,8,18, 1,6,25, 4,5,30, 10,4,30, 21,5,30, 28,7,30, 31,10,26),
            trace(3.5f, 30,12,26, 31,19,23, 31,26,17, 30,27,7, 26,26,3, 16,25,3, 7,26,4),
            trace(3.2f, 24,28,28, 18,29,29, 8,29,29, 3,27,27, 1,24,20, 1,21,11, 3,18,5),
            trace(2.8f, 4,27,6, 6,31,10, 7,31,20, 12,32,26, 21,31,26, 26,31,21)),
        model("vein_pipe_assembler",
            trace(3.2f, 1,10,24, 4,8,30, 9,6,30, 16,5,30, 25,6,30, 30,8,27, 31,13,22),
            trace(3.4f, 31,15,21, 31,22,24, 29,26,29, 23,27,30, 13,28,30, 5,26,29, 2,23,26),
            trace(3.2f, 1,23,25, 1,17,20, 1,12,9, 5,8,3, 13,6,3, 22,6,3, 29,8,4),
            trace(3.1f, 6,29,24, 6,31,16, 8,31,7, 17,31,5, 25,32,8, 26,31,19, 27,28,24)),
        model("vein_logistics_driver",
            trace(3.5f, 3,10,27, 4,21,27, 4,27,26, 4,30,20, 4,30,8),
            trace(3.3f, 29,22,27, 28,10,27, 28,5,26, 28,2,20, 28,2,8),
            trace(3.2f, 5,27,26, 11,29,26, 16,30,27, 21,29,26, 27,27,26)),
        model("vein_mill",
            trace(3.8f, 4,12,29, 2,11,27, 0,10,23, 2,11,15, 3,14,8, 7,16,3, 13,17,0),
            trace(4.1f, 8,4,30, 17,5,31, 25,6,29, 30,7,26, 32,9,22, 30,12,15, 29,12,9),
            trace(3.6f, 22,27,26, 14,26,26, 6,25,26, 2,25,20, 5,27,11, 9,29,7, 17,30,8),
            trace(3.1f, 21,17,1, 26,19,3, 29,22,8, 29,24,16, 30,23,24, 25,21,27)),
        model("vein_kiln",
            trace(4.2f, 1,13,18, 1,16,23, 4,18,28, 10,20,30, 16,21,32, 23,21,30, 28,19,28, 31,16,20),
            trace(3.8f, 30,12,20, 30,9,12, 28,7,5, 22,6,3, 13,7,2, 6,10,3, 2,12,9),
            trace(3.4f, 8,26,24, 14,28,25, 23,29,26, 27,28,20, 25,26,12, 24,25,5, 16,24,3)),
        model("vein_alloy",
            trace(4, 1,16,11, 1,19,16, 4,20,23, 8,21,24, 13,22,22, 16,21,17, 15,20,10),
            trace(3.8f, 16,25,13, 20,24,10, 26,23,9, 30,21,14, 31,17,19, 28,15,23, 22,14,24),
            trace(3.4f, 8,4,28, 14,5,30, 23,6,27, 27,6,23, 29,5,15, 28,4,7, 23,4,2),
            trace(3.3f, 24,13,4, 18,12,0, 11,10,0, 7,9,5, 3,10,11, 3,11,18)),
        model("vein_sifter",
            trace(4.1f, 0,16,12, 1,13,18, 3,10,25, 7,9,29, 15,9,30, 22,10,30, 26,11,26),
            trace(3.9f, 27,14,26, 31,16,20, 32,18,13, 29,20,8, 23,21,3, 16,21,3, 10,20,3),
            trace(3.7f, 6,19,7, 3,22,12, 3,24,18, 8,26,23, 16,28,26, 23,27,24, 28,25,21)),
        model("vein_press",
            trace(3.9f, 6,5,29, 15,4,32, 23,4,31, 29,5,27, 31,6,21, 30,7,13, 28,9,8),
            trace(4.3f, 5,16,17, 2,15,11, 5,13,6, 10,12,3, 17,12,0, 25,14,4, 30,15,10, 27,16,17),
            trace(3.9f, 29,25,12, 29,24,19, 24,24,23, 16,26,24, 9,27,23, 5,28,17, 7,29,10, 13,29,6)),
        model("vein_molder",
            trace(3.7f, 2,5,16, 3,5,24, 7,5,29, 16,4,31, 24,5,30, 29,6,26, 30,9,20),
            trace(3.5f, 30,11,20, 29,10,13, 28,8,6, 23,7,3, 14,6,4, 6,8,3, 4,12,9),
            trace(3.9f, 2,13,18, 3,18,25, 6,21,30, 14,22,30, 22,23,29, 28,21,28, 30,16,21),
            trace(3.1f, 27,24,24, 26,25,15, 23,26,9, 16,25,6, 8,24,9, 6,25,17, 9,27,23)),
        model("vein_fitter",
            trace(3.5f, 2,5,12, 3,5,21, 6,6,28, 13,5,30, 21,5,30, 28,6,28, 30,6,20),
            trace(3.6f, 29,7,16, 28,9,9, 26,11,3, 19,9,2, 10,8,3, 5,11,6, 4,15,13),
            trace(3.4f, 4,16,12, 5,21,17, 8,24,23, 16,25,24, 23,24,23, 27,21,17, 28,16,11),
            trace(3.1f, 24,26,19, 23,26,11, 19,24,6, 12,23,5, 6,21,8, 5,20,14)),
        model("vein_electrolyzer",
            trace(3.6f, 3,8,14, 3,6,24, 7,4,29, 15,4,31, 24,4,29, 29,6,25, 29,10,19),
            trace(3.5f, 29,15,17, 27,11,10, 25,9,4, 15,8,2, 7,7,4, 4,11,11, 3,17,17),
            trace(3.1f, 3,17,22, 4,23,27, 8,26,27, 11,28,22, 9,30,15, 7,30,9, 5,25,6),
            trace(3.1f, 26,22,6, 25,29,9, 23,30,16, 22,28,22, 25,26,27, 28,23,27, 29,18,22)),
        model("vein_freezer",
            trace(4.1f, 0,16,13, 1,18,17, 4,20,21, 11,22,23, 17,23,24, 25,22,22, 30,20,18, 32,18,12),
            trace(3.8f, 4,5,29, 3,6,24, 3,7,16, 4,8,9, 8,9,4, 15,10,0, 23,10,3),
            trace(3.4f, 13,30,8, 21,29,6, 28,27,8, 29,26,15, 28,25,21, 23,25,24, 15,26,24)),
        model("vein_sawmill",
            trace(3.8f, 2,4,16, 1,6,22, 3,8,29, 10,9,31, 19,9,31, 27,10,30, 31,11,23, 32,13,16),
            trace(3.8f, 30,5,20, 31,4,13, 30,4,5, 23,5,3, 16,7,3, 10,9,3, 5,10,6),
            trace(3.6f, 4,25,16, 8,25,22, 16,26,24, 23,26,22, 26,27,17, 24,29,11, 18,30,9)),
        model("vein_squeezer",
            trace(4, 3,14,28, 2,13,22, 2,11,15, 5,10,9, 10,11,5, 17,13,4, 23,14,5),
            trace(3.6f, 6,7,27, 11,6,32, 19,6,32, 26,7,28, 29,10,24, 30,14,19, 29,17,14),
            trace(4, 26,23,10, 30,24,16, 30,26,24, 21,26,25, 13,25,25, 5,25,24, 3,27,19, 7,29,12)),
        model("vein_roller",
            trace(3.8f, 1,11,18, 1,9,26, 6,8,30, 13,7,31, 22,6,30, 29,7,28, 32,10,21),
            trace(4, 2,18,29, 1,17,23, 2,16,13, 3,14,7, 9,13,2, 17,13,0, 24,15,3),
            trace(4, 27,17,5, 30,19,11, 32,21,20, 28,23,28, 20,24,26, 13,25,25, 6,24,27),
            trace(3.1f, 10,27,10, 9,29,16, 12,30,22, 19,30,23, 24,28,22)),
        model("vein_wiremill",
            trace(3.8f, 2,4,16, 2,5,21, 4,6,28, 12,6,30, 20,7,30, 27,9,27, 29,12,22),
            trace(3.5f, 4,18,22, 1,16,16, 3,13,9, 7,11,3, 14,11,1, 20,13,0, 26,14,2),
            trace(4, 27,17,2, 29,19,9, 30,21,16, 26,22,21, 21,22,23, 14,20,25, 8,19,25),
            trace(3.2f, 3,27,14, 7,26,8, 14,25,6, 21,26,7, 25,27,12, 22,29,19)),
        model("vein_melter",
            trace(4, 4,14,29, 11,12,31, 18,11,31, 24,10,30, 30,9,26, 30,8,19, 30,8,12),
            trace(3.9f, 2,23,18, 2,20,12, 4,17,6, 10,15,1, 19,15,0, 27,16,3, 29,18,10),
            trace(4.2f, 27,24,10, 30,23,17, 27,22,24, 21,23,26, 14,25,25, 7,26,25, 5,25,19),
            trace(3, 10,29,12, 13,30,9, 19,31,9, 23,30,14, 22,29,21)),
        model("vein_caster",
            trace(4, 2,4,17, 2,5,24, 7,5,31, 15,5,30, 24,6,29, 29,8,26, 30,10,20),
            trace(3.8f, 3,15,27, 2,14,22, 2,15,13, 3,17,6, 9,18,3, 16,17,2, 23,16,3),
            trace(4, 30,15,27, 30,17,19, 30,20,12, 28,22,5, 21,23,4, 14,24,4),
            trace(3.4f, 9,30,13, 9,28,20, 13,26,25, 19,25,27, 24,24,23, 25,25,16)),
        model("vein_filler",
            trace(4.1f, 4,14,27, 6,12,29, 13,11,30, 21,11,29, 27,10,27, 30,8,21, 30,6,14),
            trace(3.9f, 2,5,15, 3,7,9, 6,10,3, 14,12,0, 23,13,2, 28,14,8, 29,15,14),
            trace(3.8f, 4,23,14, 4,22,21, 10,22,26, 16,23,29, 24,24,25, 28,25,20, 28,26,14),
            trace(3.1f, 4,28,14, 8,28,10, 15,29,8, 23,28,9, 28,27,14)),
        model("vein_pump",
            trace(4.2f, 2,14,26, 7,13,29, 14,11,30, 21,10,29, 26,11,27, 29,13,22, 31,15,16),
            trace(3.9f, 3,18,22, 2,16,15, 3,13,9, 6,11,3, 15,10,1, 23,10,2, 27,12,8),
            trace(3.9f, 6,21,20, 8,23,25, 15,25,25, 21,25,23, 26,24,21, 31,22,16, 29,20,11),
            trace(3.3f, 24,29,18, 24,28,11, 18,27,9, 12,27,9, 9,29,13, 10,30,20)),
        model("vein_rock_former",
            trace(4, 2,13,26, 5,11,29, 10,9,31, 18,8,32, 26,7,29, 31,8,24, 31,10,17),
            trace(3.9f, 2,16,22, 1,15,15, 3,14,8, 9,13,3, 17,13,0, 24,14,3, 30,17,9),
            trace(4.1f, 2,26,18, 4,24,26, 12,22,25, 20,21,24, 26,22,26, 30,24,21, 30,25,14),
            trace(3.1f, 9,28,16, 10,29,10, 16,30,9, 22,30,11, 26,29,16)),
        model("vein_assembler",
            trace(3.8f, 2,4,16, 2,5,23, 5,5,31, 14,6,32, 23,6,32, 29,5,28, 31,4,20),
            trace(3.9f, 2,16,27, 2,15,20, 1,13,13, 3,10,6, 10,10,3, 18,11,1, 25,12,3),
            trace(4, 30,14,9, 31,16,16, 30,20,23, 26,22,27, 18,23,27, 10,23,27, 4,22,24),
            trace(3.6f, 2,28,18, 4,26,10, 11,25,7, 18,26,7, 25,27,10, 30,28,18)),
        model("vein_hand_generator",
            trace(3.5f, 1,12,17, 3,10,23, 7,7,28, 12,4,31, 19,3,31, 24,6,30, 29,10,24, 31,12,19),
            trace(3.8f, 1,17,16, 2,15,10, 6,12,4, 11,9,1, 17,8,2, 24,10,4, 29,13,9),
            trace(3.6f, 31,16,14, 30,18,21, 26,20,24, 21,21,29, 17,23,31, 12,22,30, 8,20,26, 3,18,23),
            trace(3.3f, 5,21,19, 6,22,12, 10,22,6, 16,21,4, 23,20,5, 27,21,10, 26,22,17)),
        model("vein_generator",
            trace(4.1f, 0,15,16, 1,12,22, 6,10,26, 15,9,28, 23,9,28, 30,11,26, 32,13,19),
            trace(3.9f, 2,13,11, 5,15,5, 9,16,1, 17,17,1, 24,19,3, 30,19,6, 32,17,16),
            trace(4.3f, 30,21,17, 28,23,22, 24,24,28, 15,23,26, 8,22,27, 1,21,24, 1,20,16),
            trace(3.5f, 5,29,9, 7,28,16, 9,29,22, 15,30,24, 22,29,23, 26,28,17, 27,29,10)),
        model("vein_geothermal_generator",
            trace(3.9f, 1,16,16, 4,14,21, 9,11,26, 16,8,31, 24,7,28, 29,8,24, 31,10,17),
            trace(4.2f, 3,17,13, 4,15,7, 9,14,2, 17,15,1, 24,16,2, 29,18,8, 31,17,15),
            trace(4, 2,22,14, 3,24,21, 9,26,25, 15,26,23, 18,25,17, 16,24,11, 11,23,8),
            trace(3.5f, 24,30,19, 29,28,17, 30,25,12, 27,24,5, 21,24,6, 18,25,10)),
        model("vein_biomass_generator",
            trace(4.1f, 1,16,17, 2,14,23, 7,11,28, 14,10,28, 21,8,27, 27,9,23, 31,11,16),
            trace(4, 5,14,8, 9,13,2, 16,13,0, 24,15,2, 29,17,6, 32,18,14, 31,20,20),
            trace(4.1f, 5,24,29, 1,25,24, 1,26,17, 4,27,12, 11,27,10, 18,26,12, 23,25,17),
            trace(3.7f, 2,29,26, 9,28,29, 16,28,30, 21,27,27, 23,25,21, 21,23,16)),
        model("vein_solar_generator",
            trace(3.7f, 2,6,21, 4,8,28, 11,9,30, 20,9,30, 28,9,29, 31,11,22, 32,13,17),
            trace(3.8f, 0,14,16, 3,13,9, 8,12,3, 16,12,0, 23,12,3, 29,14,9, 32,17,14),
            trace(3.5f, 0,22,16, 1,23,22, 7,23,25, 15,23,26, 23,23,26, 31,23,24, 32,24,18),
            trace(3.3f, 32,26,17, 31,28,12, 24,28,10, 16,28,10, 8,28,10, 1,27,12, 0,25,16)),
        model("vein_isotope_generator",
            trace(4, 0,16,16, 2,13,22, 8,10,27, 15,8,30, 23,9,28, 30,10,23, 31,12,18),
            trace(3.9f, 2,14,10, 5,16,3, 14,17,1, 21,18,0, 28,19,5, 31,19,11, 32,17,16),
            trace(4, 28,21,13, 31,23,22, 24,24,27, 16,26,29, 10,26,28, 4,24,22, 4,21,16),
            trace(3.4f, 4,27,16, 8,28,9, 16,29,9, 23,30,12, 28,30,19, 22,31,24)),
        model("vein_cell",
            trace(4, 2,15,29, 2,13,24, 0,11,17, 1,10,10, 5,8,5, 12,7,3, 20,7,3),
            trace(4.1f, 8,5,31, 16,6,32, 24,7,31, 30,10,27, 32,13,20, 32,16,14, 31,17,8),
            trace(4, 1,19,16, 1,21,24, 7,22,29, 14,23,29, 22,23,29, 28,22,26, 30,20,21),
            trace(3.6f, 25,28,20, 28,27,14, 26,26,6, 18,26,5, 10,26,6, 4,26,12, 4,28,18)),
        model("gas_tank",
            trace(3.9f, 4,3,16, 6,4,23, 12,5,27, 20,6,27, 27,8,21, 27,10,14, 24,11,8),
            trace(3.8f, 26,14,20, 27,13,13, 23,12,7, 16,12,5, 8,14,8, 5,16,15, 6,17,21),
            trace(3.6f, 23,20,25, 27,21,19, 27,22,13, 23,23,7, 16,23,5, 9,22,7, 5,21,14),
            trace(3.2f, 11,29,16, 10,27,20, 14,26,23, 21,25,24, 25,25,17, 22,27,12)),
        model("liquid_tank",
            trace(4, 5,4,11, 4,5,17, 4,5,26, 11,6,28, 19,7,28, 26,8,27, 28,9,20),
            trace(3.8f, 27,13,24, 27,14,15, 28,13,6, 19,11,5, 11,10,5, 6,9,8, 5,10,16),
            trace(3.7f, 5,16,19, 5,19,12, 7,21,6, 14,23,4, 24,23,3, 28,21,11, 27,20,18),
            trace(3.7f, 6,26,13, 3,25,20, 7,24,29, 16,24,29, 25,25,29, 29,26,21, 29,27,13)),
        model("fusion",
            trace(4.8f, 0,8,14, 2,9,24, 10,10,29, 20,10,29, 30,9,28, 32,8,19, 32,7,12),
            trace(4.4f, 31,12,19, 29,14,9, 24,16,3, 16,15,3, 7,13,3, 2,12,10, 2,11,17),
            trace(3.6f, 3,21,7, 2,23,4, 6,25,2, 9,27,6, 8,29,13),
            trace(3.5f, 12,29,25, 8,28,24, 4,26,24, 2,24,27, 6,22,30),
            trace(3.6f, 29,22,8, 30,24,5, 26,26,2, 23,28,5, 18,29,7),
            trace(3.5f, 24,29,19, 26,28,24, 29,26,26, 28,24,30, 23,22,29)),
        model("resonance",
            trace(4.8f, 0,7,15, 2,9,24, 11,10,29, 21,11,29, 29,12,25, 31,13,17, 29,12,9),
            trace(4.5f, 26,17,6, 23,14,4, 14,11,3, 5,12,3, 1,10,12, 1,11,20),
            trace(4.1f, 6,22,25, 2,25,24, 6,28,22, 13,30,25, 19,30,26, 25,29,24, 29,26,20),
            trace(3.9f, 24,27,5, 21,28,7, 16,30,7, 9,29,8, 3,26,4, 4,22,10)),
        model("factory_base",
            trace(2.5f, 2,8,12, 2,8,22, 6,9,29, 15,9,30, 24,8,29, 29,8,25, 30,9,16),
            trace(2.5f, 30,9,20, 30,8,10, 26,8,3, 17,9,2, 8,9,3, 3,8,7, 2,8,16)),
        model("pipe",
            trace(2.4f, 8,22,15, 8,23,21, 11,24,24, 18,23,24, 24,22,23, 24,20,18, 24,18,14),
            trace(2.2f, 24,11,15, 24,9,10, 21,8,8, 14,9,8, 8,10,9, 8,12,14))
    );

    private static Map.Entry<String,Trace[]> model(String name,Trace... traces) {
        return Map.entry(name,traces);
    }

    private record Trace(float width,float[] path) {}

    // 沿梁与端盖插值，提前算好切向、向外方向、弧长与横截面，不随观察者旋转。
    private static Trace trace(float width,int... knots) {
        int spans=knots.length/3-1,steps=spans*4;
        float[] path=new float[10*(steps+1)];
        int winding=0;
        for (int i=0;i<knots.length-3;i+=3)
            winding+=(knots[i+2]-16)*(knots[i+3]-16)-(knots[i]-16)*(knots[i+5]-16);
        float sign=winding>=0?1:-1;
        for (int n=0;n<=steps;n++) {
            int pos=n*10,index=Math.min(n/4,spans-1);
            float t=n*.25f-index;
            for (int axis=0;axis<3;axis++) {
                int i=index*3+axis;
                float b=knots[i],c=knots[i+3];
                float a=index==0?2*b-c:knots[i-3],d=index==spans-1?2*c-b:knots[i+6];
                float linear=(c-a)*.5f,square=a-2.5f*b+2*c-.5f*d,cube=(d-a)*.5f+1.5f*(b-c);
                path[pos+axis]=b+t*(linear+t*(square+t*cube));
                path[pos+3+axis]=linear+t*(2*square+3*t*cube);
            }
            float dx=path[pos+3],dy=path[pos+4],dz=path[pos+5];
            float ground=(float)Math.sqrt(Math.max(.0001f,dx*dx+dz*dz));
            float speed=(float)Math.sqrt(ground*ground+dy*dy);
            path[pos+3]=-sign*dz/ground;
            path[pos+4]=0;
            path[pos+5]=sign*dx/ground;
            path[pos+6]=-dy*dx/(ground*speed);
            path[pos+7]=ground/speed;
            path[pos+8]=-dy*dz/(ground*speed);
            if (n>0) {
                float x=path[pos]-path[pos-10],y=path[pos+1]-path[pos-9],z=path[pos+2]-path[pos-8];
                path[pos+9]=path[pos-1]+(float)Math.sqrt(x*x+y*y+z*z);
            }
        }
        return new Trace(width,path);
    }

    static void machine(PoseStack pose,MultiBufferSource buffers,BlockPos pos,double ticks,String id,boolean active) {
        float fade=fade(pose,9,20);
        if (fade<=0) return;
        pose.pushPose();
        pose.scale(UNIT,UNIT,UNIT);
        new VeinEmission(pose,buffers,pos,ticks,active?1:.84f,fade,false,Body.MACHINE).draw(id);
        pose.popPose();
    }

    // 星辉翼两根长晶翎的局部坐标。沿各自的活动关节追踪翼根到翼尖，时钟跟随佩戴者。
    private static final Trace WING_TOP=trace(2.35f,1,1,20, 7,0,20, 15,1,19, 23,-1,19, 32,0,19, 44,-2,18);
    private static final Trace WING_LOWER=trace(2.1f,1,1,20, 6,1,20, 13,0,20, 21,-1,19, 29,0,19, 39,-1,18);

    static void wing(PoseStack pose,MultiBufferSource buffers,float age,float spread,boolean upper) {
        float intensity=spread*fade(pose,7,16);
        if (intensity<=0) return;
        pose.pushPose();
        pose.scale(UNIT,UNIT,UNIT);
        pose.translate(0,0,upper?-12:-16);
        var light=new VeinEmission(pose,buffers,BlockPos.ZERO,age,.88f,intensity,false,Body.MACHINE);
        light.ribbon(upper?WING_TOP:WING_LOWER,upper?.17f:.58f,false);
        pose.popPose();
    }

    private static final Trace[] RACK_RIM={trace(2.8f,
            1,9,14, 2,7,23, 4,5,29, 10,3,29, 22,3,29, 27,4,29, 30,10,26, 31,13,21)};
    private static final Trace[] PATCH_RIM={trace(2.6f,
            2,25,17, 4,25,24, 9,26,26, 18,26,27, 25,25,26, 29,23,22, 30,19,17)};
    private static final Trace[] TRAY_RIM={trace(2.6f,
            0,19,24, 8,20,24, 15,19,25, 23,19,24, 32,19,24)};
    private static final Trace[] FAN_RIM={trace(2.7f,
            3,24,14, 5,27,23, 11,28,29, 21,28,29, 28,28,23, 29,26,13, 26,25,7)};

    // 分别沿柜脚、跳线面、桥架梁和风扇护圈缠绕，避开中间的维护通道
    static void server(ComputeServer.Entity server,PoseStack pose,MultiBufferSource buffers,float partial) {
        var shape=server.shape;
        var pos=server.getBlockPos();
        if (shape==ComputeServer.Shape.SINGLE) return;
        var path=switch (server.kind) {
            case ComputeServer.KIND -> pos.getY()==server.origin.getY()?RACK_RIM:null;
            case ComputeServer.RACK -> shape==ComputeServer.Shape.CLUSTER?PATCH_RIM:null;
            case ComputeServer.TRAY -> TRAY_RIM;
            case ComputeServer.HEAT -> FAN_RIM;
            default -> null;
        };
        if (path==null) return;
        float fade=fade(pose,12,26);
        if (fade<=0) return;
        pose.pushPose();
        if (pos.getZ()==server.origin.getZ()) {
            pose.translate(1,0,1);
            pose.mulPose(Axis.YP.rotationDegrees(180));
        }
        pose.scale(UNIT,UNIT,UNIT);
        new VeinEmission(pose,buffers,pos,ticks(server,partial),server.running()?1:.8f,fade,false,Body.FACTORY).draw(path);
        pose.popPose();
    }

    static void tank(PoseStack pose,MultiBufferSource buffers,BlockPos pos,double ticks,boolean gas,boolean gui) {
        float fade=gui?1:fade(pose,9,20);
        if (fade<=0) return;
        pose.pushPose();
        pose.translate(-16,0,-16);
        new VeinEmission(pose,buffers,pos,ticks,gui?.65f:.85f,fade,gui,Body.TANK).draw(gas?"gas_tank":"liquid_tank");
        pose.popPose();
    }

    private static final Map<Factories.Plan,Trace[]> FRAMES=new IdentityHashMap<>();

    // 专件在核心右侧一格。装配后沿整机底梁走线，不再跟随原先的单块棱镜。
    private static Trace[] frame(Factories.Plan plan) {
        int left=-32,right=0,depth=32;
        for (var cell:plan.members()) if (cell.y()==0) {
            left=Math.min(left,32*(cell.x()-1));
            right=Math.max(right,32*cell.x());
            depth=Math.max(depth,32*(cell.z()+1));
        }
        // 工坊下沿齐地台，电站前后各收一个单位，反应堆四面内收两个单位。
        boolean reactor=plan.id().equals("fusion") || plan.id().equals("fission");
        int inset=reactor?2:plan.power()?1:0;
        int front=32-inset,back=32-depth+inset;
        int cut=reactor?2:plan.power()?6:3;
        int y=plan.power()?6:5;
        if (reactor) {
            left+=inset;
            right-=inset;
        }
        return new Trace[]{
            rail(left,front,1,0,right-left,cut,y),
            rail(right,front,0,-1,front-back,cut,y),
            rail(right,back,-1,0,right-left,cut,y),
            rail(left,back,0,1,front-back,cut,y)
        };
    }

    // 两端绕过切角后再淡出，短机身与长机身使用接近的曲线采样间距。
    private static Trace rail(int x,int z,int dx,int dz,int length,int cut,int y) {
        int run=length-2*cut;
        int spans=Math.max(2,(run+11)/12);
        int[] points=new int[3*(spans+5)];
        for (int i=-2;i<=spans+2;i++) {
            int u=i<0?0:i>spans?length:cut+Math.round(run*(float)i/spans);
            int v=i<0?cut+(-i-1)*8:i>spans?cut+(i-spans-1)*8:0;
            int n=3*(i+2);
            points[n]=x+dx*u+dz*v;
            points[n+1]=y+(i>0 && i<spans?(i%4==1?1:i%4==3?-1:0):0);
            points[n+2]=z+dz*u-dx*v;
        }
        return trace(2.55f,points);
    }

    static void factory(Factories.Anchor anchor,PoseStack pose,MultiBufferSource buffers,float partial,
                        Factories.Plan plan,boolean active) {
        float fade=fade(pose,12,26);
        if (fade<=0) return;
        var state=anchor.getBlockState();
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(Machines.FACING).toYRot()));
        pose.translate(-.5,0,-.5);
        pose.scale(UNIT,UNIT,UNIT);
        var light=new VeinEmission(pose,buffers,anchor.getBlockPos(),ticks(anchor,partial),active?1:.8f,fade,false,Body.FACTORY);
        if (plan!=null) light.draw(FRAMES.computeIfAbsent(plan,VeinEmission::frame));
        else light.draw(switch (((Factories.Head)state.getBlock()).part) {
            case "fusion" -> "fusion";
            case "resonance" -> "resonance";
            default -> "factory_base";
        });
        pose.popPose();
    }

    static void pipe(ConduitEntity pipe,PoseStack pose,MultiBufferSource buffers,float partial) {
        float fade=fade(pose,5,12);
        if (fade<=0) return;
        pose.pushPose();
        pose.translate(.5,.5,.5);
        int turns=switch (pipe.pipe().kind) {
            case ITEM -> 0;
            case LIQUID -> 1;
            case GAS -> 2;
            case ENERGY -> 3;
            case COMPUTE -> 1;
            case BUNDLE -> 2;
        };
        pose.mulPose(Axis.YP.rotationDegrees(turns*90));
        pose.translate(-.5,-.5,-.5);
        pose.scale(UNIT,UNIT,UNIT);
        new VeinEmission(pose,buffers,pipe.getBlockPos(),ticks(pipe,partial),.78f,fade,false,Body.PIPE).draw("pipe");
        pose.popPose();
    }

    private void draw(String id) {
        draw(ROUTES.get(id));
    }

    private void draw(Trace[] strands) {
        if (strands==null) return;
        for (var trace:strands) {
            float seed=offset+index++*.381966f;
            ribbon(trace,seed,false);
            if (detail>0 && body!=Body.PIPE) ribbon(trace,seed,true);
        }
    }

    private void ribbon(Trace trace,float seed,boolean branch) {
        var path=trace.path;
        float width=trace.width,length=path[path.length-1];
        int stride=body==Body.PIPE || detail==0?20:10;
        float phase=Mth.TWO_PI*(seed-time*2);
        float ripple=Mth.TWO_PI*(seed*1.73f-time*3);
        float shift=seed*(branch?1.27f:.83f)-time*(branch?2:3);
        float scale=(branch?.52f*detail:1)*brightness;
        float prevX=0,prevY=0,prevZ=0,prevI=0,prevJ=0,prevK=0,prevU=0;
        float prevLight=0;
        for (int i=0;i<path.length;i+=stride) {
            float f=path[i+9]/length;
            float wave=Mth.sin(phase+Mth.TWO_PI*1.32f*f);
            float twist=Mth.sin(ripple+Mth.TWO_PI*2.14f*f);
            float arch=Mth.sin(Mth.PI*f);
            // 主束伏在壳面，副束绕主束穿行，只有末端一小段离开机壳。
            float end=Math.max(0,(f-.69f)/.31f);
            float curl=branch?Mth.cos(phase+Mth.TWO_PI*1.32f*f):0;
            float lift=.31f+width*(.085f+.065f*twist+.08f*arch+end*end*(branch?1.2f:.52f)
                    +(branch?.12f+.21f*curl:0));
            float bend=width*(.13f*wave+.07f*twist+(branch?.37f*wave:0));
            float x=path[i]+path[i+3]*lift+path[i+6]*bend;
            float y=path[i+1]+path[i+7]*bend;
            float z=path[i+2]+path[i+5]*lift+path[i+8]*bend;
            float roll=branch?1.09f-.7f*wave+.24f*twist:.49f*wave+.28f*twist;
            float radius=width*(branch?.71f:1)*(.52f+.55f*arch+.1f*wave);
            float lateral=Mth.cos(roll)*radius,normal=Mth.sin(roll)*radius;
            float dx=path[i+3]*normal+path[i+6]*lateral;
            float dy=path[i+7]*lateral;
            float dz=path[i+5]*normal+path[i+8]*lateral;
            float a=x-dx,b=y-dy,c=z-dz,d=x+dx,e=y+dy,g=z+dz;
            float tex=shift+path[i+9]*(branch?.021f:.026f);
            float light=scale*Math.min(1,f*(branch?4:7))*(1-f*f*f)*(.91f+.09f*twist);
            if (i>0) {
                if (!branch && detail>0)
                    segment(prevX,prevY,prevZ,prevI,prevJ,prevK,prevU,prevLight,
                            a,b,c,d,e,g,tex,light,0,detail);
                if (branch || detail<1)
                    segment(prevX,prevY,prevZ,prevI,prevJ,prevK,prevU,prevLight,
                            a,b,c,d,e,g,tex,light,.5f,branch?1:1-detail);
            }
            prevX=a;prevY=b;prevZ=c;
            prevI=d;prevJ=e;prevK=g;
            prevU=tex;prevLight=light;
        }
    }


    private void segment(float x,float y,float z,float i,float j,float k,float u,float light,
                         float a,float b,float c,float d,float e,float g,float next,float nextLight,float v,float factor) {
        int start=0xff000000|Math.round(light*factor*255)*0x010101;
        int end=0xff000000|Math.round(nextLight*factor*255)*0x010101;
        out.addVertex(pose,x,y,z).setUv(u,v).setColor(start);
        out.addVertex(pose,i,j,k).setUv(u,v+.5f).setColor(start);
        out.addVertex(pose,d,e,g).setUv(next,v+.5f).setColor(end);
        out.addVertex(pose,a,b,c).setUv(next,v).setColor(end);
    }
}
