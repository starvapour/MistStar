package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

record InspectFactory(BlockEntity core,Component title,ItemStack icon) {
    static InspectFactory find(Level level,BlockPos pos) {
        // 复用端口的成员索引与成型校验，跨档插件按底座所在机组显示
        var binding=FactoryLookup.binding(level,pos);
        if (binding==null) return null;
        var head=binding.head();
        return new InspectFactory(binding.core(),title(binding.plan().id(),head.tier),new ItemStack(head));
    }

    static Component title(String id,int tier) {
        var name=switch (id) {
            case "wash","sorting","etch","lathe","flotation","vacuum","optics","fraction","cryo","resonance" ->
                    Component.translatable("menu.miststar.machine.assembly."+id);
            default -> Component.translatable("factory.miststar.plan."+id);
        };
        return Component.translatable("menu.miststar.machine.formed."+MachineGuide.TIERS.get(tier),name);
    }
}
