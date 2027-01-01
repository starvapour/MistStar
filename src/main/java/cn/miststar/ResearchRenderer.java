package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.joml.Vector3f;

// 主机只提交一套整机外表面，散件和直管另走区块网格
final class ResearchRenderer implements BlockEntityRenderer<ResearchCore> {
    private static final ResourceLocation SKIN=Cocoon.id("textures/environment/research_panels.png");
    private static final boolean CUSTOM_PASSES=ModList.get().isLoaded("iris") || ModList.get().isLoaded("oculus");
    private static volatile Mesh[] models;

    static void register(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers event)->
                event.registerBlockEntityRenderer(Research.CORE.get(),context->new ResearchRenderer()));
        bus.addListener((ModelEvent.BakingCompleted event)->reload());
    }

    private static void reload() {
        var file=Minecraft.getInstance().getResourceManager().getResource(Cocoon.id("geometry/research.bin")).orElseThrow();
        try (var in=new DataInputStream(new BufferedInputStream(file.open()))) {
            if (in.readInt()!=0x4d535231) throw new IOException("Invalid research geometry");
            var meshes=new Mesh[6];
            for (int i=0;i<meshes.length;i++) meshes[i]=new Mesh(in);
            models=meshes;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override public boolean shouldRenderOffScreen(ResearchCore core) { return true; }

    @Override public boolean shouldRender(ResearchCore core,Vec3 camera) {
        return !core.isRemoved() && core.formed() && getRenderBoundingBox(core).distanceToSqr(camera)<getViewDistance()*getViewDistance();
    }

    @Override public AABB getRenderBoundingBox(ResearchCore core) {
        if (!core.formed()) return new AABB(core.getBlockPos());
        int radius=core.tank()?2:12;
        return new AABB(core.getBlockPos().relative(core.facing().getOpposite(),radius))
                .inflate(radius,0,radius).expandTowards(0,core.tank()?6:4,0);
    }

    @Override public void render(ResearchCore core,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (!core.formed() || core.getLevel()==null) return;
        var face=core.facing();
        int radius=core.tank()?2:12;
        int range=MachineDetail.range(getRenderBoundingBox(core));
        pose.pushPose();
        pose.translate(.5-radius*face.getStepX(),0,.5-radius*face.getStepZ());
        draw(core,core.tank(),pose,buffers,light,overlay,face,range,partial);
        pose.popPose();
    }

    // 装配图与世界投影使用占地中心的底面为原点
    static void preview(boolean tank,PoseStack pose,MultiBufferSource buffers,int light) {
        preview(tank,pose,buffers,light,Direction.SOUTH);
    }

    static void preview(boolean tank,PoseStack pose,MultiBufferSource buffers,int light,Direction facing) {
        draw(null,tank,pose,buffers,light,OverlayTexture.NO_OVERLAY,facing,0,0);
    }

    private static void draw(ResearchCore core,boolean tank,PoseStack pose,MultiBufferSource buffers,int light,int overlay,
                             Direction facing,int range,float partial) {
        var library=models;
        if (library==null) return;
        boolean preview=core==null;
        boolean animated=ModelPreferences.animated() && range<2;
        int simple=range>0 || ModelPreferences.simpleMachines()?1:0;
        boolean power=preview || core.powered();
        boolean working=preview || core.running();
        int stock=preview?64:core.stock;
        int progress=preview?595:core.progress();
        float time=animated && !preview?(core.getLevel().getGameTime()%2400)+partial:0;
        var out=buffers.getBuffer(RenderType.entitySolid(SKIN));
        pose.pushPose();
        if (facing!=Direction.SOUTH) pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        var state=new View(core,power,working,progress,time,light,overlay);
        library[(tank?2:0)+simple].render(pose.last(),out,state);
        if (!tank && range<2) {
            var part=ResearchPlan.DATA_PORT;
            pose.pushPose();
            pose.translate(-.5,part.y(),ResearchPlan.half(false)-part.z()-.5);
            int local=state.sample(new BlockPos.MutableBlockPos(),0,part.y(),ResearchPlan.half(false)-part.z()-1);
            ResearchOptics.mount(pose,buffers,local,overlay,simple!=0);
            FactoryShell.port(pose,buffers,Direction.NORTH,2,5,false,local,overlay,simple!=0);
            pose.popPose();
            if (working && !preview) ResearchOptics.beams(pose,buffers,animated?core.visualProgress(partial):progress,
                    simple!=0,animated);
        }
        if (tank?stock>0:working && progress>=ResearchCore.CYCLE-20) {
            pose.pushPose();
            float radius=tank?.29f+.36f*(float)Math.cbrt(stock/64f):.25f;
            pose.translate(0,tank?3.59:4.606,tank?0:10);
            pose.mulPose(Axis.YP.rotationDegrees(time*1.5f));
            pose.scale(radius,radius,radius);
            library[4+simple].render(pose.last(),buffers.getBuffer(RenderType.entitySolid(SKIN)),state);
            pose.popPose();
        }
        if (tank) ResearchOptics.glass(pose,buffers,light,overlay,simple!=0);
        pose.popPose();
    }

    private record View(ResearchCore core,boolean power,boolean working,int progress,float time,int light,int overlay) {
        int sample(BlockPos.MutableBlockPos pos,int x,int y,int z) {
            if (core==null) return light;
            var level=core.getLevel();
            var front=core.facing();
            pos.set(core.getBlockPos()).move(front,z-(core.tank()?2:12)).move(front.getCounterClockWise(),x).move(Direction.UP,y);
            return level.hasChunkAt(pos)?LevelRenderer.getLightColor(level,pos):light;
        }

        // 充能时两侧灯组反向依次点亮，升束后加速
        int brightness(int mode,int region) {
            return switch (mode) {
                case 0 -> 255;
                case 1 -> power?255:103;
                case 2,3 -> {
                    if (!working) yield power?132:73;
                    boolean beam=progress>=ResearchCore.CHARGE_TICKS;
                    double phase=time*Math.PI/(beam?15:40)*(mode==2?1:-1)-region*Math.PI/4;
                    yield (int)((beam?207:154+progress*0.068)+46*Math.cos(phase));
                }
                case 4 -> working?progress>=ResearchCore.CYCLE-20?255:155+progress/8:power?122:71;
                default -> 255;
            };
        }
    }

    // 每片保存四个位置、一个外法线和贴图矩形。按机段、发光分组连续提交
    private record Group(int x,int y,int z,int mode,int region,int start,int end) {}
    private static final class Mesh {
        private static final int STRIDE=19;
        private final Group[] groups;
        private final float[] faces;

        Mesh(DataInputStream in) throws IOException {
            groups=new Group[in.readUnsignedShort()];
            faces=new float[in.readInt()*STRIDE];
            int i=0;
            for (int g=0;g<groups.length;g++) {
                var group=new Group(in.readByte(),in.readByte(),in.readByte(),in.readUnsignedByte(),
                        in.readUnsignedByte(),i,i+in.readUnsignedShort()*STRIDE);
                groups[g]=group;
                for (;i<group.end;i+=STRIDE) {
                    for (int v=0;v<12;v++) faces[i+v]=in.readShort()/2048f;
                    for (int v=12;v<15;v++) faces[i+v]=in.readByte()/127f;
                    int material=in.readUnsignedByte();
                    float u=(material%8)*64,v=(material/8)*64;
                    faces[i+15]=(u+.25f)/512;
                    faces[i+16]=(v+.25f)/256;
                    faces[i+17]=(u+in.readUnsignedByte()-.25f)/512;
                    faces[i+18]=(v+in.readUnsignedByte()-.25f)/256;
                }
            }
        }

        void render(PoseStack.Pose pose,VertexConsumer out,View view) {
            var matrix=pose.pose();
            var pos=new BlockPos.MutableBlockPos();
            var p=new Vector3f();
            var n=new Vector3f();
            var f=faces;
            // 仅主相机的刚体变换可用转置矩阵反求局部眼点。阴影和装配图保留全部朝向。
            boolean cull=view.core!=null && !CUSTOM_PASSES && (matrix.properties()&org.joml.Matrix4fc.PROPERTY_ORTHONORMAL)!=0;
            float x=-(matrix.m00()*matrix.m30()+matrix.m01()*matrix.m31()+matrix.m02()*matrix.m32());
            float y=-(matrix.m10()*matrix.m30()+matrix.m11()*matrix.m31()+matrix.m12()*matrix.m32());
            float z=-(matrix.m20()*matrix.m30()+matrix.m21()*matrix.m31()+matrix.m22()*matrix.m32());
            for (var group:groups) {
                int b=view.brightness(group.mode,group.region);
                int color=0xff000000|b*0x010101;
                int light=group.mode>0 && b>140?LightTexture.FULL_BRIGHT:view.sample(pos,group.x,group.y,group.z);
                for (int i=group.start;i<group.end;i+=STRIDE) {
                    float nx=f[i+12],ny=f[i+13],nz=f[i+14];
                    if (cull && (x-f[i])*nx+(y-f[i+1])*ny+(z-f[i+2])*nz<-.4f) continue;
                    pose.transformNormal(nx,ny,nz,n);
                    for (int j=0;j<4;j++) {
                        int k=i+3*j;
                        matrix.transformPosition(f[k],f[k+1],f[k+2],p);
                        out.addVertex(p.x,p.y,p.z,color,f[i+(j==0 || j==3?15:17)],f[i+(j<2?18:16)],
                                view.overlay,light,n.x,n.y,n.z);
                    }
                }
            }
        }
    }
}
