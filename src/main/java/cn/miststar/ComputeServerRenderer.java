package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import org.joml.Vector3f;

import static cn.miststar.ComputeRackModel.Part.*;
import static cn.miststar.ComputeRackModel.mesh;

// 机架按结构表逐格渲染，共用原位的方块光照和端口朝向。图鉴整机预览走同一套几何
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ComputeServerRenderer {
    private ComputeServerRenderer() {}

    static void render(ComputeServer.Entity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var shape=e.shape;
        var pos=e.getBlockPos();
        int x=pos.getX()-e.origin.getX(),y=pos.getY()-e.origin.getY(),z=pos.getZ()-e.origin.getZ();
        if (shape==ComputeServer.Shape.SINGLE || x<0 || y<0 || z<0 || x>=shape.width || y>=shape.height || z>=shape.width)
            return;
        float time=e.getLevel()==null?0:e.getLevel().getGameTime()%3600+partial;
        int range=CompactRack.range(e);
        if (ModelPreferences.simpleMachines() || range>0) {
            CompactRack.cell(e.tier,shape,x,y,z,e.running(),range==2?0:time,pose,buffers,light,overlay);
            if (range==0) indicators(e,pose,buffers,light,overlay);
            if (ComputeServer.usable(e.tier)) {
                pose.pushPose();
                MachineRenderer.orient(e,pose);
                CompactDraw.ports(e,pose,buffers,light,overlay);
                pose.popPose();
            }
            return;
        }
        var out=ItemFaceBatch.forModel(buffers.getBuffer(Sheets.solidBlockSheet()));
        if (ComputeServer.usable(e.tier)) {
            var facing=e.getBlockState().getValue(Machines.FACING);
            for (int i=0;i<5;i++) if (MachinePortRenderer.mask(e,i)!=0)
                collar(e.tier,MachinePorts.side(facing,i),pose,out,light,overlay);
        }
        // 外缘跳线与弯头稍退到接口后方，阵列内部的连接面保持对齐
        float pad=1/96f;
        pose.pushPose();
        pose.translate(x==0?pad:0,0,z==0?pad:0);
        pose.scale(x==0 || x==shape.width-1?1-pad:1,y==shape.height-1?1-pad:1,
                z==0 || z==shape.width-1?1-pad:1);
        cell(e.tier,shape,x,y,z,e.running(),time,pose,out,light,overlay);
        indicators(e,pose,buffers,light,overlay);
        pose.popPose();
        if (!ComputeServer.usable(e.tier)) return;
        if (e.tier==5) VeinEmission.server(e,pose,buffers,partial);
        pose.pushPose();
        MachineRenderer.orient(e,pose);
        MachinePortRenderer.render(e,pose,buffers,light,overlay);
        pose.popPose();
    }

    private record Panel(BakedQuad[] bezel,BakedQuad[][] lamps) {}
    private static volatile Panel[] panels=new Panel[6];

    @SubscribeEvent public static void stitched(TextureAtlasStitchedEvent event) {
        var atlas=event.getAtlas();
        if (!InventoryMenu.BLOCK_ATLAS.equals(atlas.location())) return;
        var next=new Panel[6];
        for (int tier=3;tier<=5;tier++) next[tier]=panel(atlas,tier);
        panels=next;
    }

    // 处理器装在箱内。单机沿最上方横梁的黑色检修窗排灯，机房沿原有四层机架的右侧灯带排灯。
    static void indicators(ComputeServer.Entity machine,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var pos=machine.getBlockPos();
        if (machine.parts==null || MachineDetail.range(pos,12,24)!=0 || FactorySkin.hidden(machine.getLevel(),pos)) return;
        var state=machine.getBlockState();
        boolean rack=state.getValue(ComputeServer.FORMED);
        var panel=panels[machine.tier];
        if (panel==null) return;
        boolean compact=rack?ModelPreferences.simpleMachines():CompactModels.active(state,pos);
        int slots=machine.parts.getContainerSize();
        if (rack && pos.getZ()==machine.origin.getZ()) reverse(pose);
        else {
            pose.pushPose();
            if (!rack) MachineRenderer.orient(machine,pose);
        }
        // 面板与 32 纹素机壳对齐，灯罩略高于原面板。简化模型的正面贴近方块边界。
        pose.translate((rack?22:16-(slots-1)*1.25f)/32,(rack?25:11)/32f,compact?1:30/32f);
        if (compact) pose.scale(1,1,.35f);
        var out=ItemFaceBatch.forModel(buffers.getBuffer(Sheets.solidBlockSheet()));
        boolean running=machine.running();
        for (int i=0;i<slots;i++) {
            int grade=machine.parts.visual("",i);
            if (grade<3 || grade>machine.tier) grade=0;
            for (var face:panel.bezel) out.putBulkData(pose.last(),face,1,1,1,1,light,overlay);
            boolean on=grade!=0 && running;
            float tint=grade==0 || on?1:.72f;
            for (var face:panel.lamps[grade])
                out.putBulkData(pose.last(),face,tint,tint,tint,1,on?LightTexture.FULL_BRIGHT:light,overlay);
            if (i+1<slots) pose.translate(rack?0:2.5f/32,rack?-6/32f:0,0);
        }
        pose.popPose();
    }

    // 重用三档机箱原有的工作灯色板。只烘焙正面，黑色底座不越过抽屉边缘。
    private static Panel panel(TextureAtlas atlas,int tier) {
        var skin=atlas.getSprite(Cocoon.id("block/compact/"+MachineGuide.TIERS.get(tier)+"_server"));
        var bezel=new Lens();
        bezel.front(-1.25f,-1,1.25f,1,.07f,Patch.panel(skin,9,5));
        bezel.front(-1.25f,-1,1.25f,-.75f,.12f,Patch.panel(skin,1,2));
        var lamps=new BakedQuad[6][];
        for (int grade:new int[]{0,3,4,5}) {
            if (grade>tier) break;
            var led=new Lens();
            var glass=grade==0?skin:atlas.getSprite(Cocoon.id("block/compact/"+MachineGuide.TIERS.get(grade)+"_server"));
            led.front(-.75f,-.45f,.75f,.6f,.18f,grade==0?Patch.panel(skin,15,12):Patch.panel(glass,10,10));
            if (grade!=0) led.front(-.75f,.32f,.15f,.6f,.22f,Patch.panel(glass,15,10));
            lamps[grade]=led.faces.toArray(BakedQuad[]::new);
        }
        return new Panel(bezel.faces.toArray(BakedQuad[]::new),lamps);
    }

    private record Patch(TextureAtlasSprite sprite,float u,float v,float right,float bottom) {
        static Patch panel(TextureAtlasSprite skin,int x,int y) {
            return new Patch(skin,(x+.1f)/6,(y+.1f)/4,(x+.9f)/6,(y+.9f)/4);
        }
    }

    private static final class Lens {
        private static final FaceBakery BAKERY=new FaceBakery();
        private final List<BakedQuad> faces=new ArrayList<>();

        void front(float x,float y,float X,float Y,float z,Patch patch) {
            face(x,y,z,X,Y,z,Direction.SOUTH,patch);
        }

        private void face(float x,float y,float z,float X,float Y,float Z,Direction side,Patch p) {
            var uv=new BlockFaceUV(new float[]{p.u,p.v,p.right,p.bottom},0);
            var face=new BlockElementFace(null,-1,"#skin",uv);
            faces.add(BAKERY.bakeQuad(new Vector3f(x,y,z).mul(.5f),new Vector3f(X,Y,Z).mul(.5f),
                    face,p.sprite,side,BlockModelRotation.X0_Y0,null,true));
        }
    }

    static void preview(int tier,ComputeServer.Shape shape,float ticks,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if (shape==ComputeServer.Shape.SINGLE) return;
        boolean simple=ModelPreferences.simpleMachines();
        var out=simple?null:ItemFaceBatch.forModel(buffers.getBuffer(Sheets.solidBlockSheet()));
        for (int x=0;x<shape.width;x++) for (int z=0;z<shape.width;z++) for (int y=0;y<shape.height;y++) {
            pose.pushPose();
            pose.translate(x,y,z);
            if (simple) CompactRack.cell(tier,shape,x,y,z,ComputeServer.usable(tier),ticks,pose,buffers,light,overlay);
            else cell(tier,shape,x,y,z,ComputeServer.usable(tier),ticks,pose,out,light,overlay);
            pose.popPose();
        }
    }

    static ComputeRackModel.Part component(ComputeServer.Shape shape,int x,int y,int z) {
        boolean compact=shape==ComputeServer.Shape.CLUSTER;
        return switch (shape.kind(x,y,z)) {
            case ComputeServer.KIND -> compact?CABINET:y==0?LOWER:UPPER;
            case ComputeServer.RACK -> PATCH;
            case ComputeServer.TRAY -> BRIDGE;
            case ComputeServer.HEAT -> CHILLER;
            default -> throw new IllegalStateException(shape.id);
        };
    }

    static void reverse(PoseStack pose) {
        pose.pushPose();
        pose.translate(1,0,1);
        pose.mulPose(Axis.YP.rotationDegrees(180));
    }

    private static void cell(int tier,ComputeServer.Shape shape,int x,int y,int z,boolean running,float ticks,
                             PoseStack pose,VertexConsumer out,int light,int overlay) {
        var part=component(shape,x,y,z);
        // 相对的两列机柜和顶架都将线束朝向中间的换热与配线列
        if (z==0) reverse(pose);
        int phase=((int)ticks+13*x+23*y+7*z)%40;
        boolean activity=running && phase!=0 && phase!=1 && phase!=15 && phase!=16 && phase!=17;
        mesh(tier,part).draw(pose.last(),out,light,overlay,activity);
        if (z==0) pose.popPose();
        if (part!=CHILLER) return;
        pose.pushPose();
        pose.translate(.5,12.25/16,.5);
        pose.mulPose(Axis.YP.rotationDegrees((running?ticks*(tier*3+1):0)+39*x));
        pose.translate(-.5,0,-.5);
        mesh(tier,ROTOR).draw(pose.last(),out,light,overlay,running);
        pose.popPose();
    }

    private static void collar(int tier,Direction side,PoseStack pose,VertexConsumer out,int light,int overlay) {
        pose.pushPose();
        pose.translate(.5,.5,.5);
        if (side==Direction.UP) pose.mulPose(Axis.XP.rotationDegrees(-90));
        else if (side==Direction.DOWN) pose.mulPose(Axis.XP.rotationDegrees(90));
        else pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
        // 套口比格面略低，彩色端盖位于 15.94/32 处，不能与格面或机架共面
        pose.scale(.992f,.992f,.987f);
        pose.translate(-.5,-.5,-.5);
        mesh(tier,COLLAR).draw(pose.last(),out,light,overlay,false);
        pose.popPose();
    }
}
