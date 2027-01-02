package cn.miststar;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

@EventBusSubscriber(modid="miststar")
final class CatchCertificate extends BlockItem {
    static final String ID="catch_certificate";
    static final String MARK="miststar:hooked_catch";
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    static void register() { Wildlife.item(ID,CatchCertificate::new); }

    private CatchCertificate() { super(CertificateWall.BLOCK.get(),new Properties().stacksTo(1)); }

    @Override public String getDescriptionId() { return "item.miststar."+ID; }

    static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
    }

    static Component species(String id) { return Component.translatable("entity.miststar."+id); }

    static Component weight(int grams) {
        int unit=grams<1000?1:grams<1_000_000?1000:1_000_000;
        var value=java.math.BigDecimal.valueOf(grams).divide(java.math.BigDecimal.valueOf(unit),3,
                java.math.RoundingMode.HALF_UP).stripTrailingZeros();
        String text=value.toPlainString()+(unit==1?" g":unit==1000?" kg":" t");
        return Component.literal(text);
    }

    // 以克为单位保存一次称量值，巨兽与小型鱼使用各自的体量范围
    private static int weigh(ServerPlayer p,String id) {
        int typical=typical(id);
        return typical/2+p.getRandom().nextInt(typical+1);
    }

    static int typical(String id) {
        return switch(id) {
            case "baitfish" -> 65;
            case "cave_scavenger_beetle" -> 110;
            case "spring_drake" -> 4800;
            case "sky_cone_snail" -> 720;
            case "sea_jet_hunter" -> 120_000;
            case "flamefish","knotfish" -> 210;
            case "shoal_sandfish" -> 85;
            case "mudstripe_fish","thermocolor_fish" -> 460;
            case "leaper","silver_bream","sluicefish" -> 1250;
            case "ringfish" -> 85_000;
            case "sevenstripe_fish","triple_tube_fish" -> 2250;
            case "aurora_fish","abyssal_lantern_squid" -> 3400;
            case "ridgeback_fish","bipolar_eel" -> 6500;
            case "bladefin_pelagic_fish" -> 185_000;
            case "shatterbone_squid" -> 2_800_000;
            case "sigh_whale" -> 19_000_000;
            case "echo_basin_whale" -> 35_000_000;
            case "swellback_whale" -> 76_000_000;
            case "abyssal_needle_swimmer" -> 14;
            case "ancient_drill_crab" -> 21_000_000;
            case "cannon_lobe_fish" -> 1_700;
            case "canopy_fish" -> 180;
            case "cascade_bar_mouth" -> 96_000;
            case "cavern_mantis_crab" -> 57_000_000;
            case "cavitation_eel" -> 74_000;
            case "cleaner_suckerfish" -> 120;
            case "conetooth_cave_fish" -> 46_000_000;
            case "deep_gel_creature" -> 860_000;
            case "ember_mouse" -> 240;
            case "fourarm_current_spinner" -> 4_100;
            case "gilded_crown_turtle" -> 72_000;
            case "glow_eye_vulture" -> 510;
            case "longbody_twistworm" -> 32;
            case "marine_furball" -> 380;
            case "mirage_beast" -> 90;
            case "mirror_snake" -> 2_800;
            case "prismatic_reef_shark" -> 155_000;
            case "radiant_sea_scorpion" -> 920;
            case "riffle_grappler" -> 160;
            case "rockbed_disc_starfish" -> 105;
            case "sand_filter_mollusk" -> 6_200;
            case "silt_mimic" -> 18_000;
            case "skeletal_hand_insect" -> 370;
            case "spirit_tendril_butterfly" -> 330;
            case "tidal_horseshoe" -> 1_150;
            case "trident_crab" -> 1_800;
            case "vine_anemone" -> 2_600;
            case "blue_spine_drake" -> 17_000;
            case "celestial_songbird" -> 7;
            case "crimson_ring_dragonbird" -> 1_350;
            case "drumwing_butterfly" -> 14;
            case "flutebeak_crane" -> 4_450;
            case "gilded_cliff_bird" -> 7_200;
            case "goldscale_butterfly" -> 115;
            case "grey_ring_crane" -> 3_200;
            case "irrigator_drake" -> 650;
            case "living_flying_disc" -> 640;
            case "longneck_raptor" -> 12_500;
            case "mottled_plain_vulture" -> 5_300;
            case "nightglow_butterfly" -> 2;
            case "pale_hover_orb" -> 360;
            case "pelagic_wind_dancer" -> 1_400;
            case "polar_gull" -> 1_150;
            case "prism_dancer" -> 3_200;
            case "sea_crow" -> 1_800;
            case "strata_wing_drake" -> 870;
            case "taiji_bird" -> 1_650;
            case "white_auk" -> 810;
            default -> throw new IllegalArgumentException(id);
        };
    }

    static ItemStack create(ServerPlayer p,String species,String bait,String biome) {
        return create(p,species,bait,biome,null);
    }

    private static ItemStack create(ServerPlayer p,String species,String bait,String biome,DamageSource source) {
        var tag=new CompoundTag();
        tag.putString("Method",source==null?"landed":cause(source,p,tag));
        tag.putString("Species",species);
        tag.putString("Bait",bait);
        tag.putString("Biome",biome);
        tag.putUUID("Owner",p.getUUID());
        tag.putString("Player",p.getGameProfile().getName());
        tag.putInt("Weight",weigh(p,species));
        tag.putLong("Time",System.currentTimeMillis());
        var stack=new ItemStack(Wildlife.get(ID));
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        return stack;
    }

    private static void deliver(ServerPlayer p,ItemStack stack) {
        if (!CertificateBag.store(p,stack)) LandingLoot.deliver(p,stack);
    }

    private static String biome(ServerPlayer p,BlockPos pos) {
        return p.level().getBiome(pos).unwrapKey().orElseThrow().location().toString();
    }

    static void award(ServerPlayer p,String species,String bait,BlockPos hookPos) {
        deliver(p,create(p,species,bait,biome(p,hookPos)));
    }

    static void mark(ServerPlayer p,Mob fish,String bait,BlockPos hookPos) {
        var tag=new CompoundTag();
        tag.putUUID("Owner",p.getUUID());
        tag.putString("Bait",bait);
        tag.putString("Biome",biome(p,hookPos));
        tag.putLong("Until",p.level().getGameTime()+6000);
        fish.getPersistentData().put(MARK,tag);
    }

    static void clear(Mob fish) { fish.getPersistentData().remove(MARK); }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void caught(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob fish)) return;
        if (event.getSource() instanceof LandingLoot hit && hit.landed(fish)) {
            clear(fish);
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer p)
                || !fish.getPersistentData().contains(MARK)) return;
        var tag=fish.getPersistentData().getCompound(MARK);
        clear(fish);
        if (tag.getLong("Until")<=p.level().getGameTime() || !tag.getUUID("Owner").equals(p.getUUID())) return;
        String species=BuiltInRegistries.ENTITY_TYPE.getKey(fish.getType()).getPath();
        deliver(p,create(p,species,tag.getString("Bait"),tag.getString("Biome"),event.getSource()));
    }

    private static String cause(DamageSource source,ServerPlayer player,CompoundTag tag) {
        if (source.is(DamageTypes.THORNS)) return "thorns";
        if (source.is(DamageTypeTags.IS_EXPLOSION)) return "blast";
        if (source.is(DamageTypes.TRIDENT)) return "trident";
        if (source.is(DamageTypes.ARROW)) return "arrow";
        if (source.is(DamageTypeTags.IS_FIRE)) return "fire";
        if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)) return "magic";
        // 弹射物落地时玩家可能已换手，只有直接近战才读取主手。
        if (source.getDirectEntity() instanceof RangedGear.Shot shot) return weapon(tag,shot.weapon());
        if (source.is(DamageTypeTags.IS_PROJECTILE)) return "projectile";
        if (source.getDirectEntity()==player && source.is(DamageTypes.PLAYER_ATTACK)) {
            var held=player.getMainHandItem();
            return held.isEmpty()?"fist":weapon(tag,held);
        }
        return "other";
    }

    private static String weapon(CompoundTag tag,ItemStack stack) {
        if (stack.isEmpty()) return "other";
        tag.putString("Weapon",stack.getDescriptionId());
        return "weapon";
    }

    static Component method(CompoundTag tag) {
        String id=tag.getString("Method");
        if (id.equals("weapon")) return Component.translatable("catch.miststar.method.melee",
                Component.translatable(tag.getString("Weapon")));
        return Component.translatable("catch.miststar.method."+(id.isEmpty()?"unknown":id));
    }

    static Component baitName(String bait) {
        return bait.isEmpty()?Component.translatable("catch.miststar.unbaited"):Component.translatable("item.miststar."+bait);
    }

    private static Component date(CompoundTag tag) {
        return Component.literal(CLOCK.format(Instant.ofEpochMilli(tag.getLong("Time"))));
    }

    private static Component field(String key,Component value) {
        return Component.translatable("catch.miststar."+key).withStyle(net.minecraft.ChatFormatting.GRAY)
                .append("  ").append(value.copy().withStyle(net.minecraft.ChatFormatting.WHITE));
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flags) {
        var tag=data(stack);
        if (!tag.contains("Species")) return;
        lines.add(species(tag.getString("Species")).copy().append("  ").append(weight(tag.getInt("Weight"))));
        lines.add(field("angler",Component.literal(tag.getString("Player"))));
        lines.add(field("biome",BiomeCompass.name(tag.getString("Biome"))));
        lines.add(field("bait",baitName(tag.getString("Bait"))));
        lines.add(field("method",method(tag)));
        lines.add(field("date",date(tag)));
        lines.add(Component.translatable("catch.miststar.hint"));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!data(stack).contains("Species")) return InteractionResultHolder.pass(stack);
        if (level.isClientSide) Page.open(stack);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    static final class Page extends Screen {
        private final CompoundTag tag;

        Page(ItemStack stack) {
            super(Component.translatable("item.miststar."+ID));
            tag=data(stack);
        }

        static void open(ItemStack stack) { Minecraft.getInstance().setScreen(new Page(stack)); }

        @Override public boolean isPauseScreen() { return false; }

        @Override public void render(GuiGraphics g,int x,int y,float delta) {
            super.render(g,x,y,delta);
            g.pose().pushPose();
            g.pose().translate((width-300)/2,(height-208)/2,0);
            draw(g,tag);
            g.pose().popPose();
        }

        private static final int INK=0xFF173E46, GOLD=0xFFAF7B36, PAPER=0xFFFFF3D4;

        private static void text(GuiGraphics g,Component value,int x,int y,int width,float size,int color,boolean center) {
            var font=Minecraft.getInstance().font;
            int length=font.width(value);
            float scale=Math.min(size,(float)width/Math.max(1,length));
            g.pose().pushPose();
            g.pose().translate(center ? x+(width-length*scale)/2 : x,y,0);
            g.pose().scale(scale,scale,1);
            g.drawString(font,value,0,0,color,false);
            g.pose().popPose();
        }

        private static void row(GuiGraphics g,String key,Component value,int y) {
            text(g,Component.translatable("catch.miststar."+key),129,y,48,1,0xFF7F572E,false);
            text(g,value,180,y,98,1,INK,false);
            g.fill(129,y+11,278,y+12,0x44684A2E);
        }

        static void draw(GuiGraphics g,CompoundTag data) {
            g.fill(3,4,303,212,0x77000000);
            g.fill(0,0,300,208,INK);
            g.fillGradient(4,4,296,204,PAPER,0xFFEFD7A9);
            g.renderOutline(7,7,286,194,GOLD);
            g.renderOutline(10,10,280,188,GOLD);
            for (int x:new int[]{9,291}) for (int y:new int[]{9,199}) {
                g.fill(x-4,y-4,x+4,y+4,INK);
                g.fill(x-2,y-2,x+2,y+2,GOLD);
            }
            g.fill(20,29,70,30,GOLD);
            g.fill(230,29,280,30,GOLD);
            text(g,Component.translatable("item.miststar."+ID),75,20,150,1.6F,INK,true);
            var id=data.getString("Species");
            g.fill(19,46,119,146,INK);
            g.fillGradient(21,48,117,144,0xFF478891,0xFF12333E);
            g.renderOutline(23,50,92,92,GOLD);
            g.blit(Cocoon.id("textures/figurines_album/"+id+".png"),26,53,86,86,0,0,64,64,256,256);
            text(g,species(id),127,48,152,1.35F,INK,false);
            text(g,weight(data.getInt("Weight")),127,67,152,1.5F,0xFF9D432A,false);
            row(g,"angler",Component.literal(data.getString("Player")),85);
            row(g,"biome",BiomeCompass.name(data.getString("Biome")),101);
            row(g,"bait",baitName(data.getString("Bait")),117);
            row(g,"method",method(data),133);
            text(g,Component.translatable("catch.miststar.date"),20,155,96,1,INK,true);
            text(g,date(data),126,155,151,1,INK,false);
            g.fill(20,170,280,171,GOLD);
            text(g,Component.translatable("catch.miststar.seal"),20,178,260,1,INK,true);
        }
    }
}
