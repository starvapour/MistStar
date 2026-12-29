package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import org.joml.Vector3f;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/** 一份工单对应一次动作。工件和承台共用朝向、相位及停机位置。 */
final class MachineWorkpiece {
    private MachineWorkpiece() {}

    record Frame(double phase,float compression,ItemStack first,ItemStack second,boolean product,
                 boolean success,float flash,MachineEntity machine) {
        boolean stroke(int joint) {
            int tier=machine.tier;
            return switch (machine.kind) {
                case "press" -> tier>=3 || joint==2 || tier<=1 && joint==1;
                case "molder" -> joint==1;
                case "fitter" -> joint>=1 && joint<=3;
                case "electrolyzer" -> joint==1 || joint==2;
                case "squeezer" -> joint==(tier==1?3:2);
                case "mill" -> tier==3 && joint==2;
                default -> false;
            };
        }

        float travel(int joint) {
            if (machine.fluids.electrolyzer)
                return joint==1?machine.display.outputLevel():machine.display.oxygenLevel();
            if (!machine.kind.equals("fitter")) return compression;
            // 两侧先夹紧再下定位头，回程时先提头再松开夹具
            return joint==3?ease((compression-.4f)/.6f):ease(compression/.4f);
        }
    }

    private static float ease(float t) {
        t=Math.clamp(t,0f,1f);
        return t*t*(3-2*t);
    }

    static Frame frame(MachineEntity machine,float partial) {
        var d=machine.display;
        float phase=d.progress(partial),flash=d.flash(partial);
        boolean success=flash>0;
        // 连续一刻一批时，在这一次回执的子帧内播放压下与回程，不外推下一次成功。
        boolean instant=success && d.instant();
        boolean start=instant && flash>.5f;
        if (instant) phase=1-flash;
        float press=instant?ease(1-Math.abs(2*flash-1)):
                success?ease(flash):ease((phase-.25f)/.75f);
        boolean outputReady=!d.working() && !d.product().isEmpty() &&
                (d.first().isEmpty() || machine.kind.equals("caster"));
        boolean product=!start && (success || outputReady);
        ItemStack first=start?d.lastFirst():product?d.product():d.first();
        ItemStack second=start?d.lastSecond():product?ItemStack.EMPTY:d.second();
        return new Frame(phase,press,first,second,product,success,flash,machine);
    }

    // 原稿坐标为 1/32 格，朝前是 -Z。坐标在此只镜像一次，不反转物品纹理。
    private record Seat(float x,float y,float z,float width,float height,float depth) {}
    private static final Seat[] MILL={
        new Seat(16,6,5,8,4,7),new Seat(16,6,5,8,1.9f,7),new Seat(15,9,4,9,4,3.9f),
        new Seat(13.5f,11,10.5f,8,4,6),new Seat(16,6,4,7,4,5),new Seat(16,6,5,8,5,7)
    };
    private static final Seat[] KILN={
        new Seat(12,9,3,8,5,3.8f),new Seat(14,10,3.8f,8,5,3.5f),new Seat(14.5f,11,2,8,5,1.9f),
        new Seat(19,12,3.5f,7,3,2.9f),new Seat(16,8,3.5f,7,4,5),new Seat(16,8,2.8f,8,5,2.3f)
    };
    private static final Seat[] ALLOY={
        new Seat(16,13,4,6,4,5),new Seat(16,11,3,7,4,3.8f),new Seat(14.5f,9,1.4f,5,4,1.1f),
        new Seat(14,10,3,6,4,3.8f),new Seat(16,5,2,7,4,3.8f),new Seat(16,8,3.5f,6,4,2.8f)
    };
    private static final Seat[] SIFTER={
        new Seat(16,12,10,7,4,7),new Seat(16,13,11.5f,5,4,2.9f),new Seat(14,13,10,7,4,7),
        new Seat(14,11,9,6,3.8f,6),new Seat(16,4,3.5f,9,4,2.8f),new Seat(16,12,9,6,3.8f,6)
    };
    private static final Seat[] FREEZER={
        null,null,new Seat(15,9,3.5f,8,6,4.9f),new Seat(14.5f,11,6.5f,8,4,4.9f),
        new Seat(15.5f,7,3.5f,8,5,2.8f),new Seat(16,8,5,9,5,5.8f)
    };

    // 取压模闭合时的前缘，原料来自扣料前的工件快照。坐标仍按原稿的 1/32 格。
    private static final Seat[] IMPACT={
        new Seat(16,7.6f,14,10,0,0),new Seat(16,8,12,9,0,0),new Seat(16,9,11,9.8f,0,0),
        new Seat(16,13,13,10,0,0),new Seat(16,16,12,10,0,0),new Seat(16,16,12,6,0,0)
    };
    private static Seat point(float x,float y,float z,float width) {
        return new Seat(x,y,z,width,0,0);
    }

    private static final Seat SAW=point(13,16,2,5),SQUEEZE=point(16,6,2,2),ROLL=point(16,14,3,8),
            WIRE=point(22,6,8,3),MELT=point(16,14,2,2),CAST=point(16,11,6,7),
            FILL=point(16,15,8,3),PUMP=point(13,14,7,3),STONE=point(16,13,6,7),MOLD=point(16,9,7.5f,9);

    private static ParticleOptions swarf(MachineEntity e) {
        var raw=e.display.lastFirst();
        if (raw.isEmpty()) return null;
        if (raw.getItem() instanceof BlockItem input)
            return new BlockParticleOption(ParticleTypes.BLOCK,input.getBlock().defaultBlockState()).setPos(e.getBlockPos());
        return new ItemParticleOption(ParticleTypes.ITEM,raw);
    }

    private static ParticleOptions spray(MachineEntity e) {
        var liquid=e.display.outputFluid();
        if (liquid.isEmpty()) liquid=e.display.lastInputFluid();
        if (liquid.isEmpty()) return null;
        int rgb=IClientFluidTypeExtensions.of(liquid.getFluid()).getTintColor(liquid);
        if (liquid.getFluid()==net.minecraft.world.level.material.Fluids.WATER) rgb=0x76baff;
        return new DustParticleOptions(new Vector3f((rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f),.62f);
    }

    private static void chips(MachineEntity e) {
        var mc=Minecraft.getInstance();
        var setting=mc.options.particles().get();
        if (setting==ParticleStatus.MINIMAL || mc.level==null || mc.level!=e.getLevel()) return;
        Seat seat=switch (e.kind) {
            case "press" -> IMPACT[e.tier];
            case "molder" -> MOLD;
            case "mill" -> MILL[e.tier];
            case "sawmill" -> SAW;
            case "sifter" -> SIFTER[e.tier];
            case "kiln" -> KILN[e.tier];
            case "alloy" -> ALLOY[e.tier];
            case "freezer" -> FREEZER[e.tier];
            case "squeezer" -> SQUEEZE;
            case "roller" -> ROLL;
            case "wiremill" -> WIRE;
            case "melter" -> MELT;
            case "caster" -> CAST;
            case "filler" -> FILL;
            case "pump" -> PUMP;
            case "rock_former" -> STONE;
            default -> null;
        };
        if (seat==null) return;
        ParticleOptions particle=switch (e.kind) {
            case "kiln","alloy","melter" -> ParticleTypes.SMALL_FLAME;
            case "caster","rock_former" -> ParticleTypes.WHITE_SMOKE;
            case "freezer" -> ParticleTypes.SNOWFLAKE;
            case "squeezer","pump","filler" -> spray(e);
            default -> swarf(e);
        };
        if (particle==null) return;
        var pos=e.getBlockPos();
        var front=e.getBlockState().getValue(Machines.FACING);
        var side=front.getCounterClockWise();
        var random=mc.level.random;
        boolean chip=particle instanceof BlockParticleOption || particle instanceof ItemParticleOption;
        int count=switch (e.kind) {
            case "press","mill" -> 9;
            case "sawmill","sifter" -> 5;
            case "roller","wiremill" -> 2;
            default -> 3;
        };
        if (setting==ParticleStatus.DECREASED) count=(count+1)/2;
        if (e.display.instant()) count=Math.min(count,2);
        for (int i=0;i<count;i++) {
            double across=random.nextDouble()-.5;
            double x=(seat.x-16+across*seat.width)/32;
            double y=(seat.y+.25*seat.height+random.nextDouble())/32;
            double z=(16-seat.z+.35*seat.depth)/32;
            var bit=mc.particleEngine.createParticle(particle,
                    pos.getX()+.5+x*side.getStepX()+z*front.getStepX(),pos.getY()+y,
                    pos.getZ()+.5+x*side.getStepZ()+z*front.getStepZ(),0,0,0);
            if (bit==null) continue;
            double speed=chip?.04+.046*random.nextDouble():.014;
            double lateral=across*(chip?.14:.035);
            double rise=chip?.045+.072*random.nextDouble():particle instanceof DustParticleOptions?-.028:.025;
            bit.scale(.25f+.22f*random.nextFloat());
            bit.setLifetime(5+random.nextInt(5));
            bit.setParticleSpeed(speed*front.getStepX()+lateral*side.getStepX(),rise,
                    speed*front.getStepZ()+lateral*side.getStepZ());
        }
    }

    static void render(Frame frame,PoseStack pose,MultiBufferSource buffers,int light,int overlay,float partial) {
        var e=frame.machine;
        var d=e.display;
        if (d.multiblock()) return;
        if (e.impactPending && !frame.success) e.impactPending=false;
        if (frame.first.isEmpty() && d.inputFluid().isEmpty() && d.outputFluid().isEmpty()
                && d.oxygenLevel()==0 && !frame.success) return;
        var p=pose.last().pose();
        if (p.m30()*p.m30()+p.m31()*p.m31()+p.m32()*p.m32()>32*32) return;
        if (e.impactPending && frame.product) {
            e.impactPending=false;
            chips(e);
        }
        pose.pushPose();
        pose.scale(1f/32,1f/32,1f/32);
        new Bench(pose,buffers,light,overlay).draw(frame,partial);
        pose.popPose();
    }

    private record Bench(PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        private static final ResourceLocation BUBBLE=ResourceLocation.withDefaultNamespace("textures/particle/bubble.png");
        void part(ItemStack stack,float x,float y,float z,float w,float h,float d) {
            MachineMaterials.item(stack,pose,buffers,light,overlay,x,y+.016f,32-z,w,h-.034f,d);
        }
        void pressPart(ItemStack stack,float x,float y,float z,float w,float h,float d,float open) {
            MachineMaterials.item(stack,pose,buffers,light,overlay,x,y+.016f,32-z,w,h-.034f,d,open-.034f);
        }
        void part(ItemStack stack,Seat s,float dx,float dy,float dz) {
            part(stack,s.x+dx,s.y+dy,s.z+dz,s.width,s.height,s.depth);
        }
        void tank(FluidStack sample,float level,float x,float y,float z,float w,float h,float d) {
            MachineMaterials.fluid(sample,level,pose,buffers,light,overlay,x+.018f,y+.018f,32-z-d+.018f,
                    w-.036f,h-.036f,d-.036f);
        }

        void draw(Frame f,float partial) {
            var e=f.machine;
            var d=e.display;
            int t=e.tier;
            float p=(float)f.phase,press=f.compression;
            float wave=(float)Math.sin(2*Math.PI*p);
            var a=f.first;
            var b=f.second;
            var in=f.success && !f.product?d.lastInputFluid():d.inputFluid();
            var out=d.outputFluid();
            float level=d.inputLevel();
            float returned=d.outputLevel();
            // 管线已抽空时，短暂显示的仅是刚刚交付的流束，仓内液面按实际余量。
            float pulse=f.success && f.product?f.flash:0;
            switch (e.kind) {
                case "press" -> press(a,t,press,f.product,f.success);
                case "molder" -> {
                    float gap=7-6*press;
                    if (b.isEmpty()) pressPart(a,16,9,12,9.8f,gap,8.8f,7);
                    else {
                        pressPart(a,13.5f,9,12,4.8f,gap,8.8f,7);
                        pressPart(b,18.5f,9,12,4.8f,gap,8.8f,7);
                    }
                }
                case "fitter" -> {
                    if (b.isEmpty()) part(a,16,9,12,8,3.45f,7.8f);
                    else {
                        float offset=4.3f-1.5f*f.travel(1);
                        part(a,16-offset,9,12,5.3f,3.45f,7.8f);
                        part(b,16+offset,9,12,5.3f,3.45f,7.8f);
                    }
                }
                case "electrolyzer" -> {
                    tank(in,level,8.04f,5.04f,4.04f,15.92f,3.92f,11.92f);
                    double time=TankLight.angle(partial);
                    TankRenderer.chamber(ReactorGases.hydrogen(),returned,time,pose,buffers,light,overlay,
                            7.5f,9.05f,22,6.9f,13.9f,7.9f);
                    TankRenderer.chamber(ReactorGases.oxygen(),d.oxygenLevel(),-time,pose,buffers,light,overlay,
                            24.5f,9.05f,22,6.9f,13.9f,7.9f);
                    if (d.working() && d.speed()>0) {
                        bubbles(7.5f,4,p);
                        bubbles(24.5f,2,p);
                    }
                }
                case "mill" -> {
                    if (t==3) pressPart(a,13.5f,11,10.5f+1.5f*(float)Math.cos(4*Math.PI*p),8,
                            6-5*press,6,6);
                    else part(a,MILL[t],0,0,0);
                }
                case "kiln" -> part(a,KILN[t],0,0,t==3?-1.5f*wave:0);
                case "alloy" -> {
                    var s=ALLOY[t];
                    float z=s.z+(t==3?wave:0);
                    if (b.isEmpty()) part(a,s.x,s.y,z,s.width,s.height,s.depth);
                    else {
                        part(a,s.x-s.width/4,s.y,z,s.width*.47f,s.height,s.depth);
                        part(b,s.x+s.width/4,s.y,z,s.width*.47f,s.height,s.depth);
                    }
                }
                case "sifter" -> {
                    var s=SIFTER[t];
                    if (f.product) part(a,16,4,3.5f,9,3.5f,2.9f);
                    else {
                        float motion=(float)Math.sin((t==0?2:t==2?4:6)*Math.PI*2*p);
                        part(a,s,t==2?motion:0,t==5?.75f*(float)Math.cos(12*Math.PI*p):0,
                                t==0 || t==3?motion:0);
                    }
                }
                case "freezer" -> {
                    var s=FREEZER[t];
                    float dz=switch (t) {
                        case 2->wave;
                        case 3->-2*(float)Math.cos(2*Math.PI*p);
                        case 5->-(float)Math.cos(4*Math.PI*p);
                        default->0;
                    };
                    float fill=f.product?0:level;
                    tank(in,fill,s.x-s.width/2,s.y,s.z+dz-s.depth/2,s.width,1.4f,s.depth);
                    part(a,s.x,s.y+fill*1.4f,s.z+dz,s.width,s.height-fill*1.4f,s.depth);
                }
                case "sawmill" -> {
                    float feed=2*(float)Math.sin((t==1?1:2)*Math.PI*2*p);
                    part(a,(f.product?22:10)+feed,14,3.75f,5,5,3.3f);
                }
                case "squeezer" -> {
                    boolean stone=t==1;
                    pressPart(a,16,stone?12:15.5f,stone?15:13,stone?9:7.9f,
                            stone?4-3*press:3.25f-2.5f*press,stone?9:7.9f,stone?4:3.25f);
                    tank(out,returned,11,stone?3:4,1,10,2,stone?5:3);
                    tank(out,pulse,15,stone?5:6,1.5f,2,stone?5:1,1);
                }
                case "roller" -> {
                    // 送料与出料共用同一块前托板，辊缝前一刻压薄，回执后向外退出。
                    float reach=f.product?f.flash:ease(p);
                    pressPart(a,16,14,3.6f+reach,10,3.2f-2.7f*reach,4.7f,3.2f);
                }
                case "wiremill" -> part(a,t==5?24:21.5f,5,10,t==5?3.8f:6,3,5.8f);
                case "melter" -> {
                    tank(out,returned,8,15,7,16,3.8f,12);
                    tank(out,pulse,15,10,1,2,5,1);
                    float surface=15+returned*3.8f;
                    part(a,16,surface,12,8,(21.8f-surface)*(1-p*.88f),8);
                }
                case "caster" -> {
                    tank(in,level,12,25,9,8,2.6f,11);
                    part(a,16,9,6+1.5f*wave,10,5,3.9f);
                    if (d.working() && !f.product) {
                        var pour=d.workFluid();
                        tank(pour,p,10,9,13+1.5f*wave,12,2,4);
                        for (int x=12;x<=19;x+=7) tank(pour,1,x,9+2*p,14.7f,1,6-2*p,.6f);
                    }
                }
                case "filler" -> {
                    part(a,16,8,9,9,7,9);
                    tank(in,level,5,10,11,3,8,1);
                    tank(out,returned,25,10,11,3,8,1);
                }
                case "pump" -> {
                    tank(out,returned,24,14,10,4,t>=4?6:7,2);
                    tank(out,pulse,8,7,8,10,16,1);
                }
                case "rock_former" -> {
                    tank(in,level,3,11,7,6,9,t==4?1:9);
                    part(a,16,8,9+2*wave,9.8f,9.8f,9.8f);
                }
                case "assembler" -> {
                    if (b.isEmpty()) part(a,16,9,5,5,5,5);
                    else {
                        part(a,10,9,5,5,5,5);
                        part(b,16,9,5,5,5,5);
                    }
                }
            }
        }

        // 两极析气量为二比一，气泡只在观察窗内上浮，不创建世界粒子
        void bubbles(float center,int count,float phase) {
            var out=buffers.getBuffer(RenderType.entityTranslucent(BUBBLE));
            var transform=pose.last();
            for (int i=0;i<count;i++) {
                float rise=(phase*2+i/(float)count)%1;
                float x=center+(i%2==0?-1:1)*(1+rise);
                float y=10+11*rise,r=.4f+.32f*rise;
                int alpha=(int)(196*ease(Math.min(rise,1-rise)*6));
                for (int n=0;n<4;n++) {
                    boolean right=n==1 || n==2,top=n>=2;
                    out.addVertex(transform,x+(right?r:-r),y+(top?r:-r),25.7f).setColor(255,255,255,alpha)
                            .setUv(right?1:0,top?0:1).setOverlay(overlay).setLight(light).setNormal(transform,0,0,1);
                }
            }
        }

        void press(ItemStack a,int tier,float c,boolean product,boolean success) {
            if (product && (!success || c<.55f)) {
                part(a,16,tier<2?6.5f:7,tier==0?4.5f:tier==1?3.5f:4,9,4.5f,tier==0?6.8f:4.9f);
                return;
            }
            // 各代压模的实际承台和最窄处。侧压与四向合模跟随滑块同时缩窄。
            switch (tier) {
                case 0 -> pressPart(a,16,7,18,10,6-6*c,7,6);
                case 1 -> pressPart(a,16,7.5f,16.5f,9,5-5*c,8.8f,5);
                case 2 -> pressPart(a,16,8.5f,15.5f,9.8f,4-4*c,8.8f,4);
                case 3 -> part(a,16,12,15.5f,15.8f-6*c,5,4.9f);
                case 4 -> pressPart(a,16,15,16,9.8f,5-3*c,7.8f,5);
                case 5 -> pressPart(a,16,12+3*c,14.5f,8.8f-3*c,8-6*c,4.8f,8);
            }
        }
    }
}
