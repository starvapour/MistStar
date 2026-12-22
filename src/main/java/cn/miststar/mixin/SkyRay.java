package cn.miststar.mixin;

import cn.miststar.SkyHits;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ProjectileUtil.class)
abstract class SkyRay {
    private static final String PICK="getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;";
    private static final String PROJECTILE="getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;";

    @ModifyVariable(method={PICK,PROJECTILE},at=@At("HEAD"),argsOnly=true,ordinal=0,remap=false)
    private static Predicate<Entity> miststar$ordinary(Predicate<Entity> filter) {
        return SkyHits.ordinary(filter);
    }

    @Inject(method=PICK,at=@At("RETURN"),cancellable=true,remap=false)
    private static void miststar$sight(Entity viewer,Vec3 from,Vec3 to,AABB area,Predicate<Entity> filter,
                                       double limitSq,CallbackInfoReturnable<EntityHitResult> cir) {
        var result=SkyHits.pick(viewer.level(),viewer,from,to,area,filter,limitSq,0,true,cir.getReturnValue());
        if (result!=cir.getReturnValue()) cir.setReturnValue(result);
    }

    @Inject(method=PROJECTILE,at=@At("RETURN"),cancellable=true,remap=false)
    private static void miststar$flight(Level level,Entity source,Vec3 from,Vec3 to,AABB area,Predicate<Entity> filter,
                                        float margin,CallbackInfoReturnable<EntityHitResult> cir) {
        var result=SkyHits.pick(level,source,from,to,area,filter,Double.POSITIVE_INFINITY,margin,false,cir.getReturnValue());
        if (result!=cir.getReturnValue()) cir.setReturnValue(result);
    }
}
