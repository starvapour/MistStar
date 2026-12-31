package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Oilfield {
    private Oilfield() {}

    static final DeferredHolder<Block,Block> GAS=rock("gas_sandstone"),DEPLETED=rock("depleted_sandstone");

    private static DeferredHolder<Block,Block> rock(String id) {
        return Miststar.BLOCKS.register(id,()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.SANDSTONE)));
    }

    static void register(IEventBus bus) {
        Wildlife.item("gas_sandstone",()->new BlockItem(GAS.get(),new Item.Properties()));
        Wildlife.item("depleted_sandstone",()->new BlockItem(DEPLETED.get(),new Item.Properties()));
        Wildlife.item("geological_scanner",Scanner::new);
    }

    static boolean oil(BlockState state) {
        return state.is(MineralFluids.OIL.block.get()) && state.getFluidState().isSource();
    }

    record Reading(int oil,int gas,int x,int z,int depth,int thickness,boolean partial) {}

    // 只在玩家主动勘探时检索已加载区段，已抽空的油柱和贫化砂岩不再计量
    static Reading survey(ServerLevel level,BlockPos center,boolean detail) {
        int radius=detail?32:16,width=2*radius+1;
        int minX=center.getX()-radius,minZ=center.getZ()-radius;
        int floor=Math.max(level.getMinBuildHeight(),center.getY()-383);
        int low=level.getSectionIndex(floor),high=level.getSectionIndex(center.getY());
        var gas=GAS.get();
        var oil=MineralFluids.OIL.block.get();
        short[] depth=new short[width*width],thickness=new short[width*width];
        boolean[] hasOil=new boolean[width*width];
        int liquid=0,rock=0;
        boolean partial=false;
        for (int cx=minX>>4;cx<=(minX+2*radius)>>4;cx++) {
            for (int cz=minZ>>4;cz<=(minZ+2*radius)>>4;cz++) {
                int x0=Math.max(cx*16,minX),x1=Math.min(cx*16+15,minX+2*radius);
                int z0=Math.max(cz*16,minZ),z1=Math.min(cz*16+15,minZ+2*radius);
                int dx=Math.clamp(center.getX(),x0,x1)-center.getX();
                int dz=Math.clamp(center.getZ(),z0,z1)-center.getZ();
                if (dx*dx+dz*dz>radius*radius) continue;
                var chunk=level.getChunkSource().getChunkNow(cx,cz);
                if (chunk==null) {
                    partial=true;
                    continue;
                }
                for (int i=high;i>=low;i--) {
                    var section=chunk.getSection(i);
                    if (section.hasOnlyAir() || !section.maybeHas(s->s.is(gas) || s.is(oil))) continue;
                    int bottom=level.getSectionYFromSectionIndex(i)*16;
                    int y0=Math.max(floor,bottom),y1=Math.min(bottom+15,center.getY());
                    for (int x=x0;x<=x1;x++) for (int z=z0;z<=z1;z++) {
                        dx=x-center.getX();
                        dz=z-center.getZ();
                        if (dx*dx+dz*dz>radius*radius || !level.getWorldBorder().isWithinBounds(x,z)) continue;
                        int slot=(z-minZ)*width+x-minX;
                        for (int y=y1;y>=y0;y--) {
                            var state=section.getBlockState(x&15,y&15,z&15);
                            if (state.is(gas)) {
                                rock++;
                                thickness[slot]++;
                            } else if (oil(state)) {
                                liquid++;
                                hasOil[slot]=true;
                            } else continue;
                            if (depth[slot]==0) depth[slot]=(short)(center.getY()+1-y);
                        }
                    }
                }
            }
        }
        // 优先推荐同柱既有气又有油的近井位，其次是单独的含气层
        int best=0,score=-1;
        for (int i=0;i<depth.length;i++) if (depth[i]!=0) {
            int dx=i%width-radius,dz=i/width-radius;
            int rank=(thickness[i]>0?2:0)+(hasOil[i]?1:0);
            int value=rank*width*width-dx*dx-dz*dz;
            if (value>score) {
                best=i;
                score=value;
            }
        }
        return new Reading(liquid,rock,minX+best%width,minZ+best/width,depth[best],thickness[best],partial);
    }

    private static final class Scanner extends Item {
        Scanner() { super(new Properties().stacksTo(1).component(DataComponents.CUSTOM_DATA,EquipmentEnergy.cell(32000))); }

        @Override public boolean isBarVisible(ItemStack stack) { return EquipmentEnergy.get(stack)>0; }
        @Override public int getBarColor(ItemStack stack) { return 0x48d8cf; }
        @Override public int getBarWidth(ItemStack stack) { return Math.round(13f*EquipmentEnergy.get(stack)/EquipmentEnergy.max(stack)); }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            lines.add(Component.translatable("menu.miststar.grid.stored",EquipmentEnergy.get(stack),EquipmentEnergy.max(stack))
                    .withColor(0x94d9dc));
            lines.add(Component.translatable("tooltip.miststar.geological_scanner").withColor(0xabc3ca));
        }

        @Override public InteractionResult useOn(UseOnContext context) {
            if (context.getClickedFace()!=Direction.UP) return InteractionResult.PASS;
            if (context.getPlayer() instanceof ServerPlayer player) {
                var stack=context.getItemInHand();
                boolean detail=player.isShiftKeyDown();
                int charge=detail?500:100;
                if (!player.isCreative() && EquipmentEnergy.get(stack)<charge) {
                    player.displayClientMessage(Component.translatable("hud.miststar.survey_no_power",charge),true);
                    return InteractionResult.FAIL;
                }
                if (!player.isCreative()) EquipmentEnergy.extract(stack,charge,false);
                player.getCooldowns().addCooldown(this,detail?40:20);
                var r=survey(player.serverLevel(),context.getClickedPos(),detail);
                var result=r.depth==0?Component.translatable("hud.miststar.survey_dry")
                        :Component.translatable("hud.miststar.survey_stock",r.oil,r.gas);
                if (detail && r.depth!=0) result.append(" ").append(Component.translatable("hud.miststar.survey_strata",r.x,r.z,r.depth,r.thickness));
                if (r.partial) result.append(" ").append(Component.translatable("hud.miststar.survey_partial"));
                player.displayClientMessage(result,!detail);
            }
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
    }
}
