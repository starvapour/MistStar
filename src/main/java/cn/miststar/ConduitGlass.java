package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

import static cn.miststar.Conduits.LINKS;
import static cn.miststar.Conduits.SIDES;

final class ConduitGlass {
    private static final float OUTER=7.75f,INNER=6.30f;
    private static final int OUTSIDE=0xffffffff,INSIDE=0xffbccfe0;
    private static Vertex[][] shapes;
    private static int[] outerCounts;
    private static final int[] COLORS={0xffffbb4a,0xff50adff,0xff57e0bb,0xffff7046,0xffc18bff};
    private static final float[] TRACKS={-7.5f,-6.5f,-5.5f,6.5f,5.5f};
    private static Vertex[][][] tracks,flatTracks;

    static int trackColor(int mask,int index) {
        if (index<0 || index>=COLORS.length) return -1;
        return (mask&1<<index)!=0?COLORS[index]:0xff293141;
    }

    // 四路偏移在任意轴的横截面上都恰好分占四角，物品走中央
    // 各轴共用同一段分段线性映射，弯头斜缝两侧顶点重合，方块边界保持原位
    record Lane(int x,int y,int z) {
        private static final Lane[] LANES={null,new Lane(-1,-1,-1),new Lane(1,1,-1),
                new Lane(-1,1,1),new Lane(1,-1,1)};

        static Lane of(ConduitEntity pipe) {
            return pipe.physical()==pipe?null:LANES[pipe.pipe().kind.ordinal()];
        }

        private float position(float value,int side,float radius) {
            float delta=value-.5f;
            float center=.5f+side*(3.625f/32);
            float half=1.325f/32;
            if (delta<-radius) return value*(center-half)/(.5f-radius);
            if (delta>radius) return 1-(1-value)*(1-center-half)/(.5f-radius);
            return center+delta*half/radius;
        }

        VertexConsumer vertex(VertexConsumer out,PoseStack.Pose pose,float px,float py,float pz,float radius) {
            return out.addVertex(pose,position(px,x,radius),position(py,y,radius),position(pz,z,radius));
        }
    }

    // 图集重载时按六面组合一次烘好。直管内外各四面，弯管仅在管芯与支臂交界处分段
    static void bake(TextureAtlasSprite sprite) {
        var baked=new Vertex[64][];
        var counts=new int[baked.length];
        for (int mask=0;mask<baked.length;mask++) {
            var corners=new ArrayList<Vertex>();
            for (var side:SIDES) panels(corners,sprite,mask,side,OUTER);
            counts[mask]=corners.size();
            for (var side:SIDES) panels(corners,sprite,mask,side,INNER);
            baked[mask]=corners.toArray(Vertex[]::new);
        }
        outerCounts=counts;
        shapes=baked;
    }

    // 两边的嵌条分装物流与信号，直通段没有横箍，转角与多通只在支臂上装条
    static void bakeTracks(TextureAtlasSprite sprite) {
        var baked=new Vertex[10][TRACKS.length][];
        var flat=new Vertex[10][TRACKS.length][];
        for (int part=0;part<baked.length;part++) {
            var run=part<6?SIDES[part|1]:part<9?SIDES[2*(part-6)+1]:Direction.UP;
            float start=part<6?(part%2==0?-16:8):part<9?-16:-3.8f;
            float end=part<6?(part%2==0?-8:16):part<9?16:3.8f;
            for (int index=0;index<TRACKS.length;index++) {
                var strip=new ArrayList<Vertex>(32);
                float offset=TRACKS[index];
                float base=part==9?9.01f:8.01f;
                float peak=base+(index<3?.34f:.46f);
                for (var n:SIDES) if (n.getAxis()!=run.getAxis()) {
                    // 每条嵌件由两片斜面压合，未安装的通道露出底下的暗槽
                    for (int side=0;side<2;side++) {
                        float left=offset+(side-1)*.45f,right=offset+side*.45f;
                        float h0=side==0?base:peak,h1=side==0?peak:base;
                        rib(strip,sprite,n,run,h0,start,left,0,side*.5f,index);
                        rib(strip,sprite,n,run,h0,end,left,1,side*.5f,index);
                        rib(strip,sprite,n,run,h1,end,right,1,(side+1)*.5f,index);
                        rib(strip,sprite,n,run,h1,start,right,0,(side+1)*.5f,index);
                    }
                }
                baked[part][index]=strip.toArray(Vertex[]::new);
                // 两片斜面外缘共面，中景直接复用两端的四个顶点
                var ribbon=new Vertex[16];
                for (int i=0;i<16;i+=4) {
                    ribbon[i]=strip.get(i*2);
                    ribbon[i+1]=strip.get(i*2+1);
                    ribbon[i+2]=strip.get(i*2+6);
                    ribbon[i+3]=strip.get(i*2+7);
                }
                flat[part][index]=ribbon;
            }
        }
        flatTracks=flat;
        tracks=baked;
    }

    private static void rib(List<Vertex> vertices,TextureAtlasSprite sprite,Direction n,Direction run,
                            float height,float t,float edge,int u,float v,int channel) {
        int nx=n.getStepX(),ny=n.getStepY(),nz=n.getStepZ();
        int ax=run.getStepX(),ay=run.getStepY(),az=run.getStepZ();
        float x=16+nx*height+t*ax+edge*(ny*az-nz*ay);
        float y=16+ny*height+t*ay+edge*(nz*ax-nx*az);
        float z=16+nz*height+t*az+edge*(nx*ay-ny*ax);
        vertices.add(new Vertex(x/32,y/32,z/32,sprite.getU(.02f+.96f*u),sprite.getV(.02f+.96f*v),n,COLORS[channel]));
    }

    static void tracks(BlockState state,int channels,PoseStack.Pose pose,MultiBufferSource buffers,int light,int overlay,boolean flat) {
        if (tracks==null || channels==0) return;
        int mask=0;
        for (int i=0;i<LINKS.length;i++) if (state.getValue(LINKS[i])) mask|=1<<i;
        int parts=switch (mask) {
            case 0 -> 1<<9;
            case 3 -> 1<<6;
            case 12 -> 1<<7;
            case 48 -> 1<<8;
            default -> mask;
        };
        var out=buffers.getBuffer(Sheets.cutoutBlockSheet());
        var scratch=ItemFaceBatch.supported(out)?new Vector3f():null;
        for (;parts!=0;parts&=parts-1) {
            var strips=(flat?flatTracks:tracks)[Integer.numberOfTrailingZeros(parts)];
            for (int bits=channels;bits!=0;bits&=bits-1) {
                var vertices=strips[Integer.numberOfTrailingZeros(bits)];
                draw(vertices,vertices.length,pose,out,light,overlay,scratch);
            }
        }
    }

    private static boolean linked(int mask,Direction d) {
        return (mask&(1<<d.ordinal()))!=0;
    }

    // 弯头两条臂各取一半。以朝外的 run 为轴，切口上该轴坐标等于另一臂坐标。
    // 同一个斜截面同时供玻璃内外壁与导芯使用，接缝处没有盖板或重叠的中心方片。
    static Direction turn(int mask,Direction run) {
        if (Integer.bitCount(mask)!=2 || linked(mask,run.getOpposite())) return null;
        return SIDES[Integer.numberOfTrailingZeros(mask^(1<<run.ordinal()))];
    }

    static float miter(Direction n,Direction run,Direction other,float radius,float edge) {
        if (n==other) return radius;
        if (n==other.getOpposite()) return -radius;
        // 平面上与管轴正交的边向量为 n × run。
        return edge*((n.getStepY()*run.getStepZ()-n.getStepZ()*run.getStepY())*other.getStepX()
                +(n.getStepZ()*run.getStepX()-n.getStepX()*run.getStepZ())*other.getStepY()
                +(n.getStepX()*run.getStepY()-n.getStepY()*run.getStepX())*other.getStepZ());
    }

    private static void panels(List<Vertex> out,TextureAtlasSprite sprite,int mask,Direction normal,float r) {
        if (Integer.bitCount(mask)==2) {
            var first=SIDES[Integer.numberOfTrailingZeros(mask)];
            var second=turn(mask,first);
            if (second!=null) {
                corner(out,sprite,normal,first,second,r,true);
                corner(out,sprite,normal,second,first,r,false);
                return;
            }
        }
        boolean open=linked(mask,normal);
        Direction tangent=null;
        if (!open) {
            for (var d:SIDES) if (linked(mask,d) && d.getAxis()!=normal.getAxis()) {
                if (tangent!=null && tangent.getAxis()!=d.getAxis()) {
                    tangent=null;
                    break;
                }
                tangent=d;
            }
            if (tangent!=null) {
                panel(out,sprite,normal,tangent,r,linked(mask,tangent.getOpposite())?-16:-r,16,false);
                return;
            }
            var right=normal.getAxis()==Direction.Axis.X?Direction.SOUTH:Direction.EAST;
            panel(out,sprite,normal,right,r,-r,r,true);
        }
        // 开口方向不留横截面。两臂相交时，各自的外壁和内壁都恰好收至相应半径
        for (var d:SIDES) if (linked(mask,d) && d.getAxis()!=normal.getAxis())
            panel(out,sprite,normal,d,r,r,16,false);
    }

    private static void corner(List<Vertex> out,TextureAtlasSprite sprite,Direction n,Direction run,
                               Direction other,float r,boolean incoming) {
        if (n.getAxis()==run.getAxis()) return;
        boolean inner=r==INNER;
        float edge=inner?r:-r;
        float mid=inner?24:16, span=inner?7.94f:15.94f;
        float u0=sprite.getU(mid/32),u1=sprite.getU((mid+(incoming?-span:span))/32);
        float base=inner?16:0;
        float v0=sprite.getV((base+(incoming==inner?.06f:15.94f))/32);
        float v1=sprite.getV((base+(incoming==inner?15.94f:.06f))/32);
        point(out,n,run,r,miter(n,run,other,r,edge),edge,u0,v0);
        point(out,n,run,r,16,edge,u1,v0);
        point(out,n,run,r,16,-edge,u1,v1);
        point(out,n,run,r,miter(n,run,other,r,-edge),-edge,u0,v1);
    }

    private static void panel(List<Vertex> out,TextureAtlasSprite sprite,Direction n,Direction run,
                              float r,float start,float end,boolean center) {
        // 两端接头共享同一方向的压光，接入弯头时也保持上亮下暗
        if (n.getStepZ()*run.getStepX()-n.getStepX()*run.getStepZ()<0
                || run==Direction.DOWN || n.getAxis()==Direction.Axis.Y && run.getAxisDirection()==Direction.AxisDirection.NEGATIVE) {
            run=run.getOpposite();
            float previous=start;
            start=-end;
            end=-previous;
        }
        boolean inner=r==INNER;
        float u=inner?16:center?0:16+start;
        float v=inner || center?16:0;
        float width=inner || center?16:end-start;
        float u0=sprite.getU((u+.06f)/32),u1=sprite.getU((u+width-.06f)/32);
        float v0=sprite.getV((v+.06f)/32),v1=sprite.getV((v+15.94f)/32);
        float low=inner?r:-r;
        point(out,n,run,r,start,low,u0,inner?v0:v1);
        point(out,n,run,r,end,low,u1,inner?v0:v1);
        point(out,n,run,r,end,-low,u1,inner?v1:v0);
        point(out,n,run,r,start,-low,u0,inner?v1:v0);
    }

    private static void point(List<Vertex> out,Direction n,Direction run,float r,float dist,float side,float u,float v) {
        int nx=n.getStepX(),ny=n.getStepY(),nz=n.getStepZ();
        int dx=run.getStepX(),dy=run.getStepY(),dz=run.getStepZ();
        float x=16+r*nx+dist*dx+side*(ny*dz-nz*dy);
        float y=16+r*ny+dist*dy+side*(nz*dx-nx*dz);
        float z=16+r*nz+dist*dz+side*(nx*dy-ny*dx);
        out.add(new Vertex(x/32,y/32,z/32,u,v,r==INNER?n.getOpposite():n,r==INNER?INSIDE:OUTSIDE));
    }

    private record Vertex(float x,float y,float z,float u,float v,Direction normal,int color) {
        void draw(PoseStack.Pose pose,VertexConsumer out,int light,int overlay) {
            out.addVertex(pose,x,y,z).setColor(color).setUv(u,v).setOverlay(overlay).setLight(light)
                    .setNormal(pose,normal.getStepX(),normal.getStepY(),normal.getStepZ());
        }
    }

    // 同一图层各段共用临时向量，每个四边形先取完整精度的变换法线，再依次变换四个顶点
    private static void draw(Vertex[] vertices,int count,PoseStack.Pose pose,VertexConsumer out,int light,int overlay,
                             Vector3f scratch) {
        if (scratch==null) {
            for (int i=0;i<count;i++) vertices[i].draw(pose,out,light,overlay);
            return;
        }
        for (int i=0;i<count;i+=4) {
            var side=vertices[i].normal;
            pose.transformNormal(side.getStepX(),side.getStepY(),side.getStepZ(),scratch);
            float nx=scratch.x,ny=scratch.y,nz=scratch.z;
            for (int j=i;j<i+4;j++) {
                var v=vertices[j];
                pose.pose().transformPosition(v.x,v.y,v.z,scratch);
                out.addVertex(scratch.x,scratch.y,scratch.z,v.color,v.u,v.v,overlay,light,nx,ny,nz);
            }
        }
    }

    static void render(BlockState state,PoseStack.Pose pose,MultiBufferSource buffers,int light,int overlay,boolean outerOnly) {
        if (shapes==null) return;
        int mask=0;
        for (int i=0;i<LINKS.length;i++) if (state.getValue(LINKS[i])) mask|=1<<i;
        var out=buffers.getBuffer(Sheets.translucentCullBlockSheet());
        var vertices=shapes[mask];
        int count=outerOnly?outerCounts[mask]:vertices.length;
        draw(vertices,count,pose,out,light,overlay,ItemFaceBatch.supported(out)?new Vector3f():null);
    }
}
