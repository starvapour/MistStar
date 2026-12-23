package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

final class StarBookRenderer extends BlockEntityWithoutLevelRenderer {
    private static final RenderType BINDING = RenderType.entityCutoutNoCull(Cocoon.id("textures/entity/star_awareness.png"));
    static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        private StarBookRenderer renderer;

        @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) renderer = new StarBookRenderer();
            return renderer;
        }

        @Override public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm,
                ItemStack stack, float partial, float equip, float swing) {
            float side = arm == HumanoidArm.RIGHT ? 1 : -1;
            float open = opening(time(stack, partial));
            float strike = Mth.sin(Mth.sqrt(swing) * Mth.PI);
            // 让书的下缘伸出第一人称取景范围，翻转前封时用后封保持支点
            pose.translate(side * (.467f * (1-open) - .08f * strike), -.336f - .45f * equip, -.69f);
            pose.mulPose(Axis.YP.rotation(side * (.19f - .38f * strike) * (1-open)));
            pose.mulPose(Axis.ZP.rotation(-side * .22f * (1-open)));
            pose.scale(.56f, .56f, .56f);
            return true;
        }
    };

    private StarBookRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    private static float time(ItemStack stack, float partial) {
        var level = Minecraft.getInstance().level;
        int age = level == null ? -1 : StarBook.elapsed(stack, level.getGameTime());
        return age < 0 ? 0 : age + partial;
    }

    static float ramp(float t, float start, float end) {
        float f = Mth.clamp((t-start)/(end-start), 0, 1);
        return f*f*(3-2*f);
    }

    private static float opening(float t) {
        return ramp(t, 0, 13) * (1-ramp(t, 87, StarBook.DURATION));
    }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        boolean hand = context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        float t = hand ? time(stack, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) : 0;
        float open = opening(t);
        pose.pushPose();
        pose.translate(.5, .5, .5);
        pose.scale(1/16f, 1/16f, 1/16f);
        pose.translate(-3.8f * (1-open), 0, 0);
        pose.pushPose();
        if (hand) pose.mulPose(Axis.XP.rotationDegrees(context.firstPerson() ? -14 - 32*open : -12 - 42*open));
        int glow = Math.round(12 * ramp(t, 15, 34) * (1-ramp(t, 71, 87)));
        if (glow > LightTexture.block(light)) light = LightTexture.pack(glow, LightTexture.sky(light));
        var book = new Binding(pose, buffers.getBuffer(BINDING), light, overlay);
        book.draw(t, open);
        pose.popPose();
        if (t > 15 && t < 87) BookAurora.draw(pose, buffers, t, context.firstPerson());
        pose.popPose();
    }

    // 中缝为原点，+Z 朝向读者。前封和左半叠纸一起转动，独页绕同一根书脊翻过
    private record Binding(PoseStack pose, VertexConsumer out, int light, int overlay) {
        void draw(float t, float open) {
            float angle = 172 * open;
            spine(angle * .5f * Mth.DEG_TO_RAD);
            box(0, -5.6f, -1.04f, 8, 5.6f, -.71f, LINING, BACK, EDGE, EDGE);
            box(.18f, -5.2f, -.71f, 7.58f, 5.2f, -.025f, TEXT, TEXT, LEAVES, ENDS);
            box(1.16f, -6.22f, -.40f, 1.82f, -5.16f, -.30f, RIBBON, RIBBON, RIBBON, RIBBON);

            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-angle));
            box(0, -5.6f, .71f, 8, 5.6f, 1.04f, FRONT, LINING, EDGE, EDGE);
            box(.18f, -5.2f, .025f, 7.58f, 5.2f, .71f, CHART, CHART, LEAVES, ENDS);
            pose.popPose();

            // 每张纸从右页起落至左页，最后一页落稳后才释放整幅星海
            for (int i=0; i<14; i++) {
                float progress = ramp(t, 7+i*1.5f, 15+i*1.5f);
                if (progress <= 0 || progress >= 1) continue;
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(-angle*progress));
                face(.20f, -5.16f, 0, 7.54f, -5.16f, 0, 0, 10.32f, 0, 0, 0, 1, i%3==0 ? CHART : TEXT);
                pose.popPose();
            }
        }

        // 沿两封夹角的平分线转动外脊，展开时退到封皮背后
        private void spine(float halfAngle) {
            float sin = Mth.sin(halfAngle), cos = Mth.cos(halfAngle);
            float span = .99f*cos + .18f*sin;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(-halfAngle));
            box(-.46f-.60f*sin, -5.6f, -span, .24f-.94f*sin, 5.6f, span, SPINE, SPINE, SPINE, EDGE);

            // 把两侧纸叠的内缘投到书脊坐标，向内折出同色的浅凹槽
            float x = .18f*cos - .025f*sin, z = .18f*sin + .025f*cos;
            face(x,-5.2f,z, -.13f,-5.2f,0, 0,10.4f,0, 1,0,0, FOLD_LEFT);
            face(-.13f,-5.2f,0, x,-5.2f,-z, 0,10.4f,0, 1,0,0, FOLD_RIGHT);
            pose.popPose();
        }

        private void box(float x, float y, float z, float X, float Y, float Z, Patch front, Patch back, Patch side, Patch end) {
            face(x,y,Z, X,y,Z, 0,Y-y,0, 0,0,1, front);
            face(X,y,z, x,y,z, 0,Y-y,0, 0,0,-1, back);
            face(X,y,Z, X,y,z, 0,Y-y,0, 1,0,0, side);
            face(x,y,z, x,y,Z, 0,Y-y,0, -1,0,0, side);
            face(x,Y,Z, X,Y,Z, 0,0,z-Z, 0,1,0, end);
            face(x,y,z, X,y,z, 0,0,Z-z, 0,-1,0, end);
        }

        private void face(float x, float y, float z, float X, float Y, float Z, float dx, float dy, float dz,
                int nx, int ny, int nz, Patch uv) {
            point(x,y,z,uv.u,uv.v+uv.h,nx,ny,nz);
            point(X,Y,Z,uv.u+uv.w,uv.v+uv.h,nx,ny,nz);
            point(X+dx,Y+dy,Z+dz,uv.u+uv.w,uv.v,nx,ny,nz);
            point(x+dx,y+dy,z+dz,uv.u,uv.v,nx,ny,nz);
        }

        private void point(float x, float y, float z, int u, int v, int nx, int ny, int nz) {
            out.addVertex(pose.last(), x, y, z).setColor(-1).setUv(u/128f, v/128f)
                    .setOverlay(overlay).setLight(light).setNormal(pose.last(), nx, ny, nz);
        }
    }

    private record Patch(int u, int v, int w, int h) {}
    private static final Patch FRONT = new Patch(0,0,40,56), BACK = new Patch(40,0,40,56),
            SPINE = new Patch(80,0,10,56), EDGE = new Patch(90,0,10,56), RIBBON = new Patch(100,0,8,56),
            LINING = new Patch(84,56,40,56), CHART = new Patch(0,56,36,52), TEXT = new Patch(36,56,36,52),
            FOLD_LEFT = new Patch(34,56,2,52), FOLD_RIGHT = new Patch(0,56,2,52),
            LEAVES = new Patch(72,56,12,52), ENDS = new Patch(0,108,56,12);
}
