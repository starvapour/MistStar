package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class AdminFeather extends Item {
    static final String COMMAND = "miststar_admin";
    static final String MERCHANT_MAX = "merchant_max";
    static final String[] ACTIONS = {"seed", "shoot", "tree", "restore", "fish", "forest", "stripe", "furball", "giant", "prism", "giant_prism", "sunback", "leafback", "stonehide", "bellhart", "volt_runner", "white_ridge", "night_cat", "white_auk", "roost", "leaper", "jawreed", "arcbamboo", "ribbonweed", "anchorgrass", "wormhole","to_ice","to_fire","to_storm","to_cocoon","moon_return", "truck", "unlock_all", "lock_all", "fill_10_figurines", "fill_100_figurines", "fill_figurines", "clear_figurines", "flowing_crystal", "crystal_fall", "giant_crystal_fall", "cloud_swallow", "thunder_shock", "flicker_mist", "seafloor_velvet_colony","luminous_colony", "sandcastle_tree", "glimmerstripe_tree", "dune_pattern_grass", "line_leaf_grass", "starphantom_tree", "nightglow_butterfly", "celestial_songbird", "air_sac_jellyfish", "forest_mouse", "ember_roller", "whitestone_clam", "moss_crawler", "silkbind_spider", "hollow_gourd", "sea_salt_tree", "cloud_bloom_flower", "adhesive_gourd", "white_tower_coral", "floating_trileaf", "vapor_cloud_fruit", "rain_canopy_tree", "canopy_fish", "silver_bream", "mudstripe_fish", "resin_grass", "indigo_mat_grass", "neural_helix_tree", "stone_fissure_moss", "canyon_sideways_sapling","cliff_crack_seedling", "beach_edge_shrub", "meadow_seagrass", "cracklefruit","dull_sedge","highforest_shell_grove","dusk_carpet_colony","watermoon_surface_mat","siphon_algae","magnet_grass","volcanic_sulfur_grass", "dish_bloom","cinder_red_mycelial_felt","shatterbone_squid","abyssal_lantern_squid","giant_sphere_alga","geothermal_drake","sigh_whale","steppe_carapace_runner","heartbind_vine","ice_burrower","frostblood_insect","glacier_shadow_beast","snowfield_furball","snowdisc_quadruped","snow_crystal_rabbit","common_moonprayer_tree","longlight_tree_living","moonprayer_ancestor","ironbark_tree","thawgrove_tree","aggregate_jellyfish","ridgeback_fish","bell_crown_drifter","bladefin_pelagic_fish","silt_disc_animal","sand_filter_mollusk","cave_drape_worm","mirage_beast","deep_gel_creature","abyssal_needle_swimmer","porous_tubeworm","fourarm_current_spinner","radiant_sea_scorpion","timewheel_colony","triple_tube_fish","bipolar_eel","longbody_twistworm","rockbed_disc_starfish","sevenstripe_fish","cleaner_suckerfish","roaming_reef","aurora_fish","wind_tube_knot","gilded_crown_turtle","glide_ghost_mouse","cave_scavenger_beetle","polar_gull","taiji_bird","living_cavern_spire","tripod_mantid","silkfoot","ember_mouse","starplate_plant","light_platform","clearspace_tree","dawn_mist_tree","chimepipe_tree","dream_pollen_tree","needlewood_tree","dusk_bark_firefly","needle_tree_parasite","black_bounce_mimic","pale_hover_orb","eclipse_bee","eclipse_colony","dune_hookvine","mirror_snake","salt_grinder_bug","glow_eye_vulture","spirit_tendril_butterfly","fruit_mimic_bug","ringfish","rock_lizard","blue_spine_drake","bonecracker_bird","conetooth_cave_fish","cannon_lobe_fish","spiral_horn_drake","riffle_grappler","green_vine_snake","thermocolor_fish","crooked_tube_gnat","glowdance_insect","shoal_sandfish","fishing_beast","twin_saw_serpent","sea_glow_swarm","sea_crow","pelagic_wind_dancer","rockplate_giant_drake","hong_turtle","drumwing_butterfly","crimson_ring_dragonbird","longneck_raptor","gilded_cliff_bird","foliage_mimic_insect","living_flying_disc","prism_dancer","wheelface_beast","strata_wing_drake","pulse_beast","mistwing_luan","flutebeak_crane","canopy_fanback_giant","porcelain_fur_beast","silk_spider","shimmer_mote_colony","sky_light_filter_volume","woodland_plated_beast","astral_eyestalk","darkeye_vault_runner","phantom_plume_qiyi","footmaw_drake","ascending_cloud","silver_crystal_vortex","quartz_edge_butterfly","cloud_weaver","jixing_glider","hover_seed","star_gatherer","inkshade","oronde_villager","cranial_dome_folk","lingting","ancient_tianyuan_crystal_folk","sea_chaff_bug","cryogenic_beast","cryogenic_flag_symbiont","nightmare_drake","stellar_echo_mote","fractal_veil_dust","living_mist_fen","stasis_decomposer_colony_dome","quasar_gel_folk","glimmer_sheet_folk","tianyuan_common_abyssfolk","vinefolk","millennium_bi","tianyuan_ringeye_folk","yixing_civilian_species","moonclack_species","crowned_refuge_folk","magnet_melt_folk","stellar_plasma_folk","string_flash_swarm","eraser_construct_neutral","light_excavator","watermoon_cloud_folk","horizon_579","imitation_vessel","endseer","tianyuan_sightwright","trifocal_folk","ocean_star_folk","ironspine","tianyuan_star_envoy","iridescent_star_folk","ringworld_orb","driftform_soft_ripple_specimen","clan_wake_record","black_mountain_folk","youhai_folk","eversleeper","star_elf","coldflame_mistbird","primordial_origin","goldscale_butterfly","prism_beetle","mottled_plain_vulture","lacquer_borer","borderland_wisp","waveblade_insect","rotorwing_gnat","cavern_mantis_crab","grey_ring_crane","ice_littoral_gel","jointclaw_monkey","library_spirit","echo_basin_whale","ancient_drill_crab","spring_drake","cliff_bubble","marine_furball","green_beacon_colony","noctiluca_microbe","baitfish","alga_raft_patch","knotfish","cascade_bar_mouth","prismatic_reef_shark","sluicefish","vine_anemone","silt_mimic","sea_whorl_swarm","cavitation_eel","spiral_snail","branchstreamer","parachute_ant","bone_ant","ruststone_creature","sand_sponge","trident_crab","hostwood_tree","tidal_horseshoe","inverted_root_tree","ancient_inverted_root_tree","wandering_prism_wisp","sky_cone_snail","sea_jet_hunter","pinnacle_bird","thunderwood_tree_living","shadow_fox","boat_lotus","cliff_shadow_tree","hakun_sky_drifter","chaka_creature","stellar_aurora_drifter","island_lizard","flute_beast","shifting_hound","celestial_demon","iceberg_turtle","snow_membrane","stellar_migrant_avian","floating_thornfruit","forgewire_vine","tram_vine","glass_thread_vine","firegod_tree","stormlink_vine","ghostface_tree_living","mountain_bristle","spire_tree","curtain_anemone","luminous_threadworm","primordial_vine","hollow_vine_flower","tall_grass","stasis_tree","spire_skein_tree","bubblecap_mushroom_patch","green_vine_fruit","emerald_glint_ant","iridescent_armored_drake","mistjaw_drake","prismcoat_beast","irrigator_drake","giant_centipede","azure_crown_runner","burrow_trap_beast","groundshield_wing_beast","paired_arm_primate","living_vine_octopod","roundback_lure_insect","skeletal_hand_insect","starlit_whisker_drake","swellback_whale","roseband_kit","xiankong_halo","mercury_wing_butterfly","origin_spore_drifting_cloud","crystal_whisperer_folk","dark_lantern"};

    AdminFeather() {
        // 玩家基础攻击为一，主手持羽时达到攻击属性上限
        super(new Properties().stacksTo(1).attributes(ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,new AttributeModifier(BASE_ATTACK_DAMAGE_ID,2047,AttributeModifier.Operation.ADD_VALUE),EquipmentSlotGroup.MAINHAND)
                .build()));
    }

    static boolean shielded(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator()
                && p.getOffhandItem().getItem() instanceof AdminFeather
                && p.hasPermissions(2);
    }

    static void registerEvents() {
        var bus = NeoForge.EVENT_BUS;
        // 实际右击手持羽毛时让物品打开调试页，避免商人抢先打开交易窗口。
        bus.addListener((PlayerInteractEvent.EntityInteract e) -> {
            if (e.getEntity().isCreative() && e.getItemStack().getItem() instanceof AdminFeather && e.getTarget() instanceof Merchant) {
                e.setCancellationResult(InteractionResult.PASS);
                e.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.HIGHEST, (LivingIncomingDamageEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && shielded(p)
                    && !e.getSource().is(DamageTypes.GENERIC_KILL) && !e.getSource().is(Cocoon.DISSOCIATION))
                e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGHEST, (LivingDamageEvent.Pre e) -> {
            if (e.getEntity() instanceof ServerPlayer p && shielded(p)
                    && !e.getSource().is(DamageTypes.GENERIC_KILL) && !e.getSource().is(Cocoon.DISSOCIATION))
                e.setNewDamage(0f);
        });
        bus.addListener(EventPriority.HIGHEST, (LivingKnockBackEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && shielded(p)) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGHEST, (ExplosionKnockbackEvent e) -> {
            if (e.getAffectedEntity() instanceof ServerPlayer p && shielded(p)) e.setKnockbackVelocity(Vec3.ZERO);
        });
        bus.addListener((PlayerTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || !shielded(p)) return;
            if (p.getHealth() < p.getMaxHealth() && p.tickCount % 2 == 0) p.heal(2f);
            if (p.isOnFire()) p.clearFire();
        });
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("tooltip.miststar.admin_feather").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("tooltip.miststar.authority").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!player.isCreative()) {
            if (level.isClientSide)
                player.displayClientMessage(Component.translatable("admin.miststar.creative_required"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) AdminFeatherScreen.open();
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    static void commands(RegisterCommandsEvent event) {
        var command = Commands.literal(COMMAND).requires(source -> source.getEntity() instanceof ServerPlayer player
                && player.isCreative() && player.isHolding(stack -> stack.getItem() instanceof AdminFeather));
        for (String action : ACTIONS) {
            var option=Commands.literal(action);
            switch (action) {
                case "fill_10_figurines" -> option.executes(ctx -> figurines(ctx.getSource().getPlayerOrException(),10));
                case "fill_100_figurines" -> option.executes(ctx -> figurines(ctx.getSource().getPlayerOrException(),100));
                case "fill_figurines" -> option.executes(ctx -> figurines(ctx.getSource().getPlayerOrException(),true));
                case "clear_figurines" -> option.then(Commands.literal("confirm")
                        .executes(ctx -> figurines(ctx.getSource().getPlayerOrException(),false)));
                case SpireSkein.ID -> option.executes(ctx->skein(ctx.getSource().getPlayerOrException(),-1))
                        .then(Commands.literal("full").executes(ctx->skein(ctx.getSource().getPlayerOrException(),3)))
                        .then(Commands.literal("section").executes(ctx->skein(ctx.getSource().getPlayerOrException(),2)));
                default -> option.executes(ctx -> perform(ctx.getSource().getPlayerOrException(),action,false));
            }
            if (action.equals(CurrentAnimal.TUBE)) option.then(Commands.literal("adult")
                    .executes(ctx -> perform(ctx.getSource().getPlayerOrException(),action,true)));
            if (action.equals(RoamingReef.ID)){
                option.then(Commands.literal("fission").executes(ctx->perform(ctx.getSource().getPlayerOrException(),action,false,RoamingReef.DIVIDING)));
                option.then(Commands.literal("settle").executes(ctx->perform(ctx.getSource().getPlayerOrException(),action,false,RoamingReef.ARRIVING)));
            }
            if(action.equals(FruitMimicBug.ID)){
                option.then(Commands.literal("melon").executes(ctx->fruitForm(ctx.getSource().getPlayerOrException(),0)));
                option.then(Commands.literal("larva").executes(ctx->fruitForm(ctx.getSource().getPlayerOrException(),1)));
            }
            if(action.equals(ReactiveFlora.FRUIT))option.then(Commands.literal("tree").executes(ctx->fruitForm(ctx.getSource().getPlayerOrException(),2)));
            if (action.equals(AzureRunner.ID) || action.equals(CavernMantisCrab.ID)) option.then(Commands.literal("young")
                    .executes(ctx -> perform(ctx.getSource().getPlayerOrException(),action,true)));
            if (action.equals(OceanSquid.SHATTER_ID)) option.then(Commands.literal("young")
                    .executes(ctx -> perform(ctx.getSource().getPlayerOrException(),action,true)));
            command.then(option);
        }
        for (var trial:BossAdmin.Trial.values())
            command.then(Commands.literal("boss_"+trial.id)
                    .executes(ctx->BossAdmin.select(ctx.getSource().getPlayerOrException(),trial)));
        for (var role:NpcRole.values()) {
            var option=Commands.literal("npc_"+role.id)
                    .executes(ctx->residents(ctx.getSource().getPlayerOrException(),role,null,role.young()));
            option.then(Commands.literal("pair")
                    .executes(ctx->residents(ctx.getSource().getPlayerOrException(),role,null,true)));
            command.then(option);
        }
        for (var site:Settlement.values())
            command.then(Commands.literal("site_"+site.id)
                    .executes(ctx->residents(ctx.getSource().getPlayerOrException(),null,site,false)));
        command.then(Commands.literal(Bank.OUTPOST).executes(ctx->bankOutpost(ctx.getSource().getPlayerOrException())));
        command.then(Commands.literal(MERCHANT_MAX)
                .executes(ctx->maxMerchant(ctx.getSource().getPlayerOrException())));
        var weather=Commands.literal("weather");
        for (String option:WeatherControl.OPTIONS)
            weather.then(Commands.literal(option).executes(ctx->WeatherControl.select(ctx.getSource().getPlayerOrException(),option)));
        command.then(weather);
        var sky=Commands.literal("cocoon_sky");
        for (int i=0;i<CocoonTide.SCENES.length;i++) {
            int scene=i;
            sky.then(Commands.literal(CocoonTide.SCENES[i]).executes(ctx->
                    CocoonTide.select(ctx.getSource().getPlayerOrException(),scene)));
        }
        command.then(sky);
        command.then(Commands.literal("reset_star")
                .executes(ctx->StarReset.request(ctx.getSource().getPlayerOrException(),false))
                .then(Commands.literal("cancel").executes(ctx->StarReset.cancel(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("confirm").executes(ctx->StarReset.request(ctx.getSource().getPlayerOrException(),true))));
        FeatherMachines.commands(command);
        event.getDispatcher().register(command);
    }

    private static int maxMerchant(ServerPlayer player) {
        if (!player.isCreative() || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || !player.isHolding(stack -> stack.getItem() instanceof AdminFeather)) return 0;
        if (player.containerMenu!=player.inventoryMenu || Transit.active(player)) return fail(player,"merchant_max_fail");
        var eye=player.getEyePosition();
        var end=player.pick(player.entityInteractionRange(),1,false).getLocation();
        // 与准星一致，先取方块前最近的可选实体，再判断是否为商人。
        var hit=ProjectileUtil.getEntityHitResult(player,eye,end,player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                e->e.isPickable() && !e.isSpectator(),eye.distanceToSqr(end));
        if (hit==null || !(hit.getEntity() instanceof LivingEntity target) || !(target instanceof Merchant merchant)
                || !target.isAlive() || target.isSleeping() || target.isInvisibleTo(player) || merchant.getTradingPlayer()!=null
                || !player.canInteractWithEntity(target,0) || !player.hasLineOfSight(target)
                || !player.level().getWorldBorder().isWithinBounds(target.blockPosition())) return fail(player,"merchant_max_fail");
        var name=target.getDisplayName();
        if (target instanceof LanxingNpc npc) {
            if (npc.cityChild() || npc.role().cityGuard() || npc.refuses(player)) return fail(player,"merchant_max_fail");
            int max=Bank.isClerk(npc) ? VillagerData.MAX_VILLAGER_LEVEL : NpcSpecialty.maxTier(npc.role());
            if (npc.tier()>=max) return fail(player,"merchant_max_already",name);
            npc.overrideXp(Bank.isClerk(npc) ? Bank.MAX_XP : VillagerData.getMaxXpPerLevel(max-1));
            npc.getOffers(); // 账本只追加未解锁的等级，不触发成交、补货或邀请。
        } else if (target instanceof NamedTrade.Seller seller) {
            if (!NamedTrade.available(seller,player)) return fail(player,"merchant_max_fail");
            if (!seller.tradeSession().maximize(player)) return fail(player,"merchant_max_already",name);
        } else if (target instanceof Villager villager) {
            var data=villager.getVillagerData();
            if (villager.isBaby() || data.getProfession()==VillagerProfession.NONE
                    || data.getProfession()==VillagerProfession.NITWIT || villager.getOffers().isEmpty())
                return fail(player,"merchant_max_fail");
            if (!VillagerData.canLevelUp(data.getLevel())) return fail(player,"merchant_max_already",name);
            // 原版成交后会延迟四十刻晋级，此时再直接升满会被计时器推到六级。
            if (villager.getVillagerXp()>=VillagerData.getMaxXpPerLevel(data.getLevel())) return fail(player,"merchant_max_fail");
            maxVillager(villager);
        } else return fail(player,"merchant_max_fail");
        player.displayClientMessage(Component.translatable("admin.miststar.merchant_max_done",name),true);
        return 1;
    }

    private static void maxVillager(Villager villager) {
        var data=villager.getVillagerData();
        var offers=villager.getOffers();
        var tiers=VillagerTrades.TRADES.get(data.getProfession());
        if (villager.level().enabledFeatures().contains(FeatureFlags.TRADE_REBALANCE))
            tiers=VillagerTrades.EXPERIMENTAL_TRADES.getOrDefault(data.getProfession(),tiers);
        // 依照原版每级从职业表无放回抽取两项，只追加新交易，保留原报价对象和使用次数。
        while (VillagerData.canLevelUp(data.getLevel())) {
            data=data.setLevel(data.getLevel()+1);
            villager.setVillagerData(data);
            var rows=tiers==null ? null : tiers.get(data.getLevel());
            if (rows==null) continue;
            var pool=new ArrayList<>(List.of(rows));
            var random=villager.getRandom();
            for (int added=0;added<2 && !pool.isEmpty();) {
                var offer=pool.remove(random.nextInt(pool.size())).getOffer(villager,random);
                if (offer!=null) {
                    offers.add(offer);
                    added++;
                }
            }
        }
        villager.setVillagerXp(VillagerData.getMaxXpPerLevel(VillagerData.MAX_VILLAGER_LEVEL-1));
    }

    private static int bankOutpost(ServerPlayer player) {
        var hit=getPlayerPOVHitResult(player.level(),player,ClipContext.Fluid.NONE);
        if (hit.getType()!=HitResult.Type.BLOCK) return fail(player,"aim_block");
        var feet=hit.getBlockPos().above();
        if (!BankOutpost.admin(player,feet)) return fail(player,"bank_outpost_fail");
        var label=Component.translatable("projection.miststar.bank_outpost");
        player.displayClientMessage(Component.translatable("admin.miststar.resident_placed",label,feet.toShortString()),true);
        return 1;
    }

    private static int residents(ServerPlayer player,NpcRole role,Settlement site,boolean paired) {
        var level=player.serverLevel();
        var hit=getPlayerPOVHitResult(level,player,ClipContext.Fluid.NONE);
        if (hit.getType()!=HitResult.Type.BLOCK) return fail(player,"aim_block");
        var feet=hit.getBlockPos().above();
        // 水下同样以底床上方为锚点，生成前逐柱检查保护区和世界边界
        int radius=paired?2:role!=null && role.width>1?1:0;
        int width=site!=null?site.width:2*radius+1;
        int depth=site!=null?site.depth:2*radius+1;
        for (var pos:BlockPos.betweenClosed(feet.offset(-width/2,0,-depth/2),feet.offset((width-1)/2,0,(depth-1)/2)))
            if (!level.mayInteract(player,pos)) return fail(player,"protected_fail",pos.toShortString());
        boolean ok=site!=null ? site.admin(level,feet) : Settlement.adminNpc(level,feet,role,paired);
        if (!ok) return fail(player,site!=null?"sample_failed":"resident_failed");
        var label=Component.translatable("projection.miststar."+(site!=null?"site_"+site.id:"npc_"+role.id));
        player.displayClientMessage(Component.translatable("admin.miststar.resident_placed",label,feet.toShortString()),true);
        return 1;
    }

    static int figurines(ServerPlayer player,boolean fill) {
        return figurines(player,fill?FigurineAlbumMenu.SIZE:0);
    }

    static int figurines(ServerPlayer player,int count) {
        // 只操作执行者自己的手办册，独立于调查词条和背包；打开中的槽位不可被旁路修改。
        if (count<0 || count>FigurineAlbumMenu.SIZE || !player.isCreative() || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || !player.isHolding(stack -> stack.getItem() instanceof AdminFeather)) return 0;
        if (player.containerMenu!=player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                || Transit.active(player)) return fail(player,"figurines_busy");
        FigurineAlbumMenu.admin(player,count);
        player.displayClientMessage(count==0 ? Component.translatable("admin.miststar.figurines_cleared")
                : count==FigurineAlbumMenu.SIZE ? Component.translatable("admin.miststar.figurines_filled")
                : Component.translatable("admin.miststar.figurines_at_least",count),true);
        return 1;
    }

    private static int fruitForm(ServerPlayer p,int mode){
        var w=p.serverLevel();
        var hit=getPlayerPOVHitResult(w,p,ClipContext.Fluid.NONE);
        if(hit.getType()!=HitResult.Type.BLOCK)return fail(p,"aim_block");
        var pos=hit.getBlockPos();
        if(!w.mayInteract(p,pos))return fail(p,"protected_fail",pos.toShortString());
        if(mode==2)return CrackleCrown.admin(p,pos.above());
        return FruitMimicBug.adminMimic(p,pos.relative(hit.getDirection()),mode==1);
    }

    static int fail(ServerPlayer player,String key,Object... args) {
        player.displayClientMessage(Component.translatable("admin.miststar."+key,args),false);
        return 0;
    }

    private static int skein(ServerPlayer player,int form) {
        var w=player.serverLevel();
        var hit=getPlayerPOVHitResult(w,player,ClipContext.Fluid.NONE);
        if (hit.getType()!=HitResult.Type.BLOCK) return fail(player,"aim_block");
        var soil=hit.getBlockPos();
        if (!w.mayInteract(player,soil)) return fail(player,"protected_fail",soil.toShortString());
        var spot=SpireSkein.placePreview(player,soil.above(),form);
        if (spot==null) return fail(player,SpireSkein.ID+"_fail");
        player.displayClientMessage(Component.translatable("admin.miststar.resident_placed",
                Component.translatable("block.miststar."+SpireSkein.ID),spot.toShortString()),true);
        return 1;
    }

    static int tree(ServerPlayer player,BlockPos soil,String id) {
        var w=player.serverLevel();
        if (w.getBlockState(soil).getBlock() instanceof NativeMeadow.Grass || w.getBlockState(soil).is(Blocks.SHORT_GRASS))
            soil=soil.below();
        if (!w.mayInteract(player,soil)) return fail(player,"protected_fail",soil.toShortString());
        var p=id.equals("stripe") && w.getBlockState(soil).is(Miststar.STRIPE_SAPLING.get()) ? soil : soil.above();
        boolean margin=id.equals("stripe") && SaltFlat.salt(w,soil);
        if (id.equals("stripe") && !margin && !w.getBlockState(p.below()).is(BlockTags.DIRT)) return fail(player,"stripe_fail");
        if ((Grove.TREES.contains(id) || id.equals(Ghostface.ID) || id.equals(Firegod.ID)) && !w.getBlockState(soil).isFaceSturdy(w,soil,net.minecraft.core.Direction.UP))
            return fail(player,id+"_fail");
        var plan=new java.util.LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        java.util.function.BiConsumer<BlockPos,net.minecraft.world.level.block.state.BlockState> collect=plan::put;
        switch (id) {
            case "stripe" -> {
                if (margin) StripeCrown.structure(p,player.isShiftKeyDown(),collect);
                else new FeatherStripe(w).plan(p,collect);
            }
            case "starphantom_tree" -> PhantomTree.structure(p,collect);
            case "sea_salt_tree" -> SaltTree.structure(p,collect);
            case Grove.MOON,Grove.LIGHT,Grove.ELDER -> Grove.structure(id,id.equals(Grove.ELDER)?0:w.random.nextInt(3),p,collect);
            case Forgewire.ID -> {
                Ironbark.structure(p,net.minecraft.core.Direction.SOUTH,6,0,collect);
                Forgewire.wrap(plan);
            }
            case Ironbark.ID -> Ironbark.structure(p,w.random,collect);
            case InvertedRoot.ID -> InvertedRoot.structure(p,InvertedRoot.turns(player),true,collect);
            case "ancient_inverted_root_tree" -> RootGallery.structure(p,InvertedRoot.turns(player),collect);
            case Hostwood.ID -> Hostwood.structure(p,w.random.nextInt(2),w.random.nextInt(4),collect);
            case Needlewood.ID -> Needlewood.structure(p,w.random.nextInt(3),w.random.nextInt(4),collect);
            case DreamPollen.ID -> DreamPollen.structure(p,w.random.nextInt(3),w.random.nextInt(4),collect);
            case Chimepipe.ID -> Chimepipe.structure(p,w.random.nextInt(3),w.random.nextInt(4),collect);
            case DawnMist.ID -> DawnMist.structure(p,w.random.nextInt(3),w.random.nextInt(4),collect);
            case Clearspace.ID -> Clearspace.structure(p,Clearspace.plantedForm(w,p,w.random),w.random.nextInt(4),collect);
            case Ghostface.ID -> Ghostface.structure(p,w.random.nextInt(3),w.random.nextInt(4),collect);
            case Firegod.ID -> Firegod.structure(p,w.random.nextInt(3),w.random.nextInt(4),collect);
            case ThawTree.ID -> ThawTree.structure(p,ThawTree.variant(w.random),collect);
            case "rain_canopy_tree" -> Shore.structure(p,collect);
            default -> Frontier.structure(p,id.equals(Frontier.SAND),collect);
        }
        if (id.equals("ancient_inverted_root_tree")) RootNetwork.connect(w,p,InvertedRoot.turns(player),plan);
        if (id.equals(Grove.ELDER)) {
            for (var q:plan.keySet()) if (q.getY()==p.getY() && !w.hasChunkAt(q)) return fail(player,"chunk_fail",q.toShortString());
            if (!Grove.anchor(w,p,plan)) return fail(player,"anchor_fail");
        }
        if (id.equals(Grove.MOON) && w.getBlockState(soil).is(BlockTags.DIRT)) Heartbind.naturalSeep(plan,p);
        int height=plan.keySet().stream().mapToInt(BlockPos::getY).max().orElse(p.getY())-p.getY()+1;
        for (var q:plan.keySet()) {
            if (w.isOutsideBuildHeight(q)) return fail(player,"height_fail",height,w.getMaxBuildHeight()-p.getY());
            if (!w.hasChunkAt(q)) return fail(player,"chunk_fail",q.toShortString());
            if (!w.mayInteract(player,q) || w.getBlockState(q).hasBlockEntity()) return fail(player,"protected_fail",q.toShortString());
        }
        if (id.equals("sea_salt_tree")) plan.forEach((q,state)->SaltTree.place(w,q,state));
        else plan.forEach((q,state)->w.setBlock(q,state,2));
        if (id.equals("rain_canopy_tree")) Shore.stockPool(w,p);
        if (id.equals("starphantom_tree")) w.scheduleTick(p.above(5),Shore.block("starphantom_tree_whorl"),20);
        player.displayClientMessage(Component.translatable("admin.miststar."+id),true);
        return 1;
    }

    static boolean plant(ServerPlayer player,BlockHitResult hit,String id) {
        var w=player.serverLevel();
        var soil=hit.getBlockPos();
        var p=soil.above();
        if (id.equals(DullSedge.ID) && (hit.getDirection()!=net.minecraft.core.Direction.UP || !player.mayBuild()
                || player.isSpectator() || w.isOutsideBuildHeight(p) || !w.hasChunkAt(p))) return false;
        if (id.equals(Highforest.ID)) return hit.getDirection()==net.minecraft.core.Direction.UP
                && Highforest.plant(player,soil,player.isShiftKeyDown()?0:1);
        if (id.equals(SiphonAlgae.ID)) return SiphonAlgae.admin(player,hit);
        if (id.equals(VaporTree.FRUIT) && player.isShiftKeyDown())
            return hit.getDirection()==net.minecraft.core.Direction.UP && VaporTree.grow(w,p,w.random.nextInt(3),w.random.nextInt(4),player);
        if (id.equals(GlassThread.ID)) return GlassThread.admin(player,p);
        var bed=w.getBlockState(soil);
        if (id.equals(Starplate.ID)) {
            var face=hit.getDirection();
            var spot=soil.relative(face);
            if (!w.mayInteract(player,spot) || w.isOutsideBuildHeight(spot) || !w.hasChunkAt(spot)) return false;
            var leaf=Starplate.leaf(w,spot,face,2);
            return leaf!=null && w.setBlockAndUpdate(spot,leaf);
        }
        if (id.equals(CurtainAnemone.ID)) {
            var spot=soil.below();
            var curtain=CurtainAnemone.curtain(CurtainAnemone.dark(w.getDayTime()));
            return hit.getDirection()==net.minecraft.core.Direction.DOWN && w.hasChunkAt(spot) && !w.isOutsideBuildHeight(spot)
                    && w.mayInteract(player,spot) && w.isEmptyBlock(spot) && curtain.canSurvive(w,spot) && w.setBlockAndUpdate(spot,curtain);
        }
        if (id.equals(PrimordialVine.ID)) return PrimordialVine.admin(player,soil);
        if (id.equals(HollowVine.ID)) return HollowVine.plant(w,p,player);
        if (id.equals(TallGrass.ID)) return TallGrass.grow(w,p,player.getDirection(),player);
        if (id.equals(Bubblecap.ID)) return Bubblecap.place(w,p,w.random.nextInt(3),player);
        if (id.equals(Vinefruit.ID)) return Vinefruit.put(w,soil,hit.getDirection(),player.isShiftKeyDown()?0:2,player,player.getMainHandItem());
        if (id.equals(CanyonSapling.ID)) {
            var face=hit.getDirection();
            var spot=soil.relative(face);
            if (!player.mayBuild() || player.isSpectator() || !w.hasChunkAt(spot)
                    || !w.mayInteract(player,soil) || !w.mayInteract(player,spot)) return false;
            var bud=CanyonSapling.sprout(w,spot,face);
            return bud!=null && w.setBlockAndUpdate(spot,bud);
        }
        if (id.equals(CliffSeedling.ID)) {
            var face=hit.getDirection();
            var spot=soil.relative(face);
            if (!w.hasChunkAt(spot) || !w.mayInteract(player,spot)) return false;
            var bud=CliffSeedling.sprout(w,spot,face);
            return bud!=null && w.setBlockAndUpdate(spot,bud);
        }
        if (id.equals(SeafloorVelvet.ID)) return hit.getDirection()==net.minecraft.core.Direction.UP && w.mayInteract(player,p) && SeafloorVelvet.place(w,p,w.getBiome(p).is(DrapeWorm.ABYSS)?1:0);
        if (id.equals(LuminousColony.ID)) {
            var face=hit.getDirection();
            var spot=soil.relative(face);
            return w.mayInteract(player,spot) && LuminousColony.seed(w,spot,face);
        }
        if (!w.mayInteract(player,p)) return false;
        if (player.isShiftKeyDown() && id.equals(SnowMembrane.ID)) return SnowMembrane.admin(player,soil);
        if (player.isShiftKeyDown() && id.equals(CoastalFlora.FELT)) {
            var nest=Shore.block(GhostfireAnt.NEST).defaultBlockState().setValue(GhostfireAnt.Mound.VEILED,true);
            return player.mayBuild() && !player.isSpectator() && w.isEmptyBlock(p) && nest.canSurvive(w,p)
                    && w.noCollision(new net.minecraft.world.phys.AABB(p)) && w.setBlockAndUpdate(p,nest);
        }
        var state=Shore.block(id).defaultBlockState();
        if (id.equals("cloud_bloom_flower")) state=state.setValue(Shore.Bloom.TONE,w.random.nextInt(Shore.Bloom.COLORS));
        if (id.equals(FissureMoss.WILD) && (bed.is(BlockTags.BASE_STONE_OVERWORLD) || bed.is(Blocks.COBBLESTONE))) return w.setBlockAndUpdate(soil,state);
        if (id.equals(Geocarp.ID) && bed.is(BlockTags.DIRT)) return w.mayInteract(player,soil)
                && w.setBlockAndUpdate(soil,Geocarp.form(Geocarp.TURF));
        if (id.equals(DishBloom.ID)) {
            if (hit.getDirection()!=net.minecraft.core.Direction.UP || !player.mayBuild() || player.isSpectator()) return false;
            var bloom=DishBloom.planted(w,p);
            return bloom!=null && w.setBlockAndUpdate(p,bloom);
        }
        boolean submerged=id.equals("meadow_seagrass") || id.equals("resin_grass") || id.equals("white_tower_coral");
        return (submerged ? w.getBlockState(p).is(Blocks.WATER) : w.isEmptyBlock(p))
                && state.canSurvive(w,p) && w.setBlockAndUpdate(p,state);
    }

    private static int perform(ServerPlayer player, String action,boolean young) {
        return perform(player,action,young,RoamingReef.ROAM);
    }
    private static int perform(ServerPlayer player, String action,boolean young,int reefStage) {
        if (action.equals("unlock_all") || action.equals("lock_all")) return Survey.admin(player,action.equals("unlock_all"));
        if (action.startsWith("to_") || action.equals("moon_return")) return Transit.moon(player,action);
        if (action.equals("truck") || action.equals("wormhole")) return Transit.preview(player,action.equals("truck"));
        var level = player.serverLevel();
        boolean bed=switch(action) {
            case SandSponge.ID,TridentCrab.ID,TidalHorseshoe.ID,IceBurrower.ID,LivingSpire.ID,Timewheel.ID -> true;
            default -> false;
        };
        boolean waterTarget=bed || Wildlife.aquatic(action) || OrondeVillager.ID.equals(action)
                || RiffleGrappler.ID.equals(action) || HongTurtle.ID.equals(action);
        boolean surface=switch(action) {
            case PrimordialVine.ID,SeaGlowSwarm.ID -> true;
            case "fish","roost","air_sac_jellyfish","dish_bloom",WatermoonMat.ID -> true;
            default -> waterTarget;
        };
        var fluid=waterTarget ? ClipContext.Fluid.WATER : ClipContext.Fluid.ANY;
        var hit = getPlayerPOVHitResult(level, player,
                surface && !player.isUnderWater() ? fluid : ClipContext.Fluid.NONE);
        if (action.equals("floating_trileaf") || action.equals("giant_sphere_alga")) {
            var spot=hit.getType()==HitResult.Type.MISS ? BlockPos.containing(hit.getLocation()) : hit.getBlockPos().relative(hit.getDirection());
            boolean ok=level.mayInteract(player,spot) && (action.equals("giant_sphere_alga") ? SphereAlga.release(level,spot,true) : Trileaf.release(level,spot));
            player.displayClientMessage(Component.translatable("admin.miststar."+action+(ok?"":"_fail")),ok);
            return ok ? 1 : 0;
        }
        var pos = hit.getBlockPos();
        if (hit.getType()!=HitResult.Type.BLOCK && !action.equals("roost") && !action.equals("fish")) {
            // 潜水时射线略过水体。仅接受射程终点仍在已加载水格内的落空瞄准。
            if (!waterTarget || !player.isUnderWater() || level.isOutsideBuildHeight(pos)
                    || !level.hasChunkAt(pos) || !level.isWaterAt(pos))
                return fail(player,waterTarget || action.equals("dish_bloom") || action.equals(WatermoonMat.ID) ? "aim_water" : "aim_block");
        }
        var base = level.getBlockState(pos).is(Miststar.SAPLING.get()) ? pos : pos.above();
        if (action.equals(LibrarySpirit.ID) || action.equals(LivingVine.ID) || action.equals(DuskFirefly.ID) || action.equals(NeedleParasite.ID) || action.equals(Silkfoot.ID) || action.equals(DrapeWorm.ID) || action.equals(MirageBeast.ID)) base=pos.relative(hit.getDirection());
        if (waterTarget) {
            var face=pos.relative(hit.getDirection());
            if (level.isWaterAt(pos)) base=pos;
            else if (level.hasChunkAt(face) && level.isWaterAt(face)) base=face;
            if (bed && level.isWaterAt(base)) {
                // 底栖种沿选中的连续水柱着床，不能穿过含水实体方块或悬在水面。
                while (true) {
                    if (!level.getBlockState(base).getCollisionShape(level,base).isEmpty()) return fail(player,"aim_water");
                    var below=base.below();
                    if (level.isOutsideBuildHeight(below)) return fail(player,"aim_water");
                    if (level.getBlockState(below).isFaceSturdy(level,below,net.minecraft.core.Direction.UP)) break;
                    if (!level.isWaterAt(below)) return fail(player,"aim_water");
                    base=below;
                }
            }
        }
        var old = level.getBlockState(base);
        var target = level.getBlockState(pos);
        if (action.equals("roost")) {
            boolean result = Roost.summon(player,player.isUnderWater() ? player.blockPosition() : pos);
            player.displayClientMessage(Component.translatable(result ? "admin.miststar.roost" : "admin.miststar.roost_fail"),result);
            return result ? 1 : 0;
        }
        if (action.equals("fish")) {
            var water = hit.getType()==HitResult.Type.MISS
                    ? net.minecraft.core.BlockPos.containing(hit.getLocation()) : pos;
            if (!level.isWaterAt(water) && !Flamefish.seaTree(level,water)) water=water.relative(hit.getDirection());
            if (!level.isWaterAt(water) && player.isUnderWater()) water=player.blockPosition();
            boolean called = level.mayInteract(player,water) && (level.isWaterAt(water) || Flamefish.seaTree(level,water))
                    && Flamefish.gather(level,water,true)>0;
            player.displayClientMessage(Component.translatable(called ? "admin.miststar.fish" : "admin.miststar.fish_fail"),called);
            return called ? 1 : 0;
        }
        if (!level.mayInteract(player,pos)) return fail(player,"protected_fail",pos.toShortString());
        if (action.equals(CanyonSapling.ID)) return plant(player,hit,action)?1:fail(player,action+"_fail");
        if (action.equals(MountainBristle.ID))
            return MountainBristle.place(player,pos,hit.getDirection(),player.isShiftKeyDown())?1:fail(player,action+"_fail");
        if (action.equals(NeuralTree.ID)) return NeuralTree.admin(player,pos.above())?1:fail(player,action+"_fail");
        if (action.equals(Stormlink.ID)) return Stormlink.admin(player,pos.above())?1:fail(player,action+"_fail");
        if (action.equals(SpireTree.ID)) return SpireTree.admin(player,pos.above())?1:fail(player,action+"_fail");
        if (action.equals(StasisTree.ID)) return StasisTree.admin(player,pos.above())?1:fail(player,action+"_fail");
        if (action.equals(Thunderwood.ID)) {
            boolean placed=player.isShiftKeyDown()?DeadThunderwood.place(level,pos.above(),player):Thunderwood.grow(level,pos.above(),1,player);
            return placed?1:fail(player,action+"_fail");
        }
        if (action.equals(CliffShadowTree.ID)) {
            var face=hit.getDirection();
            return face.getAxis().isHorizontal() && CliffShadowTree.place(level,pos.relative(face),face,player)
                    ? 1 : fail(player,action+"_fail");
        }
        if (action.equals(TramVine.ID)) return TramVine.grow(level,pos,player)?1:fail(player,action+"_fail");
        if (action.equals(Heartbind.ID)) return Heartbind.attach(level,pos)?1:fail(player,action+"_fail");
        if (action.equals("stripe") || action.equals(Forgewire.ID) || Grove.TREES.contains(action) || action.equals(Ghostface.ID) || action.endsWith("_tree")) return tree(player,pos,action);
        if (!level.mayInteract(player,base)) return fail(player,"protected_fail",base.toShortString());
        if (action.equals(RoamingReef.ID) && reefStage!=RoamingReef.ROAM) return RoamingReef.admin(player,base,reefStage);
        if (Wildlife.SPECIES.containsKey(action)) return Wildlife.summonAdmin(player,base,action,young);
        boolean success = switch (action) {
            case "giant_crystal_fall" -> FlowingCrystal.fall(level,base,player,8);
            case "crystal_fall" -> FlowingCrystal.fall(level,base,player);
            case "seed", "shoot" -> {
                var plant = Miststar.SAPLING.get().defaultBlockState()
                        .setValue(BlockStateProperties.STAGE, action.equals("seed") ? 0 : 1);
                yield level.mayInteract(player, base) && plant.canSurvive(level, base)
                        && (old.is(Blocks.WATER) || old.is(Miststar.SAPLING.get()))
                        && old.getFluidState().isSource() && level.setBlockAndUpdate(base, plant);
            }
            case "furball", "giant", "prism", "giant_prism" -> Furball.summonGroup(player, base, action);
            case "forest" -> SeaTree.forest(level, base, level.random, player);
            case "tree" -> SeaTree.grow(level, base, level.random.nextBoolean(), player);
            case "restore" -> SeaTree.restore(player, pos);
            default -> Survey.PLANTS.contains(action) ? plant(player,hit,action) : WildPlants.summon(player, base, action);
        };
        if (!success) {
            return fail(player,action+"_fail");
        }
        player.displayClientMessage(Component.translatable("admin.miststar." + action), true);
        return 1;
    }
}
