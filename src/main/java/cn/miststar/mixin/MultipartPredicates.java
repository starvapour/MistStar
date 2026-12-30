package cn.miststar.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.renderer.block.model.multipart.AndCondition;
import net.minecraft.client.renderer.block.model.multipart.Condition;
import net.minecraft.client.renderer.block.model.multipart.KeyValueCondition;
import net.minecraft.client.renderer.block.model.multipart.OrCondition;
import net.minecraft.client.renderer.block.model.multipart.Selector;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Selector.class)
abstract class MultipartPredicates {
    // 同一选择器在分组时会遍历方块全部状态，只复用绑定到该状态定义的判定函数
    @Unique
    private volatile Map.Entry<StateDefinition<Block,BlockState>,Predicate<BlockState>> miststar$binding;

    @WrapOperation(method="getPredicate",at=@At(value="INVOKE",target=
            "Lnet/minecraft/client/renderer/block/model/multipart/Condition;getPredicate(Lnet/minecraft/world/level/block/state/StateDefinition;)Ljava/util/function/Predicate;"),
            require=0,remap=false)
    private Predicate<BlockState> miststar$bind(Condition condition,StateDefinition<Block,BlockState> definition,
                                                Operation<Predicate<BlockState>> original) {
        var hit=miststar$binding;
        if (hit!=null && hit.getKey()==definition) return hit.getValue();
        var predicate=original.call(condition,definition);
        var type=condition.getClass();
        if ((type==KeyValueCondition.class || type==AndCondition.class || type==OrCondition.class)
                && BuiltInRegistries.BLOCK.getKey(definition.getOwner()).getNamespace().equals("miststar")) {
            miststar$binding=Map.entry(definition,predicate);
        }
        return predicate;
    }
}
