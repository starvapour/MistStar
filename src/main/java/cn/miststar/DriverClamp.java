package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import static cn.miststar.Conduits.LINKS;
import static cn.miststar.Conduits.SIDES;

// 物流口夹住整段管壁。保留管道方块的连接位、交互形状和扳手断开操作。
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class DriverClamp {
    private DriverClamp() {}

    @SubscribeEvent public static void install(ModelEvent.ModifyBakingResult event) {
        var cache=new IdentityHashMap<BakedModel,Skin>();
        for (var block:BuiltInRegistries.BLOCK) {
            if (!(block instanceof Conduits.Pipe pipe)) continue;
            for (var state:pipe.getStateDefinition().getPossibleStates())
                event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state),
                        (key,model)->cache.computeIfAbsent(model,Skin::new));
        }
    }

    // 从区块快照读取已同步的夹臂位，接到驱动器电源面的复合管仍须保留线缆
    static BlockState body(BlockAndTintGetter view,BlockPos pos,BlockState state) {
        if (!(state.getBlock() instanceof Conduits.Pipe pipe) || pipe.kind.signal()
                || !state.hasBlockEntity()) return state;
        int mounts=pipe.kind==Conduits.Kind.BUNDLE
                ?(view.getBlockEntity(pos) instanceof ConduitEntity line?line.mounts:0):0x555;
        for (var side:SIDES) {
            var link=LINKS[side.ordinal()];
            if ((mounts>>(2*side.ordinal())&3)==1 && state.getValue(link)
                    && view.getBlockState(pos.relative(side)).getBlock() instanceof LogisticsDriver.Unit)
                state=state.setValue(link,false);
        }
        return state;
    }

    private static final class Skin extends BakedModelWrapper<BakedModel> {
        private static final ModelProperty<BlockState> BODY=new ModelProperty<>();
        Skin(BakedModel original) { super(original); }

        // 仅在选择多部件模型时替换管壁，不改区块内的连接与扳手设置
        private static BlockState wall(BlockState state) {
            return state!=null && ModelPreferences.opaquePipes()?state.setValue(Conduits.OPAQUE,true):state;
        }

        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random) {
            return super.getQuads(wall(state),side,random);
        }

        @Override public ModelData getModelData(BlockAndTintGetter view,BlockPos pos,BlockState state,ModelData data) {
            var shape=wall(body(view,pos,state));
            var result=super.getModelData(view,pos,shape,data);
            return shape==state?result:result.derive().with(BODY,shape).build();
        }

        @Override public ChunkRenderTypeSet getRenderTypes(BlockState state,RandomSource random,ModelData data) {
            return super.getRenderTypes(data.has(BODY)?data.get(BODY):wall(state),random,data);
        }

        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type) {
            return super.getQuads(data.has(BODY)?data.get(BODY):wall(state),side,random,data,type);
        }
    }

    private static final RenderType METAL=RenderType.entitySolid(Cocoon.id("textures/block/storage_materials.png"));
    private static final Quaternionf[][] FRAMES=frames();

    // 局部 +Z 指向驱动器，±Y 是两爪，X 横跨管道。无缩放镜像，六向均保持面绕序。
    private static Quaternionf[][] frames() {
        var result=new Quaternionf[6][6];
        for (var z:SIDES) for (var y:SIDES) {
            if (z.getAxis()==y.getAxis()) continue;
            var x=y.step().cross(z.step());
            result[z.ordinal()][y.ordinal()]=new Quaternionf().setFromNormalized(new Matrix3f(x,y.step(),z.step()));
        }
        return result;
    }

    private static int bit(Direction side) { return 1<<side.ordinal(); }

    static BlockState draw(ConduitEntity line,int mask,int drivers,float partial,PoseStack pose,MultiBufferSource buffers,
                           int light,int overlay) {
        var shape=line.getBlockState();
        for (int bits=drivers;bits!=0;bits&=bits-1)
            shape=shape.setValue(LINKS[Integer.numberOfTrailingZeros(bits)],false);
        int pipes=mask&~drivers,occupied=mask|line.disconnectedMask();
        var out=buffers.getBuffer(METAL);
        var level=line.getLevel();
        float time=(level.getGameTime()%12+partial)/12;
        for (var side:SIDES) {
            if ((drivers&bit(side))==0) continue;
            if (!(level.getBlockEntity(line.getBlockPos().relative(side)) instanceof LogisticsDriver.Entity e)) continue;
            var jaw=DriverGrip.opening(occupied,side);
            boolean cap=(pipes&~bit(side.getOpposite()))==0;
            boolean close=Integer.bitCount(drivers)>1;
            for (int i=0;i<2;i++,jaw=jaw.getOpposite()) {
                // 相邻驱动器之间留出中心分界，弯头、三通和断开挡片旁改用短压脚。
                int reach=(occupied&bit(jaw))!=0?0:close?1:2;
                boolean end=(pipes&~bit(jaw.getOpposite()))==0;
                var mesh=Wing.get(e.tier,end?2:cap?1:0,reach);
                pose.pushPose();
                pose.translate(.5,.5,.5);
                pose.mulPose(FRAMES[side.ordinal()][jaw.ordinal()]);
                boolean pumping=e.driving(side.getOpposite());
                for (var face:mesh) face.draw(pose.last(),out,light,overlay,e.tier,pumping,time);
                pose.popPose();
            }
        }
        return shape;
    }

    // 与整机同为 1/32 格。每个时代共用现有材质图集自己的一行，灯槽随真实搬运亮起。
    private static final int BASE=0,FRAME=1,PANEL=2,EDGE=3,BAND=4,TRIM=5,LAMP=6;
    private static final class Wing {
        private static final Face[][][] CACHE=new Face[6][9][];
        private static final int N=28;
        private final byte[] cells=new byte[16*16*N];

        static Face[] get(int tier,int cap,int reach) {
            int index=cap*3+reach;
            var group=CACHE[tier];
            if (group[index]==null) group[index]=new Wing(tier,cap,reach).bake();
            return group[index];
        }

        private void box(int x,int y,int z,int X,int Y,int Z,int color) {
            for (int k=z;k<Z;k++) for (int j=y;j<Y;j++) {
                int row=(k+6)*256+j*16+8;
                java.util.Arrays.fill(cells,row+x,row+X,(byte)(1+color));
            }
        }

        Wing(int tier,int cap,int reach) {
            // 中空叉座留下端口色标，木石机身较薄，尾榫一直插到实心梁。
            int end=tier<2?20:17;
            box(-6,3,14,6,6,end,FRAME);
            box(-6,0,14,-4,3,end,FRAME);
            box(4,0,14,6,3,end,FRAME);
            box(-5,4,13,5,6,15,PANEL);
            for (int x:new int[]{-5,3}) box(x,4,13,x+2,6,14,TRIM);
            box(-2,3,11,2,6,14,BASE);
            box(-3,4,cap==0?10:11,3,7,13,BAND);
            if (reach==0) {
                box(-3,3,cap==0?8:11,3,7,12,PANEL);
                box(-2,6,12,2,7,14,EDGE);
                box(-1,6,cap==0?9:11,1,7,12,LAMP);
                return;
            }
            int y=cap==2?12:9;
            int tip=reach==2?-4:3;
            box(-2,6,12,2,y+2,15,FRAME);
            box(-3,y-2,11,3,y+1,14,PANEL);
            box(-3,y-1,10,3,y+1,12,EDGE);
            box(-2,y,tip,2,y+2,12,FRAME);
            box(-2,y-1,tip,2,y+2,tip+3,BAND);
            box(-2,y-1,tip,2,y,tip+3,BASE);
            switch (tier) {
                case 0 -> { // 木制双梁及三道绳扎
                    for (int x:new int[]{-2,1}) box(x,y,tip,x+1,y+3,11,PANEL);
                    for (int z:new int[]{tip+1,7,10}) box(-2,y+2,z,2,y+3,z+1,TRIM);
                    box(-3,6,12,3,8,14,BAND);
                }
                case 1 -> { // 砌石配重，铜箍托住前端
                    box(-3,y,tip,3,y+3,tip+3,PANEL);
                    box(-2,y+2,tip+3,2,y+3,9,EDGE);
                    box(-3,y,9,3,y+3,12,PANEL);
                    box(-3,y+1,tip+1,3,y+2,tip+2,TRIM);
                }
                case 2 -> { // 两根外露铜杆和铆接轴承
                    for (int x:new int[]{-3,2}) box(x,y,tip+1,x+1,y+1,11,TRIM);
                    box(-3,y,tip,3,y+2,tip+2,PANEL);
                    box(-3,y+1,9,3,y+2,12,BAND);
                    box(-1,7,12,1,y,15,TRIM);
                }
                case 3 -> { // 白色伸缩护罩，前端蓝色卡扣
                    box(-2,y,tip+2,2,y+2,11,EDGE);
                    box(-3,y,7,3,y+3,11,PANEL);
                    box(-2,y+2,8,2,y+3,10,EDGE);
                    box(-2,y,tip,2,y+3,tip+2,TRIM);
                }
                case 4 -> { // 分体冷却翅片
                    for (int x:new int[]{-3,1}) {
                        box(x,y,tip,x+2,y+2,10,BAND);
                        for (int z=tip;z<10;z+=2) box(x,y+1,z,x+2,y+3,z+1,EDGE);
                    }
                    box(-3,y+1,10,3,y+2,12,TRIM);
                }
                case 5 -> { // 金边白瓷叉臂，中央菱形能脉节点
                    for (int x:new int[]{-3,2}) box(x,y,tip,x+1,y+2,12,TRIM);
                    box(-2,y,tip,2,y+2,10,EDGE);
                    box(-3,y,8,3,y+2,10,BAND);
                    box(-2,y,7,2,y+3,11,TRIM);
                    box(-1,y+2,8,1,y+3,10,LAMP);
                }
            }
            // 横轴两端的销帽、趾端衬垫和分段工作灯。
            for (int x:new int[]{-4,3}) {
                box(x,y-2,11,x+1,y+1,14,BASE);
                box(x,y-1,12,x+1,y,13,TRIM);
            }
            box(-1,y,tip,1,y+2,tip+1,EDGE);
            for (int z=tip+2;z<=10;z+=3) box(-1,y+1,z,1,y+2,z+1,LAMP);
            box(-1,y-2,11,1,y-1,12,LAMP);
        }

        private int at(int axis,int p,int u,int v) {
            if (p<0 || p>=(axis==2?N:16)) return 0;
            return cells[switch (axis) {
                case 0 -> p+u*16+v*256;
                case 1 -> v+p*16+u*256;
                default -> u+v*16+p*256;
            }];
        }

        // 只留实体表面，合并同材质的相邻矩形。弯头及多驱动的变体按需烘焙一次。
        private Face[] bake() {
            var result=new ArrayList<Face>();
            var marks=new int[N*N];
            for (int a=0;a<3;a++) for (int side=-1;side<=1;side+=2) {
                int w=a==1?N:16,h=a==0?N:16;
                for (int p=0;p<(a==2?N:16);p++) {
                    for (int v=0;v<h;v++) for (int u=0;u<w;u++)
                        marks[v*w+u]=at(a,p+side,u,v)==0?at(a,p,u,v):0;
                    for (int v=0;v<h;v++) for (int u=0;u<w;u++) {
                        int mark=marks[v*w+u];
                        if (mark==0) continue;
                        int U=u+1,V=v+1;
                        while (U<w && marks[v*w+U]==mark) U++;
                        row:while (V<h) {
                            for (int x=u;x<U;x++) if (marks[V*w+x]!=mark) break row;
                            V++;
                        }
                        for (int y=v;y<V;y++) java.util.Arrays.fill(marks,y*w+u,y*w+U,0);
                        result.add(new Face(a,side,p+(side>0?1:0),u,v,U,V,mark-1));
                    }
                }
            }
            return result.toArray(Face[]::new);
        }
    }

    private record Face(int axis,int side,int plane,int u,int v,int endU,int endV,int material) {
        void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int tier,boolean active,float time) {
            int col=material;
            if (material==LAMP && active) {
                int z=axis==0?v:axis==1?u:plane;
                float phase=(z-2)/18f+time;
                if (phase%1<.55f) {
                    col=7;
                    if (tier>=2) light=LightTexture.FULL_BRIGHT;
                }
            }
            vertex(pose,out,light,overlay,tier,col,u,v);
            vertex(pose,out,light,overlay,tier,col,side>0?endU:u,side>0?v:endV);
            vertex(pose,out,light,overlay,tier,col,endU,endV);
            vertex(pose,out,light,overlay,tier,col,side>0?u:endU,side>0?endV:v);
        }

        private void vertex(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int row,int col,int a,int b) {
            int x=(axis==0?plane:axis==1?b:a)-8;
            int y=axis==0?a:axis==1?plane:b;
            int z=(axis==0?b:axis==1?a:plane)-6;
            float s=col*16+.14f+Math.min(15.72f,(a-u)*.99f);
            float t=row*16+15.86f-Math.min(15.72f,(b-v)*.99f);
            out.addVertex(pose,x/32f,y/32f,z/32f).setColor(-1).setUv(s/256,t/256).setOverlay(overlay).setLight(light)
                    .setNormal(pose,axis==0?side:0,axis==1?side:0,axis==2?side:0);
        }
    }
}
