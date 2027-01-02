package cn.miststar;

import cn.miststar.client.model.npc.NpcMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.EnumSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.Boat;
import org.joml.Vector3f;

/** 渔具随掌心走，钓线和浮漂只在客户端绘制，避免生成能钩住玩家的额外实体。 */
final class SeaAnglerLook extends RenderLayer<LanxingNpc, LanxingNpcRenderer.Body> {
    private static final RenderType CLOTH = RenderType.entityCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/block/white_wool.png"));
    private static final ModelPart.Cube BOX = new ModelPart.Cube(0,0,-2,-2,-2,4,4,4,0,0,0,false,16,16,
            EnumSet.allOf(Direction.class));
    private final NpcMotion rig;
    private final boolean small, crest;
    private final ModelPart root, body, head, arm, elbow, hand, other, prop, left, right, leftKnee, rightKnee;
    private boolean active;
    private float reel;

    SeaAnglerLook(LanxingNpcRenderer renderer, NpcMotion rig, NpcRole role) {
        super(renderer);
        this.rig = rig;
        small = role == NpcRole.XINYU_VOYAGER;
        crest = role == NpcRole.HENGGUANG_TRAVELER;
        root = rig.bone("root");
        body = rig.bone("body");
        head = rig.bone("head");
        arm = rig.bone("right_arm");
        elbow = rig.bone(small ? "right_sleeve" : crest ? "right_forearm" : "right_elbow");
        hand = rig.bone("right_hand");
        other = rig.bone("left_arm");
        prop = small ? rig.bone("travel_bough") : null;
        left = rig.bone("left_leg");
        right = rig.bone("right_leg");
        leftKnee = rig.bone(crest ? "left_shin" : "left_calf");
        rightKnee = rig.bone(crest ? "right_shin" : "right_calf");
    }

    // 渔民与普通居民轮流使用同一副骨架。
    void reset() {
        if (!active) return;
        active = false;
        if (prop != null) prop.visible = true;
        if (!small && !crest) {
            rig.bone("robe").yScale = 1;
            rig.bone("cloak").yScale = 1;
        }
        root.resetPose();
        left.resetPose();
        right.resetPose();
        leftKnee.resetPose();
        rightKnee.resetPose();
        arm.resetPose();
        other.resetPose();
        elbow.resetPose();
    }

    void pose(LanxingNpc npc, float time) {
        active = true;
        if (prop != null) prop.visible = false;
        if (npc.getVehicle() instanceof Boat || npc.getVehicle() instanceof AscendingCloud) {
            if (!small && !crest) {
                rig.bone("robe").yScale = .45F;
                rig.bone("cloak").yScale = .62F;
            }
            root.y += -left.y - (small ? 3.7F : 5F);
            left.xRot = right.xRot = -1.48F;
            left.yRot = left.x > 0 ? -.19F : .19F;
            right.yRot = -left.yRot;
            leftKnee.xRot = rightKnee.xRot = small ? 1.26F : .82F;
        }
        if (!npc.isAddedToLevel()) {
            // 图鉴站姿与海上垂钓动作分开，手边只挂收起的浮漂。
            arm.setRotation(-.37F + .035F*Mth.sin(time*.08F),0,0);
            elbow.setRotation(-.72F,0,0);
            return;
        }
        if (!SeaAngler.fishing(npc)) return;
        // 间歇收线、提竿再甩出，各船错开节奏。
        float cycle = time % 236F;
        reel = cycle > 192F ? Mth.sin(Mth.PI * (cycle - 192F) / 44F) : 0;
        reel *= reel;
        arm.setRotation(-.77F - .48F*reel + .04F*Mth.sin(time*.11F),0,0);
        elbow.setRotation(-.62F - .21F*reel,0,0);
        other.setRotation(-.55F - .64F*reel,0,(crest ? -1 : 1)*(.18F + .49F*reel));
        head.xRot += .12F - .16F*reel;
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, LanxingNpc npc,
                                 float stride, float speed, float partial, float age, float yaw, float pitch) {
        if (npc.isInvisible() || !SeaAngler.is(npc)) return;
        var out = buffers.getBuffer(CLOTH);
        var draw = new Draw(pose,out,light);
        pose.pushPose();
        rig.root().translateAndRotate(pose);
        root.translateAndRotate(pose);
        body.translateAndRotate(pose);
        if (!small) rig.bone("neck").translateAndRotate(pose);
        head.translateAndRotate(pose);
        draw.hat(small,crest);
        pose.popPose();
        boolean preview = !npc.isAddedToLevel();
        if (!preview && !SeaAngler.fishing(npc)) return;

        // 求模型坐标内的握点，竿梢不会随手腕的闲置旋转脱离钓线。
        var grip = new PoseStack();
        rig.root().translateAndRotate(grip);
        root.translateAndRotate(grip);
        body.translateAndRotate(grip);
        arm.translateAndRotate(grip);
        elbow.translateAndRotate(grip);
        hand.translateAndRotate(grip);
        var at = grip.last().pose().transformPosition(0,(small ? .55F : .95F)/16F,0,new Vector3f()).mul(16);
        float time = age + (npc.getId() & 127);
        float angle = (preview ? .84F : .35F + reel*.77F) + .018F*Mth.sin(.13F*time);
        float length = small ? 19 : 24;
        if (preview) length *= .66F;
        pose.pushPose();
        pose.translate(at.x/16,at.y/16,at.z/16);
        pose.mulPose(Axis.XN.rotation(angle));
        draw.rod(length,crest ? 0x459fbc : small ? 0xe17737 : 0x639b47);
        pose.popPose();
        at.add(0,-length*Mth.sin(angle),-length*Mth.cos(angle));
        if (preview) {
            draw.line(at,new Vector3f(at.x+.45F*Mth.sin(.09F*time),at.y+6,at.z-.45F));
            return;
        }
        float surface = 24F + .38F*Mth.sin(time*.18F);
        var boat = npc.getVehicle();
        if (boat != null) surface += (float)(npc.getY()-(boat instanceof AscendingCloud
                ? npc.level().getSeaLevel()-.11 : boat.getY()))*16F;
        var end = new Vector3f(at.x + 1.3F*Mth.sin(time*.03F),surface,-49F)
                .lerp(new Vector3f(at.x,at.y+6,at.z-3),reel);
        draw.line(at,end);
    }

    private record Draw(PoseStack pose, VertexConsumer out, int light) {
        void box(int color,float x,float y,float z,float w,float h,float d) {
            pose.pushPose();
            pose.translate(x/16,y/16,z/16);
            pose.scale(w/4,h/4,d/4);
            BOX.compile(pose.last(),out,light,OverlayTexture.NO_OVERLAY,0xff000000|color);
            pose.popPose();
        }

        void hat(boolean small,boolean crest) {
            if (crest) {
                // 避开恒洸人向后舒展的头冠。
                box(0x254862,0,-4.95F,-2.69F,6.48F,1.27F,1.12F);
                box(0x66cbc7,0,-5.27F,-3.27F,6.3F,.23F,.15F);
                box(0x417692,0,-4.46F,-4.09F,6.76F,.35F,2.17F);
                box(0x9ce3d0,0,-4.39F,-5.31F,5.76F,.28F,.33F);
                for (int s : new int[]{-1,1}) {
                    box(0x254862,s*3,-4.87F,-.14F,.63F,1.11F,4.7F);
                    box(0xd4af5e,s*3.33F,-4.94F,-1.9F,.29F,.72F,.83F);
                }
            } else if (small) {
                box(0x243954,0,-5.12F,0,7.2F,.48F,6.88F);
                box(0xde702e,0,-5.6F,.17F,6.44F,.54F,6.3F);
                box(0xffab46,0,-6.42F,.18F,5.82F,1.19F,5.74F);
                box(0xffce61,0,-7.23F,.14F,4.16F,.48F,4.3F);
                box(0xffe3b3,0,-5.65F,-3.07F,1.36F,.6F,.36F);
                box(0xc95d2c,0,-4.2F,3.04F,6.2F,1.56F,.63F);
            } else {
                for (int i=0;i<4;i++) {
                    float width=10.5F-i*1.94F;
                    box((i&1)==0 ? 0xe9b761 : 0xf4ce7e,0,-4.96F-i*.64F,0,width,.68F,width);
                }
                box(0x96613c,0,-4.56F,0,10.62F,.24F,10.62F);
                box(0x347254,0,-5.69F,0,8.73F,.44F,8.73F);
                box(0x85b854,3.7F,-6.33F,-2.9F,.54F,1.48F,1.33F);
                box(0x588046,3.7F,-7.12F,-2.51F,.41F,.68F,.66F);
            }
        }

        void rod(float length,int band) {
            box(0x553723,0,0,1,.81F,.84F,6);
            box(0xcca060,0,0,4,.86F,.9F,.63F);
            box(0xb97a40,0,0,-length*.25F,.61F,.61F,length*.5F);
            box(0xf6cc76,0,0,-length*.75F,.36F,.36F,length*.5F);
            for (int i=1;i<=4;i++) {
                float width=i>2 ? .48F : .73F;
                box(band,0,0,-length*i*.25F,width,width,.71F);
                box(0x393c42,0,.43F,-length*i*.25F,.34F,.44F,.21F);
            }
            box(0x2c3642,0,.84F,-2.41F,1.2F,1.66F,1.71F);
            box(0xe8ae4c,0,1.17F,-2.41F,1.57F,1.2F,1.24F);
            box(0x384b57,0,1.17F,-2.41F,2.24F,.38F,.4F);
        }

        void line(Vector3f from,Vector3f to) {
            var previous = new Vector3f(from);
            var current = new Vector3f();
            var delta = new Vector3f();
            for (int i=1;i<=10;i++) {
                float f=i*.1F;
                current.set(from).lerp(to,f).add(0,6*f*(1-f),0);
                delta.set(current).sub(previous);
                float length=delta.length();
                if (length>.001F) {
                    pose.pushPose();
                    pose.translate(previous.x/16,previous.y/16,previous.z/16);
                    pose.mulPose(new org.joml.Quaternionf().rotationTo(0,0,1,delta.x,delta.y,delta.z));
                    box(0x26323a,0,0,length*.5F,.12F,.12F,length+.03F);
                    pose.popPose();
                }
                previous.set(current);
            }
            box(0xff5944,to.x,to.y-.81F,to.z,1.4F,1.04F,1.4F);
            box(0xffefbf,to.x,to.y,to.z,1.48F,.65F,1.48F);
            box(0x33383f,to.x,to.y+.81F,to.z,1.3F,1F,1.3F);
        }
    }
}
