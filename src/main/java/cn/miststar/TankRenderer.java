package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import cn.miststar.PhaseTank.Mode;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.fluids.FluidStack;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class TankRenderer {
    private static final ResourceLocation WHITE=ResourceLocation.withDefaultNamespace("block/snow");

    private TankRenderer() {}

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Miststar.VAPOR_LIFT.get(),context->new VaporCloudRenderer());
        event.registerBlockEntityRenderer(PhaseTank.TYPE.get(),context->(tank,partial,pose,buffers,light,overlay)->
                render(tank.getBlockState(),tank.contents(),tank.mode(Direction.UP),tank.mode(Direction.DOWN),
                        partial,pose,buffers,light,overlay,false,tank.getBlockPos()));
        event.registerBlockEntityRenderer(HyperParticles.TYPE.get(),context->(tank,partial,pose,buffers,light,overlay)->
                AggregationField.render(tank.id(),tank.amount(),partial,pose,light,null));
    }

    @SubscribeEvent public static void items(RegisterClientExtensionsEvent event) {
        var extension=new IClientItemExtensions() {
            private InHand renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer==null) renderer=new InHand();
                return renderer;
            }
        };
        for (int tier=0;tier<PhaseTank.TIERS;tier++)
            event.registerItem(extension,Wildlife.get(PhaseTank.tank(false,tier)),Wildlife.get(PhaseTank.tank(true,tier)));
        event.registerItem(extension,HyperParticles.BLOCK.get().asItem());
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        var stack=event.getItemStack();
        var fluid=stack.getItem() instanceof BucketItem bucket?bucket.content:
                stack.getItem() instanceof PhaseTankItem?PhaseTank.contents(stack).getFluid():null;
        if (fluid==null) return;
        if (ReactorGases.sealed(fluid) || ProcessFluids.tint(fluid)!=0) {
            var type=fluid.getFluidType();
            event.getToolTip().add(Component.translatable("hint.miststar.phase_heat",
                    type.getTemperature()-273,type.getLightLevel()).withStyle(ChatFormatting.GRAY));
            return;
        }
        String key=MaterialPhases.key(fluid);
        if (key.isEmpty()) return;
        boolean gas=fluid instanceof MaterialVapor;
        int temp=MaterialPhases.celsius(key,gas);
        event.getToolTip().add(Component.translatable("hint.miststar.phase_heat",temp,MaterialPhases.light(key,gas))
                .withStyle(temp>=700?ChatFormatting.GOLD:ChatFormatting.GRAY));
    }

    private static final class InHand extends BlockEntityWithoutLevelRenderer {
        InHand() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());
        }

        @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,
                                           MultiBufferSource buffers,int light,int overlay) {
            var mc=Minecraft.getInstance();
            float partial=mc.getTimer().getGameTimeDeltaPartialTick(false);
            if (stack.is(HyperParticles.BLOCK.get().asItem())) {
                AggregationField.render(HyperParticles.id(stack),HyperParticles.amount(stack),partial,pose,light,context);
                return;
            }
            var state=Block.byItem(stack.getItem()).defaultBlockState().setValue(PhaseTank.FACING,Direction.SOUTH);
            mc.getBlockRenderer().renderSingleBlock(state,pose,buffers,light,overlay,ModelData.EMPTY,null);
            render(state,PhaseTank.contents(stack),PhaseTank.mode(stack,Direction.UP),PhaseTank.mode(stack,Direction.DOWN),
                    partial,pose,buffers,light,overlay,context==ItemDisplayContext.GUI,BlockPos.ZERO);
        }
    }

    // 原点在底面中心，单位为半个纹素，量管和接缝随朝南的外壳一起转动
    private static void render(BlockState state,FluidStack fluid,Mode top,Mode bottom,float partial,PoseStack pose,
                               MultiBufferSource buffers,int light,int overlay,boolean gui,BlockPos pos) {
        var tank=(PhaseTank)state.getBlock();
        if (fluid.isEmpty() && tank.tier<2) return;
        pose.pushPose();
        pose.translate(.5,0,.5);
        var facing=state.getValue(PhaseTank.FACING);
        if (facing!=Direction.SOUTH) pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.scale(1f/32,1f/32,1f/32);
        if (tank.tier>=2 && (top!=Mode.OFF || bottom!=Mode.OFF)) {
            var white=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
            var out=buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
            var ports=new Ports(pose.last(),out,overlay,white.getU(.5f),white.getV(.5f));
            if (top!=Mode.OFF) ports.mark(tank,top,true);
            if (bottom!=Mode.OFF) ports.mark(tank,bottom,false);
        }
        if (!fluid.isEmpty()) fill(fluid,tank,pose.last(),buffers,light,overlay,partial);
        if (tank.tier==4) TankLight.suspend(tank.gas,partial,pose.last(),buffers,gui);
        if (tank.tier==5) {
            var level=Minecraft.getInstance().level;
            double ticks=level==null?0:level.getGameTime()%2400L+(double)partial;
            VeinEmission.tank(pose,buffers,pos,ticks,tank.gas,gui);
        }
        pose.popPose();
    }

    private record Ports(PoseStack.Pose pose,VertexConsumer out,int overlay,float u,float v) {
        // 各款顶底最后半纹素的外壁距轴心的距离，按南、西、北、东排列
        private static final int[][] LIQUID_TOP={{5,5,5,5},{6,6,6,6},{12,12,12,12},{9,9,9,9}};
        private static final int[][] LIQUID_BASE={{6,6,6,6},{6,6,6,6},{14,12,12,12},{12,12,12,12}};
        private static final int[][] GAS_TOP={{5,5,5,5},{5,6,6,6},{5,5,5,9},{7,7,7,7}};
        private static final int[][] GAS_BASE={{11,11,11,11},{12,12,12,12},{13,13,13,13},{11,11,11,11}};

        private void mark(PhaseTank tank,Mode mode,boolean top) {
            int[][] radii=tank.gas?(top?GAS_TOP:GAS_BASE):(top?LIQUID_TOP:LIQUID_BASE);
            int[] rim=radii[tank.tier-2];
            int left=mode==Mode.BOTH?Mode.INPUT.color():mode.color();
            int right=mode==Mode.BOTH?Mode.OUTPUT.color():mode.color();
            int normal=top?1:-1;
            float y=top?32.04f:-.04f;
            ring(y,normal,2,3.68f,left,right);
            // 侧面短标贴合各自的端盖，不盖过表头、阀杆和罐身
            for (var dir:Direction.Plane.HORIZONTAL) {
                float radius=rim[dir.get2DDataValue()]+.04f;
                float base=top?31:0;
                if (mode==Mode.BOTH) {
                    strip(dir,radius,base,-2,0,left,left);
                    strip(dir,radius,base,0,2,right,right);
                } else strip(dir,radius,base,-2,2,left,left);
            }
        }

        private void ring(float y,int normal,float inner,float outer,int left,int right) {
            cap(y,normal,-outer,-inner,-inner,inner,left);
            cap(y,normal,inner,-inner,outer,inner,right);
            for (int sign=-1;sign<=1;sign+=2) {
                float z=sign<0?-outer:inner,end=sign<0?-inner:outer;
                if (left==right) cap(y,normal,-outer,z,outer,end,left);
                else {
                    cap(y,normal,-outer,z,0,end,left);
                    cap(y,normal,0,z,outer,end,right);
                }
            }
        }

        private void cap(float y,int normal,float x,float z,float endX,float endZ,int tint) {
            float near=normal>0?endZ:z,far=normal>0?z:endZ;
            vertex(x,y,near,tint,0,normal,0);
            vertex(endX,y,near,tint,0,normal,0);
            vertex(endX,y,far,tint,0,normal,0);
            vertex(x,y,far,tint,0,normal,0);
        }

        private void strip(Direction dir,float r,float base,int from,int to,int low,int high) {
            int dx=dir.getStepX(),dz=dir.getStepZ();
            float x=dx*r+dz*from,z=dz*r-dx*from,endX=dx*r+dz*to,endZ=dz*r-dx*to;
            vertex(x,base+.04f,z,low,dx,0,dz);
            vertex(endX,base+.04f,endZ,low,dx,0,dz);
            vertex(endX,base+.96f,endZ,high,dx,0,dz);
            vertex(x,base+.96f,z,high,dx,0,dz);
        }

        private void vertex(float x,float y,float z,int tint,int nx,int ny,int nz) {
            out.addVertex(pose,x,y,z).setColor(tint).setUv(u,v).setOverlay(overlay)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(pose,nx,ny,nz);
        }
    }

    // 创造罐与能脉罐沿用相同内腔和表尺，远处直接显示常规液面和双层雾壳
    static void creative(PoseStack pose,MultiBufferSource buffers,FluidStack fluid,boolean gas,boolean detailed,
                         int light,int overlay,TextureAtlasSprite sprite,int tint) {
        if (detailed && !gas) return;
        int emission=fluid.getFluidType().getLightLevel(fluid);
        int lit=LightTexture.pack(Math.max(LightTexture.block(light),emission),LightTexture.sky(light));
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.scale(1f/32,1f/32,1f/32);
        if (!detailed) {
            var out=buffers.getBuffer(gas?RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS)
                    :RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
            var volume=new Volume(pose.last(),out,lit,overlay,sprite,tint);
            if (gas) volume.gas(6.06f,20.94f,1,0);
            else volume.liquid(5,1);
        }
        if (gas) {
            var meter=buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
            var white=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
            new Volume(pose.last(),meter,lit,overlay,white,tint).meter(1);
        }
        pose.popPose();
    }

    private static void fill(FluidStack fluid,PhaseTank tank,PoseStack.Pose pose,MultiBufferSource buffers,
                             int light,int overlay,float partial) {
        var style=IClientFluidTypeExtensions.of(fluid.getFluid());
        var texture=style.getStillTexture(fluid);
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        int rgb=style.getTintColor(fluid);
        int emission=fluid.getFluidType().getLightLevel(fluid);
        int lit=LightTexture.pack(Math.max(LightTexture.block(light),emission),LightTexture.sky(light));
        float level=Math.min(1f,fluid.getAmount()/(float)PhaseTank.capacity(tank.tier));
        var sprite=atlas.apply(texture==null?WHITE:texture);
        if (tank.gas) {
            var mist=buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            new Volume(pose,mist,lit,overlay,sprite,rgb).gas(tank.tier==5?6.06f:5.06f,20.94f,level,TankLight.angle(partial));
            var meter=buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
            new Volume(pose,meter,lit,overlay,atlas.apply(WHITE),rgb).meter(level);
        } else {
            var out=buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
            new Volume(pose,out,lit,overlay,sprite,rgb).liquid(tank.tier,level);
        }
    }

    static void chamber(Fluid gas,float pressure,double time,PoseStack pose,MultiBufferSource buffers,int light,int overlay,
                        float x,float y,float z,float width,float height,float depth) {
        if (pressure==0) return;
        var style=IClientFluidTypeExtensions.of(gas);
        var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(style.getStillTexture());
        var mist=buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        pose.pushPose();
        pose.translate(x,y,z);
        pose.scale(width/(2*Volume.R),1,depth/(2*Volume.R));
        new Volume(pose.last(),mist,light,overlay,sprite,style.getTintColor()).gas(0,height,pressure,time);
        pose.popPose();
    }

    private record Volume(PoseStack.Pose pose,VertexConsumer out,int light,int overlay,TextureAtlasSprite sprite,int color) {
        private static final float R=8.92f;
        private static final int[] CEILING={26,25,26,25,26,24};

        private void liquid(int tier,float level) {
            float bottom=6.06f,top=bottom+(CEILING[tier]-.06f-bottom)*level;
            float rim=Math.max(bottom,top-.50f);
            int side=ARGB32.multiply(color,0xe4f4f4f4);
            int deep=ARGB32.multiply(color,0xe4b0b0b0);
            int shine=ARGB32.lerp(.15f,color,0xffffffff);
            for (Direction dir:Direction.Plane.HORIZONTAL) {
                int dx=dir.getStepX(),dz=dir.getStepZ();
                float x=(dx-dz)*R,z=(dz+dx)*R;
                if (rim>bottom) wall(x,z,z,-x,bottom,rim,deep,side,dx,dz);
                wall(x,z,z,-x,rim,top,side,shine,dx,dz);
            }
            for (int i=0;i<4;i++) {
                float x=i==1 || i==2?R:-R,z=i<2?R:-R;
                vertex(x,top,z,.5f+x/32,.5f+z/32,shine,0,1,0);
            }
        }

        private void wall(float x,float z,float endX,float endZ,float bottom,float top,int low,int high,int dx,int dz) {
            float left=.5f-R/32,right=.5f+R/32;
            vertex(x,bottom,z,left,1-bottom/32,low,dx,0,dz);
            vertex(endX,bottom,endZ,right,1-bottom/32,low,dx,0,dz);
            vertex(endX,top,endZ,right,1-top/32,high,dx,0,dz);
            vertex(x,top,z,left,1-top/32,high,dx,0,dz);
        }

        // 两层错开的八角雾壳共用侧面动画，肩部较浓，存量只改变雾密度
        private void gas(float bottom,float top,float level,double time) {
            float density=(.35f+.65f*level)*Math.min(1,level*12);
            for (int layer=0;layer<2;layer++) {
                float r=R-layer*2.2f,c=r-4+layer;
                float v=.08f+.16f*layer;
                double phase=time*(layer==0?2:-3)+layer;
                for (Direction dir:Direction.Plane.HORIZONTAL) {
                    int dx=dir.getStepX(),dz=dir.getStepZ();
                    float x=dx*r-dz*c,z=dz*r+dx*c;
                    float a=dx*r+dz*c,b=dz*r-dx*c;
                    float u=.5f+.11f*(float)Math.sin(phase+dx+2*dz);
                    float skew=.08f*(float)Math.cos(phase-dx+dz);
                    int low=ARGB32.color((int)(density*(27+level*52)),color);
                    int high=ARGB32.color((int)(density*(229+23*Math.sin(phase+dx-dz))),ARGB32.lerp(.10f,color,-1));
                    vertex(x,bottom,z,u-.31f,v+.7f,low,dx,0,dz);
                    vertex(a,bottom,b,u+.31f,v+.7f,low,dx,0,dz);
                    vertex(a,top,b,u+.31f+skew,v,high,dx,0,dz);
                    vertex(x,top,z,u-.31f+skew,v,high,dx,0,dz);
                    float nx=(dx+dz)*.707107f,nz=(dz-dx)*.707107f;
                    vertex(a,bottom,b,.15f,v+.7f,low,nx,0,nz);
                    vertex(z,bottom,-x,.45f,v+.7f,low,nx,0,nz);
                    vertex(z,top,-x,.45f+skew,v,high,nx,0,nz);
                    vertex(a,top,b,.15f+skew,v,high,nx,0,nz);
                }
            }
        }

        // 量管正面是一块完整矩形，端点独立于旁边的五条刻线
        private void meter(float level) {
            float top=6+14*level,z=11.035f;
            int ink=ARGB32.lerp(.12f,ARGB32.opaque(color),-1);
            int edge=ARGB32.lerp(.34f,ink,-1);
            vertex(-4,6,z,.5f,.5f,edge,0,0,1);
            vertex(-2,6,z,.5f,.5f,ink,0,0,1);
            vertex(-2,top,z,.5f,.5f,ink,0,0,1);
            vertex(-4,top,z,.5f,.5f,edge,0,0,1);
        }

        private void vertex(float x,float y,float z,float u,float v,int tint,float nx,float ny,float nz) {
            out.addVertex(pose,x,y,z).setColor(tint).setUv(sprite.getU(u),sprite.getV(v))
                    .setOverlay(overlay).setLight(light).setNormal(pose,nx,ny,nz);
        }
    }
}
