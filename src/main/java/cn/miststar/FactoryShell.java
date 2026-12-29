package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.entity.BlockEntity;

// 共用像素明度图。胶垫、内衬、支架、轴承、盖板、管路、铆头和冷却带分开着色
final class FactoryShell {
    private FactoryShell() {}
    private static final ResourceLocation STEEL=ResourceLocation.withDefaultNamespace("block/iron_block");
    private static final ResourceLocation LINING=ResourceLocation.withDefaultNamespace("block/polished_blackstone");

    private static final int[][] MATERIALS={
            {0x593425,0x724126,0xbd7640,0xeab270,0xffdea1,0x9e5427,0xffcb68,0xc6a273},
            {0x383644,0x625b62,0x97949e,0xb7b2b5,0xe5deca,0x877a75,0xcac1ab,0x9d9ba8},
            {0x24232c,0x474758,0x9293a1,0xc0bfc6,0xe6e3d8,0xd38351,0xffcd71,0x82bfd7},
            {0x162943,0x243d68,0x407db1,0xc2d5e2,0xf0f9ff,0xcc7948,0xffc961,0x40ceff},
            {0x0d1b37,0x224071,0xa1bddf,0xbce7ff,0xe2faff,0x4b8cd5,0xb1f4ff,0x2cdaff},
            {0x0e132e,0x23183e,0x49437b,0xc3cde7,0xfcf9ff,0xa7754c,0xffdb7c,0x70cfff}
    };

    static int tint(int tier,int material,int sample) {
        if (material==6) return sample<0?0x374458:sample;
        return material>=10 && material<18 && tier>=0 && tier<MATERIALS.length
                ?MATERIALS[tier][material-10]:0xffffff;
    }

    // 核心上下接口留在原位。右面与背面的管路随整机引到专件，边框给工件和转轮留出观察窗
    static void ports(Factories.Head head,BlockEntity core,Direction face,PoseStack pose,VertexConsumer out,
                      int light,int overlay) {
        for (int i=0;i<5;i++) {
            if (i==2) continue;
            int channels=MachinePortRenderer.mask(core,i);
            if (channels==0) continue;
            var side=i<2?MachinePorts.side(face,i):FactoryPorts.outside(head,face,i);
            pose.pushPose();
            pose.translate(.5,.5,.5);
            if (i<2) pose.translate(face.getClockWise().getStepX(),0,face.getClockWise().getStepZ());
            if (side==Direction.UP || side==Direction.DOWN)
                pose.mulPose(Axis.XP.rotationDegrees(side==Direction.UP?-90:90));
            else pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
            pose.scale(1/32f,1/32f,1/32f);
            var frame=pose.last();
            var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            var metal=atlas.apply(STEEL);
            var dark=atlas.apply(LINING);
            int color=MATERIALS[head.tier][3];
            if (i==3 && side==face) {
                // 专件正面保留投料口和叶轮。仅在窗沿设支撑，不让中段挡住工件
                flange(pose,out,metal,color,light,overlay,-11,-10,15,11,-8,16.01f);
                flange(pose,out,metal,color,light,overlay,-11,8,15,11,10,16.01f);
                flange(pose,out,dark,0xffffff,light,overlay,-11,-8,15,-8,8,16.01f);
                flange(pose,out,dark,0xffffff,light,overlay,8,-8,15,11,8,16.01f);
                strip(frame,out,light,overlay,channels,0,0,16,2);
                strip(frame,out,light,overlay,channels,0,14,16,16);
                strip(frame,out,light,overlay,channels,0,2,2,14);
                strip(frame,out,light,overlay,channels,14,2,16,14);
            } else {
                if (i==4 && side==Direction.UP && !head.plan.power()) {
                    // 跨过上方开孔连接到右侧立柱。转子最高到 30.5，盖板底面为 31
                    flange(pose,out,dark,0xffffff,light,overlay,12,-8,8,15,8,15);
                    flange(pose,out,metal,color,light,overlay,-9,-9,15,15,9,16.01f);
                } else {
                    flange(pose,out,metal,color,light,overlay,-9,-9,i<2?14:10,9,9,16.01f);
                }
                strip(frame,out,light,overlay,channels,0,0,16,16);
            }
            pose.popPose();
        }
    }

    private static void flange(PoseStack pose,VertexConsumer out,TextureAtlasSprite sprite,int color,int light,int overlay,
                               float x,float y,float z,float X,float Y,float Z) {
        for (int side=0;side<6;side++) {
            pose.pushPose();
            pose.translate((x+X)*.5f,(y+Y)*.5f,(z+Z)*.5f);
            if (side<4) pose.mulPose(Axis.YP.rotationDegrees(90*side));
            else pose.mulPose(Axis.XP.rotationDegrees(side==4?90:-90));
            float a=(side==1 || side==3?Z-z:X-x)*.5f;
            float b=(side>=4?Z-z:Y-y)*.5f;
            float c=(side>=4?Y-y:side==1 || side==3?X-x:Z-z)*.5f;
            var p=pose.last();
            int rgb=0xff000000|color;
            out.addVertex(p,-a,-b,c).setColor(rgb).setUv(sprite.getU0(),sprite.getV1()).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
            out.addVertex(p,a,-b,c).setColor(rgb).setUv(sprite.getU1(),sprite.getV1()).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
            out.addVertex(p,a,b,c).setColor(rgb).setUv(sprite.getU1(),sprite.getV0()).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
            out.addVertex(p,-a,b,c).setColor(rgb).setUv(sprite.getU0(),sprite.getV0()).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
            pose.popPose();
        }
    }

    private static void strip(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int channels,
                              int x,int y,int X,int Y) {
        int count=Integer.bitCount(channels),part=0;
        for (int bits=channels;bits!=0;bits&=bits-1) {
            int a=Math.max(x,16*part/count),b=Math.min(X,16*(++part)/count);
            if (a<b) segment(pose,out,light,overlay,Integer.numberOfTrailingZeros(bits),a,y,b,Y);
        }
    }

    private static void segment(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int style,
                                int x,int y,int X,int Y) {
        var sprite=ConduitFittings.atlas();
        int u=style*16,v=48;
        float left=sprite.getU((u+x+.05f)/128),right=sprite.getU((u+X-.05f)/128);
        float top=sprite.getV((v+y+.05f)/128),bottom=sprite.getV((v+Y-.05f)/128);
        point(pose,out,x-8,8-Y,left,bottom,light,overlay);
        point(pose,out,X-8,8-Y,right,bottom,light,overlay);
        point(pose,out,X-8,8-y,right,top,light,overlay);
        point(pose,out,x-8,8-y,left,top,light,overlay);
    }

    private static void point(PoseStack.Pose pose,VertexConsumer out,float x,float y,float u,float v,int light,int overlay) {
        out.addVertex(pose,x,y,16.025f).setColor(-1).setUv(u,v).setOverlay(overlay)
                .setLight(light).setNormal(pose,0,0,1);
    }
}
