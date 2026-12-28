package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class UnderdeepHazards {
    private UnderdeepHazards() {}

    static void step(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.getY()>48 || !p.onGround()
                || p.isShiftKeyDown() || !UnderdeepEncounters.visitor(p)) return;
        var w=p.serverLevel();
        var floor=p.blockPosition().below();
        if (!Starplate.onStar(w) || !w.getBlockState(floor).is(Blocks.CRACKED_STONE_BRICKS)) return;
        var piece=Underdeep.at(w,floor);
        if (piece==null) return;
        for (var trap:piece.plan().traps) if (floor.equals(piece.absolute(trap.floor()))) {
            fire(p,floor,piece.absolute(trap.source()),trap.kind());
            return;
        }
    }

    static boolean fire(ServerPlayer p,BlockPos floor,BlockPos source,String kind) {
        var w=p.serverLevel();
        if (!UnderdeepEncounters.visitor(p) || p.isShiftKeyDown() || !Starplate.onStar(w)
                || !w.hasChunkAt(source) || !w.hasChunkAt(floor)
                || !w.getBlockState(floor).is(Blocks.CRACKED_STONE_BRICKS)) return false;
        // 先结清点位再发射，和平探索、拆掉机关与重入都不会再给一次机会
        if (!UnderdeepEncounters.get(w).claim(floor) || !UnderdeepEncounters.enabled(w)) return false;
        var state=w.getBlockState(source);
        switch (kind) {
            case "bolt" -> {
                if (!state.is(Blocks.CHISELED_STONE_BRICKS)) return false;
                // 固定方向只横穿石板一线，封住箭孔即可截停
                var dir=Vec3.atLowerCornerOf(floor.above().subtract(source)).normalize();
                var start=source.getCenter().add(dir.scale(.82)).add(0,.22,0);
                if (!w.isEmptyBlock(BlockPos.containing(start))) return false;
                var arrow=new Arrow(w,start.x,start.y,start.z,new ItemStack(Items.ARROW),null);
                arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
                arrow.setBaseDamage(2);
                arrow.shoot(dir.x,0,dir.z,1.2f,0);
                if (!w.addFreshEntity(arrow)) return false;
                w.levelEvent(1002,source,0);
            }
            case "stalactite" -> {
                if (!state.is(Blocks.POINTED_DRIPSTONE)
                        || state.getValue(BlockStateProperties.VERTICAL_DIRECTION)!=Direction.DOWN) return false;
                w.playSound(null,source,SoundEvents.POINTED_DRIPSTONE_HIT,SoundSource.BLOCKS,1,.7f);
                w.sendParticles(ParticleTypes.FALLING_DRIPSTONE_WATER,source.getX()+.5,source.getY(),source.getZ()+.5,5,.12,0,.12,0);
                w.scheduleTick(source,Blocks.POINTED_DRIPSTONE,14);
            }
            case "rock" -> {
                if (!state.is(Blocks.CRACKED_DEEPSLATE_BRICKS)) return false;
                w.playSound(null,source,SoundEvents.DEEPSLATE_BREAK,SoundSource.BLOCKS,1,.65f);
                FallingBlockEntity.fall(w,source,state).setHurtsEntities(1,3);
            }
            default -> { return false; }
        }
        return true;
    }
}
