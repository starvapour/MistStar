package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import static cn.miststar.Conduits.*;

// 管内净孔为 12/32，流柱与接头四壁各留半个纹素
final class ConduitStream {
    private static final float R=5.5f/32,LO=.5f-R,HI=.5f+R;
    private static final ResourceLocation MIST=Cocoon.id("block/vapor_side");
    private static final ResourceLocation WATER=ResourceLocation.withDefaultNamespace("block/water_flow");
    private final Arm[] arms=new Arm[6];
    private double expires;

    record Style(boolean gas,ResourceLocation texture,int color,int emission) {
        static Style of(ConduitTrace trace) {
            if (trace.fluid()==Fluids.EMPTY) return new Style(true,MIST,trace.gasColor(),0);
            var stack=new FluidStack(trace.fluid(),1000);
            var type=stack.getFluidType();
            boolean vapor=type.isLighterThanAir();
            var client=IClientFluidTypeExtensions.of(trace.fluid());
            var sprite=client.getFlowingTexture(stack);
            if (sprite==null) sprite=client.getStillTexture(stack);
            if (sprite==null) sprite=vapor?MIST:WATER;
            return new Style(vapor,sprite,client.getTintColor(stack),type.getLightLevel(stack));
        }
    }

    private record Arm(Direction travel,Style style,double start,double end,double step) {
        float front(double now) { return (float)Math.min(1,(now-start)/step); }
        float back(double now) { return (float)Math.max(0,(now-end)/step); }
        boolean active(double now) { return now>=start && now<end+step; }
    }

    void receive(Direction in,Direction out,Style style,double time,double step) {
        update(in.getOpposite(),in,style,time,step);
        update(out,out,style,time,step);
        expires=Math.max(expires,time+10+step);
    }

    // 同一支路连续输送只续长尾端，分流时每个实际走过的端口各自计时
    private void update(Direction side,Direction travel,Style style,double time,double step) {
        var old=arms[side.ordinal()];
        boolean extend=old!=null && old.travel==travel && old.style.equals(style) && old.end>=time;
        arms[side.ordinal()]=new Arm(travel,style,extend?old.start:time,time+10,step);
    }

    boolean active(double now) {
        for (var arm:arms) if (arm!=null && arm.active(now)) return true;
        return false;
    }

    boolean expired(double now) { return now>=expires; }

    boolean render(ConduitEntity e,BlockState body,float partial,PoseStack.Pose pose,MultiBufferSource buffers,
                   int light,int overlay,boolean compact) {
        long tick=e.getLevel().getGameTime();
        double now=tick+(double)partial;
        if (expired(now)) return false;
        int mask=0;
        Arm first=null,turn=null;
        for (var side:SIDES) {
            int i=side.ordinal();
            var arm=arms[i];
            if (arm==null || !arm.active(now) || !body.getValue(LINKS[i])) continue;
            mask|=1<<i;
            if (first==null) first=arm;
            else if (arm.travel.getAxis()!=first.travel.getAxis()) turn=arm;
        }
        if (first==null) return true;
        boolean gas=first.style.gas;
        int period=gas?5:8;
        // 仅绘流柱正面，避免相邻管段背面排序差异造成横向色带；先于玻璃的固定批次提交。
        var layer=NeoForgeRenderTypes.getItemLayeredTranslucent(InventoryMenu.BLOCK_ATLAS);
        var mesh=new Mesh(pose,buffers.getBuffer(layer),light,overlay,(tick%period+partial)/period,ConduitGlass.Lane.of(e),compact);
        // 直通时整格只绘一次，方块边界共用同一流向和纹理相位
        if (turn==null && Integer.bitCount(mask)==2 && first.equals(arms[first.travel.ordinal()])
                && first.equals(arms[first.travel.getOpposite().ordinal()])) {
            mesh.draw(first,now,0,1);
            return true;
        }
        if (turn!=null && Integer.bitCount(mask)==2 && first.style.equals(turn.style)) {
            var a=SIDES[Integer.numberOfTrailingZeros(mask)];
            var b=ConduitGlass.turn(mask,a);
            var entry=first.travel==a?b:a;
            var exit=entry==a?b:a;
            var in=arms[entry.ordinal()];
            var out=arms[exit.ordinal()];
            if (in.travel==entry.getOpposite() && out.travel==exit) {
                mesh.elbow(in,out,now);
                return true;
            }
        }
        // 分支只绘一块共用中心，沿实际接通的面开孔，避免管内叠面闪烁
        Arm hub=null;
        for (var side:SIDES) {
            if ((mask&(1<<side.ordinal()))==0) continue;
            var arm=arms[side.ordinal()];
            if (side==arm.travel) mesh.draw(arm,now,HI,1);
            else mesh.draw(arm,now,0,LO);
            if (arm.front(now)>=LO && arm.back(now)<=HI && (hub==null || arm.end>hub.end)) hub=arm;
        }
        if (hub!=null) {
            mesh.style(hub.style);
            for (var normal:SIDES) {
                if ((mask&(1<<normal.ordinal()))!=0) continue;
                Direction travel=first.travel;
                if (normal.getAxis()==travel.getAxis()) {
                    if (turn==null) mesh.cap(normal,R);
                    else mesh.wall(normal,turn.travel,LO,HI);
                } else mesh.wall(normal,travel,LO,HI);
            }
        }
        return true;
    }

    private static final class Mesh {
        final PoseStack.Pose pose;
        final VertexConsumer out;
        final int light,overlay;
        final float shift;
        final ConduitGlass.Lane lane;
        final boolean compact;
        TextureAtlasSprite sprite;
        Style style;
        Direction run,other;
        int lit,deep,body,crest;

        Mesh(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,float shift,ConduitGlass.Lane lane,boolean compact) {
            this.pose=pose;
            this.out=out;
            this.light=light;
            this.overlay=overlay;
            this.shift=shift;
            this.lane=lane;
            this.compact=compact;
        }

        void style(Style next) {
            if (next.equals(style)) return;
            style=next;
            sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(next.texture);
            lit=LightTexture.pack(Math.max(LightTexture.block(light),next.emission),LightTexture.sky(light));
            body=ARGB32.opaque(next.color);
            deep=ARGB32.multiply(body,next.gas?0xb0d8d8d8:0xffb0b0b0);
            crest=ARGB32.lerp(next.gas?.52f:.32f,body,0xffffffff);
        }

        void draw(Arm arm,double now,float start,float end) {
            float a=Math.max(start,arm.back(now)),b=Math.min(end,arm.front(now));
            if (a>=b) return;
            style(arm.style);
            for (var normal:SIDES) if (normal.getAxis()!=arm.travel.getAxis()) wall(normal,arm.travel,a,b);
            if (a>start || other!=null && a==.5f && arm.back(now)==a) cap(arm.travel.getOpposite(),.5f-a);
            if (b<end || other!=null && b==.5f && arm.front(now)==b) cap(arm.travel,b-.5f);
        }

        void elbow(Arm in,Arm next,double now) {
            run=in.travel.getOpposite();
            other=next.travel;
            draw(in,now,0,.5f);
            other=run;
            run=next.travel;
            draw(next,now,.5f,1);
        }

        void cap(Direction n,float distance) {
            Direction across=n.getAxis()==Direction.Axis.Y?Direction.NORTH:Direction.UP;
            quad(n,across,distance,LO,HI,LO,HI,body,crest);
        }

        // 按图集边界切开滚动纹理，亮纹跟随介质从入口移动到出口
        void wall(Direction normal,Direction travel,float a,float b) {
            for (int tile=-1;tile<=0;tile++) {
                float base=tile+shift;
                if (base>=b || base+1<=a) continue;
                // 中景保留相同的纹理滚动相位和亮峰位置，以两面插值代替四段压光
                if (compact) {
                    band(normal,travel,a,b,base,0,.70f,deep,crest);
                    band(normal,travel,a,b,base,.70f,1,crest,deep);
                    continue;
                }
                band(normal,travel,a,b,base,0,.53f,deep,body);
                band(normal,travel,a,b,base,.53f,.70f,body,crest);
                band(normal,travel,a,b,base,.70f,.80f,crest,body);
                band(normal,travel,a,b,base,.80f,1,body,deep);
            }
        }

        void band(Direction normal,Direction travel,float a,float b,float base,float lo,float hi,int left,int right) {
            float start=Math.max(a,base+lo),end=Math.min(b,base+hi);
            if (start>=end) return;
            float s=start-base,t=end-base;
            quad(normal,travel,R,start,end,s,t,ARGB32.lerp((s-lo)/(hi-lo),left,right),ARGB32.lerp((t-lo)/(hi-lo),left,right));
        }

        void quad(Direction n,Direction along,float radius,float a,float b,float s,float t,int c1,int c2) {
            int nx=n.getStepX(),ny=n.getStepY(),nz=n.getStepZ();
            int dx=along.getStepX(),dy=along.getStepY(),dz=along.getStepZ();
            float x=.5f+radius*nx,y=.5f+radius*ny,z=.5f+radius*nz;
            float ux=R*(ny*dz-nz*dy),uy=R*(nz*dx-nx*dz),uz=R*(nx*dy-ny*dx);
            float ax=x+(a-.5f)*dx,ay=y+(a-.5f)*dy,az=z+(a-.5f)*dz;
            float bx=x+(b-.5f)*dx,by=y+(b-.5f)*dy,bz=z+(b-.5f)*dz;
            float u=sprite.getU(LO),v=sprite.getU(HI),from=sprite.getV(.998f-.996f*s),to=sprite.getV(.998f-.996f*t);
            vertex(ax-ux,ay-uy,az-uz,u,from,c1,n);
            vertex(bx-ux,by-uy,bz-uz,u,to,c2,n);
            vertex(bx+ux,by+uy,bz+uz,v,to,c2,n);
            vertex(ax+ux,ay+uy,az+uz,v,from,c1,n);
        }

        void vertex(float x,float y,float z,float u,float v,int color,Direction n) {
            if (other!=null) {
                // 与双层玻璃相同的斜切面。按距端口的比例收放沿轴坐标，
                // 纹理、明暗带、移动液面一起转弯，两半在中点共用同一条截线。
                float along=(x-.5f)*run.getStepX()+(y-.5f)*run.getStepY()+(z-.5f)*run.getStepZ();
                float across=(x-.5f)*other.getStepX()+(y-.5f)*other.getStepY()+(z-.5f)*other.getStepZ();
                float offset=(1-2*along)*across;
                x+=offset*run.getStepX();
                y+=offset*run.getStepY();
                z+=offset*run.getStepZ();
            }
            var vertex=lane==null?out.addVertex(pose,x,y,z):lane.vertex(out,pose,x,y,z,R);
            vertex.setColor(color).setUv(u,v).setOverlay(overlay)
                    .setLight(lit).setNormal(pose,n.getStepX(),n.getStepY(),n.getStepZ());
        }
    }
}
