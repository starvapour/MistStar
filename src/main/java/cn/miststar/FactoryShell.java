package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Quaternionf;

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

    private static final Quaternionf[] FLANGES={Axis.YP.rotationDegrees(0),Axis.YP.rotationDegrees(90),
            Axis.YP.rotationDegrees(180),Axis.YP.rotationDegrees(270),Axis.XP.rotationDegrees(90),Axis.XP.rotationDegrees(-90)};

    // 正面保留控制器与料道，外接口只画在装配图选定的实心面。空白面不提交任何顶点。
    static void ports(Factories.Anchor anchor,Factories.Head head,Factories.Plan plan,BlockEntity core,Direction front,
                      PoseStack pose,MultiBufferSource buffers,int light,int overlay,boolean compact) {
        var binding=anchor.ports;
        if (binding==null || binding.core()!=core || binding.plan()!=plan || binding.front()!=front)
            binding=FactoryPorts.refresh(anchor);
        if (binding==null) return;
        var routes=binding.routes();
        int dx=front.getStepX(),dz=front.getStepZ();
        for (int i=0;i<routes.count();i++) {
            int channels=MachinePortRenderer.channels(core,routes.mode(i));
            if (channels==0) continue;
            var face=routes.face(i);
            var side=face.direction(front);
            pose.pushPose();
            // 渲染原点是专件，图纸原点是它左侧的核心。
            int x=face.x()-1,z=face.z();
            pose.translate(dz*x-dx*z,face.y(),-dx*x-dz*z);
            port(pose,buffers,side,channels,head.tier,plan.power(),light,overlay,compact);
            pose.popPose();
        }
    }

    // 调用方在独立姿态中平移到接口方块的原点，所有多方块设备共用端盖与简化贴片
    static void port(PoseStack pose,MultiBufferSource buffers,Direction side,int channels,int tier,boolean power,
                     int light,int overlay,boolean compact) {
        if (compact) {
            CompactDraw.port(pose,buffers,side,channels,light,overlay);
            return;
        }
        pose.translate(.5,.5,.5);
        if (side.getAxis().isVertical()) pose.mulPose(Axis.XP.rotationDegrees(side==Direction.UP?-90:90));
        else pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
        pose.scale(1/32f,1/32f,1/32f);
        var out=buffers.getBuffer(Sheets.solidBlockSheet());
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var metal=atlas.apply(STEEL);
        int[] palette=MATERIALS[tier];
        // 压入底盘的承座与外壳接触，金属边和密封环分层，彩环及插芯使用管道原图集
        // 电站后角饰板最深处退入 9 个模型单位，内衬覆盖整个接触面
        float depth=side==Direction.UP?1:!power?2:side==Direction.DOWN?4:9.25f;
        if (depth>1) {
            flange(pose,out,atlas.apply(LINING),0xffffff,light,overlay,-11,-10,16-depth,11,10,15.65f);
            flange(pose,out,metal,palette[tier==5?6:2],light,overlay,-10,-10,15.65f,10,10,15.9f);
        }
        flange(pose,out,metal,palette[3],light,overlay,-9,-9,depth==1?15:15.9f,9,9,16.01f);
        strip(pose.last(),out,light,overlay,channels);
    }

    private static void flange(PoseStack pose,VertexConsumer out,TextureAtlasSprite sprite,int color,int light,int overlay,
                               float x,float y,float z,float X,float Y,float Z) {
        for (int side=0;side<6;side++) {
            pose.pushPose();
            pose.translate((x+X)*.5f,(y+Y)*.5f,(z+Z)*.5f);
            if (side!=0) pose.mulPose(FLANGES[side]);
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

    private static void strip(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int channels) {
        int count=Integer.bitCount(channels),part=0;
        for (int bits=channels;bits!=0;bits&=bits-1) {
            int a=16*part/count,b=16*(++part)/count;
            if (a<b) segment(pose,out,light,overlay,Integer.numberOfTrailingZeros(bits),a,0,b,16);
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
