package cn.miststar.mixin;

import cn.miststar.CampGear;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
abstract class CampSleep {
    // 保留原版同维度人数、深睡计时和 NeoForge 睡眠结束事件，只在判定与提示中替换比例。
    @WrapOperation(method={"tick","canSleepThroughNights","announceSleepStatus"},remap=false,
            at=@At(value="INVOKE",target="Lnet/minecraft/world/level/GameRules;getInt(Lnet/minecraft/world/level/GameRules$Key;)I"))
    private int miststar$sleepPercentage(GameRules rules, GameRules.Key<GameRules.IntegerValue> key, Operation<Integer> original) {
        int value=original.call(rules,key);
        return key==GameRules.RULE_PLAYERS_SLEEPING_PERCENTAGE
                ?CampGear.sleepPercentage((ServerLevel)(Object)this,value):value;
    }
}
