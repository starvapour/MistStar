package cn.miststar;

import cn.miststar.mixin.AlbumUpload;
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
        static final Clock[] all=load();
        private static Clock[] load() {
            try(var in=FigurineMotion.open("clocks.dat")) {
                var clocks=new Clock[ART.length];
                for(int i=0;i<clocks.length;i++)clocks[i]=new Clock(in,false);
                if(in.read()!=-1)throw new IOException("Unexpected album clock data");
                return clocks;
            } catch(IOException e) {
                com.mojang.logging.LogUtils.getLogger().warn("Invalid figurine album clocks, using item icons",e);
                return new Clock[ART.length];
            }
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
        var clock=animated?AlbumClocks.all[index]:null;
        if (clock==null || clock.frame.length==0 || !ready(art.sheet)) {
            var sprite=minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(art.sprite);
            g.blit(x-size/2,y-size/2,0,size,size,sprite);
            return;
        }
        int f=clock.frame[clock.interval(Util.getMillis())];
        g.blit(art.sheet,x-size/2,y-size/2,size,size,(f%4)*64,(f/4)*64,64,64,256,256);
    }
    private static boolean ready(ResourceLocation sheet) {
        var task=sheets.get(sheet);
        if (task==null) {
            var textures=Minecraft.getInstance().getTextureManager();
            // 连同上传中的纹理最多 96 张。全在上传时先画静态图，下一帧再试。
            if (sheets.size()>=96) {
                var it=sheets.entrySet().iterator();
                while (it.hasNext()) {
                    var e=it.next();
                    if(!e.getValue().isDone())continue;
                    // 资源包重载会另开任务。解码完成后仍有一次排队的登记，上传时才清空图像引用。
                    if (textures.getTexture(e.getKey(),null) instanceof AlbumUpload upload) {
                        var image=upload.miststar$pendingImage();
                        if (image!=null && !image.isCompletedExceptionally()) continue;
                    }
                    textures.release(e.getKey());
                    it.remove();
                    break;
                }
                if (sheets.size()>=96) return false;
            }
            task=textures.preload(sheet,Util.backgroundExecutor());
            sheets.put(sheet,task);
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

    static final class Clock {
        final int[] frame;
        final float[] time;
        final int period;
        final float seconds;
        Clock(DataInputStream in,boolean needsInterval) throws IOException {
            seconds=in.readFloat();
            float millis=seconds*1000;
            period=Math.round(millis);
            int n=in.readInt();
            if (n<0 || n>4096 || needsInterval && n<2 || !Float.isFinite(millis)
                    || seconds<0 || millis>=0x1.0p31f || n>=2 && period==0)
                throw new IOException("Invalid figurine timeline");
            frame=new int[n];
            time=new float[n];
            for(int i=0;i<n;i++) {
                time[i]=in.readFloat()*1000;
                frame[i]=in.readUnsignedByte();
                // 时间严格递增。允许停顿、倒放以及多次使用同一帧。
                if(frame[i]>=16 || !Float.isFinite(time[i]) || (i==0?time[i]!=0:time[i]<=time[i-1]))
                    throw new IOException("Invalid figurine keyframe");
            }
            if(n>=2 && time[n-1]<period-1)throw new IOException("Incomplete figurine timeline");
        }
        int interval(long now) {
            if (time.length<2) return 0;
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
        final char[] refs;
        final float[] points;
        long last=-1;
        int plinth=-1;
        Mesh(DataInputStream in,boolean animated) throws IOException {
            count=in.readInt();
            int header=in.readInt();
            int n=FigurineMotion.check(count,header,animated);
            clock=new Clock(in,n>0);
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
            var motion=FigurineMotion.read(in,header,base,animated);
            if(animated && in.read()!=-1)throw new IOException("Unexpected figurine motion data");
            moving=motion.moving();
            poses=motion.poses();
            refs=motion.refs();
            points=refs==null?null:new float[poses.length/16];
        }
        int bytes() {
            return count*(xyz==base?92:140)+moving.length*4+poses.length*2
                    +(refs==null?0:refs.length*2+points.length*4);
        }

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
            if(moving.length==0 || last==now)return;
            last=now;
            int t=clock.interval(now);
            float a=(now%clock.period-clock.time[t])/(clock.time[t+1]-clock.time[t]);
            int l=clock.frame[t],r=clock.frame[t+1];
            if (refs!=null) {
                // 先插值共享角点，恢复各面原有顺序后再按面计算法线。
                int left=points.length*l,right=points.length*r;
                for (int i=0;i<points.length;i++) {
                    float u=poses[left+i]/65536f,v=poses[right+i]/65536f;
                    points[i]=u+(v-u)*a;
                }
                for (int m=0;m<moving.length;m++) {
                    int f=moving[m],start=12*f;
                    for (int j=0;j<4;j++) {
                        int p=3*refs[m*4+j];
                        xyz[start++]=points[p];
                        xyz[start++]=points[p+1];
                        xyz[start++]=points[p+2];
                    }
                    normal(f);
                }
                return;
            }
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

    // 超出容量的陈列可能每一帧都按相同顺序访问。只记录上次相邻的编号，不持有额外网格。
    private static final int[] following=new int[ART.length];
    private static final BitSet upcoming=new BitSet(ART.length);
    private static int previous=-1;

    private static Mesh cached(int id) {
        if (cache.isEmpty()) {
            Arrays.fill(following,0);
        } else if (previous>=0 && previous!=id) {
            following[previous]=id+1;
        }
        previous=id;
        return cache.get(id);
    }

    // 已经超出预算时，优先保留上次排在当前模型后面的至多 48 件。遇到重复或未知编号就停止。
    private static void trim(int current) {
        upcoming.clear();
        int id=current;
        for (int i=0;i<48 && i<cache.size()-1;i++) {
            id=following[id]-1;
            if (id<0 || id==current || upcoming.get(id)) break;
            upcoming.set(id);
        }
        var it=cache.entrySet().iterator();
        while (cost>FigurineMotion.BUDGET && it.hasNext()) {
            var e=it.next();
            if (upcoming.get(e.getKey())) continue;
            cost-=e.getValue().bytes();
            it.remove();
        }
        // 预测中的条目也放不下时，继续按最近使用顺序淘汰。
        var rest=cache.values().iterator();
        while (cost>FigurineMotion.BUDGET && rest.hasNext()) {
            cost-=rest.next().bytes();
            rest.remove();
        }
    }

    // 包括关闭输入流在内的读取都成功后，才替换旧条目并更新总量。
    private static Mesh replace(int id,boolean animated,DataInputStream in) throws IOException {
        Mesh mesh;
        try(in) { mesh=new Mesh(in,animated); }
        Mesh old=cache.remove(id);
        if (old!=null) cost-=old.bytes();
        cost+=mesh.bytes();
        if (cost>FigurineMotion.BUDGET) trim(id);
        if (cost<=FigurineMotion.BUDGET) cache.put(id,mesh);
        else cost-=mesh.bytes();
        return mesh;
    }

    // 按字节限制最近用过的模型，同种手持和陈列按同一时刻复用姿势
    private static void renderMesh(int id,PoseStack pose,MultiBufferSource buffers,int light,int overlay,boolean placed) {
        boolean animated=ModelPreferences.animated();
        Mesh mesh=cached(id);
        if(mesh==null || animated!=(mesh.xyz!=mesh.base)) {
            var file=Figurines.KEYS.get(id)+".bin";
            try { mesh=replace(id,animated,FigurineMotion.open(file)); }
            catch(IOException e) { throw new UncheckedIOException("Cannot read figurine "+file,e); }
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
            var part=placed && mesh.plinth>=0 && v>=mesh.plinth && v<mesh.plinth+155*4?stand:transform;
            draw.addVertex(part,mesh.xyz[3*v],mesh.xyz[3*v+1],mesh.xyz[3*v+2]).setColor(-1)
                .setUv(mesh.uv[2*v],mesh.uv[2*v+1]).setOverlay(overlay).setLight(light)
                .setNormal(part,mesh.normal[n],mesh.normal[n+1],mesh.normal[n+2]);
        }
        if(placed)pose.popPose();
    }
}
