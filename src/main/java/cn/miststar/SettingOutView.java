package cn.miststar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import static cn.miststar.SettingOut.*;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class SettingOutView {
    private record Mark(BlockPos pos,int x,int y) {}
    private record Plan(Guide guide,List<Mark> marks,long expires) {}
    private static final EnumMap<Tool,Plan> PLANS=new EnumMap<>(Tool.class);

    static void register() {
        for(var tool:Tool.values()) {
            ItemPropertyFunction state=(stack,world,holder,seed)->{
                var plan=PLANS.get(tool);
                if(plan==null || holder==null || holder!=Minecraft.getInstance().player
                        || stack!=holder.getMainHandItem() && stack!=holder.getOffhandItem()) return 0;
                return switch(tool) {
                    case LINE -> 1;
                    case COMPASS -> plan.guide.alternate()?1:2;
                    case DIVIDER -> plan.guide.alternate()?2:1;
                };
            };
            ItemProperties.register(Wildlife.get(tool.id),Cocoon.id(tool.id+"_stage"),state);
        }
    }

    static void receive(Guide g) {
        var level=Minecraft.getInstance().level;
        if(level==null || g.ticks()==0) {
            PLANS.remove(g.tool());
            return;
        }
        var marks=new ArrayList<Mark>();
        switch(g.tool()) {
            case LINE -> {
                int width=g.width(),height=g.height();
                var corner=new BlockPos(Math.min(g.first().getX(),g.last().getX()),
                        Math.min(g.first().getY(),g.last().getY()),Math.min(g.first().getZ(),g.last().getZ()));
                // 从画面左下角沿面内两轴展开，无论先点哪个端点都只收一次角格
                if(g.right().getAxisDirection()==Direction.AxisDirection.NEGATIVE)
                    corner=corner.relative(g.right().getOpposite(),width-1);
                if(g.up()==Direction.NORTH) corner=corner.south(height-1);
                for(int x=0;x<width;x++) for(int y=0;y<height;y++) {
                    if(x==0 || y==0 || x==width-1 || y==height-1)
                        marks.add(new Mark(corner.relative(g.right(),x).relative(g.up(),y),x,y));
                }
            }
            case COMPASS -> {
                int r=g.size();
                for(int y=g.alternate()?0:-r;y<=r;y++) for(int x=-r;x<=r;x++)
                    if(rim(r,x,y)) marks.add(new Mark(g.first().relative(g.right(),x).relative(g.up(),y),x,y));
            }
            case DIVIDER -> {
                for(int i=0;i<=(g.pending()?0:g.size());i++) {
                    var q=g.column(i);
                    marks.add(new Mark(q,i,i==0?0:q.distManhattan(g.column(i-1))));
                }
            }
        }
        PLANS.put(g.tool(),new Plan(g,marks,level.getGameTime()+g.ticks()));
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if(event.getLevel().isClientSide()) PLANS.clear();
    }

    @SubscribeEvent public static void expire(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || !mc.player.isAlive()) PLANS.clear();
        else if(!PLANS.isEmpty()) PLANS.values().removeIf(plan->mc.level.getGameTime()>=plan.expires);
    }

    // 在投影面内绘制小刻线，先减去摄像机坐标再转为单精度
    private static final class Pen {
        final BufferBuilder buffer;
        final Direction right,up;
        float x,y,z;

        Pen(BufferBuilder buffer,Guide g) {
            this.buffer=buffer;
            right=g.right();
            up=g.tool()==Tool.DIVIDER?right.getCounterClockWise():g.up();
        }

        void point(float a,float b,int color) {
            buffer.addVertex(x+right.getStepX()*a+up.getStepX()*b,y+up.getStepY()*b,
                    z+right.getStepZ()*a+up.getStepZ()*b).setColor(color);
        }

        void bar(float left,float bottom,float right,float top,int color) {
            point(left,bottom,color);
            point(right,bottom,color);
            point(right,top,color);
            point(left,top,color);
        }

        void line(Guide g,Mark m,int alpha) {
            boolean edgeX=m.x==0 || m.x==g.width()-1;
            boolean edgeY=m.y==0 || m.y==g.height()-1;
            float t=(float)m.pos.distManhattan(g.first())/Math.max(1,g.length());
            int color=alpha<<24|0xFF0000|(int)(64+t*170)<<8|(int)(180-t*68);
            if(edgeY && g.width()>1) bar(m.x==0?0:-.5f,-.035f,m.x==g.width()-1?0:.5f,.035f,color);
            if(edgeX && g.height()>1) bar(-.035f,m.y==0?0:-.5f,.035f,m.y==g.height()-1?0:.5f,color);
            if(edgeX && edgeY) {
                bar(-.15f,-.12f,.15f,.12f,color);
                bar(-.065f,-.055f,.065f,.055f,alpha<<24|0xFFF8D5);
            } else if((edgeX?m.y:m.x)%4==0) bar(-.085f,-.085f,.085f,.085f,color);
        }

        void arc(boolean highlight) {
            int color=highlight?0xFFFBD27D:0xE580E6F4;
            bar(-.35f,-.35f,.35f,.35f,highlight?0x55F7B855:0x303ABAC8);
            for(int i=-1;i<=1;i+=2) {
                bar(-.405f,.38f*i-.025f,.405f,.38f*i+.025f,color);
                bar(.38f*i-.025f,-.355f,.38f*i+.025f,.355f,color);
            }
        }

        void divider(Guide g,Mark m) {
            int color=m.x==0 || m.x==g.size()?0xFFD8FCFF:g.canShift() && m.x*2==g.size()?0xFFFFA56C:0xFFFFE79A;
            bar(-.32f,-.04f,.32f,.04f,color);
            bar(-.04f,-.32f,.04f,.32f,color);
            // 相邻两柱之间的数字紧贴柱位，使用与十字刻线相同的深度测试
            if(m.y>0) {
                if(m.y>=10) digit(m.y/10,-.77f,color);
                digit(m.y%10,m.y>=10?-.56f:-.64f,color);
            }
        }

        private static final int[] DIGITS={0b111101101101111,0b010110010010111,0b111001111100111,
                0b111001111001111,0b101101111001001,0b111100111001111,0b111100111101111,
                0b111001010010010,0b111101111101111,0b111101111001111};
        void digit(int d,float center,int color) {
            for(int i=0;i<15;i++) if((DIGITS[d]&(1<<i))!=0) {
                float a=center+(1-i%3)*.055f,b=(i/3-2)*.055f;
                bar(a-.028f,b-.028f,a+.028f,b+.028f,color);
            }
        }
    }

    private static int row(Guide g,Camera camera) {
        var look=camera.getLookVector();
        var axis=g.face();
        var eye=camera.getPosition();
        var origin=g.first().getCenter().relative(axis,.5);
        double dot=axis.getAxis().choose(look.x(),look.y(),look.z());
        if(Math.abs(dot)<.001) return 0;
        var delta=origin.subtract(eye);
        double t=axis.getAxis().choose(delta.x,delta.y,delta.z)/dot;
        if(t<0) return 0;
        int y=(int)Math.round(g.up()==Direction.UP?look.y()*t-delta.y:delta.z-look.z()*t);
        return Mth.clamp(y,g.alternate()?0:-g.size(),g.size());
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if(PLANS.isEmpty() || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        var level=mc.level;
        if(level==null || mc.player==null || mc.getCameraEntity()!=mc.player) return;
        var eye=e.getCamera().getPosition();
        var buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        for(var plan:PLANS.values()) {
            var g=plan.guide;
            var normal=Vec3.atLowerCornerOf(g.face().getNormal());
            if(eye.subtract(g.first().getCenter()).dot(normal)<=.5) continue;
            var pen=new Pen(buffer,g);
            int focus=g.tool()==Tool.COMPASS?row(g,e.getCamera()):0;
            int alpha=(int)(245*Mth.clamp((plan.expires-level.getGameTime())/200f,0,1));
            for(var mark:plan.marks) {
                var q=mark.pos;
                var front=q.relative(g.face());
                if(!level.hasChunkAt(q) || !level.hasChunkAt(front) || !e.getFrustum().isVisible(new AABB(q).inflate(.45))) continue;
                if(g.tool()!=Tool.DIVIDER && (!level.getBlockState(q).isCollisionShapeFullBlock(level,q)
                        || !level.getBlockState(front).getCollisionShape(level,front).isEmpty())) continue;
                var v=q.getCenter().relative(g.face(),.5+1.0/128).subtract(eye);
                pen.x=(float)v.x;
                pen.y=(float)v.y;
                pen.z=(float)v.z;
                switch(g.tool()) {
                    case LINE -> pen.line(g,mark,alpha);
                    case COMPASS -> pen.arc(mark.y==focus);
                    case DIVIDER -> pen.divider(g,mark);
                }
            }
        }
        var mesh=buffer.build();
        if(mesh==null) return;
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
    }

    @SubscribeEvent public static void layers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Cocoon.id("setting_out"),(graphics,delta)->draw(graphics));
    }

    private static void draw(GuiGraphics graphics) {
        if(PLANS.isEmpty()) return;
        var mc=Minecraft.getInstance();
        if(mc.options.hideGui || mc.player==null || mc.getCameraEntity()!=mc.player || mc.screen!=null) return;
        var compass=PLANS.get(Tool.COMPASS);
        if(compass!=null) diagram(graphics,mc,compass);
        var ruler=PLANS.get(Tool.DIVIDER);
        if(ruler==null || !ruler.guide.canShift()) return;
        var g=ruler.guide;
        int n=g.size(),length=g.length();
        var text=Component.translatable("setting.miststar.lengths",length-1,length+1);
        boolean fewer=n>2,more=n<16 && length>=2*(n+1);
        if(fewer || more) text.append(Component.translatable("setting.miststar.spans",
                fewer && more?(n-1)+" / "+(n+1):Integer.toString(fewer?n-1:n+1)));
        graphics.drawCenteredString(mc.font,text,graphics.guiWidth()/2,graphics.guiHeight()-82,0xFFFFE9A8);
    }

    // 小图只用圆规半径和朝向，墙上没有承印面时仍可按行查阅
    private static void diagram(GuiGraphics graphics,Minecraft mc,Plan plan) {
        var g=plan.guide;
        int focus=row(g,mc.gameRenderer.getMainCamera());
        int pitch=Math.min(5,70/(2*g.size()+1));
        int x=48,y=graphics.guiHeight()/2;
        graphics.fill(5,y-50,91,y+51,0xB510202B);
        graphics.drawCenteredString(mc.font,Component.translatable("setting.miststar.row",focus),x,y-46,0xFFFFEDAE);
        int min=g.size(),max=0,count=0;
        for(var mark:plan.marks) {
            int a=x+mark.x*pitch-pitch/2,b=y-mark.y*pitch-pitch/2;
            if(mark.y==focus) {
                min=Math.min(min,Math.abs(mark.x));
                max=Math.max(max,Math.abs(mark.x));
                count++;
            }
            graphics.fill(a,b,a+pitch,b+pitch,mark.y==focus?0xFFFBDC83:0xFF8ADDE8);
        }
        graphics.fill(x-1,y-1,x+1,y+1,0xFFFF857D);
        String range=min==0?(-max)+"…"+max:(-max)+"…"+(-min)+"  "+min+"…"+max;
        graphics.drawCenteredString(mc.font,range+" ("+count+")",x,y+39,0xFFFFEDAE);
    }
}
