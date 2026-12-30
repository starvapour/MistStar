package cn.miststar;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.nio.ByteOrder;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Vector3f;

// 每次绘制独占一组临时变量，嵌套绘制也不会借用外层物品的法线或顶点
public final class ItemFaceBatch extends VertexConsumerWrapper {
    private static final boolean ENABLED=ByteOrder.nativeOrder()==ByteOrder.LITTLE_ENDIAN
            && DefaultVertexFormat.BLOCK.getVertexSize()==32
            && !ModList.get().isLoaded("sodium") && !ModList.get().isLoaded("embeddium")
            && !ModList.get().isLoaded("iris") && !ModList.get().isLoaded("oculus");
    private final Vector3f position=new Vector3f(),normal=new Vector3f();

    ItemFaceBatch(VertexConsumer out) { super(out); }

    static boolean supported(VertexConsumer out) {
        return ENABLED && out.getClass()==BufferBuilder.class;
    }

    static VertexConsumer forModel(VertexConsumer out) {
        return supported(out)?new ItemFaceBatch(out):out;
    }

    public static VertexConsumer forItem(VertexConsumer out,ItemStack stack) {
        return supported(out) && !stack.isEmpty()
                && BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("miststar")
                ?new ItemFaceBatch(out):out;
    }

    @Override public void putBulkData(PoseStack.Pose pose,BakedQuad quad,float r,float g,float b,float alpha,
                                      int light,int overlay) {
        putBulkData(pose,quad,r,g,b,alpha,light,overlay,false);
    }

    @Override public void putBulkData(PoseStack.Pose pose,BakedQuad quad,float r,float g,float b,float alpha,
                                      int light,int overlay,boolean existingColor) {
        int[] data=quad.getVertices();
        if (data.length!=32) {
            parent.putBulkData(pose,quad,r,g,b,alpha,light,overlay,existingColor);
            return;
        }
        // 只在四点同光、同法线时复用。使用顶点着色的面还需四个烘焙色都相同
        if ((data[7]&0xffffff)!=0 && (!existingColor || equal4(data,3)) && equal4(data,6) && equal4(data,7)) {
            int color=existingColor?tinted(data[3],r,g,b,alpha):plain(r,g,b,alpha);
            int lit=lighting(light,data[6]);
            transformNormal(pose,data[7]&0xffffff);
            for (int i=0;i<32;i+=8) vertex(pose,data,i,color,overlay,lit);
            return;
        }
        // 首点没有内嵌法线时才需要面朝向，否则首点会将其完全覆盖。
        if ((data[7]&0xffffff)==0) {
            var direction=quad.getDirection().getNormal();
            pose.transformNormal(direction.getX(),direction.getY(),direction.getZ(),normal);
        }
        int lastNormal=0;
        int color=existingColor?0:plain(r,g,b,alpha);
        for (int i=0;i<32;i+=8) {
            if (existingColor) color=tinted(data[i+3],r,g,b,alpha);
            // 缺失法线时沿用当前法线
            int packed=data[i+7]&0xffffff;
            if (packed!=0 && packed!=lastNormal) {
                lastNormal=packed;
                transformNormal(pose,packed);
            }
            vertex(pose,data,i,color,overlay,lighting(light,data[i+6]));
        }
    }

    private static boolean equal4(int[] data,int k) {
        int first=data[k];
        return first==data[k+8] && first==data[k+16] && first==data[k+24];
    }

    private static int plain(float r,float g,float b,float alpha) {
        return FastColor.ARGB32.color((int)(alpha*255),(int)(r*255),(int)(g*255),(int)(b*255));
    }

    private static int tinted(int tint,float r,float g,float b,float alpha) {
        return FastColor.ARGB32.color((int)(alpha*(tint>>>24)/255f*255f),
                (int)((tint&255)*r),(int)(((tint>>>8)&255)*g),(int)(((tint>>>16)&255)*b));
    }

    // 与 NeoForge 一致，两个光照分量独立取最大值
    private static int lighting(int light,int uv2) {
        return Math.max(light&65535,uv2&65535) | Math.max(light>>>16,uv2>>>16)<<16;
    }

    private void transformNormal(PoseStack.Pose pose,int packed) {
        normal.set((byte)packed/127f,(byte)(packed>>>8)/127f,(byte)(packed>>>16)/127f).mul(pose.normal());
    }

    // 1.21.1 BLOCK 小端布局。直接读取原始数据，省去每个顶点复制 32 字节的开销
    private void vertex(PoseStack.Pose pose,int[] data,int i,int color,int overlay,int lit) {
        pose.pose().transformPosition(Float.intBitsToFloat(data[i]),Float.intBitsToFloat(data[i+1]),
                Float.intBitsToFloat(data[i+2]),position);
        parent.addVertex(position.x,position.y,position.z,color,
                Float.intBitsToFloat(data[i+4]),Float.intBitsToFloat(data[i+5]),
                overlay,lit,normal.x,normal.y,normal.z);
    }
}
