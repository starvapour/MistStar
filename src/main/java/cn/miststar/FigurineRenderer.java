package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

final class FigurineRenderer implements BlockEntityRenderer<Figurines.Display> {
    private record Art(ResourceLocation icon,ResourceLocation shadow,ResourceLocation sheet,ResourceLocation texture,ResourceLocation sprite) {
        Art(String key) {
            this(path("item/figurine_"+key),path("figurines_silhouette/"+key),
                    path("figurines_album/"+key),path("figurines/"+key),ResourceLocation.parse("miststar:item/figurine_"+key));
        }
        static ResourceLocation path(String key) { return ResourceLocation.parse("miststar:textures/"+key+".png"); }
    }
    private static final Art[] ART=Figurines.KEYS.stream().map(Art::new).toArray(Art[]::new);
    private static final Map<ResourceLocation,CompletableFuture<Void>> sheets=new LinkedHashMap<>(96,.75f,true);
    private static final class AlbumClocks {
        static final Clock[] all=new Clock[ART.length];
        static {
            try(var in=new DataInputStream(new BufferedInputStream(FigurineRenderer.class.getResourceAsStream(
                    "/assets/miststar/figurines/clocks.dat")))) {
                for(int i=0;i<all.length;i++)all[i]=new Clock(in);
            } catch(IOException e) { throw new UncheckedIOException(e); }
        }
    }
    private static final Map<Integer,Mesh> cache=new LinkedHashMap<>(32,.75f,true);
    private static int cost;

    // 图鉴只读取索引中的时间表和可见格的小图，不构造三维网格
    static void silhouette(GuiGraphics g,int index,int x,int y,int size) {
        g.blit(ART[index].shadow,x-size/2,y-size/2,size,size,0,0,64,64,64,64);
    }
    static void album(GuiGraphics g,int index,int x,int y,int size,boolean animated) {
        var art=ART[index];
        var minecraft=Minecraft.getInstance();
        // 先显示原版物品图集已有的首帧，仅异步解码当前可见的动态格
        if (!animated || !ready(art.sheet)) {
            var sprite=minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(art.sprite);
            g.blit(x-size/2,y-size/2,0,size,size,sprite);
            return;
        }
        var clock=AlbumClocks.all[index];
        int f=clock.frame[clock.interval(Util.getMillis())];
        g.blit(art.sheet,x-size/2,y-size/2,size,size,(f%4)*64,(f/4)*64,64,64,256,256);
    }
    private static boolean ready(ResourceLocation sheet) {
        var textures=Minecraft.getInstance().getTextureManager();
        var task=sheets.computeIfAbsent(sheet,key->textures.preload(key,Util.backgroundExecutor()));
        // 最多缓存两页已加载的动画，正在上传的纹理留到下一帧清理
        if (sheets.size()>96) {
            var it=sheets.entrySet().iterator();
            while(sheets.size()>96 && it.hasNext()) {
                var e=it.next();
                if(!e.getValue().isDone() || e.getKey().equals(sheet))continue;
                textures.release(e.getKey());
                it.remove();
            }
        }
        return task.isDone() && !task.isCompletedExceptionally();
    }
    static final IClientItemExtensions EXTENSIONS=new IClientItemExtensions() {
        private BlockEntityWithoutLevelRenderer renderer;
        @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if(renderer==null)renderer=new InHand();
            return renderer;
        }
    };
    private static class InHand extends BlockEntityWithoutLevelRenderer {
        InHand() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());
        }
        @Override public void renderByItem(ItemStack item,ItemDisplayContext context,PoseStack pose,
                                           MultiBufferSource buffers,int light,int overlay) {
            int index=Figurines.index(item.getItem());
            if(context==ItemDisplayContext.GUI || context==ItemDisplayContext.GROUND) {
                var draw=buffers.getBuffer(RenderType.entityTranslucent(ART[index].icon));
                var transform=pose.last();
                for(int i=0;i<4;i++) {
                    int u=i==1||i==2?1:0,v=i<2?1:0;
                    draw.addVertex(transform,u,1-v,.5f).setColor(-1).setUv(u,v)
                            .setOverlay(overlay).setLight(light).setNormal(transform,0,0,1);
                }
                return;
            }
            pose.pushPose();
            pose.translate(.5,.37,.5);
            if(context.firstPerson())pose.scale(1.95f,1.95f,1.95f);
            else if(context==ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context==ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
                pose.scale(1.6f,1.6f,1.6f);
            renderMesh(index,pose,buffers,light,overlay,false);
            pose.popPose();
        }
    }

    @Override public int getViewDistance() { return 32; }
    @Override public void render(Figurines.Display display,float partial,PoseStack pose,
                                 MultiBufferSource buffers,int light,int overlay) {
        var state=display.getBlockState();
        if(!(state.getBlock() instanceof Figurines.Plinth block))return;
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(180-state.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot()));
        // 以底座金边宽度为一格，物种和支架保持等比
        float scale=65536f/13632;
        pose.scale(scale,scale,scale);
        renderMesh(block.index,pose,buffers,light,overlay,true);
        pose.popPose();
    }

    private static DataInputStream open(int id) {
        return new DataInputStream(new BufferedInputStream(FigurineRenderer.class.getResourceAsStream(
            "/assets/miststar/figurines/"+Figurines.KEYS.get(id)+".bin")));
    }
    private static final class Clock {
        final int[] frame;
        final float[] time;
        final int period;
        Clock(DataInputStream in) throws IOException {
            period=Math.round(in.readFloat()*1000);
            int n=in.readInt();
            frame=new int[n];
            time=new float[n];
            for(int i=0;i<n;i++) {
                time[i]=in.readFloat()*1000;
                frame[i]=in.readUnsignedByte();
            }
        }
        int interval(long now) {
            long t=now%period;
            int i=0;
            while(i<time.length-2 && t>=time[i+1])i++;
            return i;
        }
    }

    // 一份首姿供静态和动态共用。静态客户端读完首姿即关闭流
    private static final class Mesh {
        final int count;
        final Clock clock;
        final float[] base,uv,xyz,normal;
        final int[] moving;
        final short[] poses;
        long last=-1;
        int plinth=-1;
        Mesh(int id,boolean animated) throws IOException {
            try(var in=open(id)) {
                count=in.readInt();
                int n=in.readInt();
                clock=new Clock(in);
                base=new float[count*12];
                uv=new float[count*8];
                normal=new float[count*3];
                for(int i=0;i<count*4;i++) {
                    for(int j=0;j<3;j++)base[i*3+j]=in.readShort()/65536f;
                    if(plinth<0 && base[i*3+1]==0)plinth=i/4*4;
                    uv[2*i]=in.readUnsignedShort()/65535f;
                    uv[2*i+1]=in.readUnsignedShort()/65535f;
                }
                xyz=animated?base.clone():base;
                for(int f=0;f<count;f++)normal(f);
                moving=new int[animated?n:0];
                poses=new short[moving.length*180];
                for(int i=0;i<moving.length;i++) {
                    moving[i]=in.readInt();
                    for(int s=i*180;s<(i+1)*180;s++)poses[s]=in.readShort();
                }
            }
        }
        int bytes() { return count*(xyz==base?92:140)+moving.length*364; }

        // 末角可重复，统一用前三个角计算平面法向
        private void normal(int f) {
            int i=f*12;
            float ax=xyz[i+3]-xyz[i],ay=xyz[i+4]-xyz[i+1],az=xyz[i+5]-xyz[i+2];
            float bx=xyz[i+6]-xyz[i],by=xyz[i+7]-xyz[i+1],bz=xyz[i+8]-xyz[i+2];
            float x=ay*bz-az*by,y=az*bx-ax*bz,z=ax*by-ay*bx;
            float len=(float)Math.sqrt(x*x+y*y+z*z);
            if(len==0)return;
            normal[3*f]=x/len;
            normal[3*f+1]=y/len;
            normal[3*f+2]=z/len;
        }
        void update(long now) {
            if(last==now)return;
            last=now;
            int t=clock.interval(now);
            float a=(now%clock.period-clock.time[t])/(clock.time[t+1]-clock.time[t]);
            int l=clock.frame[t],r=clock.frame[t+1];
            for(int m=0;m<moving.length;m++) {
                int f=moving[m],start=12*f;
                int left=180*m+12*(l-1),right=180*m+12*(r-1);
                for(int c=0;c<12;c++) {
                    float u=l==0?base[start+c]:poses[left+c]/65536f;
                    float v=r==0?base[start+c]:poses[right+c]/65536f;
                    xyz[start+c]=u+(v-u)*a;
                }
                normal(f);
            }
        }
    }

    // 按字节限制最近用过的模型，同种手持和陈列按同一时刻复用姿势
    private static void renderMesh(int id,PoseStack pose,MultiBufferSource buffers,int light,int overlay,boolean placed) {
        boolean animated=ModelPreferences.animated();
        Mesh mesh=cache.get(id);
        if(mesh==null || animated!=(mesh.xyz!=mesh.base)) {
            if(mesh!=null)cost-=mesh.bytes();
            try { mesh=new Mesh(id,animated); }
            catch(IOException e) { throw new UncheckedIOException(e); }
            cache.put(id,mesh);
            cost+=mesh.bytes();
            var iter=cache.values().iterator();
            while(cost>64*1024*1024 && cache.size()>1) {
                cost-=iter.next().bytes();
                iter.remove();
            }
        }
        if(animated)mesh.update(Util.getMillis()/16*16);
        var draw=buffers.getBuffer(RenderType.entityTranslucent(ART[id].texture));
        var transform=pose.last();
        // stand.py 的 155 个底座面含前方徽记，只有落地时把前后边界对齐格线
        var stand=transform;
        if(placed) {
            pose.pushPose();
            pose.scale(1,1,13632f/11548);
            pose.translate(0,0,203f/65536);
            stand=pose.last();
        }
        for(int v=0;v<mesh.count*4;v++) {
            int n=(v/4)*3;
            var part=placed && v>=mesh.plinth && v<mesh.plinth+155*4?stand:transform;
            draw.addVertex(part,mesh.xyz[3*v],mesh.xyz[3*v+1],mesh.xyz[3*v+2]).setColor(-1)
                .setUv(mesh.uv[2*v],mesh.uv[2*v+1]).setOverlay(overlay).setLight(light)
                .setNormal(part,mesh.normal[n],mesh.normal[n+1],mesh.normal[n+2]);
        }
        if(placed)pose.popPose();
    }
}
