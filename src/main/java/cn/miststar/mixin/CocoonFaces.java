package cn.miststar.mixin;

import cn.miststar.CocoonShell;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class CocoonFaces {
    @Inject(method="setBlocksDirty",at=@At("HEAD"),remap=false)
    private void miststar$exposure(BlockPos pos,BlockState before,BlockState after,CallbackInfo info) {
        if (before.getBlock()!=after.getBlock()) CocoonShell.changed((ClientLevel)(Object)this,pos);
    }
}
