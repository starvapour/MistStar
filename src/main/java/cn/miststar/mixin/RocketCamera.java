package cn.miststar.mixin;

import cn.miststar.RocketLaunchView;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class RocketCamera {
    @Shadow(remap=false) protected abstract void setPosition(Vec3 pos);
    @Shadow(remap=false) protected abstract void setRotation(float yaw,float pitch,float roll);

    // 原版先计算第一或第三人称镜位，随后只覆盖本地乘员这一帧的视锥原点和朝向
    @Inject(method="setup",at=@At("TAIL"),remap=false)
    private void miststar$launch(BlockGetter level,Entity viewer,boolean detached,boolean mirrored,float partial,CallbackInfo ci) {
        if (!viewer.isPassenger()) return;
        var camera=RocketLaunchView.shot(viewer,partial);
        if (camera!=null) {
            setPosition(camera.eye());
            setRotation(camera.yaw(),camera.pitch(),0);
        }
    }
}
