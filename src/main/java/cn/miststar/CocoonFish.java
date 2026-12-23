package cn.miststar;

import java.util.List;
import java.util.function.Function;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.stats.Stats;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.*;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CocoonFish {
    static final String ID="flowing_crystal_fishing_rod";
    static final DeferredHolder<EntityType<?>, EntityType<Bobber>> TYPE=Miststar.ENTITIES.register("crystal_bobber",()->
            EntityType.Builder.<Bobber>of(Bobber::new,MobCategory.MISC).noSave().noSummon()
                    .sized(.25f,.25f).clientTrackingRange(4).updateInterval(1).build("miststar:crystal_bobber"));

    // 只登记没有群系及事件生成途径的宇宙生命，不能按图鉴页批量抓取
    private static final List<Function<ServerLevel,Mob>> VISITORS=List.of(w->{
        var bird=StellarMigrant.TYPE.get().create(w);
        bird.juvenile(w.random.nextInt(4)==0);
        return bird;
    },w->Visitor.TYPES.get(Visitor.HAKUN).get().create(w),
      w->Visitor.TYPES.get(Visitor.CHAKA).get().create(w),
      w->Visitor.TYPES.get(Visitor.HOUND).get().create(w),
      w->Visitor.TYPES.get(Visitor.DEMON).get().create(w),
      w->OceanStock.FLUTE.get().create(w),
      w->OceanStock.ISLAND.get().create(w),
      w->{
          var drifter=AuroraDrifter.TYPE.get().create(w);
          drifter.setBaby(w.random.nextInt(4)==0);
          return drifter;
      },
      w->SilverCrystalVortex.TYPE.get().create(w),
      w->QuartzEdgeButterfly.TYPE.get().create(w),
      w->MercuryWing.TYPE.get().create(w),
      w->SkybridgeFlyer.CLOUD.get().create(w),
      w->SkybridgeFlyer.STAR.get().create(w),
      w->OriginSpore.TYPE.get().create(w),
      w->HoverSeed.TYPE.get().create(w),
      w->SeaChaffBug.TYPE.get().create(w),
      w->CryogenicBeast.TYPE.get().create(w),
      w->FlagSymbiont.TYPE.get().create(w),
      w->NightmareDrake.TYPE.get().create(w),
      w->EchoMote.TYPE.get().create(w),
      w->FractalDust.TYPE.get().create(w),
      w->MistFen.TYPE.get().create(w),
      w->StasisDecomposer.TYPE.get().create(w),
      w->QuasarGel.TYPE.get().create(w),
      w->GlimmerSheet.TYPE.get().create(w),
      w->Whisperer.TYPE.get().create(w),
      w->StarGatherer.TYPE.get().create(w),
      w->Abyssfolk.TYPE.get().create(w),
      w->Inkshade.TYPE.get().create(w),
      w->Vinefolk.TYPE.get().create(w),
      w->MillenniumBi.TYPE.get().create(w),
      w->Ringeye.TYPE.get().create(w),
      w->Yixing.TYPE.get().create(w),
      w->OrondeVillager.TYPE.get().create(w),
      w->Moonclack.TYPE.get().create(w),
      w->RefugeLink.TYPE.get().create(w),
      w->CranialDome.TYPE.get().create(w),
      w->MeltLink.TYPE.get().create(w),
      w->CrystalSoul.TYPE.get().create(w),
      w->Lingting.TYPE.get().create(w),
      w->StringFlash.TYPE.get().create(w),
      w->Eraser.TYPE.get().create(w),
      w->TianyuanRecord.TYPE.get().create(w),
      w->LightExcavator.TYPE.get().create(w),
      w->CloudFolk.TYPE.get().create(w),
      w->HorizonFolk.TYPE.get().create(w),
      w->ImitationVessel.TYPE.get().create(w),
      w->Endseer.TYPE.get().create(w),
      w->Sightwright.TYPE.get().create(w),
      w->Trifocal.TYPE.get().create(w),
      w->OceanStarFolk.TYPE.get().create(w),
      w->Ironspine.TYPE.get().create(w),
      w->StarEnvoy.TYPE.get().create(w),
      w->IrisRecord.TYPE.get().create(w),
      w->RingworldOrb.TYPE.get().create(w),
      w->DriftLens.TYPE.get().create(w),
      w->WakeRecord.TYPE.get().create(w),
      w->BlackMountainFolk.TYPE.get().create(w),
      w->Youhai.TYPE.get().create(w),
      w->Eversleeper.TYPE.get().create(w),
      w->StarElf.TYPE.get().create(w),
      w->PrimordialOrigin.TYPE.get().create(w),
      w->DarkLantern.TYPE.get().create(w));

    static void register() { Wildlife.item(ID,Rod::new); }
    static boolean protectedFromSea(Entity e) { return e instanceof Bobber; }

    static void hint(Player p,String key,Object... args) {
        p.displayClientMessage(Component.translatable("message.miststar.cocoon_fish."+key,args),true);
    }

    private static boolean edibleBait(ItemStack stack) {
        return stack.is(Miststar.MEAT.get()) || stack.is(Miststar.ROAST.get());
    }

    // 始终取实际物品栈。主物品栏的 0–8 是快捷栏，9–35 是背包，不含盔甲和容器。
    static ItemStack bait(Player p) {
        var off=p.getOffhandItem();
        if (edibleBait(off)) return off;
        var slots=p.getInventory().items;
        for (int i=0;i<slots.size();i++) {
            var stack=slots.get(i);
            if (edibleBait(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static final class Rod extends FishingRodItem {
        Rod() { super(new Item.Properties().durability(256)); }

        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            lines.add(Component.translatable("message.miststar.cocoon_fish.bait").withStyle(net.minecraft.ChatFormatting.GRAY));
            lines.add(Component.translatable("message.miststar.cocoon_fish.visitors").withStyle(net.minecraft.ChatFormatting.GRAY));
        }

        @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            if (level.dimension()!=Cocoon.KEY || p.fishing!=null && !(p.fishing instanceof Bobber)) {
                if (!level.isClientSide) hint(p,"wrong_sea");
                return InteractionResultHolder.fail(stack);
            }
            if (hand!=InteractionHand.MAIN_HAND || p.fishing==null && bait(p).isEmpty()) {
                if (!level.isClientSide) hint(p,"bait");
                return InteractionResultHolder.fail(stack);
            }
            // 已抛线时即使刚失饵也要进入 retrieve，及时收回浮标。
            if (p.fishing!=null) return super.use(level,p,hand);
            if (level instanceof ServerLevel w) {
                var hook=new Bobber(TYPE.get(),w);
                hook.setOwner(p);
                hook.moveTo(p.getX(),p.getEyeY(),p.getZ(),p.getYRot(),p.getXRot());
                hook.setDeltaMovement(p.getLookAngle().scale(1.58));
                var lure=EnchantmentHelper.getFishingTimeReduction(w,stack,p);
                hook.wait=Math.max(50,120+w.random.nextInt(121)-(int)(20*lure));
                if (!w.addFreshEntity(hook)) {
                    hook.discard();
                    return InteractionResultHolder.fail(stack);
                }
                w.playSound(null,p.blockPosition(),SoundEvents.FISHING_BOBBER_THROW,SoundSource.PLAYERS,.6f,.8f);
                p.awardStat(Stats.ITEM_USED.get(this));
                p.gameEvent(GameEvent.ITEM_INTERACT_START);
            }
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
    }

    static final class Bobber extends FishingHook {
        private int wait;
        private BlockPos pool;

        Bobber(EntityType<? extends FishingHook> type,Level level) { super(type,level); }

        boolean biting() { return pool!=null && wait<=0 && wait>-60; }

        // 原版钓钩不处理位置更正，专用浮标由服务端判定落点和下沉时刻
        @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps) {
            setPos(x,y,z);
        }

        @Override public void tick() {
            baseTick();
            if (!(level() instanceof ServerLevel w)) return;
            var p=getPlayerOwner();
            if (p==null || !p.isAlive() || p.level()!=w || p.fishing!=this || distanceToSqr(p)>32*32
                    || !p.getMainHandItem().is(Wildlife.get(ID))) {
                discard();
                return;
            }
            if (bait(p).isEmpty()) {
                hint(p,"bait_lost");
                discard();
                return;
            }
            if (pool==null) {
                // 一次可跨越多格，用射线取第一个液面或实体方块，禁止穿过岛岸
                Vec3 next=position().add(getDeltaMovement());
                var hit=w.clip(new ClipContext(position(),next,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this));
                if (hit.getType()==HitResult.Type.MISS) {
                    setPos(next);
                    setDeltaMovement(getDeltaMovement().scale(.95).add(0,-.05,0));
                    return;
                }
                if (!Cocoon.sea(w,hit.getBlockPos())) {
                    hint(p,"wrong_sea");
                    discard();
                    return;
                }
                pool=hit.getBlockPos();
                setPos(hit.getLocation());
                setDeltaMovement(Vec3.ZERO);
                splash(w);
            }
            if (!Cocoon.sea(w,pool)) {
                discard();
                return;
            }
            if (--wait==0) {
                splash(w);
                hint(p,"nibble");
            }
            if (wait<=-60) {
                hint(p,"miss");
                discard();
                return;
            }
            double y=pool.getY()+w.getFluidState(pool).getHeight(w,pool);
            setPos(getX(),y+(wait>0?.06:-.16)+.06*Math.sin(tickCount*.42),getZ());
            if (wait<36 && tickCount%3==0)
                w.sendParticles(ParticleTypes.END_ROD,getX(),y+.08,getZ(),3,.14,.05,.14,.035);
        }

        private void splash(ServerLevel w) {
            w.playSound(null,blockPosition(),SoundEvents.FISHING_BOBBER_SPLASH,SoundSource.NEUTRAL,.8f,1.1f);
            w.sendParticles(ParticleTypes.END_ROD,getX(),getY(),getZ(),18,.2,.16,.2,.10);
        }

        @Override public int retrieve(ItemStack rod) {
            var p=getPlayerOwner();
            if (!(level() instanceof ServerLevel w) || p==null || p.fishing!=this) return 0;
            discard();
            if (!p.isAlive() || p.level()!=w || p.getMainHandItem()!=rod || !rod.is(Wildlife.get(ID))) return 0;
            var food=bait(p);
            if (food.isEmpty()) {
                hint(p,"bait_lost");
                return 0;
            }
            if (!biting() || !Cocoon.sea(w,pool) || p.distanceToSqr(this)>32*32) {
                hint(p,"miss");
                return 0;
            }
            // 每种来客和书各占一签，交付失败不重抽也不扣饵或耐久
            int draw=random.nextInt(catchCount());
            if (draw==visitorCount()) {
                if (!deliverBook(w,p)) {
                    hint(p,"miss");
                    return 0;
                }
                trail(w,position(),p.getBoundingBox().getCenter());
            } else {
                var mob=visitor(w,draw);
                if (!land(w,mob,position())) {
                    hint(p,"crowded");
                    return 0;
                }
                if (mob instanceof Visitor visitor && visitor.species().equals(Visitor.DEMON)) Wildlife.award(p,"basket_of_stars");
                hint(p,"catch",mob.getDisplayName());
                Wildlife.award(p,"cosmic_catch");
            }
            food.consume(1,p);
            p.getInventory().setChanged();
            CocoonTide.surge(w);
            if (p instanceof net.minecraft.server.level.ServerPlayer player) Xinglan.gift(player,random);
            return 1;
        }
    }

    static int visitorCount() { return VISITORS.size(); }
    static int catchCount() { return visitorCount()+1; }
    static Mob visitor(ServerLevel w,int index) { return VISITORS.get(index).apply(w); }

    private static boolean deliverBook(ServerLevel w,Player p) {
        var book=new ItemStack(Wildlife.get(StarBook.ID));
        // 创造模式下满包也可能报告添加成功，先确认有空槽
        if (p.getInventory().getFreeSlot()>=0 && p.addItem(book)) {
            hint(p,"book");
            return true;
        }
        // 星海会解离掉落物，满包时在身旁最近的稳固岛面上静置
        for (var pos:BlockPos.withinManhattan(p.blockPosition(),2,2,2)) {
            if (!Cocoon.island(pos.getX(),pos.getZ()) || !w.hasChunkAt(pos)
                    || !w.isEmptyBlock(pos) || !w.getBlockState(pos.below()).is(Cocoon.ROCK.get())) continue;
            var drop=new ItemEntity(w,pos.getX()+.5,pos.getY()+.1,pos.getZ()+.5,book,0,0,0);
            drop.setTarget(p.getUUID());
            drop.setDefaultPickUpDelay();
            if (!w.addFreshEntity(drop)) return false;
            hint(p,"book_full");
            return true;
        }
        return false;
    }

    private static void trail(ServerLevel w,Vec3 hook,Vec3 aim) {
        for (int k=0;k<20;k++) {
            var point=hook.lerp(aim,k/20.).add(0,3*Math.sin(Math.PI*k/20),0);
            w.sendParticles(ParticleTypes.END_ROD,point.x,point.y,point.z,2,.08,.08,.08,.025);
        }
    }

    // 水面至岸边只有光迹，在安全落点才加入活体，不向任何生物发放临时免死状态
    static boolean land(ServerLevel w,Mob mob,Vec3 hook) {
        if (mob instanceof MillenniumBi bi) return bi.land(w,hook);
        if (mob instanceof NightmareDrake drake) return drake.takeOff(w,hook);
        if (mob instanceof Lingting && !Lingting.alone(w,new BlockPos(0,66,0))) return false;
        if (mob instanceof WakeRecord && !WakeRecord.alone(w,new BlockPos(0,66,0))) return false;
        if (mob instanceof IrisRecord && !IrisRecord.alone(w,new BlockPos(0,66,0))) return false;
        if (mob instanceof DriftLens && !DriftLens.alone(w,new BlockPos(0,66,0))) return false;
        if (mob instanceof Youhai && !Youhai.room(w,new BlockPos(0,66,0))) return false;
        if (mob instanceof PrimordialOrigin && !PrimordialOrigin.alone(w,new BlockPos(0,66,0))) return false;
        if (mob instanceof TianyuanRecord && !TianyuanRecord.alone(w,new BlockPos(0,66,0))) return false;
        double heading=Math.atan2(hook.z,hook.x);
        // 岛心没有可缠附的侧面。源孢从平台外第一圈台阶上岸，拥挤时沿岸另找，不覆盖方块。
        boolean strand=mob instanceof OriginSpore;
        int[] radii=strand ? new int[]{29,28} : new int[]{21,15,9,4,0};
        for (int r:radii) for (int i=0;i<(r==0?1:16);i++) {
            if (mob instanceof Eversleeper && r!=21) continue;
            if (mob instanceof LightExcavator && r<9) continue;
            if (mob instanceof Ironspine && r<9) continue;
            if (mob instanceof DriftLens && r<9) continue;
            if (mob instanceof WakeRecord && r<9) continue;
            if (mob instanceof BlackMountainFolk && r<9) continue;
            if (mob instanceof PrimordialOrigin && r<9) continue;
            double a=heading+(i%2==0?1:-1)*((i+1)/2)*Math.PI/8;
            int x=(int)Math.round(r*Math.cos(a)),z=(int)Math.round(r*Math.sin(a));
            var pos=new BlockPos(x,Cocoon.surface(x,z),z);
            if (mob instanceof Eversleeper && !w.hasChunksAt(pos.offset(-5,0,-5),pos.offset(5,9,5))) continue;
            mob.moveTo(Vec3.atBottomCenterOf(pos),w.random.nextFloat()*360,0);
            var box=mob.getBoundingBox();
            if (!w.noCollision(mob,box) || !w.getEntities(mob,box.inflate(.4),Entity::isAlive).isEmpty()
                    || w.containsAnyLiquid(box) || !supported(w,box,pos.getY()-1)) continue;
            if (mob instanceof OriginSpore spore) {
                if (pos.getY()!=66) continue;
                for (var side:Direction.Plane.HORIZONTAL) if (spore.snag(w,side)) break;
                if (spore.mode()!=OriginSpore.TANGLED) continue;
                box=mob.getBoundingBox();
            }
            if (mob instanceof Eversleeper visitor) {
                if (!visitor.dock(mob.position(),true)) continue;
                box=mob.getBoundingBox();
            }
            if (!CryogenicBeast.berth(w,mob)) continue;
            if (!w.addFreshEntity(mob)) return false;
            var aim=box.getCenter();
            trail(w,hook,aim);
            w.sendParticles(ParticleTypes.PORTAL,aim.x,aim.y,aim.z,48,1,1,1,.5);
            return true;
        }
        return false;
    }

    private static boolean supported(ServerLevel w,AABB box,int y) {
        for (var p:BlockPos.betweenClosed(BlockPos.containing(box.minX,y,box.minZ),BlockPos.containing(box.maxX,y,box.maxZ)))
            if (!Cocoon.island(p.getX(),p.getZ()) || !w.getBlockState(p).isFaceSturdy(w,p,Direction.UP)) return false;
        return true;
    }
}
