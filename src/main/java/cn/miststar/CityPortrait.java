package cn.miststar;

import com.mojang.blaze3d.platform.Lighting;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 具名发信人的图鉴预览。只为已打开的角色页烘焙模型，无需创建世界实体。 */
final class CityPortrait {
    private Rig current;
    private float yaw,pitch,zoom=1;

    void reset() {
        yaw=pitch=0;
        zoom=1;
    }

    void drag(double dx,double dy) {
        yaw+=dx*2;
        pitch=Math.clamp(pitch+(float)dy,-75f,75f);
    }

    void zoom(double dy) { zoom=Math.clamp(zoom+(float)dy*.1f,.4f,2.4f); }

    void draw(GuiGraphics g,int left,int top,String entry) {
        if (current==null || !current.key.equals(entry)) current=load(entry);
        g.fill(178,59,297,167,0xff0a1f2e);
        g.enableScissor(left+178,top+59,left+297,top+167);
        g.flush();
        Lighting.setupForEntityInInventory();
        var pose=g.pose();
        pose.pushPose();
        try {
            var turn=new Quaternionf().rotateX((pitch-3)*Mth.DEG_TO_RAD)
                    .rotateY((yaw+(current.orb==null?14:0))*Mth.DEG_TO_RAD);
            float scale=current.baseScale*zoom;
            pose.translate(237.5,113,320);
            pose.scale(scale,scale,-scale);
            pose.mulPose(turn);
            // 绕躯干的固定中轴转动，向后伸展的发束不改变旋转中心。
            pose.translate(0,current.centerY-1.5f,0);
            current.animate();
            current.root.render(pose,g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(current.texture)),
                    LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            g.flush();
        } finally {
            pose.popPose();
            Lighting.setupFor3DItems();
            g.disableScissor();
        }
    }

    private static Rig load(String key) {
        return load(key,Cocoon.id("textures/gui/portraits/"+key+".png"),null);
    }

    // 实体另行烘焙，并按骨骼和最大面的实际面积筛选中远景细节。图鉴始终保留全部部件。
    interface Detail {
        void inspect(String bone,ModelPart cube,float area);
    }

    static Rig load(String key,ResourceLocation texture,Detail detail) {
        var path=Cocoon.id("portraits/"+key+".bin");
        var resource=Minecraft.getInstance().getResourceManager().getResource(path).orElseThrow();
        try (var in=new DataInputStream(new BufferedInputStream(resource.open()))) {
            return new Rig(key,texture,in,detail);
        } catch (IOException ex) {
            throw new UncheckedIOException(key,ex);
        }
    }

    private record Track(ModelPart joint,float step,float[] samples) {
        void pose(float seconds) {
            float at=seconds/step%(samples.length/3-1);
            int i=(int)at,a=i*3;
            joint.xRot=Mth.lerp(at-i,samples[a],samples[a+3]);
            joint.yRot=Mth.lerp(at-i,samples[a+1],samples[a+4]);
            joint.zRot=Mth.lerp(at-i,samples[a+2],samples[a+5]);
        }
    }

    private record Strand(ModelPart joint,float phase,float amplitude) {
        void pose(float time) {
            joint.xRot=amplitude*Mth.sin(time*1.21f+phase);
            joint.yRot=amplitude*Mth.cos(time*1.63f+phase);
        }
    }

    static final class Rig {
        final String key;
        final ResourceLocation texture;
        final ModelPart root,body,head,open,lowered,shut,orb;
        final float centerY,baseScale;
        final List<Track> tracks=new ArrayList<>();
        final List<Strand> hair=new ArrayList<>();
        private final Map<String,ModelPart> map=new HashMap<>();
        final long start=Util.getMillis();

        Rig(String key,ResourceLocation texture,DataInputStream in,Detail detail) throws IOException {
            this.key=key;
            this.texture=texture;
            if (in.readInt()!=0x50444131) throw new IOException("Portrait format");
            int w=in.readUnsignedShort(),h=in.readUnsignedShort();
            int count=in.readUnsignedShort(),cubes=in.readUnsignedShort();
            var low=vector(in);
            var high=vector(in);
            centerY=(low.y+high.y)*.5f;
            // 只按站姿宽高确定一次取景比例。俯仰时投影缩短，不能再放大到填满窗口。
            baseScale=Math.min(109f/(high.x-low.x),94f/(high.y-low.y));
            var mesh=new MeshDefinition();
            var joints=new PartDefinition[count];
            var parents=new int[count];
            var names=new String[count];
            var visible=new boolean[count];
            for (int i=0;i<count;i++) {
                names[i]=in.readUTF();
                parents[i]=in.readShort();
                visible[i]=in.readBoolean();
                var parent=parents[i]<0?mesh.getRoot():joints[parents[i]];
                joints[i]=parent.addOrReplaceChild(names[i],CubeListBuilder.create(),
                        PartPose.offset(in.readFloat(),in.readFloat(),in.readFloat()));
            }
            var holder=new int[cubes];
            var scales=new Vector3f[cubes];
            var area=detail==null?null:new float[cubes];
            for (int i=0;i<cubes;i++) {
                holder[i]=in.readUnsignedShort();
                int u=in.readUnsignedShort(),v=in.readUnsignedShort();
                int x=in.readUnsignedShort(),y=in.readUnsignedShort(),z=in.readUnsignedShort();
                var pivot=PartPose.offsetAndRotation(in.readFloat(),in.readFloat(),in.readFloat(),
                        in.readFloat(),in.readFloat(),in.readFloat());
                scales[i]=vector(in);
                if (detail!=null) {
                    float a=x*scales[i].x,b=y*scales[i].y,c=z*scales[i].z;
                    area[i]=Math.max(a*b,Math.max(a*c,b*c));
                }
                var part=CubeListBuilder.create().texOffs(u,v).addBox(-x*.5f,-y*.5f,-z*.5f,x,y,z);
                joints[holder[i]].addOrReplaceChild("cube_"+i,part,pivot);
            }
            root=LayerDefinition.create(mesh,w,h).bakeRoot();
            var pieces=new ModelPart[count];
            for (int i=0;i<count;i++) {
                var parent=parents[i]<0?root:pieces[parents[i]];
                var part=pieces[i]=parent.getChild(names[i]);
                part.visible=visible[i];
                map.put(names[i],part);
                if (names[i].startsWith("live_") || names[i].startsWith("filament_")) {
                    var section=names[i].split("_");
                    float phase=Integer.parseInt(section[1])*1.8f-Integer.parseInt(section[2])*.55f;
                    float amount=key.equals("daoxue")?.0035f:section[0].equals("filament")?.022f:.009f;
                    hair.add(new Strand(part,phase,amount));
                }
            }
            for (int i=0;i<cubes;i++) {
                var part=pieces[holder[i]].getChild("cube_"+i);
                part.xScale=scales[i].x;
                part.yScale=scales[i].y;
                part.zScale=scales[i].z;
                if (detail!=null) detail.inspect(names[holder[i]],part,area[i]);
            }
            body=map.get("body");
            head=map.get("head");
            open=map.get("eyes_open");
            lowered=map.get("eyes_lowered");
            shut=map.get("eyes_shut");
            orb=map.get("world");
            int n=in.readUnsignedShort();
            for (int i=0;i<n;i++) {
                var part=pieces[in.readUnsignedShort()];
                var samples=new float[3*in.readUnsignedShort()];
                float step=in.readFloat();
                for (int j=0;j<samples.length;j++) samples[j]=in.readFloat();
                tracks.add(new Track(part,step,samples));
            }
        }

        ModelPart bone(String name) { return java.util.Objects.requireNonNull(map.get(name),name); }

        void play(float time) {
            for (var track:tracks) track.pose(time);
        }

        private static Vector3f vector(DataInputStream in) throws IOException {
            return new Vector3f(in.readFloat(),in.readFloat(),in.readFloat());
        }

        void animate() {
            float time=(Util.getMillis()-start)*.001f;
            float blink=time%4.7f;
            open.visible=blink<4.5f;
            shut.visible=blink>=4.55f && blink<4.65f;
            lowered.visible=!open.visible && !shut.visible;
            head.xRot=.018f*Mth.sin(time*1.61f);
            body.zRot=.008f*Mth.cos(time*1.13f);
            play(time);
            for (var strand:hair) strand.pose(time);
            if (orb!=null) orb.yRot=.22f*Mth.sin(time*.65f);
            else if (!hair.isEmpty()) root.y=.37f*Mth.sin(time*1.83f);
        }
    }
}
