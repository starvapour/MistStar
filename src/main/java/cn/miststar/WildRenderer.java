package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

final class WildRenderer<T extends Mob> extends MobRenderer<T, WildRenderer.Shape<T>> {
    private final ResourceLocation texture;

    static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Wildlife.SPEAR_BEAST.get(),SpearBeastRenderer::new);
        event.registerEntityRenderer(Wildlife.CENTIPEDE.get(),GiantCentipedeRenderer::new);
        event.registerEntityRenderer(Wildlife.AZURE_RUNNER.get(),AzureRunnerRenderer::new);
        event.registerEntityRenderer(Wildlife.BURROW_TRAP.get(),BurrowTrapRenderer::new);
        event.registerEntityRenderer(Wildlife.IRONWING.get(),IronwingRenderer::new);
        event.registerEntityRenderer(Wildlife.PAIRED_ARM.get(),PairedArmRenderer::new);
        event.registerEntityRenderer(Wildlife.LIVING_VINE.get(),LivingVineRenderer::new);
        event.registerEntityRenderer(Wildlife.LURE_INSECT.get(),LureInsectRenderer::new);
        event.registerEntityRenderer(Wildlife.HAND_INSECT.get(),HandInsectRenderer::new);
        event.registerEntityRenderer(Wildlife.TRIPOD.get(),ctx->new InsectRenderer<>(ctx,true));
        event.registerEntityRenderer(AlgaRaft.TYPE.get(),AlgaRaftRenderer::new);
        event.registerEntityRenderer(Wildlife.RIDGEBACK.get(),RidgebackRenderer::new);
        event.registerEntityRenderer(Wildlife.STORM_BELL.get(),StormBellRenderer::new);
        event.registerEntityRenderer(Wildlife.BLADEFIN.get(),BladefinRenderer::new);
        event.registerEntityRenderer(Wildlife.SEA_DISC.get(),SeaDiscRenderer::new);
        event.registerEntityRenderer(Wildlife.FILTER.get(),SandFilterRenderer::new);
        event.registerEntityRenderer(Wildlife.DRAPE.get(),DrapeRenderer::new);
        event.registerEntityRenderer(Wildlife.MIRAGE.get(),DrapeRenderer.Mirage::new);
        event.registerEntityRenderer(Wildlife.SPIRE.get(),ctx->new SpireRenderer(ctx));
        event.registerEntityRenderer(Wildlife.VINE.get(),HookvineRenderer::new);
        event.registerEntityRenderer(Wildlife.MIRROR.get(),ctx->new SaltRenderer<>(ctx,true));
        event.registerEntityRenderer(Wildlife.GRINDER.get(),ctx->new SaltRenderer<>(ctx,false));
        event.registerEntityRenderer(Wildlife.VULTURE.get(),GlowEyeRenderer::new);
        event.registerEntityRenderer(Wildlife.MISTJAW.get(),MistjawDrakeRenderer::new);
        event.registerEntityRenderer(Wildlife.HUNTER.get(),PlainsHunterRenderer::new);
        event.registerEntityRenderer(Wildlife.BURROWER.get(),IceBurrowerRenderer::new);
        event.registerEntityRenderer(Wildlife.FROSTBLOOD.get(),FrostbloodRenderer::new);
        event.registerEntityRenderer(MountainBristle.FALLING.get(),MountainBristleRenderer::new);
        event.registerEntityRenderer(MountainBristle.THROWN.get(),MountainBristleRenderer::new);
        event.registerEntityRenderer(Wildlife.PUFF.get(),SnowfieldRenderer.Puff::new);
        event.registerEntityRenderer(Wildlife.SHADE.get(),SnowfieldRenderer.Shade::new);
        event.registerEntityRenderer(Wildlife.WHIPLASH.get(),WhiplashRenderer::new);
        event.registerEntityRenderer(Wildlife.REAPER.get(),SkyReaperRenderer::new);
        event.registerEntityRenderer(Wildlife.ECLIPSE.get(),ctx->new SwarmRenderer<>(ctx,EclipseBee.ID));
        event.registerEntityRenderer(Wildlife.HIVE.get(),ctx->new SwarmRenderer<>(ctx,EclipseColony.ID));
        event.registerEntityRenderer(Wildlife.TENDRIL.get(),ctx->new SwarmRenderer<>(ctx,TendrilButterfly.ID));
        event.registerEntityRenderer(Wildlife.BOUNCE.get(),BounceRenderer::new);
        event.registerEntityRenderer(Wildlife.GHOSTFIRE.get(),GhostfireAntRenderer::new);
        event.registerEntityRenderer(Wildlife.RAINBOW_DRAKE.get(),RainbowDrakeRenderer::new);
        event.registerEntityRenderer(Wildlife.EMBER_MOUSE.get(),EmberMouseRenderer::new);
        event.registerEntityRenderer(Wildlife.SILKFOOT.get(),ctx->new InsectRenderer<>(ctx,false));
        event.registerEntityRenderer(Wildlife.GEL.get(),ctx->new AmbushRenderer(ctx,true));
        event.registerEntityRenderer(Wildlife.NEEDLE.get(),ctx->new AmbushRenderer(ctx,false));
        event.registerEntityRenderer(Wildlife.POROUS.get(),ctx->new CurrentRenderer(ctx,true));
        event.registerEntityRenderer(Wildlife.SPINNER.get(),ctx->new CurrentRenderer(ctx,false));
        event.registerEntityRenderer(Wildlife.SCORPION.get(),ctx->new TidalClockRenderer<>(ctx,true));
        event.registerEntityRenderer(Wildlife.WHEEL.get(),ctx->new TidalClockRenderer<>(ctx,false));
        event.registerEntityRenderer(Wildlife.TUBE.get(),ctx->new AbyssRenderer<>(ctx,"triple_tube_fish"));
        event.registerEntityRenderer(Wildlife.EEL.get(),ctx->new AbyssRenderer<>(ctx,"bipolar_eel"));
        event.registerEntityRenderer(Wildlife.WORM.get(),ctx->new AbyssRenderer<>(ctx,"longbody_twistworm"));
        event.registerEntityRenderer(Wildlife.DISC.get(),ctx->new AbyssRenderer<>(ctx,"rockbed_disc_starfish"));
        event.registerEntityRenderer(Wildlife.LANTERN.get(),ctx->new OceanSquidRenderer(ctx,true));
        event.registerEntityRenderer(Wildlife.STRIPE_FISH.get(),ctx->new CoastRenderer<>(ctx,"sevenstripe_fish"));
        event.registerEntityRenderer(Wildlife.CLEANER.get(),ctx->new CoastRenderer<>(ctx,"cleaner_suckerfish"));
        event.registerEntityRenderer(Wildlife.REEF.get(),ctx->new CoastRenderer<>(ctx,"roaming_reef"));
        event.registerEntityRenderer(Wildlife.AURORA.get(),AuroraRenderer::new);
        event.registerEntityRenderer(Wildlife.COLONY.get(),AggregateJellyRenderer::new);
        event.registerEntityRenderer(Wildlife.WHALE.get(),SighWhaleRenderer::new);
        event.registerEntityRenderer(Wildlife.SHATTER.get(),ctx->new OceanSquidRenderer(ctx,false));
        event.registerEntityRenderer(Wildlife.DRAKE.get(),DrakeRenderer::new);
        event.registerEntityRenderer(Wildlife.BEETLE.get(),CaveBeetleRenderer::new);
        event.registerEntityRenderer(Wildlife.CROWN.get(),CrownTurtleRenderer::new);
        event.registerEntityRenderer(RockLizard.TYPE.get(),RockLizardRenderer::new);
        event.registerEntityRenderer(IrrigatorDrake.TYPE.get(),IrrigatorDrakeRenderer::new);
        event.registerEntityRenderer(BlueSpineDrake.TYPE.get(),BlueSpineDrakeRenderer::new);
        event.registerEntityRenderer(BonecrackerBird.TYPE.get(),BonecrackerBirdRenderer::new);
        event.registerEntityRenderer(Conetooth.TYPE.get(),ConetoothRenderer::new);
        event.registerEntityRenderer(CannonLobeFish.TYPE.get(),CannonLobeFishRenderer::new);
        event.registerEntityRenderer(SpiralHornDrake.TYPE.get(),SpiralHornDrakeRenderer::new);
        event.registerEntityRenderer(RiffleGrappler.TYPE.get(),RiffleGrapplerRenderer::new);
        event.registerEntityRenderer(GreenVineSnake.TYPE.get(),GreenVineSnakeRenderer::new);
        event.registerEntityRenderer(ThermocolorFish.TYPE.get(),ThermocolorFishRenderer::new);
        event.registerEntityRenderer(LuminousThreadworm.TYPE.get(),LuminousThreadwormRenderer::new);
        event.registerEntityRenderer(CrookedTubeGnat.TYPE.get(),CrookedTubeGnatRenderer::new);
        event.registerEntityRenderer(GlowdanceInsect.TYPE.get(),GlowdanceInsectRenderer::new);
        event.registerEntityRenderer(ShoalSandfish.TYPE.get(),ShoalSandfishRenderer::new);
        event.registerEntityRenderer(FishingBeast.TYPE.get(),FishingBeastRenderer::new);
        event.registerEntityRenderer(TwinSawSerpent.TYPE.get(),TwinSawSerpentRenderer::new);
        event.registerEntityRenderer(SeaGlowSwarm.TYPE.get(),SeaGlowSwarmRenderer::new);
        event.registerEntityRenderer(SeaCrow.TYPE.get(),SeaCrowRenderer::new);
        event.registerEntityRenderer(SeaJetHunter.TYPE.get(),SeaJetHunterRenderer::new);
        event.registerEntityRenderer(PelagicWindDancer.TYPE.get(),PelagicWindDancerRenderer::new);
        event.registerEntityRenderer(RockplateGiantDrake.TYPE.get(),RockplateGiantDrakeRenderer::new);
        event.registerEntityRenderer(HongTurtle.TYPE.get(),HongTurtleRenderer::new);
        event.registerEntityRenderer(Drumwing.TYPE.get(),DrumwingRenderer::new);
        event.registerEntityRenderer(Dragonbird.TYPE.get(),DragonbirdRenderer::new);
        event.registerEntityRenderer(LongneckRaptor.TYPE.get(),LongneckRaptorRenderer::new);
        event.registerEntityRenderer(GildedCliffBird.TYPE.get(),GildedCliffBirdRenderer::new);
        event.registerEntityRenderer(FoliageMimicInsect.TYPE.get(),FoliageMimicInsectRenderer::new);
        event.registerEntityRenderer(LivingFlyingDisc.TYPE.get(),LivingFlyingDiscRenderer::new);
        event.registerEntityRenderer(PrismDancer.TYPE.get(),PrismDancerRenderer::new);
        event.registerEntityRenderer(WheelfaceBeast.TYPE.get(),WheelfaceBeastRenderer::new);
        event.registerEntityRenderer(WhiskerDrake.TYPE.get(),WhiskerDrakeRenderer::new);
        event.registerEntityRenderer(RosebandKit.TYPE.get(),RosebandKitMesh::new);
        event.registerEntityRenderer(StrataWingDrake.TYPE.get(),StrataWingDrakeRenderer::new);
        event.registerEntityRenderer(PulseBeast.TYPE.get(),PulseBeastRenderer::new);
        event.registerEntityRenderer(MistwingLuan.TYPE.get(),MistwingLuanRenderer::new);
        event.registerEntityRenderer(FlutebeakCrane.TYPE.get(),FlutebeakCraneRenderer::new);
        event.registerEntityRenderer(CanopyFanbackGiant.TYPE.get(),CanopyFanbackGiantRenderer::new);
        event.registerEntityRenderer(PorcelainFurBeast.TYPE.get(),PorcelainFurBeastRenderer::new);
        event.registerEntityRenderer(SilkSpider.TYPE.get(),SilkSpiderRenderer::new);
        event.registerEntityRenderer(HaloDrift.TYPE.get(),HaloDriftRenderer::new);
        event.registerEntityRenderer(ShimmerMoteColony.TYPE.get(),ShimmerMoteColonyRenderer::new);
        event.registerEntityRenderer(SkyLightFilter.TYPE.get(),SkyLightFilterRenderer::new);
        event.registerEntityRenderer(WoodlandPlatedBeast.TYPE.get(),WoodlandPlatedBeastRenderer::new);
        event.registerEntityRenderer(AstralEyestalk.TYPE.get(),AstralEyestalkRenderer::new);
        event.registerEntityRenderer(Darkeye.TYPE.get(),DarkeyeRenderer::new);
        event.registerEntityRenderer(PhantomPlumeQiyi.TYPE.get(),PhantomPlumeQiyiRenderer::new);
        event.registerEntityRenderer(FootmawDrake.TYPE.get(),FootmawDrakeRenderer::new);
        event.registerEntityRenderer(AscendingCloud.TYPE.get(),AscendingCloudRenderer::new);
        event.registerEntityRenderer(SilverCrystalVortex.TYPE.get(),SilverCrystalVortexRenderer::new);
        event.registerEntityRenderer(IceLittoralGel.TYPE.get(),IceLittoralGelRenderer::new);
        event.registerEntityRenderer(HoverSeed.TYPE.get(),HoverSeedRenderer::new);
        event.registerEntityRenderer(StasisDecomposer.TYPE.get(),StasisDecomposerRenderer::new);
        event.registerEntityRenderer(QuasarGel.TYPE.get(),QuasarGelRenderer::new);
        event.registerEntityRenderer(Vinefolk.TYPE.get(),VinefolkRenderer::new);
        event.registerEntityRenderer(Yixing.TYPE.get(),YixingRenderer::new);
        event.registerEntityRenderer(RefugeLink.TYPE.get(),RefugeLinkRenderer::new);
        event.registerEntityRenderer(CloudFolk.TYPE.get(),CloudFolkRenderer::new);
        event.registerEntityRenderer(HorizonFolk.TYPE.get(),HorizonFolkRenderer::new);
        event.registerEntityRenderer(Endseer.TYPE.get(),EndseerRenderer::new);
        event.registerEntityRenderer(OceanStarFolk.TYPE.get(),OceanStarFolkRenderer::new);
        event.registerEntityRenderer(StarEnvoy.TYPE.get(),StarEnvoyRenderer::new);
        event.registerEntityRenderer(StarElf.TYPE.get(),StarElfRenderer::new);
        event.registerEntityRenderer(QuartzEdgeButterfly.TYPE.get(),QuartzEdgeButterflyRenderer::new);
        event.registerEntityRenderer(SkybridgeFlyer.CLOUD.get(),SkybridgeRenderer::new);
        event.registerEntityRenderer(SkybridgeFlyer.STAR.get(),SkybridgeRenderer::new);
        event.registerEntityRenderer(StarGatherer.TYPE.get(),StarGathererRenderer::new);
        event.registerEntityRenderer(Inkshade.TYPE.get(),InkshadeRenderer::new);
        event.registerEntityRenderer(OrondeVillager.TYPE.get(),OrondeVillagerRenderer::new);
        event.registerEntityRenderer(CranialDome.TYPE.get(),CranialDomeRenderer::new);
        event.registerEntityRenderer(Lingting.TYPE.get(),LingtingRenderer::new);
        event.registerEntityRenderer(TianyuanRecord.TYPE.get(),TianyuanRecordRenderer::new);
        event.registerEntityRenderer(SeaChaffBug.TYPE.get(),SeaChaffBugRenderer::new);
        event.registerEntityRenderer(CryogenicBeast.TYPE.get(),CryogenicRenderer<CryogenicBeast>::new);
        event.registerEntityRenderer(FlagSymbiont.TYPE.get(),CryogenicRenderer<FlagSymbiont>::new);
        event.registerEntityRenderer(NightmareDrake.TYPE.get(),NightmareDrakeRenderer::new);
        event.registerEntityRenderer(EchoMote.TYPE.get(),EchoMoteRenderer::new);
        event.registerEntityRenderer(FractalDust.TYPE.get(),DustRenderer::new);
        event.registerEntityRenderer(MistFen.TYPE.get(),MistFenRenderer::new);
        event.registerEntityRenderer(GlimmerSheet.TYPE.get(),GlimmerSheetRenderer::new);
        event.registerEntityRenderer(Abyssfolk.TYPE.get(),AbyssfolkRenderer::new);
        event.registerEntityRenderer(MillenniumBi.TYPE.get(),MillenniumBiRenderer::new);
        event.registerEntityRenderer(Ringeye.TYPE.get(),RingeyeRenderer::new);
        event.registerEntityRenderer(Moonclack.TYPE.get(),MoonclackRenderer::new);
        event.registerEntityRenderer(MeltLink.TYPE.get(),MeltLinkRenderer::new);
        event.registerEntityRenderer(CrystalSoul.TYPE.get(),CrystalSoulRenderer::new);
        event.registerEntityRenderer(StringFlash.TYPE.get(),StringFlashRenderer::new);
        event.registerEntityRenderer(Eraser.TYPE.get(),EraserRenderer::new);
        event.registerEntityRenderer(LightExcavator.TYPE.get(),LightExcavatorRenderer::new);
        event.registerEntityRenderer(ImitationVessel.TYPE.get(),ImitationVesselRenderer::new);
        event.registerEntityRenderer(Sightwright.TYPE.get(),SightwrightRenderer::new);
        event.registerEntityRenderer(Trifocal.TYPE.get(),TrifocalRenderer::new);
        event.registerEntityRenderer(Ironspine.TYPE.get(),IronspineRenderer::new);
        event.registerEntityRenderer(IrisRecord.TYPE.get(),IrisRecordRenderer::new);
        event.registerEntityRenderer(RingworldOrb.TYPE.get(),RingworldOrbRenderer::new);
        event.registerEntityRenderer(DriftLens.TYPE.get(),DriftLensRenderer::new);
        event.registerEntityRenderer(WakeRecord.TYPE.get(),WakeRecordRenderer::new);
        event.registerEntityRenderer(SailRaft.TYPE.get(),SailRaftRenderer::new);
        event.registerEntityRenderer(BlackMountainFolk.TYPE.get(),BlackMountainFolkRenderer::new);
        event.registerEntityRenderer(Youhai.TYPE.get(),YouhaiRenderer::new);
        event.registerEntityRenderer(Eversleeper.TYPE.get(),EversleeperRenderer::new);
        event.registerEntityRenderer(ColdflameMistbird.TYPE.get(),ColdflameMistbirdRenderer::new);
        event.registerEntityRenderer(PrimordialOrigin.TYPE.get(),PrimordialOriginRenderer::new);
        event.registerEntityRenderer(DarkLantern.TYPE.get(),DarkLanternRenderer::new);
        event.registerEntityRenderer(GoldscaleButterfly.TYPE.get(),GoldscaleButterflyRenderer::new);
        event.registerEntityRenderer(PrismBeetle.TYPE.get(),PrismBeetleRenderer::new);
        event.registerEntityRenderer(MottledPlainVulture.TYPE.get(),MottledPlainVultureRenderer::new);
        event.registerEntityRenderer(LacquerBorer.TYPE.get(),LacquerBorerRenderer::new);
        event.registerEntityRenderer(BorderlandWisp.TYPE.get(),BorderlandWispRenderer::new);
        event.registerEntityRenderer(Waveblade.TYPE.get(),WavebladeRenderer::new);
        event.registerEntityRenderer(RotorwingGnat.TYPE.get(),RotorwingGnatRenderer::new);
        event.registerEntityRenderer(CavernMantisCrab.TYPE.get(),CavernMantisCrabRenderer::new);
        event.registerEntityRenderer(GreyRingCrane.TYPE.get(),GreyRingCraneRenderer::new);
        event.registerEntityRenderer(JointclawMonkey.TYPE.get(),JointclawMonkeyRenderer::new);
        event.registerEntityRenderer(SwellbackWhale.TYPE.get(),SwellbackWhaleRenderer::new);
        event.registerEntityRenderer(EchoBasinWhale.TYPE.get(),EchoBasinWhaleRenderer::new);
        event.registerEntityRenderer(AncientDrillCrab.TYPE.get(),AncientDrillCrabRenderer::new);
        event.registerEntityRenderer(SpringDrake.TYPE.get(),SpringDrakeRenderer::new);
        event.registerEntityRenderer(CliffBubble.TYPE.get(),CliffBubbleRenderer::new);
        event.registerEntityRenderer(MarineFurball.TYPE.get(),MarineFurballRenderer::new);
        event.registerEntityRenderer(GreenBeacon.TYPE.get(),GreenBeaconRenderer::new);
        event.registerEntityRenderer(Noctiluca.TYPE.get(),NoctilucaRenderer::new);
        event.registerEntityRenderer(Baitfish.TYPE.get(),BaitfishRenderer::new);
        event.registerEntityRenderer(Sluicefish.TYPE.get(),SluicefishRenderer::new);
        event.registerEntityRenderer(LibrarySpirit.TYPE.get(),LibrarySpiritRenderer::new);
        event.registerEntityRenderer(Knotfish.TYPE.get(),KnotfishRenderer::new);
        event.registerEntityRenderer(CascadeBarMouth.TYPE.get(),CascadeBarMouthRenderer::new);
        event.registerEntityRenderer(PrismaticReefShark.TYPE.get(),PrismaticReefSharkRenderer::new);
        event.registerEntityRenderer(VineAnemone.TYPE.get(),VineAnemoneRenderer::new);
        event.registerEntityRenderer(SiltMimic.TYPE.get(),SiltMimicRenderer::new);
        event.registerEntityRenderer(SeaWhorlSwarm.TYPE.get(),SeaWhorlSwarmRenderer::new);
        event.registerEntityRenderer(CavitationEel.TYPE.get(),CavitationEelRenderer::new);
        event.registerEntityRenderer(Branchstreamer.TYPE.get(),BranchstreamerRenderer::new);
        event.registerEntityRenderer(MercuryWing.TYPE.get(),MercuryWingRenderer::new);
        event.registerEntityRenderer(OriginSpore.TYPE.get(),OriginSporeRenderer::new);
        event.registerEntityRenderer(Whisperer.TYPE.get(),WhispererRenderer::new);
        event.registerEntityRenderer(AuroraDrifter.TYPE.get(),AuroraDrifterRenderer::new);
        event.registerEntityRenderer(OceanStock.ISLAND.get(),ctx->new OceanStockRenderer(ctx,true));
        event.registerEntityRenderer(OceanStock.FLUTE.get(),ctx->new OceanStockRenderer(ctx,false));
        event.registerEntityRenderer(Wildlife.GULL.get(),PolarGullRenderer::new);
        event.registerEntityRenderer(Wildlife.TAIJI.get(),TaijiBirdRenderer::new);
        event.registerEntityRenderer(Wildlife.TRIDENT_CRAB.get(),TridentCrabRenderer::new);
        event.registerEntityRenderer(Wildlife.TIDAL.get(),TidalHorseshoeRenderer::new);
        event.registerEntityRenderer(Wildlife.SAND_SPONGE.get(),SandSpongeRenderer::new);
        event.registerEntityRenderer(Wildlife.THORNFRUIT.get(),ThornfruitRenderer::new);
        event.registerEntityRenderer(Wildlife.RUST.get(),RuststoneRenderer::new);
        event.registerEntityRenderer(Wildlife.FRUIT_BUG.get(),FruitMimicBugRenderer::new);
        event.registerEntityRenderer(Wildlife.DUSK.get(),DuskFireflyRenderer::new);
        event.registerEntityRenderer(Wildlife.PARASITE.get(),NeedleParasiteRenderer::new);
        event.registerEntityRenderer(Wildlife.PARACHUTE.get(),ParachuteAntRenderer::new);
        event.registerEntityRenderer(Wildlife.ANT.get(),BoneAntRenderer::new);
        event.registerEntityRenderer(Wildlife.GHOST.get(),GhostMouseRenderer::new);
        event.registerEntityRenderer(Wildlife.KNOT.get(),WindKnotRenderer::new);
        event.registerEntityRenderer(Wildlife.SNOW_RABBIT.get(),SnowRabbitRenderer::new);
        event.registerEntityRenderer(Wildlife.ROLLER.get(),EmberRollerRenderer::new);
        event.registerEntityRenderer(Wildlife.SPHERE.get(),SphereAlgaRenderer::new);
        event.registerEntityRenderer(Wildlife.CRYSTAL.get(),CrystalRenderer::new);
        event.registerEntityRenderer(Wildlife.TRILEAF.get(),TrileafRenderer::new);
        event.registerEntityRenderer(Wildlife.ROOST.get(),RoostRenderer::new);
        event.registerEntityRenderer(Wildlife.CLOUD.get(),SkyRenderer::new);
        event.registerEntityRenderer(Wildlife.STORM.get(),SkyRenderer::new);
        event.registerEntityRenderer(Wildlife.MIST.get(),SkyRenderer::new);
        event.registerEntityRenderer(Wildlife.GOLD.get(),ctx->new RiverRenderer(ctx,"canopy_fish"));
        event.registerEntityRenderer(Wildlife.SILVER.get(),ctx->new RiverRenderer(ctx,"silver_bream"));
        event.registerEntityRenderer(MudstripeRoe.TYPE.get(),MudstripeRoeRenderer::new);
        event.registerEntityRenderer(Wildlife.MUD.get(),ctx->new RiverRenderer(ctx,"mudstripe_fish"));
        for (var entry:Wildlife.DRIFTERS)
            event.registerEntityRenderer(entry.get(),ctx->new DrifterRenderer(ctx,entry.getId().getPath()));
        for (var entry:Wildlife.UNDERSTORY)
            event.registerEntityRenderer(entry.get(),ctx->new UnderstoryRenderer(ctx,entry.getId().getPath()));
        // 仅由通用模型承担的九个物种在此注册，避免覆盖专用渲染器
        for (var type:java.util.List.of(Wildlife.SUN,Wildlife.LEAF,Wildlife.BOAR,Wildlife.DEER,Wildlife.AUK,
                Wildlife.VOLT,Wildlife.RIDGE,Wildlife.NIGHT,Wildlife.FISH))
            event.registerEntityRenderer(type.get(),ctx->new WildRenderer<>(ctx,type.getId().getPath()));
        event.registerEntityRenderer(AukEgg.TYPE.get(), ThrownItemRenderer::new);
    }

    private WildRenderer(EntityRendererProvider.Context ctx, String name) {
        super(ctx,new Shape<>(name),name.equals("white_auk") ? .23F : .4F);
        if (name.equals("white_auk")) addLayer(new RenderLayer<T, Shape<T>>(this) {
            @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, T bird,
                    float stride, float amount, float partial, float age, float yaw, float pitch) {
                if (bird.isInvisible() || !FishSnatch.small(bird.getMainHandItem())) return;
                pose.pushPose();
                var shape=getParentModel();
                pose.translate(0,1.5F*(1-shape.scale),0);
                pose.scale(shape.scale,shape.scale,shape.scale);
                shape.root.getChild("head").translateAndRotate(pose);
                pose.translate(0,1.3/16,-4.37/16);
                pose.scale(-1,-1,1);
                FishInBeak.draw(bird,pose,buffers,light,.48F);
                pose.popPose();
            }
        });
        texture = ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+name+".png");
    }

    private static final ResourceLocation CHICK =
            ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/white_auk_chick.png");

    @Override public ResourceLocation getTextureLocation(T mob) {
        return mob instanceof Wildlife.Auk && mob.isBaby() ? CHICK : texture;
    }

    static final class Shape<T extends Mob> extends EntityModel<T> {
        private final MeshDefinition mesh = new MeshDefinition();
        private final List<String> names = new ArrayList<>();
        private final ModelPart root;
        private final String kind;
        private final float scale;
        private int tint;
        private boolean dimHooves;

        private void joint(String name, CubeListBuilder b,float x,float y,float z) {
            names.add(name);
            mesh.getRoot().addOrReplaceChild(name,b,PartPose.offset(x,y,z));
        }
        Shape(String kind) {
            this.kind = kind;
            scale = kind.equals("white_auk") ? AnimalGeometry.AUK_SCALE : kind.equals("leafback") ? 2.35F : 1;
            if (kind.equals("white_auk")) parts(AnimalGeometry.AUK);
            else if (kind.equals("bellhart")) parts(AnimalGeometry.DEER);
            else bakeField();
            int atlas=kind.equals("white_auk") || kind.equals("bellhart") ? 128 : 256;
            root = LayerDefinition.create(mesh,atlas,atlas).bakeRoot();
            if (atlas==256) for (var part : FieldGeometry.model(kind)) {
                ModelPart parent=bones.getOrDefault(part.parent(),root);
                bones.put(part.id(),parent.getChild(part.id()));
            }
        }

        private void parts(List<AnimalGeometry.Part> parts) {
            for (var part : parts) {
                boolean paired = AnimalGeometry.paired(part.name());
                for (int i=0;i<(paired ? 2 : 1);i++) {
                    var geometry = CubeListBuilder.create();
                    for (var b : part.boxes()) {
                        geometry.texOffs(b.tile()%4*32,b.tile()/4*32).mirror(i==1)
                                .addBox(i==0 ? b.x() : -b.x()-b.w(),b.y(),b.z(),b.w(),b.h(),b.d());
                    }
                    joint(paired ? part.name()+i : part.name(),geometry,
                            i==0 ? part.x() : -part.x(),part.y(),part.z());
                }
            }
        }

        private void animateBird(Wildlife.Auk bird,float stride,float amount,float age,float yaw,float pitch) {
            boolean jet = bird.jetting();
            boolean spread = jet || !bird.isBaby() && !bird.onGround() && !bird.isInWater();
            float flap = spread && !jet ? Mth.sin(age*1.1F) : 0;
            float bob = jet ? 0 : spread ? .22F*flap : .11F*Mth.sin(age*.16F);
            float look = jet ? 0 : Mth.clamp(yaw*Mth.DEG_TO_RAD,-.87F,.87F);
            float nod = jet ? 0 : Mth.clamp(pitch*Mth.DEG_TO_RAD,-.43F,.52F);
            for (var name : names) {
                var p = root.getChild(name);
                p.resetPose();
                p.xScale=p.yScale=p.zScale=1;
                int side = name.endsWith("0") ? 1 : -1;
                if (name.equals("head") || name.startsWith("eye")) {
                    p.yRot=look;
                    p.xRot=nod;
                    p.y+=jet ? 1.65F : bob;
                    if (jet) p.z-=.9F;
                    if (bird.isBaby()) p.xScale=p.yScale=p.zScale=1.10F;
                } else if (name.startsWith("fold")) {
                    p.visible=!spread;
                    if (bird.isBaby()) p.yScale=p.zScale=.7F;
                } else if (name.startsWith("wing") || name.startsWith("vent")) {
                    p.visible=name.startsWith("vent") ? jet : spread;
                    p.zRot=side*flap*.82F;
                } else if (name.startsWith("foot")) {
                    p.visible=!spread && !bird.isInWater();
                    p.xRot=side*Mth.cos(stride*.74F)*amount*.6F;
                } else if (name.equals("tail")) {
                    p.xRot=jet ? 0 : .24F+bob;
                }
            }
        }

        private void animateDeer(Wildlife.Bellhart deer,float stride,float amount,float age,float yaw,float pitch) {
            dimHooves=deer.dimmed();
            var dye = deer.getColor();
            tint = dye==DyeColor.WHITE ? 0xFF659EE3 : dye.getTextureDiffuseColor();
            boolean down = !deer.isSheared();
            float time = age + (deer.getId() & 63);
            float partial=Mth.clamp(age-deer.tickCount,0,1);
            float eat=Mth.clamp(deer.getHeadEatPositionScale(partial),0,1);
            var g=AnimalGeometry.grazing(eat);
            float bite=deer.getHeadEatAngleScale(partial)-Mth.PI/5;
            float c=Mth.cos(g.lean()),s=Mth.sin(g.lean());
            for (String name : names) {
                ModelPart p = root.getChild(name);
                p.resetPose();
                p.visible=true;
                if (name.equals("neck") || name.endsWith("Neck") || name.startsWith("plumeNeck")) {
                    p.visible=down || name.equals("neck");
                    p.xRot=g.neck();
                    p.y=g.shoulderY()-7*Mth.sin(g.neck());
                    p.z=g.shoulderZ()+7*Mth.cos(g.neck());
                } else if (name.equals("body") || name.startsWith("ruff") || name.startsWith("plume") || name.equals("tail")) {
                    p.visible=down || name.equals("body") || name.equals("tail");
                    float y=p.y-8,z=p.z-5;
                    p.y=8+y*c-z*s;
                    p.z=5+y*s+z*c;
                    p.xRot=g.lean();
                    if (name.equals("tail")) {
                        p.xRot-=.48F;
                        p.yRot=.22F*Mth.sin(time*.19F);
                    }
                } else if (name.startsWith("antler") || name.equals("head")) {
                    p.y=g.headY()+eat*bite*.84F;
                    p.z=g.headZ();
                    p.yRot=(1-eat)*Mth.clamp(yaw*Mth.DEG_TO_RAD,-.86F,.86F);
                    float idle=.12F+Mth.clamp(pitch*Mth.DEG_TO_RAD,-.48F,.65F)+.035F*Mth.sin(time*.12F);
                    p.xRot=Mth.lerp(eat,idle,1.17F+bite*.5F);
                } else {
                    boolean fore=name.startsWith("fore") || name.startsWith("shin") || name.startsWith("hoofF");
                    p.xRot=(fore==name.endsWith("0") ? 1 : -1)*Mth.cos(stride*.66F)*amount*.86F*(1-eat);
                    if (fore) {
                        p.y=8+10*s;
                        p.z=5-10*c;
                        p.xRot-=g.step();
                        if (!name.startsWith("fore")) {
                            float lower=p.xRot+g.step()+g.lower();
                            p.y+=5*(Mth.cos(p.xRot)-Mth.cos(lower));
                            p.z+=5*(Mth.sin(p.xRot)-Mth.sin(lower));
                            p.xRot=lower;
                        }
                    }
                }
            }
        }

        private final java.util.Map<String,ModelPart> bones = new java.util.LinkedHashMap<>();
        private float bank, lift;

        private void bakeField() {
            var definitions = new java.util.HashMap<String,PartDefinition>();
            definitions.put("",mesh.getRoot());
            var skeleton=FieldGeometry.model(kind);
            for (var part : skeleton) {
                var geometry=CubeListBuilder.create();
                for (var b : part.boxes()) {
                    geometry.texOffs(b.tile()%4*64,b.tile()/4*64)
                            .addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
                }
                definitions.put(part.id(),definitions.get(part.parent()).addOrReplaceChild(part.id(),geometry,
                        PartPose.offsetAndRotation(part.x(),part.y(),part.z(),part.pitch(),part.yaw(),part.roll())));
                if (part.parent().isEmpty()) names.add(part.id());
            }
        }

        private void fieldPose(T mob,float stride,float amount,float age,float yaw,float pitch) {
            boolean sitting = mob instanceof TamableAnimal pet && pet.isInSittingPose();
            boolean hunt = mob instanceof TamableAnimal && !sitting && (mob.isAggressive() || mob.isCrouching());
            boolean fish = mob instanceof Wildlife.Leaper;
            boolean cat = mob instanceof Wildlife.Night;
            boolean volt = mob instanceof Wildlife.Volt;
            float rear = mob instanceof Wildlife.Volt v ? v.getStandAnim(age-mob.tickCount) : 0;
            float graze = mob instanceof Wildlife.Volt v ? v.getEatAnim(age-mob.tickCount) : 0;
            float step = stride*(kind.equals("leafback") ? .34F : cat ? .86F : .66F);
            float beat = age+(mob.getId()&63);
            bank=lift=0;
            if (fish && !mob.isInWater()) {
                bank=mob.onGround() ? 1.49F : .48F*Mth.sin(age*.48F);
                lift=mob.onGround() ? 0 : Mth.clamp((float)mob.getDeltaMovement().y*1.65F,-.94F,.94F);
            }
            for (var entry : bones.entrySet()) {
                var name=entry.getKey();
                var p=entry.getValue();
                p.resetPose();
                p.visible=true;
                if (name.equals("coat")) p.visible=!((Sheep)mob).isSheared();
                if (name.equals("collar")) {
                    p.visible=((TamableAnimal)mob).isTame();
                    tint=(cat ? ((Wildlife.Night)mob).getCollarColor() :
                            ((Wildlife.Ridge)mob).getCollarColor()).getTextureDiffuseColor();
                }
                if (name.equals("saddle")) p.visible=((net.minecraft.world.entity.Saddleable)mob).isSaddled();
                if (name.equals("head")) {
                    p.yRot=Mth.clamp(yaw*Mth.DEG_TO_RAD,-.82F,.82F);
                    p.xRot+=Mth.clamp(pitch*Mth.DEG_TO_RAD,-.41F,.52F)+.036F*Mth.sin(beat*.14F);
                    if (volt) p.xRot-=graze*.64F;
                } else if (name.equals("neck")) {
                    p.xRot+=.04F*Mth.sin(beat*.09F)+graze*1.54F;
                    if (!volt) p.yRot=.14F*Mth.sin(beat*.041F);
                } else if (name.startsWith("fern")) {
                    p.zRot+=.09F*Mth.sin(beat*.11F+p.z)+amount*.12F*Mth.sin(step);
                } else if (name.startsWith("ear")) {
                    p.xRot+=.22F*Mth.sin(beat*.31F+p.x)*Math.max(0,Mth.cos(beat*.08F));
                } else if (name.startsWith("leg") || name.startsWith("knee")) {
                    int i=name.charAt(name.length()-1)-'0';
                    boolean front=i<2, upper=name.startsWith("leg");
                    float swing=step+(i==0 || i==3 ? 0 : Mth.PI);
                    if (sitting) {
                        if (!front) {
                            p.xRot=upper ? -1.33F : 1.7F;
                            if (upper) p.y+=2;
                        }
                    } else {
                        float reach=kind.equals("leafback") ? .38F : volt ? .88F : .68F;
                        p.xRot=upper ? Mth.cos(swing)*amount*reach :
                                (front ? 1 : -1)*Math.max(0,Mth.sin(swing))*amount*.65F;
                        if (hunt) p.xRot+=upper ? -.64F : 1.28F;
                        if (front) p.xRot+=rear*(upper ? -1.13F : 1.5F);
                    }
                } else if (name.startsWith("tail") || name.startsWith("tip") || name.startsWith("curl")) {
                    int i=name.charAt(name.length()-1)-'0';
                    int segment=name.startsWith("tail") ? 0 : name.startsWith("tip") ? 1 : 2;
                    if (fish) p.yRot=(.24F+.17F*segment)*Mth.sin(age*.54F-segment*.93F);
                    else if (cat) {
                        float phase=beat*(.078F+i*.017F)+i*2.1F-segment*.68F;
                        p.yRot+=(.14F+segment*.09F)*Mth.sin(phase);
                        p.xRot+=.18F*Mth.cos(phase)+(sitting && segment==0 ? -.44F : 0);
                    } else p.yRot+=(.12F+amount*.14F)*Mth.sin(beat*.13F-segment*.9F);
                } else if (name.startsWith("fin")) {
                    p.yRot+=Math.signum(p.x)*.28F*Mth.sin(age*.41F);
                }
            }
            if (mob instanceof Wildlife.Stonehide boar) {
                float stage=boar.coat(age-mob.tickCount);
                for (var entry:bones.entrySet()) {
                    var id=entry.getKey();
                    if (stage==0 && !id.startsWith("molt")) continue;
                    if (id.equals("saddle")) continue;
                    var p=entry.getValue();
                    var q=StonehideMotion.pose(id,p.x,p.y,p.z,p.xRot,p.yRot,p.zRot,stage);
                    p.x=q.x();p.y=q.y();p.z=q.z();
                    p.xRot=q.pitch();p.yRot=q.yaw();p.zRot=q.roll();
                    p.visible=q.visible();
                }
            }
            if (mob instanceof Wildlife.Leafback leaf) {
                float fold=leaf.fold(age-mob.tickCount);
                float tremor=.13F*Mth.sin(beat*1.7F)*fold;
                for (String name:names) {
                    var part=bones.get(name);
                    if (name.startsWith("leg")) {
                        part.xRot=Mth.lerp(fold,part.xRot,part.z<0 ? -.99F : .99F);
                        part.y+=2.45F*fold;
                    } else {
                        part.y+=4.4F*fold+tremor;
                        if (name.equals("neck")) part.xRot=Mth.lerp(fold,part.xRot,1.36F);
                        if (name.equals("tail0")) part.xRot+=.31F*fold;
                    }
                }
                var head=bones.get("head");
                head.xRot=Mth.lerp(fold,head.xRot,-1.3F);
                head.yRot*=1-fold;
                bones.get("eyes").visible=fold<.77F;
            }
            if (sitting) {
                bones.get("body").xRot=-.29F;
                bones.get("body").y+=1;
            }
            for (var name : names) {
                var p=bones.get(name);
                if (hunt && !name.startsWith("leg")) p.y+=1.15F;
                if (sitting && name.startsWith("tail")) p.y+=2.5F;
                // Rotate around the rear hips. All tack follows the same pivot.
                if (rear>0 && !name.equals("leg2") && !name.equals("leg3")) {
                    float angle=-rear*.59F, y=p.y-10,z=p.z-6.5F;
                    p.y=10+y*Mth.cos(angle)-z*Mth.sin(angle);
                    p.z=6.5F+z*Mth.cos(angle)+y*Mth.sin(angle);
                    p.xRot+=angle;
                }
            }
        }

        @Override public void setupAnim(T mob,float stride,float amount,float age,float yaw,float pitch) {
            if (mob instanceof Wildlife.Auk auk) {
                animateBird(auk,stride,amount,age,yaw,pitch);
                return;
            }
            tint = -1;
            if (mob instanceof Wildlife.Bellhart deer) {
                animateDeer(deer,stride,amount,age,yaw,pitch);
                return;
            }
            fieldPose(mob,stride,amount,age,yaw,pitch);
        }

        @Override public void renderToBuffer(PoseStack pose,VertexConsumer buffer,int light,int overlay,int color) {
            pose.pushPose();
            float size = scale*(young ? .55F : 1);
            pose.translate(0,1.5F*(1-size),0);
            pose.scale(size,size,size);
            if (kind.equals("leaper")) {
                pose.translate(0,1.25F,0);
                pose.mulPose(com.mojang.math.Axis.XP.rotation(lift));
                pose.mulPose(com.mojang.math.Axis.ZP.rotation(bank));
                pose.translate(0,-1.25F,0);
            }
            for (String name : names) {
                boolean down = name.startsWith("ruff") || name.startsWith("plume");
                int shade = down || name.equals("collar") ? tint : color;
                boolean glow = name.startsWith("hoof") && !dimHooves || name.startsWith("charge");
                root.getChild(name).render(pose,buffer,glow ? net.minecraft.client.renderer.LightTexture.FULL_BRIGHT : light,overlay,shade);
            }
            pose.popPose();
        }
    }
}
