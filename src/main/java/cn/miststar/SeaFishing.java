package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid="miststar")
final class SeaFishing {
    static final String ROD="ironbark_spinning_rod";
    static final List<String> BAITS=List.of("shoal_bait","reef_bait","trophy_bait","leviathan_bait",
            "river_fly_bait","sandworm_bait","kelp_bait","glow_bait","polar_bait","spinner_bait");
    // 只在逻辑服务端保存一竿的状态。换竿、切维度或收钩时随钩清掉。
    private static final Map<FishingHook,Cast> CASTS=new WeakHashMap<>();

    static void register() {
        CatchCertificate.register();
        Wildlife.item(ROD,SpinningRod::new);
        for (String id:BAITS) Wildlife.item(id,()->new Item(new Item.Properties()));
    }

    static boolean rod(ItemStack stack) { return stack.getItem() instanceof SpinningRod; }

    static int large(Player p) { return StarEnchantments.level(p.getMainHandItem(),"heavy_lure"); }
    static int rare(Player p) { return StarEnchantments.level(p.getMainHandItem(),"rare_lure"); }

    private static final class SpinningRod extends FishingRodItem {
        SpinningRod() { super(new Item.Properties().durability(192)); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if (hand!=InteractionHand.MAIN_HAND) return InteractionResultHolder.fail(p.getItemInHand(hand));
            if (p.fishing!=null) {
                if (p instanceof ServerPlayer sp && p.isShiftKeyDown()) control(sp,2);
                return InteractionResultHolder.sidedSuccess(p.getMainHandItem(),w.isClientSide);
            }
            var result=super.use(w,p,hand);
            if (p instanceof ServerPlayer && p.fishing!=null) CASTS.put(p.fishing,new Cast());
            return result;
        }
    }

    static String bait(Player p) {
        for (String id:BAITS) if (p.getOffhandItem().is(Wildlife.get(id))) return id;
        return "";
    }

    static boolean spend(ServerPlayer p,String id) {
        if (id.isEmpty() || !id.equals(bait(p))) return false;
        p.getOffhandItem().consume(1,p);
        return true;
    }

    static ItemStack catchItem(FishingHook hook,int count) {
        var basic=new ItemStack(Wildlife.get("leaper"),count);
        if (!(hook.getPlayerOwner() instanceof ServerPlayer p) || p.fishing!=hook) return basic;
        var cast=CASTS.get(hook);
        if (cast==null || cast.spent) return basic;
        String id=bait(p);
        // 只分流原表已经抽中的鱼，保留宝物、垃圾及附魔运气的原有权重
        if (p.getRandom().nextInt(100)<19) {
            ItemStack extra=p.getRandom().nextInt(4)==0?flotsam(p,hook):BotanicalCatch.pick(p,hook,id);
            if (!extra.isEmpty()) {
                cast.spent=true;
                if (!id.isEmpty()) spend(p,id);
                return extra;
            }
        }
        String pick=baitCatch(p,hook,id);
        cast.catchBait="";
        if (pick==null || !spend(p,id)) return basic;
        cast.catchBait=id;
        cast.spent=true;
        return new ItemStack(BuiltInRegistries.ITEM.get(Cocoon.id(pick)),count);
    }

    static String baitCatch(ServerPlayer p,FishingHook hook,String id) {
        var zone=p.serverLevel().getBiome(hook.blockPosition());
        String pick=null;
        if (id.equals("shoal_bait")) {
            if (zone.is(Cocoon.id("river")) || zone.is(Cocoon.id("rainbow_shelf"))) pick="baitfish_raw";
            else if (zone.is(Cocoon.id("prairie")) || zone.is(Cocoon.id("northern_plains"))
                    || zone.is(Cocoon.id("indigo_glade")) || zone.is(Cocoon.id("moonlight_forest"))
                    || zone.is(Cocoon.id("gulong_rainforest"))) pick="raw_mudstripe_fillet";
        } else if (id.equals("reef_bait")) {
            if (zone.is(Cocoon.id("rainbow_shelf")) || zone.is(Cocoon.id("star_isles"))) pick="sevenstripe_fish";
            else if (zone.is(Cocoon.id("abyss"))) pick="flamefish";
        }
        if (id.equals("river_fly_bait") && zone.is(Cocoon.id("river"))) pick="raw_mudstripe_fillet";
        if (id.equals("sandworm_bait") && (zone.is(Cocoon.id("star_isles")) || zone.is(Cocoon.id("rainbow_shelf"))))
            pick="sevenstripe_fish";
        return pick;
    }

    static ItemStack flotsam(ServerPlayer p,FishingHook h) {
        var pos=h.blockPosition();
        var w=p.serverLevel();
        var zone=w.getBiome(pos);
        if (!w.isWaterAt(pos) && !w.isWaterAt(pos.below())) return ItemStack.EMPTY;
        if (!zone.unwrapKey().orElseThrow().location().getNamespace().equals("miststar")) return new ItemStack(Items.BONE);
        if (p.getRandom().nextInt(3)==0) return new ItemStack(Items.BONE);
        String part=switch(zone.unwrapKey().orElseThrow().location().getPath()) {
            case "abyss" -> p.getRandom().nextBoolean()?"bipolar_eel_small_bones":"fourarm_current_spinner_arm_bone";
            case "rainbow_shelf" -> "air_sac_jellyfish_fragment";
            case "star_isles" -> p.getRandom().nextBoolean()?"shoal_sandfish_fine_scales":"auk_feather";
            case "polar_sea" -> "polar_gull_feather";
            case "deep_caverns" -> "glow_eye_vulture_feather";
            default -> "";
        };
        if (!part.isEmpty()) return new ItemStack(BuiltInRegistries.ITEM.get(Cocoon.id(part)));
        return new ItemStack(p.getRandom().nextBoolean()?Items.STICK:Items.STRING);
    }

    static boolean busy(Mob fish) {
        for (Cast cast:CASTS.values()) if (fish.getUUID().equals(cast.fish)) return true;
        return LeviathanFishing.reserved(fish);
    }

    static boolean reeling(ServerPlayer p) {
        var c=CASTS.get(p.fishing);
        return c!=null && c.input(p)==1;
    }

    static void control(ServerPlayer p,int mode) {
        var h=p.fishing;
        if (h==null || h.getPlayerOwner()!=p || !rod(p.getMainHandItem()) || !p.isAlive() || p.isSpectator()) return;
        var c=CASTS.get(h);
        if (c==null || mode<0 || mode>2) return;
        if (mode==2) {
            h.discard();
            return;
        }
        c.mode=mode;
        c.lastInput=p.tickCount;
    }

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void hooked(net.neoforged.neoforge.event.entity.player.ItemFishedEvent event) {
        var cast=CASTS.get(event.getHookEntity());
        if (cast!=null) cast.loot=event.getDrops();
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof FishingHook h)) return;
        Cast c=CASTS.remove(h);
        if (c==null || c.loot==null || !(h.getPlayerOwner() instanceof ServerPlayer p)) return;
        for (var drop:p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,h.getBoundingBox().inflate(.25))) {
            if (c.loot.stream().noneMatch(stack->stack==drop.getItem())) continue;
            var key=BuiltInRegistries.ITEM.getKey(drop.getItem().getItem());
            if (!key.getNamespace().equals("miststar")) continue;
            String species=switch(key.getPath()) {
                case "leaper","sevenstripe_fish","flamefish" -> key.getPath();
                case "baitfish_raw" -> "baitfish";
                case "raw_mudstripe_fillet" -> "mudstripe_fish";
                default -> "";
            };
            if (!species.isEmpty()) {
                CatchCertificate.award(p,species,c.catchBait,h.blockPosition());
                FishSnatch.offer(p,drop);
            }
        }
    }

    @SubscribeEvent
    public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof FishingHook h) || h.isRemoved() || h.getClass()!=FishingHook.class
                || !(h.getPlayerOwner() instanceof ServerPlayer p) || p.fishing!=h) return;
        var c=CASTS.get(h);
        if (c==null) return;
        if (!rod(p.getMainHandItem())) { h.discard(); return; }
        c.update(p,h);
    }

    static final class Cast {
        int skyTicks,mode,lastInput,waterTicks,age,slack;
        boolean giant,spent;
        java.util.List<ItemStack> loot;
        UUID fish;
        double line,tension=38,stamina=100;
        float yaw;
        BlockPos origin;
        String species,catchBait="";
        int input(ServerPlayer p) { return p.tickCount-lastInput>9?0:mode; }

        boolean sky,advised;
        Vec3 cloudCenter;
        private int payout;
        private double previousDistance;

        void clouds(ServerPlayer p,FishingHook hook,Mob target) {
            var center=cloudCenter;
            if (center==null) return;
            var packet=new SpinningPackets.Bank(hook.getId(),center.x,center.y,center.z,
                    skyTicks,fish==null?0:age+1,target==null?0:target.getId());
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersNear(
                    p.serverLevel(),null,center.x,center.y,center.z,80,packet);
        }
        boolean bite(ServerPlayer p,FishingHook h,Mob m,String id) {
            if (fish!=null || busy(m) || !id.isEmpty() && !spend(p,id)) return false;
            catchBait=id;
            origin=h.blockPosition();
            sky=skyTicks>0 && !h.isInWater();
            fish=m.getUUID();
            CatchCertificate.mark(p,m,id,origin);
            species=BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getPath();
            previousDistance=p.distanceTo(m);
            line=Math.max(5,previousDistance);
            if (sky) clouds(p,h,m);
            yaw=p.getYRot();
            spent=true;
            if (!sky) splash(p,h);
            p.displayClientMessage(Component.translatable("message.miststar.reel.bite",m.getName()),true);
            return true;
        }

        void update(ServerPlayer p,FishingHook h) {
            if (fish!=null) {
                duel(p,h);
                return;
            }
            boolean local=PlanetEcology.nativeWorld(p.level()) && h.getHookedIn()==null;
            if (local && !giant && !h.isInWater() && SkyAngling.tick(p,h,this)) {
                if (!advised && cloudCenter!=null) {
                    advised=true;
                    BaitAdvice.sky(p,h,bait(p));
                }
                return;
            }
            if (local && (giant || h.isInWater())) {
                String id=bait(p);
                if (!advised) {
                    advised=true;
                    BaitAdvice.water(p,h,id);
                }
                if (giant || id.equals("leviathan_bait")) {
                    giant=LeviathanFishing.tick(p,h);
                    if (giant || h.isRemoved()) return;
                } else if (++waterTicks==65 && (!id.isEmpty() || p.getRandom().nextInt(3)==0)) {
                    Mob m=BankAngling.find(p,h,id);
                    if (m==null) m=p.level().getBiome(h.blockPosition()).is(Cocoon.id("deep_caverns"))
                            ?CaveAngling.find(p,h,id)
                            :HookFish.find(p,h,id,!id.isEmpty());
                    if (m!=null && bite(p,h,m,id)) return;
                }
            }
            if (input(p)==1 && h.tickCount>4) {
                int cost=h.retrieve(p.getMainHandItem());
                p.getMainHandItem().hurtAndBreak(cost,p,EquipmentSlot.MAINHAND);
                p.playSound(SoundEvents.FISHING_BOBBER_RETRIEVE,1,1);
            } else if (h.tickCount%5==0) SpinningPackets.send(p,0,(int)p.distanceTo(h),-1,0);
        }

        // 拉扯方向以开咬时的观察方向为基准，避免对鼠标增量或帧率的依赖。
        void duel(ServerPlayer p,FishingHook h) {
            if (!(p.serverLevel().getEntity(fish) instanceof Mob m) || !m.isAlive() || m.hasCustomName()
                    || m.isPassenger() || m.isVehicle() || m.isLeashed() || m.distanceToSqr(p)>900
                    || !p.hasLineOfSight(m) || ++age>700) {
                finish(p,h,"lost"); return;
            }
            int input=input(p);
            double turn=Mth.clamp(Mth.wrapDegrees(p.getYRot()-yaw)/22.0,-1,1);
            double side=side(age);
            double pull=pull(age);
            boolean counter=turn*side<-.18;
            double distance=p.distanceTo(m);
            double outward=distance-previousDistance;
            previousDistance=distance;
            wind(input,turn,side,pull,counter,Math.min(outward,distance-line));
            if (cloudCenter!=null && age%10==0) clouds(p,h,m);
            if (tension>=100 || slack>24) {
                finish(p,h,tension>=100?"snap":"lost"); return;
            }
            var inward=p.position().subtract(m.position()).multiply(1,0,1).normalize();
            var lateral=new Vec3(inward.z,0,-inward.x);
            double reach=distance-line;
            double targetY=Mth.lerp(Mth.clamp((line-2)/6,0,1),p.getY(),origin.getY()+.4);
            double lift=Mth.clamp(targetY-m.getY(),-.22,.22);
            if (sky && line>4) lift+=.16*Math.cos(age*.19);
            if ((species.equals("leaper") || species.equals("ridgeback_fish")) && age%54<5) lift=.28;
            if (species.equals("abyssal_lantern_squid") && age%50<14) lift=-.19;
            if (species.equals("shoal_sandfish") && age%48<15) lift=-.13;
            var move=inward.scale(Mth.clamp(reach*.22-pull*.06,-.21,.36))
                    .add(lateral.scale(side*(counter?.08:.21))).add(0,lift,0);
            m.getNavigation().stop();
            // 自定义泳姿通常会覆盖速度，咬钩期间由线的拉力控制实际移动。
            if (!(m instanceof RiverFish || m instanceof Wildlife.Leaper)) {
                m.setDeltaMovement(Vec3.ZERO);
                m.move(net.minecraft.world.entity.MoverType.SELF,move);
                if (move.horizontalDistanceSqr()>.0004) {
                    m.setYRot((float)Math.toDegrees(Math.atan2(-move.x,move.z)));
                    m.setYBodyRot(m.getYRot());
                    m.setYHeadRot(m.getYRot());
                }
            } else m.setDeltaMovement(move);
            m.hasImpulse=true;
            h.setPos(m.getX(),m.getY()+m.getBbHeight()*.65,m.getZ());
            h.setDeltaMovement(Vec3.ZERO);
            if (age%6==0) p.serverLevel().sendParticles(sky?ParticleTypes.CLOUD:ParticleTypes.SPLASH,h.getX(),h.getY(),h.getZ(),5,.2,.1,.2,.05);
            if (age%2==0) SpinningPackets.send(p,(int)tension,(int)Math.ceil(line),(int)Math.max(0,stamina),
                    Math.abs(side)<.15?0:side>0?1:-1,payout);
            if (line<=2 && stamina<=0 && distance<3.75 && input==1) {
                String product=switch(species) {
                    case "ridgeback_fish" -> "ridgeback_fish_raw";
                    case "bipolar_eel" -> "bipolar_eel_meat";
                    case "mudstripe_fish" -> "raw_mudstripe_fillet";
                    case "silver_bream","leaper","sevenstripe_fish" -> species;
                    default -> "";
                };
                if (!product.isEmpty()) {
                    var item=BuiltInRegistries.ITEM.get(Cocoon.id(product));
                    var drop=new net.minecraft.world.entity.item.ItemEntity(p.level(),m.getX(),m.getY(),m.getZ(),new ItemStack(item));
                    drop.setDeltaMovement(inward.scale(.22).add(0,.25,0));
                    if (item!=Items.AIR && p.serverLevel().addFreshEntity(drop)) {
                        m.discard();
                        p.awardStat(net.minecraft.stats.Stats.FISH_CAUGHT);
                        CatchCertificate.award(p,species,catchBait,origin);
                        FishSnatch.offer(p,drop);
                        net.minecraft.world.entity.ExperienceOrb.award(p.serverLevel(),p.position(),3);
                    }
                } else {
                    CatchCertificate.clear(m);
                    CatchCertificate.award(p,species,catchBait,origin);
                    m.setDeltaMovement(inward.scale(.38).add(0,.35,0));
                }
                finish(p,h,"landed");
            }
        }

        void wind(int input,double turn,double side,double pull,boolean counter,double outward) {
            // 鱼耗尽体力后，不再用满力把刚收的线拖回去。
            pull*=.35+.65*stamina/100;
            double strain=counter?-.8:turn*side>.2?.85:0;
            tension=Mth.clamp(tension+pull+strain+(input==1?1.2:-2.6),0,100);
            payout=0;
            slack=tension<6?slack+1:0;
            if (input==1) {
                if (tension>8 && tension<88) stamina=Math.max(0,stamina-(counter?1.8:1));
                line-=counter?.19:.13;
            } else if (outward>0 && line<28) {
                // 松手后泄力器随鱼向外拉出的实际长度转动，回游时不再送线
                double paid=Math.min(28-line,Math.min(outward,.08+pull*.04));
                line+=paid;
                payout=Math.clamp((int)Math.round(paid*500),1,100);
            }
            line=Mth.clamp(line,1.5,28);
        }

        double side(int t) {
            return switch(species) {
                case "silver_bream" -> .6*Math.sin(t*.07);
                case "sevenstripe_fish" -> Math.sin(t*.125);
                case "ridgeback_fish" -> t%54<16?Math.sin(t*.32):.65*Math.cos(t*.09);
                case "leaper" -> (t/27%2==0?1:-1)*(.45+.48*Math.cos(t*.23));
                case "bipolar_eel" -> Math.sin(.24*t+.9*Math.cos(.17*t));
                case "mudstripe_fish" -> Math.sin(t*.33)*.6;
                case "knotfish" -> Math.sin(t*.1)*Math.cos(t*.22);
                case "shoal_sandfish" -> t%48<30?0:Math.cos(t*.28);
                case "thermocolor_fish" -> Math.sin(t*.06+.8*Math.sin(t*.14));
                case "sluicefish" -> t/36%2==0?.7:-.7;
                case "ringfish" -> Math.cos(t*.18);
                case "triple_tube_fish" -> Math.sin(t*.12+.4*Math.sin(t*.35));
                case "aurora_fish" -> .8*Math.cos(t*.055);
                case "bladefin_pelagic_fish" -> t%40<12?(t%80<40?1:-1):0;
                case "cave_scavenger_beetle" -> .5*Math.sin(t*.32);
                case "spring_drake" -> Math.sin(t*.114+.8*Math.cos(t*.09));
                case "sky_cone_snail" -> .7*Math.sin(t*.09);
                case "sea_jet_hunter" -> t%56<20?Math.cos(t*.18):0;
                case "tidal_horseshoe","trident_crab" -> (t/24%2==0?.9:-.9)*Math.cos(t*.035);
                default -> {
                    int stride=26+Math.floorMod(species.hashCode(),32);
                    double phase=2*Math.PI*t/stride;
                    yield sky?Math.sin(phase+.65*Math.cos(t*.12)):Math.cos(phase)*Math.sin(t*.073);
                }
            };
        }

        double pull(int t) {
            return switch(species) {
                case "silver_bream" -> .49;
                case "sevenstripe_fish" -> .6+.3*Math.cos(t*.25);
                case "ridgeback_fish" -> t%54<16?2.65:.24;
                case "leaper" -> t%54<8?2:.39;
                case "bipolar_eel" -> t%31<10?1.9:.54;
                case "mudstripe_fish" -> t%42<5?1.55:.33;
                case "knotfish" -> .64+.42*Math.sin(t*.11);
                case "shoal_sandfish" -> t%48<30?.2:1.7;
                case "thermocolor_fish" -> .51+.25*Math.cos(t*.14);
                case "sluicefish" -> t%36<20?1.05:.16;
                case "ringfish" -> .96+.4*Math.cos(t*.18);
                case "triple_tube_fish" -> t%45<18?1.55:.4;
                case "aurora_fish" -> .35+.74*Math.abs(Math.sin(t*.052));
                case "bladefin_pelagic_fish" -> t%40<12?2.85:.43;
                case "cave_scavenger_beetle" -> .28+.19*Math.cos(t*.37);
                case "spring_drake" -> .86+.41*Math.sin(t*.12);
                case "sky_cone_snail" -> .67+.36*Math.cos(t*.09);
                case "sea_jet_hunter" -> t%56<20?2.3:.24;
                default -> {
                    int stride=26+Math.floorMod(species.hashCode(),32);
                    double strength=Mth.clamp(Math.log10(CatchCertificate.typical(species))*.46,.8,2.55);
                    yield t%stride<stride/3?strength:.34+.15*Math.cos(t*.17);
                }
            };
        }
    }

    private static void finish(ServerPlayer p,FishingHook h,String reason) {
        if (h.isInWater()) splash(p,h);
        h.discard();
        p.getMainHandItem().hurtAndBreak(reason.equals("snap")?3:1,p,EquipmentSlot.MAINHAND);
        p.displayClientMessage(Component.translatable("message.miststar.reel."+reason),true);
    }

    private static void splash(ServerPlayer p,FishingHook h) {
        p.serverLevel().sendParticles(ParticleTypes.SPLASH,h.getX(),h.getY(),h.getZ(),18,.3,.15,.3,.1);
        p.level().playSound(null,h.blockPosition(),SoundEvents.FISHING_BOBBER_SPLASH,SoundSource.NEUTRAL,1,.85f);
    }
}
