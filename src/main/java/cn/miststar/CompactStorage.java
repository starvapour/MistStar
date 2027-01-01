package cn.miststar;

import cn.miststar.Storage.Kind;
import cn.miststar.StorageRenderer.Assembly;
import cn.miststar.StorageRenderer.Port;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.phys.Vec3;

// 只保存六面外墙的图块编号与采光。端口直接替换一格，仓量变化不重建外墙
final class CompactStorage {
    private static final int GAUGE=8,LABEL=9,METER=10,PIPE=11,PORT=12,CELL=18,BIN=19,DOOR=20;
    private static final int PRESSURE=29,FLOOR=31,PLATE=32,CORNER=35,TERMINAL=36,BUS=37,
            CLAMP=38,DUCT=39,VALVE=40,VENT=41,LOCK=42,RIB=43,BAND=44,BUCKLE=45;
    private static final int CHARGE=49,EDGE=50,GREEN=51,RED=52,WHITE=53,LAMP=54,BOTH=55;
    private static final int WINDOW=-1,GAS=-2;
    private final Face[] faces=new Face[6];

    CompactStorage(Assembly m) {
        for (var direction:Direction.values()) faces[direction.ordinal()]=new Face(m,direction);
        for (var port:m.sockets) faces[port.face().ordinal()].socket(port);
    }

    private static int roof(Kind kind,int u,int v,int width,int depth) {
        boolean side=u==0 || u==width-1,end=v==0 || v==depth-1;
        if (side && end) return CORNER;
        if (end) return kind==Kind.POWER?TERMINAL:33;
        if (kind==Kind.POWER) return side?34:BUS;
        if (v==depth/2) {
            if (kind==Kind.ITEM) return u==width/2?LOCK:CLAMP;
            if (kind==Kind.GAS) {
                if (u==width/2-1) return VENT;
                if (u==width/2+1) return VALVE;
            } else if (u==width/2) return VALVE;
            return DUCT;
        }
        if (side) return 34;
        return switch (kind) {
            case LIQUID -> WINDOW;
            case GAS -> RIB;
            default -> PLATE;
        };
    }

    private static int tile(Kind kind,Direction dir,int u,int v,int width,int height) {
        if (dir==Direction.DOWN) return FLOOR;
        if (dir==Direction.UP) return roof(kind,u,v,width,height);
        boolean front=dir==Direction.SOUTH,gas=kind==Kind.GAS,window=gas || kind==Kind.LIQUID;
        if (v==0) {
            if (u==width/2) return front && kind==Kind.ITEM?LABEL:GAUGE;
            return u==0?0:u==width-1?2:window?1:48;
        }
        if (v==height-1) {
            if (gas) return u==0?46:u==width-1?47:front && u==width/2?PRESSURE:28;
            return u==0?5:u==width-1?7:window?6:30;
        }
        if (u==0) return window && (front || dir==Direction.EAST)?METER:3;
        if (u==width-1) return window && (dir==Direction.EAST || dir==Direction.NORTH)?PIPE:4;
        if (window) return gas?GAS:WINDOW;
        if (kind==Kind.POWER) return CELL;
        int gate=Math.min(3,width-2),left=(width-gate)/2,right=left+gate;
        if (front && u>=left && u<right)
            return DOOR+(u==left?1:0)+(u==right-1?2:0)+(v==height-2?4:0);
        return BIN;
    }

    void draw(Assembly m,StorageCore core,PoseStack.Pose pose,MultiBufferSource buffers,Vec3 eye,
              int light,int overlay,float fill,int tint,boolean overflow,int range) {
        var sprite=CompactModels.sprite("storage");
        if (sprite==null) return;
        var out=buffers.getBuffer(Sheets.solidBlockSheet());
        int emission=fill<=0 || m.sample.isEmpty()?0:m.sample.getFluidType().getLightLevel(m.sample);
        var draw=new Paint(pose,out,overlay,sprite.getU0(),sprite.getV0(),(sprite.getU1()-sprite.getU0())/512,
                (sprite.getV1()-sprite.getV0())/512,m.tier,fill,tint,emission,overflow);
        for (var face:faces) {
            if (eye!=null && !face.visible(eye)) continue;
            if (core!=null) face.sample(m,core,light,range);
            face.draw(draw,core,light);
        }
    }

    private record Paint(PoseStack.Pose pose,VertexConsumer out,int overlay,float startU,float startV,
                         float scaleU,float scaleV,int tier,float fill,int tint,int emission,boolean overflow) {}

    private static final class Face {
        // 法线、向右和向上三个方向均在整座仓库的局部坐标中
        final int nx,ny,nz,rx,rz,uy,uz,x,y,z,width,height;
        final byte[] tiles;
        final int[] lights;
        Port[] ports;
        long lastLight=Long.MIN_VALUE;

        Face(Assembly m,Direction direction) {
            nx=direction.getStepX();
            ny=direction.getStepY();
            nz=direction.getStepZ();
            rx=ny==0?nz:1;
            rz=-nx;
            uy=ny==0?1:0;
            uz=-ny;
            x=nx>0 || rx<0?m.width:0;
            y=ny>0?m.height:0;
            z=nz>0 || rz<0 || uz<0?m.depth:0;
            width=rx==0?m.depth:m.width;
            height=uy==0?m.depth:m.height;
            tiles=new byte[width*height];
            lights=new int[tiles.length];
            for (int v=0;v<height;v++) for (int u=0;u<width;u++)
                tiles[v*width+u]=(byte)tile(m.kind,direction,u,v,width,height);
        }

        void socket(Port port) {
            if (ports==null) ports=new Port[tiles.length];
            int u=rx==1?port.x():rx==-1?width-1-port.x():rz==1?port.z():width-1-port.z();
            int v=uy==1?port.y():uz==1?port.z():height-1-port.z();
            ports[v*width+u]=port;
        }

        boolean visible(Vec3 eye) {
            return nx*(eye.x-16*x)+ny*(eye.y-16*y)+nz*(eye.z-16*z)>=-.1;
        }

        // 在可见外墙外侧采光，背面不轮询。首次进入视野时补齐该面，远景分八刻更新
        void sample(Assembly m,StorageCore core,int light,int range) {
            var level=core.getLevel();
            long tick=level.getGameTime();
            if (tick==lastLight) return;
            int interval=range>=2?8:4;
            boolean refresh=lastLight==Long.MIN_VALUE || tick-lastLight>interval;
            lastLight=tick;
            var pos=new BlockPos.MutableBlockPos();
            var right=m.front.getCounterClockWise();
            int a=x-(nx<0 || rx<0?1:0)-m.width/2;
            int b=y-(ny<0?1:0)-1;
            int c=z-(nz<0 || rz<0 || uz<0?1:0)-m.depth+1;
            for (int v=0;v<height;v++) for (int u=0;u<width;u++) {
                if (!refresh && ((tick+u+v)&(interval-1))!=0) continue;
                pos.set(m.origin).move(right,a+rx*u).move(m.front,c+rz*u+uz*v).move(Direction.UP,b+uy*v);
                lights[v*width+u]=level.hasChunkAt(pos)?LevelRenderer.getLightColor(level,pos):light;
            }
        }

        void draw(Paint p,StorageCore core,int light) {
            float level=1+(p.fill>0?Math.max(.015f,p.fill*(height-2)):0);
            for (int v=0;v<height;v++) for (int u=0;u<width;u++) {
                int i=v*width+u,id=tiles[i],lit=core==null?light:lights[i];
                if (ports!=null && ports[i]!=null) {
                    var port=StorageRenderer.port(ports[i],core);
                    id=PORT;
                    if (port!=null && port.mode()!=0) {
                        id=port.mode()==3?BOTH:PORT+2*port.mode()+(port.active?1:0);
                        lit=LightTexture.pack(Math.max(11,LightTexture.block(lit)),LightTexture.sky(lit));
                    }
                }
                if (id<0) {
                    window(p,u,v,lit,level,id==GAS);
                    continue;
                }
                panel(p,u,v,id,lit,-1,0,0,16,16,false);
                if (p.tier==4 && (id==3 || id==4 || id==METER || id==PIPE))
                    panel(p,u,v,LAMP,LightTexture.FULL_BRIGHT,-1,7,2,9,16,true);
                if (p.fill<=0) continue;
                int bright=LightTexture.FULL_BRIGHT;
                if (id==GAUGE || id==PRESSURE)
                    panel(p,u,v,p.overflow?RED:GREEN,bright,-1,3,8,3+10*p.fill,10,true);
                if (id==METER && level>v)
                    panel(p,u,v,p.overflow?RED:WHITE,bright,p.overflow?-1:p.tint,11,0,13,Math.min(16,16*(level-v)),true);
                if (id==CELL && level>v) {
                    int bars=Math.clamp((int)Math.ceil(4*(level-v)-.5),v==1?1:0,4);
                    if (bars>0) panel(p,u,v,CHARGE,bright,-1,5,2,11,bars*4,true);
                }
                if (id==BIN && level>v+6/16f)
                    panel(p,u,v,EDGE,lit,-1,6,6,9,9,true);
            }
        }

        // 气体铺满整窗，以浓淡表示压力。液面在对应分片内切开，不额外绘制内壁
        private void window(Paint p,int u,int v,int light,float level,boolean gas) {
            int lit=LightTexture.pack(Math.max(p.emission,LightTexture.block(light)),LightTexture.sky(light));
            int empty=0xff486480;
            if (gas) {
                float density=(.25f+.75f*p.fill)*Math.min(1,p.fill*24);
                int color=ARGB32.lerp(density,empty,p.tint);
                int low=ARGB32.lerp(.18f*(v-1)/(height-2),color,-1);
                int high=ARGB32.lerp(.18f*v/(height-2),color,-1);
                glass(p,u,v,lit,low,high,0,1,true);
                if (v%2==0)
                    panel(p,u,v,u==width/2?BUCKLE:BAND,light,-1,0,5,16,11,true);
            } else if (ny>0) {
                int color=ARGB32.lerp(.72f*p.fill,empty,p.tint);
                glass(p,u,v,lit,color,color,0,1,false);
            } else {
                float h=Math.clamp(level-v,0,1);
                if (h<1) glass(p,u,v,light,empty,empty,h,1,false);
                if (h>0) {
                    int bottom=ARGB32.multiply(p.tint,0xffb4cde8);
                    int top=ARGB32.multiply(p.tint,0xfff1faff);
                    int low=ARGB32.lerp((v-1)/(level-1),bottom,top);
                    int high=ARGB32.lerp((v+h-1)/(level-1),bottom,top);
                    glass(p,u,v,lit,low,high,0,h,false);
                    if (v+h==level) panel(p,u,v,WHITE,lit,ARGB32.lerp(.33f,p.tint,-1),
                            0,Math.max(0,h*16-1),16,h*16,true);
                }
            }
        }

        private void glass(Paint p,int u,int v,int light,int low,int high,float bottom,float top,boolean gas) {
            int a=(gas?384:128)+16*u-8*width,b=384-16*v+8*height;
            rect(p,u,v+bottom,u+1,v+top,a,b-16*bottom,a+16,b-16*top,low,high,light,false);
        }

        private void panel(Paint p,int u,int v,int id,int light,int color,
                           float left,float bottom,float right,float top,boolean raised) {
            int a=(id&31)*16,b=(2*p.tier+(id>>5)+1)*16;
            rect(p,u+left/16,v+bottom/16,u+right/16,v+top/16,
                    a+.12f+.985f*left,b-.12f-.985f*bottom,a+.12f+.985f*right,b-.12f-.985f*top,
                    color,color,light,raised);
        }

        private void rect(Paint p,float a,float b,float c,float d,float u0,float v0,float u1,float v1,
                          int low,int high,int light,boolean raised) {
            float inset=raised?.001f:.004f;
            float left=p.startU+p.scaleU*u0,right=p.startU+p.scaleU*u1;
            float bottom=p.startV+p.scaleV*v0,top=p.startV+p.scaleV*v1;
            vertex(p,a,b,inset,left,bottom,low,light);
            vertex(p,c,b,inset,right,bottom,low,light);
            vertex(p,c,d,inset,right,top,high,light);
            vertex(p,a,d,inset,left,top,high,light);
        }

        private void vertex(Paint p,float a,float b,float inset,float u,float v,int color,int light) {
            p.out.addVertex(p.pose,x+rx*a-nx*inset,y+uy*b-ny*inset,z+rz*a+uz*b-nz*inset)
                    .setColor(color).setUv(u,v).setOverlay(p.overlay).setLight(light).setNormal(p.pose,nx,ny,nz);
        }
    }
}
