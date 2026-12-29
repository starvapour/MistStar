package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

// 每座装置只由选举出的那枚内部单元提交整机。其余单元与端口都不独立绘制。
final class StorageRenderer implements BlockEntityRenderer<StorageCore> {
    private static final ResourceLocation SHEET=Cocoon.id("textures/block/storage_materials.png");
    private static final ResourceLocation GLAZING=Cocoon.id("textures/block/storage_glazing.png");
    private static final boolean SHADERS=ModList.get().isLoaded("iris") || ModList.get().isLoaded("oculus");
    private static final StorageMesh[][] JACKS=new StorageMesh[7][6];
    private static final WeakHashMap<StoragePlan,Assembly> PREVIEWS=new WeakHashMap<>();
    private final WeakHashMap<StorageCore,Assembly> models=new WeakHashMap<>();

    static void register(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers event)->
                event.registerBlockEntityRenderer(StorageCore.TYPE.get(),ctx->new StorageRenderer()));
    }

    private static boolean ready(StorageCore core) {
        return !core.isRemoved() && core.formed && core.getBlockState().hasProperty(Storage.FORMED)
                && core.getBlockState().getValue(Storage.FORMED) && core.width>=3 && core.width<=11
                && core.height>=3 && core.height<=16 && core.depth>=3 && core.depth<=11;
    }

    // 即使代表所在区段被剔除，远端外墙仍可能入镜。以外墙到相机的距离判定可见性。
    @Override public boolean shouldRenderOffScreen(StorageCore core) { return true; }
    @Override public boolean shouldRender(StorageCore core,Vec3 camera) {
        return ready(core) && getRenderBoundingBox(core).distanceToSqr(camera)<(double)getViewDistance()*getViewDistance();
    }

    @Override public AABB getRenderBoundingBox(StorageCore core) {
        if (!ready(core)) return new AABB(core.getBlockPos());
        var box=new AABB(core.origin());
        var front=core.front();
        var right=front.getCounterClockWise();
        int left=core.width/2,extra=core.width-left-1;
        return box.expandTowards(-left*right.getStepX(),-1,-left*right.getStepZ())
                .expandTowards(extra*right.getStepX(),core.height-2,extra*right.getStepZ())
                .expandTowards((1-core.depth)*front.getStepX(),0,(1-core.depth)*front.getStepZ());
    }

    record Port(int x,int y,int z,Direction face,BlockPos pos) {}

    static final class Assembly {
        final int width,height,depth,tier,revision;
        final Storage.Kind kind;
        final Direction front;
        final BlockPos origin;
        final List<BlockPos> ports;
        final List<Port> sockets=new ArrayList<>();
        StorageMesh mesh;
        CompactStorage compact;
        long lastLight=Long.MIN_VALUE;
        String medium="";
        FluidStack sample=FluidStack.EMPTY;
        ItemStack icon=ItemStack.EMPTY;

        Assembly(StorageCore core) {
            width=core.width;
            height=core.height;
            depth=core.depth;
            tier=core.tier;
            kind=core.kind;
            front=core.front();
            origin=core.origin().immutable();
            revision=0;
            // 客户端仅在真实坐标改变时替换只读列表。连续吞吐只改变读数。
            ports=core.portPositions();
            for (var pos:ports) add(pos);
        }

        Assembly(StoragePlan plan) {
            width=plan.width;
            height=plan.height;
            depth=plan.depth;
            tier=plan.tier;
            kind=plan.kind;
            front=Direction.SOUTH;
            origin=BlockPos.ZERO;
            revision=plan.revision;
            ports=List.of();
            for (var slot:plan.slots) {
                var p=slot.local();
                if (slot.part()==Storage.Part.PORT) {
                    int z=depth-1-p.getZ();
                    sockets.add(new Port(p.getX(),p.getY(),z,slot.face(),null));
                }
            }
        }

        // 只在首次近看时构造体素网格，避免远处和简模也扫描整座仓库的空腔
        void prepare(int range) {
            if (range>0) {
                if (compact==null) compact=new CompactStorage(this);
                if (range>=2 || ModelPreferences.simpleMachines()) mesh=null;
            } else if (mesh==null) {
                var model=new StorageModel(tier,kind,width,height,depth);
                model.assemble();
                for (var port:sockets) model.socket(port.x*16,port.y*16,port.z*16);
                mesh=new StorageMesh(model);
                lastLight=Long.MIN_VALUE;
            }
        }

        private void add(BlockPos pos) {
            var right=front.getCounterClockWise();
            int dx=pos.getX()-origin.getX(),dz=pos.getZ()-origin.getZ();
            int x=width/2+dx*right.getStepX()+dz*right.getStepZ();
            int y=1+pos.getY()-origin.getY();
            int z=depth-1+dx*front.getStepX()+dz*front.getStepZ();
            if (x<0 || x>=width || y<0 || y>=height || z<0 || z>=depth) return;
            var face=x==0?Direction.WEST:x==width-1?Direction.EAST:y==0?Direction.DOWN:
                    y==height-1?Direction.UP:z==0?Direction.NORTH:Direction.SOUTH;
            sockets.add(new Port(x,y,z,face,pos));
        }

        boolean matches(StorageCore core) {
            return width==core.width && height==core.height && depth==core.depth && front==core.front()
                    && origin.equals(core.origin()) && ports==core.portPositions();
        }

        void update(StorageCore core,int fallback,int range) {
            if (!medium.equals(core.medium)) {
                medium=core.medium;
                sample=FluidStack.EMPTY;
                icon=ItemStack.EMPTY;
                var id=ResourceLocation.tryParse(medium);
                if (id!=null) {
                    if (core.kind==Storage.Kind.ITEM) icon=BuiltInRegistries.ITEM.getOptional(id)
                            .map(ItemStack::new).orElse(ItemStack.EMPTY);
                    else {
                        var fluid=BuiltInRegistries.FLUID.get(id);
                        if (fluid!=Fluids.EMPTY) sample=new FluidStack(fluid,1);
                    }
                }
            }
            if (range>0) return;
            var level=core.getLevel();
            long tick=level.getGameTime();
            if (tick==lastLight) return;
            // 首次成形完整取光，此后分四刻轮询。只读已加载方块，不在客户端探测整个空腔。
            boolean refresh=lastLight==Long.MIN_VALUE || tick-lastLight>4;
            lastLight=tick;
            var right=front.getCounterClockWise();
            var pos=new BlockPos.MutableBlockPos();
            for (var tile:mesh.tiles) {
                if (!refresh && ((tick+tile.x+tile.y+tile.z)&3)!=0) continue;
                pos.set(origin).move(right,tile.x-width/2).move(front,tile.z-depth+1)
                        .move(Direction.UP,tile.y-1);
                if (tile.window()) {
                    if (tile.y==height-1) pos.move(Direction.UP);
                    else if (tile.z==0) pos.move(front.getOpposite());
                    else if (tile.z==depth-1) pos.move(front);
                    else if (tile.x==0) pos.move(right.getOpposite());
                    else if (tile.x==width-1) pos.move(right);
                }
                mesh.light(tile,level.hasChunkAt(pos)?LevelRenderer.getLightColor(level,pos):fallback);
            }
        }
    }

    static void preview(StoragePlan plan,PoseStack pose,MultiBufferSource buffers,int light) {
        var model=PREVIEWS.get(plan);
        if (model==null || model.revision!=plan.revision) PREVIEWS.put(plan,model=new Assembly(plan));
        draw(model,null,0,pose,buffers,light,OverlayTexture.NO_OVERLAY,ModelPreferences.simpleMachines()?1:0);
    }

    @Override public void render(StorageCore core,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (core.getLevel()==null || !ready(core)) return;
        var model=models.get(core);
        if (model==null || !model.matches(core)) models.put(core,model=new Assembly(core));
        int range=MachineDetail.range(getRenderBoundingBox(core));
        if (range==0 && ModelPreferences.simpleMachines()) range=1;
        draw(model,core,partial,pose,buffers,light,overlay,range);
    }

    // 正交装配图及第三方阴影通道不按主相机剔面。透视主通道将眼点还原到模型局部纹素坐标。
    private static Vec3 viewpoint(StorageCore core,PoseStack pose) {
        if (core==null || SHADERS) return null;
        var mc=Minecraft.getInstance();
        if (core.getLevel()!=mc.level) return null;
        var m=pose.last().pose();
        if ((m.properties()&Matrix4fc.PROPERTY_TRANSLATION)==0) return null;
        var camera=mc.gameRenderer.getMainCamera().getPosition();
        var pos=core.getBlockPos();
        if (Math.abs(m.m30()+camera.x-pos.getX())>.001 || Math.abs(m.m31()+camera.y-pos.getY())>.001
                || Math.abs(m.m32()+camera.z-pos.getZ())>.001) return null;
        var projection=RenderSystem.getProjectionMatrix();
        if (!(projection.m00()>0 && projection.m11()>0 && Math.abs(projection.m23()+1)<.01)) return null;
        var inverse=new Matrix4f(projection).mul(RenderSystem.getModelViewMatrix()).invert();
        double x=inverse.m20()/inverse.m23(),y=inverse.m21()/inverse.m23(),z=inverse.m22()/inverse.m23();
        return x*x+y*y+z*z<1?new Vec3(x,y,z):null;
    }

    private static Vec3 local(PoseStack.Pose pose,Vec3 eye) {
        if (eye==null) return null;
        var m=pose.pose();
        double x=eye.x-m.m30(),y=eye.y-m.m31(),z=eye.z-m.m32();
        return new Vec3(m.m00()*x+m.m01()*y+m.m02()*z,m.m10()*x+m.m11()*y+m.m12()*z,
                m.m20()*x+m.m21()*y+m.m22()*z).scale(16);
    }

    private static void draw(Assembly m,StorageCore core,float partial,PoseStack pose,
                             MultiBufferSource buffers,int light,int overlay,int range) {
        if (range>0 && CompactModels.sprite("storage")==null) range=0;
        m.prepare(range);
        if (core!=null) m.update(core,light,range);
        var eye=viewpoint(core,pose);
        pose.pushPose();
        if (core!=null) {
            var actual=core.getBlockPos();
            pose.translate(m.origin.getX()-actual.getX(),m.origin.getY()-actual.getY(),m.origin.getZ()-actual.getZ());
        }
        pose.translate(.5,0,.5);
        if (m.front!=Direction.SOUTH) pose.mulPose(Axis.YP.rotationDegrees(-m.front.toYRot()));
        pose.translate(-(m.width/2)-.5,-1,.5-m.depth);
        var frame=pose.last();
        var view=local(frame,eye);
        long capacity=core==null?0:core.capacity();
        long stored=core!=null && core.workingTier()?core.shown:0;
        float fill=stored<=0?0:capacity<=stored?1:(float)((double)stored/capacity);
        int material=core==null?0:core.tint;
        int tint=0xff000000|material;
        if (m.sample.is(Fluids.LAVA)) tint=0xffff7725;
        else if (material==0) tint=m.sample.isEmpty()?0xff9fcbeb:
                ARGB32.opaque(IClientFluidTypeExtensions.of(m.sample.getFluid()).getTintColor(m.sample));
        if (range>0) {
            m.compact.draw(m,core,frame,buffers,view,light,overlay,fill,tint,stored>capacity,range);
            if (stored>0 && !m.icon.isEmpty() && (view==null || view.z>=16*m.depth-.1))
                item(m,frame,buffers,light,overlay,m.depth-.001f);
            pose.popPose();
            return;
        }
        int tileLight=core==null?light:-1;
        var solid=buffers.getBuffer(RenderType.entitySolid(SHEET));
        m.mesh.draw(frame,solid,view,tileLight,overlay,false,fill,tint,stored>capacity);
        for (var port:m.sockets) jack(m,port,core,pose,solid,eye,light,overlay);
        if (stored>0 && !m.icon.isEmpty()) item(m,frame,buffers,light,overlay,m.depth-.045f);
        if (stored>0 && !m.sample.isEmpty()) {
            int emission=m.sample.getFluidType().getLightLevel(m.sample);
            int lit=m.mesh.mediumLight(light,emission);
            if (core.kind==Storage.Kind.GAS) mist(m,frame,buffers,lit,overlay,fill,tint,
                    (core.getLevel().getGameTime()%2400L)+partial);
            if (core.kind==Storage.Kind.LIQUID) liquid(m,frame,buffers,lit,overlay,fill);
        }
        if (m.mesh.transparent) {
            var texture=m.mesh.continuousGlass?GLAZING:SHEET;
            int windowLight=m.mesh.continuousGlass && core!=null?m.mesh.mediumLight(light,0):tileLight;
            m.mesh.draw(frame,buffers.getBuffer(NeoForgeRenderTypes.getItemLayeredTranslucent(texture)),
                    view,windowLight,overlay,true,fill,tint,false);
        }
        pose.popPose();
    }

    static StoragePort port(Port port,StorageCore core) {
        if (core==null) return null;
        var level=core.getLevel();
        if (!level.hasChunkAt(port.pos) || !(level.getBlockEntity(port.pos) instanceof StoragePort target)
                || target.isRemoved() || !target.getBlockState().hasProperty(Storage.FORMED)
                || !target.getBlockState().getValue(Storage.FORMED)) return null;
        return target;
    }

    private static void jack(Assembly m,Port port,StorageCore core,PoseStack pose,VertexConsumer out,Vec3 eye,int light,int overlay) {
        int mode=0;
        boolean active=false;
        if (core!=null) {
            var target=port(port,core);
            if (target==null) return;
            mode=target.mode();
            active=target.active;
            light=LevelRenderer.getLightColor(core.getLevel(),port.pos);
        }
        int id=2*mode+(active?1:0);
        var mesh=JACKS[m.tier][id];
        if (mesh==null) {
            var block=new StorageModel(m.tier,Storage.Kind.POWER,1,1,1);
            block.port(mode,active);
            JACKS[m.tier][id]=mesh=new StorageMesh(block);
        }
        pose.pushPose();
        pose.translate(port.x+.5,port.y+.5,port.z+.5);
        if (port.face==Direction.UP || port.face==Direction.DOWN)
            pose.mulPose(Axis.XP.rotationDegrees(port.face==Direction.UP?-90:90));
        else if (port.face!=Direction.SOUTH) pose.mulPose(Axis.YP.rotationDegrees(-port.face.toYRot()));
        pose.translate(-.5,-.5,-.5);
        mesh.draw(pose.last(),out,local(pose.last(),eye),light,overlay,false,0,-1,false);
        pose.popPose();
    }

    // 仓门下沿的物品标牌不占可配置端口，只读第一种物品的图标，不接收物品组件。
    private static void item(Assembly m,PoseStack.Pose frame,MultiBufferSource buffers,int light,int overlay,float z) {
        var mc=Minecraft.getInstance();
        var icon=mc.getItemRenderer().getModel(m.icon,mc.level,null,0).getParticleIcon();
        var out=buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        // 第一件货物本身是简模机器时，只取六面图左上角的正面
        var texture=icon.contents().name();
        boolean compact=texture.getNamespace().equals("miststar") && texture.getPath().startsWith("block/compact/");
        float right=compact?icon.getU(1/3f):icon.getU1(),bottom=compact?icon.getV(.5f):icon.getV1();
        float x=m.width/2+.5f;
        var draw=new Surface(frame,out,light,overlay);
        draw.vertex(x-.22f,.395f,z,icon.getU0(),bottom,-1,0,0,1);
        draw.vertex(x+.22f,.395f,z,right,bottom,-1,0,0,1);
        draw.vertex(x+.22f,.835f,z,right,icon.getV0(),-1,0,0,1);
        draw.vertex(x-.22f,.835f,z,icon.getU0(),icon.getV0(),-1,0,0,1);
    }

    private record Surface(PoseStack.Pose pose,VertexConsumer out,int light,int overlay) {
        void vertex(float x,float y,float z,float u,float v,int color,int nx,int ny,int nz) {
            out.addVertex(pose,x,y,z).setColor(color).setUv(u,v).setOverlay(overlay).setLight(light)
                    .setNormal(pose,nx,ny,nz);
        }

        void wall(float x,float z,int dx,int dz,float length,float bottom,float top,float left,float right,
                  float v0,float v1,int low,int high) {
            vertex(x,bottom,z,left,v1,low,dx,0,dz);
            vertex(x+dz*length,bottom,z-dx*length,right,v1,low,dx,0,dz);
            vertex(x+dz*length,top,z-dx*length,right,v0,high,dx,0,dz);
            vertex(x,top,z,left,v0,high,dx,0,dz);
        }
    }

    // 每格复用原介质纹理。上表面保持连续，不在内部块之间画分界。
    private static void liquid(Assembly m,PoseStack.Pose frame,MultiBufferSource buffers,int light,int overlay,float fill) {
        var style=IClientFluidTypeExtensions.of(m.sample.getFluid());
        var texture=style.getStillTexture(m.sample);
        if (texture==null) texture=style.getFlowingTexture(m.sample);
        if (texture==null) texture=ResourceLocation.withDefaultNamespace("block/water_still");
        var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
        int color=ARGB32.opaque(style.getTintColor(m.sample));
        // 水贴图已有透明度。保持顶点不透明，单独提交到玻璃之前；
        // 原版方块图集的固定半透明批次延迟到玻璃写深度后才出图。
        int low=ARGB32.multiply(color,0xffb4cde8),high=ARGB32.multiply(color,0xfff1faff);
        int shine=ARGB32.lerp(.24f,color,-1);
        var layer=NeoForgeRenderTypes.getItemLayeredTranslucent(InventoryMenu.BLOCK_ATLAS);
        var draw=new Surface(frame,buffers.getBuffer(layer),light,overlay);
        float surface=1+Math.max(.015f,fill*(m.height-2.006f));
        // 腔体可用格数不包含墙。视觉上让液面一直延伸到玻璃内面，只留一纹素密封垫。
        float inset=.44f;
        for (var side:Direction.Plane.HORIZONTAL) {
            int dx=side.getStepX(),dz=side.getStepZ();
            int n=(dx==0?m.width:m.depth)-1;
            float span=(n+1-inset*2)/n;
            for (int i=0;i<n;i++) {
                float x=dx==0?(dz>0?inset+i*span:m.width-inset-i*span):dx>0?m.width-inset:inset;
                float z=dz==0?(dx<0?inset+i*span:m.depth-inset-i*span):dz>0?m.depth-inset:inset;
                for (int y=1;y<surface;y++) {
                    float top=Math.min(y+1,surface);
                    int a=ARGB32.lerp((y-1)/(surface-1),low,high);
                    float rim=top==surface?top-Math.min(1/16f,(top-y)*.5f):top;
                    int b=ARGB32.lerp((rim-1)/(surface-1),low,high);
                    float v=sprite.getV(1-rim+y);
                    draw.wall(x,z,dx,dz,span,y,rim,sprite.getU0(),sprite.getU1(),v,sprite.getV1(),a,b);
                    if (rim<top) draw.wall(x,z,dx,dz,span,rim,top,sprite.getU0(),sprite.getU1(),
                            sprite.getV(1-top+y),v,b,shine);
                }
            }
        }
        float w=(m.width-2*inset)/(m.width-1),d=(m.depth-2*inset)/(m.depth-1);
        for (int i=0;i<m.width-1;i++) for (int k=0;k<m.depth-1;k++) {
            float x=inset+i*w,z=inset+k*d;
            draw.vertex(x,surface,z+d,sprite.getU0(),sprite.getV1(),shine,0,1,0);
            draw.vertex(x+w,surface,z+d,sprite.getU1(),sprite.getV1(),shine,0,1,0);
            draw.vertex(x+w,surface,z,sprite.getU1(),sprite.getV0(),shine,0,1,0);
            draw.vertex(x,surface,z,sprite.getU0(),sprite.getV0(),shine,0,1,0);
        }
    }

    // 两重错位气雾弥散至整个腔体。压强改变雾密度，实际充装比例另由量管显示。
    private static void mist(Assembly m,PoseStack.Pose frame,MultiBufferSource buffers,int light,int overlay,
                             float fill,int tint,double time) {
        var draw=new Surface(frame,buffers.getBuffer(RenderType.entityTranslucentCull(SHEET)),light,overlay);
        float density=(.25f+.75f*fill)*Math.min(1,fill*24);
        for (int layer=0;layer<2;layer++) {
            float gap=.54f+.22f*layer;
            double phase=(layer==0?1:-2)*time*Math.PI/120+layer;
            for (var side:Direction.Plane.HORIZONTAL) {
                int dx=side.getStepX(),dz=side.getStepZ();
                int n=(dx==0?m.width:m.depth)-1;
                float span=(n+1-gap*2)/n;
                for (int i=0;i<n;i++) {
                    float x=dx==0?(dz>0?gap+i*span:m.width-gap-i*span):dx>0?m.width-gap:gap;
                    float z=dz==0?(dx<0?gap+i*span:m.depth-gap-i*span):dz>0?m.depth-gap:gap;
                    float shift=(float)Math.sin(phase+dx+dz*2+i*.42);
                    float u=(19+shift*2)/256,v=(131+(float)Math.cos(phase-i*.7)*2)/256;
                    for (int j=1;j<m.height-1;j++) {
                        double drift=phase+i*.61+j*.47+dx+dz;
                        float a=(j-1f)/(m.height-2),b=j/(float)(m.height-2);
                        int low=ARGB32.color((int)(density*(75+127*a+34*Math.sin(drift))),tint);
                        int high=ARGB32.color((int)(density*(75+127*b+34*Math.sin(drift+.47))),
                                ARGB32.lerp(.18f*b,tint,-1));
                        draw.wall(x,z,dx,dz,span,j,j+1,u,u+10/256f,v,v+10/256f,low,high);
                    }
                }
            }
        }
    }
}
