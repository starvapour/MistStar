package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;

import static cn.miststar.Conduits.*;

// 组合件只记录通道位和各管设置，不能把任意物品或带货管道嵌套进管壁
final class BundleParts {
    static final Kind[] KINDS={Kind.ITEM,Kind.LIQUID,Kind.GAS,Kind.ENERGY,Kind.COMPUTE};
    private static final int ALL=(1<<KINDS.length)-1;

    static void appearance(ItemStack stack,int bits) {
        if (bits==0) return;
        var tag=new CompoundTag();
        tag.putInt("Channels",bits);
        BlockItem.setBlockEntityData(stack,TYPE.get(),tag);
    }

    static ItemStack example(int tier) {
        var inputs=new ArrayList<ItemStack>();
        for (var kind:KINDS) inputs.add(new ItemStack(pipe(kind,tier)));
        return combine(inputs);
    }

    static int mask(ItemStack stack) {
        if (stack.isEmpty() || !(Block.byItem(stack.getItem()) instanceof Pipe pipe)) return 0;
        if (pipe.kind!=Kind.BUNDLE) return 1<<pipe.kind.ordinal();
        // 渲染每条色带都要读掩码，只读这一个字段，避免反复复制等待交付的货物
        return mask(stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA,CustomData.EMPTY).getUnsafe());
    }

    static int mask(CompoundTag tag) {
        int bits=tag.getInt("Channels");
        return (bits&~ALL)==0 && Integer.bitCount(bits)>=2?bits:0;
    }

    private static ItemStack item(Pipe pipe,boolean covered,CompoundTag tag) {
        var result=new ItemStack(pipe);
        if (covered) result.set(DataComponents.BLOCK_STATE,BlockItemStateProperties.EMPTY.with(OPAQUE,true));
        if (!tag.isEmpty()) BlockItem.setBlockEntityData(result,TYPE.get(),tag);
        return result;
    }

    static boolean validSingle(ItemStack in) {
        if (in.isEmpty() || !(Block.byItem(in.getItem()) instanceof Pipe part) || part.kind==Kind.BUNDLE) return false;
        if (in.getComponentsPatch().isEmpty()) return true;
        var data=in.getOrDefault(DataComponents.BLOCK_ENTITY_DATA,CustomData.EMPTY).copyTag();
        data.remove("id");
        if (!data.isEmpty() && (!part.operational() || !valid(data,part))) return false;
        return ItemStack.isSameItemSameComponents(in,item(part,opaque(in),data));
    }

    static ItemStack combine(List<ItemStack> inputs) {
        if (inputs.size()<2 || inputs.size()>KINDS.length) return ItemStack.EMPTY;
        var tag=new CompoundTag();
        int tier=-1,bits=0,covers=0;
        for (var in:inputs) {
            if (!validSingle(in)) return ItemStack.EMPTY;
            var part=(Pipe)Block.byItem(in.getItem());
            if (tier>=0 && tier!=part.tier) return ItemStack.EMPTY;
            tier=part.tier;
            int bit=1<<part.kind.ordinal();
            if ((bits&bit)!=0) return ItemStack.EMPTY;
            bits|=bit;
            if (opaque(in)) covers|=bit;
            var data=in.getOrDefault(DataComponents.BLOCK_ENTITY_DATA,CustomData.EMPTY).copyTag();
            data.remove("id");
            if (!data.isEmpty()) tag.put("Lane"+part.kind.ordinal(),data);
        }
        tag.putInt("Channels",bits);
        if (covers!=0) tag.putInt("Covers",covers);
        return item(pipe(Kind.BUNDLE,tier),covers==bits,tag);
    }

    private static boolean valid(CompoundTag data,Pipe part) {
        for (var key:data.getAllKeys()) if (!key.equals("Speed") && !key.equals("Ports") && !key.equals("Disconnected")
                && !(key.equals("VacuumJacket") && part.kind==Kind.LIQUID && part.tier==4 && data.getBoolean(key)))
            return false;
        int speed=data.getInt("Speed"),ports=data.getInt("Ports");
        if (speed<0 || speed>(part.tier<3?0:4) || (data.getInt("Disconnected")&~63)!=0 || (ports>>>18)!=0)
            return false;
        for (int i=0;i<6;i++,ports>>>=3) {
            int index=ports&7;
            if (index!=0 && (part.kind.signal() || index>=PhaseTank.Mode.ALL.length
                    || !PhaseTank.Mode.ALL[index].available(part.tier))) return false;
        }
        return true;
    }

    private static boolean laneKey(String key,int bits) {
        for (var kind:KINDS) if ((bits&(1<<kind.ordinal()))!=0 && key.equals("Lane"+kind.ordinal())) return true;
        return false;
    }

    static List<ItemStack> split(ItemStack input) {
        if (input.isEmpty() || !(Block.byItem(input.getItem()) instanceof Pipe part) || part.kind!=Kind.BUNDLE
                || ConduitEntity.carrying(input)) return List.of();
        var data=input.getOrDefault(DataComponents.BLOCK_ENTITY_DATA,CustomData.EMPTY).copyTag();
        int bits=mask(data);
        if (bits==0 || (data.getInt("Covers")&~bits)!=0 || (data.getInt("Disconnected")&~63)!=0
                || !TYPE.getId().toString().equals(data.getString("id"))) return List.of();
        if (!ItemStack.isSameItemSameComponents(input,item(part,opaque(input),data.copy()))) return List.of();
        for (var key:data.getAllKeys()) if (!key.equals("id") && !key.equals("Channels") && !key.equals("Covers")
                && !key.equals("Disconnected") && !laneKey(key,bits)) return List.of();
        var parts=new ArrayList<ItemStack>();
        for (var kind:KINDS) {
            int bit=1<<kind.ordinal();
            if ((bits&bit)==0) continue;
            var single=pipe(kind,part.tier);
            var settings=data.getCompound("Lane"+kind.ordinal());
            if (!valid(settings,single) || !single.operational() && !settings.isEmpty()) return List.of();
            parts.add(item(single,(data.getInt("Covers")&bit)!=0,settings));
        }
        return List.copyOf(parts);
    }
}
