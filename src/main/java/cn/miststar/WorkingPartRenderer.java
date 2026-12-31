package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockElementRotation;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

// 只在资源重载时使用构造器。各档共用相同尺寸的夹座和工作件，机内仅保留面数组的引用。
final class WorkingPartRenderer {
    private static final Direction[] SIDES=Direction.values();
    private static final int[] GRADES={0,2,3,4,5};
    private final Map<ModelResourceLocation,BakedModel> models;
    private final Map<String,TextureAtlasSprite> textures=new HashMap<>();
    private final Map<String,Head> cache=new HashMap<>();
    private final FaceBakery bakery=new FaceBakery();
    private final ArrayList<BakedQuad> faces=new ArrayList<>();

    WorkingPartRenderer(Map<ModelResourceLocation,BakedModel> models) {
        this.models=models;
    }

    record Mount(BakedQuad[] base,Head head) {
        void empty(Consumer<BakedQuad> add) {
            for (var face:base) add.accept(face);
            for (var face:head.tools[0]) add.accept(face);
            if (head.vanes!=null) for (var face:head.vanes[0]) add.accept(face);
        }

        void draw(PoseStack pose,VertexConsumer out,int light,int overlay,double time,RunningParts parts) {
            int grade=parts.visual("",0);
            if (head.drill && grade!=0) {
                // 钻座与推板共用进给行程，只有花键以下的刀具沿主轴自转
                pose.translate(.5,0,.75);
                pose.mulPose(Axis.YP.rotationDegrees((float)(1080*time)));
                pose.translate(-.5,0,-.75);
            }
            var frame=pose.last();
            for (var face:head.tools[grade]) out.putBulkData(frame,face,1,1,1,1,light,overlay);
            if (head.vanes!=null) for (var face:head.vanes[parts.visual("",1)])
                out.putBulkData(frame,face,1,1,1,1,light,overlay);
        }
    }

    private record Head(BakedQuad[] holder,BakedQuad[][] tools,BakedQuad[][] vanes,boolean drill) {}

    Mount mount(String id,int joint,BakedQuad[] original) {
        if (joint==0 || joint>4) return null;
        int split=id.indexOf('_');
        if (split<0) return null;
        switch (id.substring(0,split)) {
            case "iron","cnc","super","vein" -> {}
            default -> { return null; }
        }
        String kind=id.substring(split+1);
        String key=switch (kind) {
            case "mill","press","sifter" -> id;
            case "sawmill","squeezer","roller","wiremill","pump","rock_former","molder","fitter",
                    "generator","biomass_generator" -> kind;
            default -> null;
        };
        if (key==null) return null;
        var head=cache.computeIfAbsent(key+joint,this::bake);
        if (head==null) return null;
        // 原机外侧的传动轮和造石机的推板仍由原关节带动
        if (kind.equals("rock_former")) {
            for (var face:original) faces.add(face);
        } else if (kind.equals("roller") || id.equals("iron_mill") && joint==1) {
            float edge=(kind.equals("roller")?29:23)/32f;
            for (var face:original) {
                int[] v=face.getVertices();
                int stride=v.length/4;
                if (Float.intBitsToFloat(v[0])>=edge && Float.intBitsToFloat(v[stride])>=edge
                        && Float.intBitsToFloat(v[2*stride])>=edge && Float.intBitsToFloat(v[3*stride])>=edge)
                    faces.add(face);
            }
        }
        if (faces.isEmpty()) return new Mount(head.holder,head);
        for (var face:head.holder) faces.add(face);
        return new Mount(finish(),head);
    }

    private Head bake(String key) {
        // -1 只烘焙夹座，0 只烘焙空位中露出的凹口
        if (!shape(key,-1)) return null;
        var holder=finish();
        var tools=new BakedQuad[8][];
        var vanes=key.equals("pump1")?new BakedQuad[8][]:null;
        for (int g:GRADES) {
            shape(key,g);
            tools[g]=finish();
            if (vanes!=null) {
                impeller(g);
                vanes[g]=finish();
            }
        }
        // 同步值的三位编码中尚未使用的值按空位处理
        tools[1]=tools[6]=tools[7]=tools[0];
        if (vanes!=null) vanes[1]=vanes[6]=vanes[7]=vanes[0];
        return new Head(holder,tools,vanes,key.equals("rock_former3"));
    }

    private BakedQuad[] finish() {
        var baked=faces.toArray(BakedQuad[]::new);
        faces.clear();
        return baked;
    }

    private boolean shape(String key,int g) {
        switch (key) {
            case "pump1" -> {
                if (g==-1) box("steel",13,15,8.5,3,3,1);
                hub(g,13,15,1,8);
            }
            case "generator1" -> {
                hub(g,16,15,0,4.5);
                if (g>0) fan(g);
            }
            case "biomass_generator1" -> drum(g,11.5,8,5,18,true);
            case "rock_former3" -> drill(g);
            case "sawmill1" -> saw(g);
            case "roller1","roller2" -> roll(g,key.endsWith("1")?10:20);
            case "wiremill3" -> nozzle(g);
            case "fitter3" -> tool(g);
            case "iron_mill1","iron_mill2" -> drum(g,18,key.endsWith("1")?10:21,6,23,false);
            case "super_mill1","super_mill2" -> burr(g,key.endsWith("1")?10.5:21.5);
            case "cnc_mill2" -> die(g,13.5,14.5,11,12,10,false,true);
            case "vein_mill1","vein_mill2" -> jaw(g,key.endsWith("1"),13,15,13,4,true);
            case "iron_sifter2" -> screen(g,14,11,2,21,12,8);
            case "cnc_sifter1" -> screen(g,14,9,2,14,14,6);
            case "cnc_sifter2" -> screen(g,14,16,10,23,14,6);
            case "super_sifter1" -> sieve(g);
            case "vein_sifter1" -> screen(g,16,18,6,20,12,2);
            case "vein_sifter2" -> screen(g,16,10,2,21,12,6);
            case "squeezer2" -> die(g,16,17.5,13,13,13,false,false);
            case "molder1" -> die(g,16,13,12,15,14,false,false);
            case "iron_press2" -> die(g,15,10.5,15.5,12,11,false,false);
            case "cnc_press1","cnc_press2" -> jaw(g,key.endsWith("1"),9.5,15,15.5,8,false);
            case "super_press1","super_press2" -> {
                boolean lower=key.endsWith("1");
                die(g,16,lower?12.5:18.5,15.5,15,11,lower,false);
            }
            case "vein_press1","vein_press2" -> jaw(g,key.endsWith("1"),11.5,16,15,4,false);
            case "vein_press3","vein_press4" -> {
                boolean lower=key.endsWith("3");
                die(g,16,lower?13.5:18.5,15,8,8,lower,false);
            }
            default -> { return false; }
        }
        return true;
    }

    private TextureAtlasSprite texture(String name) {
        boolean vanilla=switch (name) {
            case "iron","copper","diamond","emerald","amethyst","prismarine" -> true;
            default -> false;
        };
        String path=name.equals("prismarine")?"dark_prismarine":name+"_block";
        var id=vanilla?ResourceLocation.withDefaultNamespace(path):Cocoon.id(path);
        return models.get(new ModelResourceLocation(id,"inventory")).getParticleIcon();
    }

    // 复用金属块、宝石块的材质。沿用机台原稿的 32 格坐标，Z 轴朝向机背。
    private void box(String metal,double x,double y,double z,double w,double h,double d) {
        box(metal,x,y,z,w,h,d,null);
    }

    private void box(String metal,double x,double y,double z,double w,double h,double d,BlockElementRotation rotation) {
        var sprite=textures.computeIfAbsent(metal,this::texture);
        var lo=new Vector3f((float)(x-w/2),(float)(y-h/2),(float)(32-z-d/2)).mul(.5f);
        var hi=new Vector3f((float)(x+w/2),(float)(y+h/2),(float)(32-z+d/2)).mul(.5f);
        for (var side:SIDES) {
            float u=(float)Math.clamp(side.getAxis()==Direction.Axis.X?d:w,1,14);
            float v=(float)Math.clamp(side.getAxis()==Direction.Axis.Y?d:h,1,14);
            var uv=new BlockFaceUV(new float[]{1,1,1+u,1+v},0);
            var face=new BlockElementFace(null,-1,"#all",uv);
            faces.add(bakery.bakeQuad(lo,hi,face,sprite,side,BlockModelRotation.X0_Y0,rotation,true));
        }
    }

    private static BlockElementRotation turn(double x,double y,double z,Direction.Axis axis,double degrees) {
        return new BlockElementRotation(new Vector3f((float)x,(float)y,(float)(32-z)).div(32),axis,(float)degrees,false);
    }

    private static String metal(int g) {
        return switch (g) {
            case 2 -> "iron";
            case 3 -> "steel";
            case 4 -> "nickel";
            default -> "iridium";
        };
    }

    private static String edge(int g,String stone,String finish) {
        return switch (g) {
            case 2 -> "copper";
            case 3 -> "brass";
            case 4 -> stone;
            default -> finish;
        };
    }

    private static String rotor(int g) {
        return switch (g) {
            case 2 -> "iron";
            case 3 -> "zinc";
            case 4 -> "nickel";
            default -> "osmiridium";
        };
    }

    private static String pole(int g) { return edge(g,"sapphire","amethyst"); }

    private void hub(int g,double x,double y,double front,double back) {
        if (g==-1) {
            box("steel",x,y,back-.5,5,5,1);
            box("brass",x,y,back-1.3,3,3,.6);
        } else if (g==0) {
            box("tungsten",x,y,back-1.7,1.7,1.7,.2);
        } else {
            box(rotor(g),x,y,(front+back)/2,3.8,3.8,back-front-1);
            box(pole(g),x,y,front+.25,2,2,.5);
            int poles=g==2?2:g==3?4:g==4?6:8;
            for (int i=0;i<poles;i++) {
                var r=turn(x,y,front,Direction.Axis.Z,360.0*i/poles);
                box(g==5 && i%2==1?"diamond":pole(g),x,y+2.2,front+1.2,g==2?2:1,1.2,1.1,r);
            }
        }
    }

    private void fan(int g) {
        int count=2*g;
        for (int i=0;i<count;i++) {
            var r=turn(16,15,3,Direction.Axis.Z,360.0*i/count);
            box(rotor(g),16,19,3,1.65,4.8,1.65,r);
            box(g==5?"osmiridium":rotor(g),g>2?15.5:16,21.8,3,g==2?4:3.25,1.7,2.2,r);
            box(g==5 && i%2==0?"diamond":pole(g),g>2?15:16,22.1,1.55,g>=4?2:1.5,1,.7,r);
        }
    }

    private void impeller(int g) {
        if (g==0) return;
        int count=2*g;
        // 叶轮有独立的套环，抽走转子时仍固定在泵腔内
        for (int s=-1;s<=1;s+=2) {
            box("steel",13+s*2,15,6.5,1,5,2);
            box("steel",13,15+s*2,6.5,3,1,2);
        }
        for (int i=0;i<count;i++) {
            var r=turn(13,15,6,Direction.Axis.Z,360.0*i/count);
            box(g==3?"aluminum_bronze":g==5?"platinum":metal(g),13,18.2,6,1.3,3.3,2.5,r);
            box(edge(g,"peridot","emerald"),12.35,20,5.6,g>3?1.9:2.6,1.7,2.8,r);
        }
    }

    private void drill(int g) {
        if (g==-1) {
            box("steel",16,24.75,12,7,2.5,15);
            box("brass",16,24.75,4,5,1.5,1);
            box("tungsten",16,23,8,6,1,6);
            for (int s=-1;s<=1;s+=2) {
                box("nickel",16+2.6*s,22,8,1.1,1.5,3);
                box("copper",16+3.8*s,24.75,11,1,1,10);
            }
        } else if (g>0) {
            String bit=g==5?"tungsten":metal(g);
            box(bit,16,21.75,8,2.8,2,2.8);
            box(edge(g,"nickel","tungsten"),16,20.5,8,4.5,.75,4.5);
            box(bit,16,19.25,8,2.4,2,2.4);
            // 不同刃数和导程的螺旋棱在钻尖汇合
            int flutes=g>=4?3:2;
            for (int i=0;i<flutes;i++) for (int step=0;step<g;step++) {
                double y=20-(step+.5)*2.5/g;
                var r=turn(16,y,8,Direction.Axis.Y,360.0*i/flutes+step*26);
                box(g>=4 && step%2==0?"diamond":bit,17.7-1.15*step/g,y,8,1.4,2.7/g,1.5,r);
            }
            box(g>=4?"diamond":"iron",16,17.9,8,1.4,1,1.4);
        }
    }

    private void saw(int g) {
        if (g==-1) {
            box("steel",16,18,11,2,2,6);
            box("brass",16,18,9.9,4,4,1);
        } else if (g>0) {
            // 分段齿缘，刀根向转动方向错开；高级锯片的轮辐间留排屑孔
            int teeth=4+4*g;
            for (int i=0;i<teeth;i++) {
                var r=turn(16,18,8,Direction.Axis.Z,i*360.0/teeth);
                box(g<4?metal(g):edge(g,"ruby","diamond"),16.35,25.7,8.5,24.0/teeth,2.25,1,r);
            }
            for (int i=0;i<8;i++) {
                var r=turn(16,18,8,Direction.Axis.Z,i*45);
                box(metal(g),16,24,8.5,5,1.8,1.45+(i%2)*.12,r);
                if (i%2==0 || g==5) box(metal(g),16,21.5,8.5,g<4?4:1.65,4.6,1.22,r);
            }
            box(edge(g,"ruby","diamond"),16,18,7,4,4,1.8);
            box("steel",16,18,5.8,2,2,.6);
        }
    }

    // 横置磨辊沿轴长分齿，生物质发电机的电枢改为分段绕组
    private void drum(int g,double y,double z,double left,double right,boolean power) {
        double x=(left+right)/2,w=right-left;
        if (g==-1) {
            box("steel",x,y,z,w,2.4,2.4);
            for (int s=-1;s<=1;s+=2) box("brass",x+s*(w-1)/2,y,z,1,3,3);
        } else if (g>0) {
            String core=power?rotor(g):metal(g);
            String rim=power?pole(g):edge(g,"ruby","diamond");
            box(core,x,y,z,w-1.25,4.5,4.5);
            for (int i=0;i<2*g;i++) {
                var r=turn(x,y,z,Direction.Axis.X,i*180.0/g);
                int steps=power?3:2;
                for (int j=0;j<steps;j++) {
                    double center=x+((j+.5)/steps-.5)*(w-2);
                    if (!power) center+=i%2==0?.75:-.75;
                    box(power && j==1?core:rim,center,y+(power?3:3.45),z,(w-3.5)/steps,power?2:2.9,g<4?2.1:1.3,r);
                }
            }
        }
    }

    private void burr(int g,double x) {
        if (g==-1) {
            box("steel",x,15,14,2,2,18);
            box("brass",x,15,21,4,4,2);
            box("nickel",x,15,5,3,3,1);
        } else if (g>0) {
            box(metal(g),x,15,13,4.6,4.6,18);
            String cut=edge(g,"ruby","diamond");
            int count=g*2;
            for (int i=0;i<count;i++) {
                var r=turn(x,15,14,Direction.Axis.Z,360.0*i/count);
                box(metal(g),x,18.2,13,1.75,2.5,18.5-.2*(i%2),r);
                box(cut,x,19.45,12+(i%2),g==2?2.3:1.6,1.3,16,r);
                box(cut,x,18,3.6,1.25,1.8,.9,r);
            }
            box("steel",x,15,3.5,4,4,1);
            box(cut,x,15,2.5,2,2,1);
        }
    }

    private void roll(int g,double y) {
        if (g==-1) {
            box("steel",16,y,12,16,2.6,2.6);
            for (int x=9;x<=23;x+=14) box("brass",x,y,12,1.5,4,4);
        } else if (g>0) {
            String core=g==5?"tungsten":metal(g);
            box(core,16,y,12,13,5.4,5.4);
            for (int i=0;i<8;i++) {
                var r=turn(16,y,12,Direction.Axis.X,i*45);
                box(i%4==0?"nickel":core,16,y+3.25,12,12-.25*(i%2),1.5,3.1,r);
                for (int s=-1;s<=1;s+=2)
                    box(edge(g,"sapphire","diamond"),16+s*(7-g*.5),y+4,12,g==3?2:1,.6,2.8,r);
            }
            if (g>=4) for (int i=0;i<4;i++)
                box(core,16,y+4,12,1,.5,2.8,turn(16,y,12,Direction.Axis.X,i*90));
        }
    }

    private void nozzle(int g) {
        if (g==-1) {
            box("steel",15.5,13.5,10,3,1,4);
            for (int s=-1;s<=1;s+=2) box("brass",15.5+s*1.8,15,10,.8,3,2);
        } else if (g>0) {
            // 上下模口留出贯通的线孔
            for (int s=-1;s<=1;s+=2) {
                box(metal(g),15.5,15.25+s,9.5,3,1,4);
                box(metal(g),15.5+s,15.25,9.5,1,1,4);
                for (int i=0;i<g-1;i++)
                    box(edge(g,"sapphire","diamond"),15.5,15.25+s,7.45-i*.65,3-i*.35,.85,.6);
            }
        }
    }

    private void tool(int g) {
        if (g==-1) {
            box("steel",16,19.5,14,8,3,10);
            box("brass",16,19.5,8.5,5,1,1);
            for (int s=-1;s<=1;s+=2) {
                box("nickel",16+s*4.5,18.5,14,1,3,8);
                box("steel",16+s*4.5,16,11.5,1,2,3);
            }
        } else if (g>0) {
            box(g==5?"osmium":metal(g),16,17,12,6,2,6);
            box(edge(g,"amethyst","prismarine"),16,17,8.5,4,1,1);
            int tips=g-1;
            for (int i=0;i<tips;i++) {
                double x=16+((i+.5)/tips-.5)*6;
                box("tungsten",x,15.5,12,1.2,1,2);
                box(edge(g,"amethyst","prismarine"),x,14.6,12,1,.8,1);
            }
        }
    }

    private void die(int g,double x,double y,double z,double w,double depth,boolean lower,boolean grinder) {
        int s=lower?-1:1;
        if (g==-1) {
            box("steel",x,y+2.25*s,z,w,1.5,depth);
            for (int sign=-1;sign<=1;sign+=2)
                box("brass",x+sign*(w/2-1),y+1.5*s,z,1.5,1.5,depth-1);
            if (grinder || y==10.5) {
                for (int sign=-1;sign<=1;sign+=2)
                    box("nickel",x+sign*3.5,y+5.75,z,2,5.5,4);
            } else if (depth>=13) {
                box("nickel",x,y+4,z,4,2,4);
                if (w==15) box("steel",x,y+5.75,z,2,1.5,3);
            }
        } else if (g>0) {
            String edge=edge(g,"ruby","diamond");
            box(metal(g),x,y+s,z,w-3,1,depth-.5);
            if (grinder) {
                for (int i=0;i<g+2;i++)
                    box(edge,x+((i+.5)/(g+2)-.5)*(w-2),y+.25,z,(w-4)/(g+2),.5,depth-2);
            } else box(edge,x,y+s*.25,z,w-2,.5,depth-1);
            // 前沿的锁键也能从机架外看清
            for (int i=0;i<g-1;i++)
                box(edge,x+((i+.5)/(g-1)-.5)*(w-2),y+s,z-depth/2-.25,(w-3)/g,1.35,1);
        }
    }

    private void jaw(int g,boolean left,double contact,double y,double z,double h,boolean grinder) {
        double x=left?contact:32-contact;
        int s=left?-1:1;
        if (g==-1) {
            box("steel",x+s*1.6,y,z,1.2,h,grinder?4:8);
            box("brass",x+s*1.6,y,z-(grinder?2.5:4.5),1.2,h/2,1);
        } else if (g>0) {
            box(metal(g),x+s*.7,y,z,.6,h-.6,grinder?4:7);
            for (int i=0;i<g-1;i++)
                box(edge(g,"ruby","diamond"),x+s*.25,y+((i+.5)/(g-1)-.5)*h,z,.5,.75*h/(g-1),grinder?5:8);
        }
    }

    private void screen(int g,double x,double y,double front,double back,double w,double h) {
        double length=back-front,mid=(front+back)/2;
        if (g==-1) {
            for (int s=-1;s<=1;s+=2) {
                box("steel",x+s*(w/2+1),y+h/2,mid,2,h,length);
                box("brass",x+s*(w/2+1),y+h*.55,front-.5,2,h*.45,1);
            }
            box("steel",x,y+h/2,back-1,w,h,2);
            box("steel",x,y+.5,front+1,w,1,2);
        } else if (g>0) {
            String mesh=g==5?"silver":g==4?"aluminum":metal(g);
            for (int i=1;i<=g+1;i++) {
                double px=x+(i/(g+2.0)-.5)*w;
                box(mesh,px,y+.8,mid,.7,.8,length-2);
                box(mesh,px,y+h/2,front+.6,.7,h-1.2,.85);
                box(mesh,x,y+1.6,front+1+i*(length-3)/(g+2.0),w,.8,.75);
            }
            box(edge(g,"sapphire","amethyst"),x,y+h-.35,front+.65,w,.7,1.6);
            if (h>=6) box(mesh,x,y+3,front+1.5,w,.6,.8);
        }
    }

    private void sieve(int g) {
        if (g==-1) {
            box("steel",16,16,19,4,4,6);
            for (int i=0;i<4;i++)
                box("brass",16,20,19,1.5,5,2,turn(16,16,19,Direction.Axis.Z,90*i));
        } else if (g>0) {
            int count=4+2*g;
            for (int i=0;i<count;i++) {
                var r=turn(16,16,12,Direction.Axis.Z,360.0*i/count);
                box(g==5?"silver":metal(g),16,22.6,11,1.2,1.3,20,r);
                box(edge(g,"sapphire","amethyst"),16,22.2,1,38.0/count,1.5,1.6,r);
                if (i%2==0) box(metal(g),16,19.3,2,1,5.8,1,r);
            }
            box("steel",16,16,2,3,3,2);
        }
    }
}
