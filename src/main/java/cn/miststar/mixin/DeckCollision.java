package cn.miststar.mixin;

import cn.miststar.MovingDeck;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityGetter.class)
public interface DeckCollision {
    @Inject(method="getEntityCollisions",at=@At("RETURN"),cancellable=true,remap=false)
    default void miststar$deck(Entity entity,AABB box,CallbackInfoReturnable<List<VoxelShape>> result) {
        var shapes=MovingDeck.collisions((EntityGetter)this,entity,box,result.getReturnValue());
        if (shapes!=result.getReturnValue()) result.setReturnValue(shapes);
    }
}
