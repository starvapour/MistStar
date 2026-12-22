package cn.miststar.mixin;

import cn.miststar.SkyHits;
import java.util.List;
import java.util.function.ObjDoubleConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets="mcp.mobius.waila.gui.hud.RayCaster",remap=false)
abstract class SkyOverlay {
    @ModifyVariable(method="cast",at=@At("STORE"),ordinal=0,require=0,remap=false)
    private static List<Entity> miststar$visible(List<Entity> list,Level level,Entity viewer,Vec3 from,Vec3 dir,
                                                double distance,ObjDoubleConsumer<HitResult> accept) {
        return SkyHits.overlay(list,level,viewer,from,dir,distance,accept);
    }
}
