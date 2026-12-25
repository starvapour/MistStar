package cn.miststar;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class Specimen {
    private Mob mob;
    // Cache only exposed half-grids, never baked quads or texture atlas references.
    private static final class NeuralView {
        record Panel(int bit,Direction normal){}
        private static java.util.Map<Panel,java.util.List<BlockPos>> surface(int form){
            var plan=NeuralTree.preview(form);
            var points=new java.util.LinkedHashSet<BlockPos>();
            plan.cells().forEach((q,s)->{
                int mask=s.getValue(NeuralTree.MASK);
                for(int i=0;i<8;i++)if((mask&(1<<i))!=0)
                    points.add(q.multiply(2).offset(i&1,(i>>1)&1,i>>2));
            });
            var result=new java.util.LinkedHashMap<Panel,java.util.List<BlockPos>>();
            for(var p:points){
                int bit=1<<((p.getX()&1)+((p.getY()&1)<<1)+((p.getZ()&1)<<2));
                var q=new BlockPos(p.getX()>>1,p.getY()>>1,p.getZ()>>1);
                for(var d:Direction.values())if(!points.contains(p.relative(d)))
                    result.computeIfAbsent(new Panel(bit,d),k->new java.util.ArrayList<>()).add(q);
            }
            return result;
        }
        static final java.util.List<java.util.Map<Panel,java.util.List<BlockPos>>> PANELS=
                java.util.List.of(surface(0),surface(1),surface(2));
        static void draw(GuiGraphics g,int form){
            var pose=g.pose();
            pose.translate(0,.5-NeuralTree.preview(form).height()*.5,0);
            var renderer=Minecraft.getInstance().getBlockRenderer();
            var vertices=g.bufferSource().getBuffer(net.minecraft.client.renderer.Sheets.cutoutBlockSheet());
            var random=net.minecraft.util.RandomSource.create(42);
            PANELS.get(form).forEach((panel,positions)->{
                var state=NeuralTree.SHELL.get().defaultBlockState().setValue(NeuralTree.MASK,panel.bit());
                var faces=renderer.getBlockModel(state).getQuads(state,null,random,
                        net.neoforged.neoforge.client.model.data.ModelData.EMPTY,null);
                for(var face:faces)if(face.getDirection()==panel.normal())for(var q:positions){
                    pose.pushPose();
                    pose.translate(q.getX(),q.getY(),q.getZ());
                    vertices.putBulkData(pose.last(),face,1,1,1,1,15728880,OverlayTexture.NO_OVERLAY);
                    pose.popPose();
                }
            });
        }
    }
    private static final class ElderView {
        // 图鉴每三格合成一个显示单元，只在初次预览时取样
        static final java.util.Map<BlockPos,BlockState> CELLS=new java.util.LinkedHashMap<>();
        static {
            Grove.structure(Grove.ELDER,0,BlockPos.ZERO,(p,s)->{
                var key=new BlockPos(Math.floorDiv(p.getX()+1,3),p.getY()/3,Math.floorDiv(p.getZ()+1,3));
                CELLS.putIfAbsent(key,s);
            });
        }
    }
    private float yaw,pitch;
    private float zoom=1;
    private boolean manual;
    private int form;
    private long echoStart=-1;
    private static final java.util.Set<String> SKY_PLATES=java.util.Set.of(
            StellarSpot.ID,Flyby.ID,Architect.ID,PulsarTree.ID,CanopyPassage.ID,SoulModulator.ID,
            VelocityFold.ID,FalseStar.ID,DormantSentinel.ID,TianyuanNexus.ID,
            DarkVoice.ID,"universe_end");
    private String plateKey;
    private ResourceLocation plateTexture;

    private static final java.util.Map<String,java.util.List<NpcRole>> NPC_FORMS=new java.util.HashMap<>();
    static {
        for (var role:NpcRole.values()) {
            NPC_FORMS.put(role.id,java.util.List.of(role));
            NPC_FORMS.computeIfAbsent("race_"+role.race,k->new java.util.ArrayList<>()).add(role);
        }
    }

    static boolean hasNpcPreview(String key) { return NPC_FORMS.containsKey(key); }

    private void drawNpc(GuiGraphics g,NpcRole role,float time,boolean selector) {
        if (mob==null) {
            mob=role.type.get().create(Minecraft.getInstance().level);
            mob.setNoAi(true);
            mob.setSilent(true);
        }
        mob.tickCount=(int)time;
        mob.setYRot(0);
        mob.yBodyRot=mob.yBodyRotO=mob.yHeadRot=mob.yHeadRotO=0;
        if (!manual) {
            yaw=150;
            pitch=-10;
        }
        // 取景包含头饰与悬浮行程，恒洸以本体居中并保留长发向两侧和后方舒展
        float center=role.height*.5f+.04f, depth=0, size=72/(role.height+.1f);
        switch (role.race) {
            case "xihai" -> size=68/(role.height+.12f);
            case "xinyu" -> {
                center=.60f+LanxingNpc.HOVER_BASE;
                size=49;
            }
            case "hengguang" -> {
                if (!manual) yaw=160;
                center=role.height*.5f+.05f;
                depth=role.young()?.25f:.35f;
                size=role.young()?46:37;
            }
        }
        var rotation=new Quaternionf().rotateZ((float)Math.PI).rotateX((float)Math.toRadians(pitch))
                .rotateY((float)Math.toRadians(yaw));
        var offset=rotation.transform(new Vector3f(0,-center,depth));
        InventoryScreen.renderEntityInInventory(g,237,selector?120:114,size*zoom,offset,rotation,null,mob);
    }

    private static int forms(String key) {
        if (hasNpcPreview(key)) return NPC_FORMS.get(key).size();
        if (key.equals(OceanSquid.SHATTER_ID)) return 3;
        if (key.equals("aggregate_jellyfish")) return 2;
        if (key.equals(SkyConeSnail.ID)) return 4;
        if (key.equals("hollow_gourd")) return 2;
        if (key.equals(Geocarp.ID)) return 3;
        if (key.equals(RiffleGrappler.ID)) return 2;
        if (key.equals(SnowMembrane.ID)) return 3;
        if (key.equals(ThawTree.ID) || key.equals(CoastalFlora.FELT)) return 2;
        if (key.equals(Trileaf.ID)) return 3;
        if (key.equals(SiphonAlgae.ID)) return 3;
        if (key.equals(DishBloom.ID)) return 3;
        if (key.equals("mudstripe_fish")) return 2;
        if (key.equals(CurrentAnimal.TUBE)) return 2;
        if (key.equals(WatermoonMat.ID)) return 3;
        if (key.equals(DuskCarpet.ID)) return 3;
        if (key.equals(CavernMantisCrab.ID)) return 3;
        if (key.equals("snow_crystal_rabbit") || key.equals(Ironbark.ID) || key.equals(Thornfruit.ID) || key.equals(SiltMimic.ID) || key.equals(SeaWhorlSwarm.ID) || key.equals(PrismaticReefShark.ID) || key.equals(EchoBasinWhale.ID) || key.equals(MarineFurball.ID) || key.equals(Knotfish.ID) || key.equals(CascadeBarMouth.ID) || key.equals(VineAnemone.ID)) return 2;
        if (key.equals(OriginSpore.ID)) return 4;
        if (key.equals(Whisperer.ID)) return 3;
        if (key.equals(MercuryWing.ID) || key.equals(AuroraDrifter.ID) || key.equals("rare_furball")) return 3;
        if (key.equals(GreenBeacon.ID) || key.equals(GreyRingCrane.ID)) return 2;
        if (key.equals(Ridgeback.ID)) return 2;
        if (key.equals(Noctiluca.ID)) return 2;
        if (key.equals(HaloDrift.ID)) return 3;
        if (key.equals(ShimmerMoteColony.ID)) return 2;
        if (key.equals(SeaGlowSwarm.ID)) return 2;
        if (key.equals(SeaCrow.ID)) return 3;
        if (key.equals(SeaJetHunter.ID)) return 3;
        if (key.equals(CurtainAnemone.ID)) return 2;
        if (key.equals(PrimordialVine.ID)) return 5;
        if (key.equals(HollowVine.ID)) return 2;
        if (key.equals(SpearBeast.ID)) return 3;
        if (key.equals(GiantCentipede.ID)) return 3;
        if (key.equals(AzureRunner.ID)) return 2;
        if (key.equals(BurrowTrap.ID)) return 2;
        if (key.equals(Ironwing.ID)) return 3;
        if (key.equals(PairedArm.ID)) return 4;
        if (key.equals(LivingVine.ID)) return 4;
        if (key.equals(LureInsect.ID)) return 2;
        if (key.equals(PulseBeast.ID)) return 3;
        if (key.equals(HandInsect.ID)) return 3;
        if (key.equals(FlutebeakCrane.ID)) return 3;
        if (key.equals(PorcelainFurBeast.ID)) return 4;
        if (key.equals(SilkSpider.ID)) return 3;
        if (key.equals(WoodlandPlatedBeast.ID)) return 3;
        if (key.equals(AstralEyestalk.ID)) return 3;
        if (key.equals(Darkeye.ID)) return 4;
        if (key.equals(FootmawDrake.ID)) return 7;
        if (key.equals(FruitMimicBug.ID)) return 6;
        if (key.equals("cloud_bloom_flower")) return 3;
        if (key.equals(VaporTree.FRUIT)) return 5;
        if (key.equals(Highforest.ID)) return 2;
        if (key.equals(NeuralTree.ID)) return 3;
        if (key.equals(StasisTree.ID)) return 4;
        if (key.equals(SpireSkein.ID)) return 3;
        if (key.equals(SeafloorVelvet.ID)) return 4;
        if (key.equals(Bubblecap.ID)) return 4;
        if (key.equals(Vinefruit.ID)) return 5;
        if (key.equals(MistjawDrake.ID)) return 2;
        if (key.equals(PrismDancer.ID)) return 3;
        if (key.equals(WhiskerDrake.ID)) return 3;
        if (key.equals(RoamingReef.ID)) return 4;
        if (key.equals("sigh_whale")) return 2;
        if (key.equals(SwellbackWhale.ID)) return 3;
        if (key.equals(RosebandKit.ID)) return 3;
        if (key.equals(Sluicefish.ID)) return 3;
        if (key.equals(LibrarySpirit.ID)) return 3;
        if (key.equals(IceLittoralGel.ID)) return 2;
        if (key.equals(HoverSeed.ID)) return 3;
        if (key.equals(DullSedge.ID)) return 2;
        if (key.equals(StasisDecomposer.ID)) return 3;
        if (key.equals(QuasarGel.ID)) return 3;
        if (key.equals(Vinefolk.ID)) return 5;
        if (key.equals(Yixing.ID)) return 5;
        if (key.equals(RefugeLink.ID)) return 5;
        if (key.equals(CloudFolk.ID)) return 5;
        if (key.equals(HorizonFolk.ID)) return 3;
        if (key.equals(Endseer.ID)) return 5;
        if (key.equals(OceanStarFolk.ID)) return 6;
        if (key.equals(StarEnvoy.ID)) return 4;
        if (key.equals(StarElf.ID)) return 4;
        if (key.equals(QuartzEdgeButterfly.ID)) return 3;
        if (key.equals(StarGatherer.ID)) return 3;
        if (key.equals(Inkshade.ID)) return 3;
        if (key.equals(OrondeVillager.ID)) return 3;
        if (key.equals(CranialDome.ID)) return 3;
        if (key.equals(Lingting.ID)) return 3;
        if (key.equals(TianyuanRecord.ID)) return 3;
        if (key.equals(SeaChaffBug.ID)) return 2;
        if (key.equals(StrataWingDrake.ID)) return 3;
        if (key.equals(MistwingLuan.ID)) return 3;
        if (key.equals(CanopyFanbackGiant.ID)) return 3;
        if (key.equals(SkyLightFilter.ID)) return 2;
        if (key.equals(PhantomPlumeQiyi.ID)) return 3;
        if (key.equals(AscendingCloud.ID)) return 3;
        if (key.equals(SilverCrystalVortex.ID)) return 4;
        if (key.equals(SkybridgeFlyer.WEAVER)) return 3;
        if (key.equals(SkybridgeFlyer.GLIDER)) return 3;
        if (key.equals(CryogenicBeast.ID)) return 3;
        if (key.equals(FlagSymbiont.ID)) return 3;
        if (key.equals(NightmareDrake.ID)) return 2;
        if (key.equals(EchoMote.ID)) return 2;
        if (key.equals(FractalDust.ID)) return 3;
        if (key.equals(MistFen.ID)) return 4;
        if (key.equals(Thunderwood.ID)) return 2;
        if (key.equals(GlimmerSheet.ID)) return 3;
        if (key.equals(Abyssfolk.ID)) return 3;
        if (key.equals(MillenniumBi.ID)) return 2;
        if (key.equals(Ringeye.ID)) return 3;
        if (key.equals(Moonclack.ID)) return 3;
        if (key.equals(MeltLink.ID)) return 3;
        if (key.equals(CrystalSoul.ID)) return 3;
        if (key.equals(StringFlash.ID)) return 5;
        if (key.equals("stonehide")) return 3;
        if (key.equals(Eraser.ID)) return 3;
        if (key.equals(LightExcavator.ID)) return 3;
        if (key.equals(ImitationVessel.ID)) return 3;
        if (key.equals(Sightwright.ID)) return 4;
        if (key.equals(Trifocal.ID)) return 6;
        if (key.equals(Ironspine.ID)) return 4;
        if (key.equals(IrisRecord.ID)) return 3;
        if (key.equals(RingworldOrb.ID)) return 4;
        if (key.equals(DriftLens.ID)) return 3;
        if (key.equals(WakeRecord.ID)) return 3;
        if (key.equals(BlackMountainFolk.ID)) return 5;
        if (key.equals(Youhai.ID)) return 3;
        if (key.equals(Eversleeper.ID)) return 4;
        if (key.equals(ColdflameMistbird.ID)) return 3;
        if (key.equals(PrimordialOrigin.ID)) return 3;
        if (key.equals(GildedCliffBird.ID)) return 2;
        if (key.equals(FoliageMimicInsect.ID)) return 2;
        if (key.equals(IrrigatorDrake.ID)) return 6;
        if (key.equals(GhostfireAnt.ID)) return 3;
        if (key.equals(RainbowDrake.ID)) return 3;
        if (key.equals("stripe")) return 4;
        if (key.equals(Clearspace.ID) || key.equals(DreamPollen.ID) || key.equals(SpireTree.ID)) return 5;
        if (key.equals(TridentCrab.ID)) return 1+SpecimenModels.PITS.length;
        return key.equals(TramVine.ID)?3:key.equals(LuminousColony.ID)?2:1;
    }

    int rareForm() { return form; }

    String formIcon(String key) {
        if (form==0) return null;
        return switch (key) {
            case Clearspace.ID -> form==4 ? "clearspace_juvenile_tree_specimen_folio" : null;
            case CurrentAnimal.TUBE -> "porous_tubeworm_field_notes";
            case RoamingReef.ID -> form==1 ? "roaming_reef_fresh_fragment_bed" : form==3 ? "settled_roaming_reef_field_note" : null;
            case FruitMimicBug.ID -> form==3 ? "fruit_mimic_larva_exhibit_folio" : form>=4 ? "fruit_mimic_yellow_melon_form_folio" : null;
            case "cloud_bloom_flower" -> switch (form) {
                case 1 -> "cloud_bloom_parasol_seed";
                default -> "cloud_bloom_shell_grains";
            };
            case "hollow_gourd" -> "hollow_gourd_landed_wingseed_observation";
            case Thunderwood.ID -> "thunderwood_mottled_standing_remains";
            case GlimmerSheet.ID -> form==1 ? "glimmer_sheet_folk_curled_single_form" : null;
            case OceanSquid.SHATTER_ID -> "shatterbone_squid_juvenile_study";
            case "aggregate_jellyfish" -> "aggregate_jellyfish_inner_polyps_exhibit";
            case SkyConeSnail.ID -> form==1 ? "sky_cone_snail_retracted_observer" : form>1 ? "sky_cone_snail_grounded_exhibit" : null;
            case RiffleGrappler.ID -> "riffle_grappler_bank_den";
            case GreyRingCrane.ID -> "grey_ring_crane_chick";
            case CavernMantisCrab.ID -> form==2 ? "cavern_mantis_crab_cave_juvenile" : form==1 ? "domestic_cavern_mantis_crab" : null;
            case Thornfruit.ID -> "floating_thornfruit_inflated";
            case "snow_crystal_rabbit" -> "snow_crystal_rabbit_den";
            case DreamPollen.ID -> form>=3 ? "dream_pollen_flag" : null;
            case Ironbark.ID -> "ironbark_resin_seal";
            case SeafloorVelvet.ID -> form==2?SeafloorVelvet.FOLIO:form==3?SeafloorVelvet.SECTION:null;
            case LuminousColony.ID -> "luminous_colony_fossil";
            case EchoBasinWhale.ID -> "echo_basin_whale_juvenile";
            case TridentCrab.ID -> "trident_crab_pits";
            default -> null;
        };
    }

    boolean change(String key,double x,double y) {
        int count=forms(key);
        if (count==1 || x<178 || x>=297 || y<59 || y>=74) return false;
        int next=Math.floorMod(form+(x<237?-1:1),count);
        reset();
        form=next;
        if (key.equals(TridentCrab.ID) && form>0) pitch=52;
        if (key.equals(DreamPollen.ID) && form>=3) pitch=-8;
        if (key.equals("snow_crystal_rabbit") && form>0) {
            yaw=180;
            pitch=24;
        }
        return true;
    }

    void reset() {
        echoStart=-1;
        plateKey=null;
        plateTexture=null;
        form=0;
        mob=null;
        yaw=35;
        pitch=15;
        manual=false;
        zoom=1;
    }

    void zoom(double delta) {
        zoom=(float)Math.clamp(zoom*Math.pow(1.18,delta),.4,3.);
    }

    void drag(double dx,double dy) {
        manual=true;
        yaw+=(float)dx*1.6f;
        pitch=Math.clamp(pitch+(float)dy,-70f,70f);
    }

    // 仅在打开天穹词条时查一次资源。缺图时正文仍可用全宽阅读。
    ResourceLocation skyPlate(String key) {
        if (!SKY_PLATES.contains(key)) return null;
        if (!key.equals(plateKey)) {
            plateKey=key;
            var id=ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/sky_plate/"+key+".png");
            plateTexture=Minecraft.getInstance().getResourceManager().getResource(id).isPresent()?id:null;
        }
        return plateTexture;
    }

    static void drawSkyPlate(GuiGraphics g,ResourceLocation texture) {
        // 完整保留 4:3 画幅，下缘避开侍卫副页的翻页栏。
        g.fill(178,67,296,156,0xff294757);
        g.blit(texture,179,68,116,87,0,0,320,240,320,240);
    }

    static void sky(GuiGraphics g,String key,int x,int y,int size) {
        boolean eye=key.equals("star_eye");
        if (key.equals("qingshang") || key.equals("sun") || Planets.isPlanet(key)) {
            g.blit(ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/"+key+".png"),x,y,size,size,0,0,16,16,16,16);
        } else if (eye && size>16) {
            g.blit(ResourceLocation.fromNamespaceAndPath("miststar","textures/environment/eye.png"),181,84,114,57,0,0,256,128,256,128);
        } else if (eye || key.equals("planet")) {
            String path=eye ? "item/star_eye" : "gui/planet";
            g.blit(ResourceLocation.fromNamespaceAndPath("miststar","textures/"+path+".png"),x,y,size,size,0,0,16,16,16,16);
        } else {
            var id=ResourceLocation.fromNamespaceAndPath("miststar","textures/environment/"+key+".png");
            int pad=size<=16 ? 3 : 0;
            g.blit(id,x+pad,y+pad,size-pad*2,size-pad*2,10,10,12,12,128,128);
        }
    }

    void draw(GuiGraphics g,String key,int left,int top) {
        var mc=Minecraft.getInstance();
        float time=mc.level.getGameTime()%3600+mc.getTimer().getGameTimeDeltaPartialTick(false);
        if (SentinelEcho.PAGE.equals(key)) {
            long tick=mc.level.getGameTime();
            if (echoStart<0 || tick<echoStart) echoStart=tick;
            float age=(tick-echoStart)%144+mc.getTimer().getGameTimeDeltaPartialTick(false);
            if (!manual) {
                pitch=15;
                yaw=23+7*(float)Math.sin(age*Math.PI/72);
            }
            SentinelEcho.draw(g,left,top,zoom,pitch,yaw,age);
            return;
        }
        if (key.equals("hollow_gourd") && form==1 && !manual) pitch=43;
        if (key.equals(Geocarp.ID) && form!=0 && !manual) pitch=46;
        if (key.equals(SnowMembrane.ID) && !manual) pitch=form==0?28:14;
        if (key.equals(ThawTree.ID) && form>0 && !manual) pitch=8;
        if (key.equals(CoastalFlora.FELT) && !manual) pitch=34;
        if (key.equals(DuskCarpet.ID) && !manual) pitch=38;
        if (key.equals(DishBloom.ID) && !manual) pitch=form==2?36:26;
        if (key.equals(WatermoonMat.ID) && !manual) pitch=38;
        if (key.equals(SiphonAlgae.ID) && !manual) pitch=47;
        if (key.equals(BoatLotus.ID) && !manual) pitch=-36;
        if (key.equals(SeafloorVelvet.ID) && !manual) pitch=form<2?54:28;
        if (!manual && key.equals("cloud_bloom_flower")) pitch=form==2?35:18;
        if (!manual && key.equals(VaporTree.FRUIT)) pitch=form==4?34:22;
        if (key.equals(Highforest.ID) && !manual) pitch=22;
        if (key.equals(NeuralTree.ID) && !manual) pitch=14;
        if (key.equals(Starplate.ID) && !manual) pitch=52;
        float angle=manual ? yaw : yaw+time*.4f;
        if (key.equals(DreamPollen.ID) && form>=3 && !manual) {
            yaw=(form==4?90:0)+26*(float)Math.sin(time*Math.PI/180);
            angle=yaw;
        }
        if (form>0 && key.equals(Ironbark.ID) && !manual) {
            yaw=25*(float)Math.sin(time*Math.PI/180);
            angle=yaw;
        }
        if (form>0 && key.equals("snow_crystal_rabbit") && !manual) {
            yaw=180+24*(float)Math.sin(time*Math.PI/180);
            angle=yaw;
        }
        // 土层标本只有单面剖开，自动展示在剖面两侧摆动，手动拖动仍可翻看背面
        if (InvertedRoot.ID.equals(key) && !manual) {
            yaw=22f*(float)Math.sin(time*Math.PI/180);
            angle=yaw;
        }
        g.fill(178,59,297,167,0xff081923);
        g.hLine(186,288,153,0xff194456);
        g.enableScissor(left+178,top+59,left+297,top+167);
        var roles=NPC_FORMS.get(key);
        if (roles!=null) {
            drawNpc(g,roles.get(form),time,roles.size()>1);
        } else if (form==1 && key.equals("mudstripe_fish")) {
            if (!manual) {
                pitch=8;
                yaw=angle=13*(float)Math.sin(time*.038);
            }
            var pose=g.pose();
            pose.pushPose();
            pose.translate(237,117,70);
            float scale=126*zoom;
            pose.scale(scale,-scale,scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(0,-.25,0);
            MudstripeRoeRenderer.strands(pose,g.bufferSource(),15728880,time%110);
            g.flush();
            pose.popPose();
        } else if (key.equals("planet") || Survey.SKY.contains(key)) {
            g.pose().pushPose();
            g.pose().translate(237,113,0);
            g.pose().scale(zoom,zoom,1);
            g.pose().translate(-237,-113,0);
            sky(g,key,189,64,96);
            g.pose().popPose();
        } else if (key.equals(OceanSquid.SHATTER_ID) || key.equals("aggregate_jellyfish") || key.equals(SkyConeSnail.ID) || key.equals(RiffleGrappler.ID) || key.equals(Trileaf.ID) || key.equals(CavernMantisCrab.ID) || key.equals(MistjawDrake.ID) || key.equals(GhostfireAnt.ID) || key.equals(SiltMimic.ID) || key.equals(SeaWhorlSwarm.ID) || key.equals(RainbowDrake.ID) || key.equals(PrismaticReefShark.ID) || key.equals(FruitMimicBug.ID) || key.equals(SpearBeast.ID) || key.equals(GreyRingCrane.ID) || key.equals(GreenBeacon.ID) || key.equals(VineAnemone.ID) || key.equals(Knotfish.ID) || key.equals(CascadeBarMouth.ID) || key.equals(MarineFurball.ID) || key.equals(PrismDancer.ID) || key.equals(WhiskerDrake.ID) || key.equals("sigh_whale") || key.equals(SwellbackWhale.ID) || key.equals(RosebandKit.ID) || key.equals(StrataWingDrake.ID) || key.equals(MistwingLuan.ID) || key.equals(CanopyFanbackGiant.ID) || key.equals(SkyLightFilter.ID) || key.equals(PhantomPlumeQiyi.ID) || key.equals(AscendingCloud.ID) || key.equals(SilverCrystalVortex.ID) || key.equals(SkybridgeFlyer.WEAVER) || key.equals(SkybridgeFlyer.GLIDER) || key.equals(CryogenicBeast.ID) || key.equals(FlagSymbiont.ID) || key.equals(NightmareDrake.ID) || key.equals(EchoMote.ID) || key.equals(FractalDust.ID) || key.equals(MistFen.ID) || key.equals(GlimmerSheet.ID) || key.equals(Abyssfolk.ID) || key.equals(MillenniumBi.ID) || key.equals(Ringeye.ID) || key.equals(Moonclack.ID) || key.equals(MeltLink.ID) || key.equals(CrystalSoul.ID) || key.equals(StringFlash.ID) || key.equals("stonehide") || key.equals(Eraser.ID) || key.equals(LightExcavator.ID) || key.equals(ImitationVessel.ID) || key.equals(Sightwright.ID) || key.equals(Trifocal.ID) || key.equals(Ironspine.ID) || key.equals(IrisRecord.ID) || key.equals(RingworldOrb.ID) || key.equals(DriftLens.ID) || key.equals(WakeRecord.ID) || key.equals(BlackMountainFolk.ID) || key.equals(Youhai.ID) || key.equals(Eversleeper.ID) || key.equals(ColdflameMistbird.ID) || key.equals(PrimordialOrigin.ID) || key.equals(GildedCliffBird.ID) || key.equals(FoliageMimicInsect.ID) || key.equals(IrrigatorDrake.ID) || key.equals(EchoBasinWhale.ID) || key.equals(GiantCentipede.ID) || key.equals(AzureRunner.ID) || key.equals(BurrowTrap.ID) || key.equals(OriginSpore.ID) || key.equals(Whisperer.ID) || key.equals(MercuryWing.ID) || key.equals(AuroraDrifter.ID) || key.equals(Ridgeback.ID) || key.equals(Noctiluca.ID) || key.equals(SeaGlowSwarm.ID) || key.equals(Ironwing.ID) || key.equals(SeaCrow.ID) || key.equals(PairedArm.ID) || key.equals(SeaJetHunter.ID) || key.equals(LivingVine.ID) || key.equals(LureInsect.ID) || key.equals(PulseBeast.ID) || key.equals(HandInsect.ID) || key.equals(FlutebeakCrane.ID) || key.equals(PorcelainFurBeast.ID) || key.equals(SilkSpider.ID) || key.equals(HaloDrift.ID) || key.equals(ShimmerMoteColony.ID) || key.equals(WoodlandPlatedBeast.ID) || key.equals(AstralEyestalk.ID) || key.equals(Darkeye.ID) || key.equals(FootmawDrake.ID) || key.equals(Sluicefish.ID) || key.equals(LibrarySpirit.ID) || key.equals(IceLittoralGel.ID) || key.equals(HoverSeed.ID) || key.equals(StasisDecomposer.ID) || key.equals(QuasarGel.ID) || key.equals(Vinefolk.ID) || key.equals(Yixing.ID) || key.equals(RefugeLink.ID) || key.equals(CloudFolk.ID) || key.equals(HorizonFolk.ID) || key.equals(Endseer.ID) || key.equals(OceanStarFolk.ID) || key.equals(StarEnvoy.ID) || key.equals(StarElf.ID) || key.equals(QuartzEdgeButterfly.ID) || key.equals(StarGatherer.ID) || key.equals(Inkshade.ID) || key.equals(OrondeVillager.ID) || key.equals(CranialDome.ID) || key.equals(Lingting.ID) || key.equals(TianyuanRecord.ID) || key.equals(SeaChaffBug.ID) || key.equals(RoamingReef.ID) || key.equals("rare_furball") || key.equals(CurrentAnimal.TUBE) || form==0 && (Wildlife.SPECIES.containsKey(key) || key.equals("fish") || key.equals("furball"))) {
            if (mob==null) {
                var type=switch(key) {
                    case "fish" -> Miststar.FISH.get();
                    case "furball","rare_furball" -> Miststar.FURBALL.get();
                    default -> Wildlife.SPECIES.get(key).get();
                };
                mob=type.create(mc.level);
                if (mob instanceof RoamingReef colony && form>0){
                    colony.cyclePreview(form);
                    if(!manual)pitch=-24;
                }
                if (mob instanceof SighWhale mother && form==1) { mother.showFamily(true); if (!manual) pitch=-24; }
                if (mob instanceof SwellbackWhale whale) { whale.preview(form); if (!manual) pitch=-23; }
                if (mob instanceof EchoBasinWhale whale && form==1) whale.setGrowth(72000);
                if (mob instanceof FruitMimicBug bug && form>0) bug.previewMimic(form);
                if (mob instanceof MarineFurball marine) marine.preview(form);
                if (mob instanceof MistjawDrake drake) {
                    drake.preview(form);
                    if (!manual) pitch=-14;
                }
                if (mob instanceof GhostfireAnt ant) {
                    ant.preview(form);
                    if (!manual) pitch=-32;
                }
                if (mob instanceof RainbowDrake drake) {
                    drake.preview(form);
                    if (!manual) pitch=-12;
                }
                if (mob instanceof Ridgeback fish && form==1) fish.ageFish(24000);
                if (mob instanceof Sluicefish fish) {fish.preview(form);if (!manual) pitch=-16;}
                if (mob instanceof LibrarySpirit light) {light.preview(form);if (!manual) pitch=form==2?24:-23;}
                if (mob instanceof IceLittoralGel gel) {gel.preview(form);if (!manual) pitch=form==1?-12:-26;}
                if (mob instanceof HoverSeed sprout) {sprout.preview(form);if (!manual) pitch=form==2?-52:form==1?-37:-16;}
                if (mob instanceof StasisDecomposer colony) {colony.preview(form);if (!manual) pitch=form==2?-23:-12;}
                if (mob instanceof QuasarGel visitor) {visitor.preview(form);if (!manual) pitch=-12;}
                if (mob instanceof Vinefolk visitor) {visitor.preview(form);if (!manual) pitch=form==2?-32:-13;}
                if (mob instanceof Yixing visitor) {visitor.preview(form);if (!manual) pitch=-8;}
                if (mob instanceof RefugeLink visitor) {visitor.preview(form);if (!manual) pitch=-3;}
                if (mob instanceof CloudFolk visitor) {visitor.preview(form);if (!manual) pitch=-15;}
                if (mob instanceof HorizonFolk visitor) {visitor.preview(form);if (!manual) pitch=-15;}
                if (mob instanceof Endseer visitor) {visitor.preview(form);if (!manual) pitch=form==3?2:-9;}
                if (mob instanceof OceanStarFolk visitor) {visitor.preview(form);if (!manual) pitch=form==2?-4:-10;}
                if (mob instanceof StarEnvoy visitor) {visitor.preview(form);if (!manual) pitch=form==3?-22:-13;}
                if (mob instanceof StarElf visitor) {visitor.preview(form);if (!manual) pitch=form==1?-13:-8;}
                if (mob instanceof QuartzEdgeButterfly butterfly) {butterfly.preview(form);if (!manual) pitch=form==1?26:-24;}
                if (mob instanceof StarGatherer sender) { sender.preview(form); if (!manual) pitch=-11; }
                if (mob instanceof Inkshade guest) { guest.preview(form); if (!manual) pitch=-11; }
                if (mob instanceof OrondeVillager guest) { guest.preview(form); if (!manual) pitch=-11; }
                if (mob instanceof CranialDome guest) { guest.preview(form); if (!manual) pitch=-8; }
                if (mob instanceof Lingting guest) { guest.preview(form); if (!manual) pitch=-8; }
                if (mob instanceof TianyuanRecord guest) { guest.preview(form); if (!manual) pitch=-8; }
                if (mob instanceof SeaChaffBug bug) {bug.preview(form);if (!manual) pitch=form==0?-22:-33;}
                if (mob instanceof Knotfish knot) knot.preview(form);
                if (mob instanceof PrismDancer dancer) { dancer.preview(form); if (!manual) pitch=-31; }
                if (mob instanceof WhiskerDrake beast) { beast.preview(form); if (!manual) pitch=-18; }
                if (mob instanceof RosebandKit beast) { beast.preview(form); if (!manual) pitch=-12; }
                if (mob instanceof StrataWingDrake drake) { drake.preview(form); if (!manual) pitch=-23; }
                if (mob instanceof MistwingLuan luan) { luan.preview(form); if (!manual) pitch=-23; }
                if (mob instanceof CanopyFanbackGiant drake) { drake.preview(form); if (!manual) pitch=form==0?-8:-18; }
                if (mob instanceof SkyLightFilter drake) { drake.preview(form); if (!manual) pitch=-19; }
                if (mob instanceof PhantomPlumeQiyi plumes) { plumes.preview(form); if (!manual) pitch=form==2?0:-13; }
                if (mob instanceof AscendingCloud drake) { drake.preview(form); if (!manual) pitch=form==2?-20:-30; }
                if (mob instanceof SilverCrystalVortex vortex) { vortex.preview(form); if (!manual) pitch=form==3?-7:-15; }
                if (mob instanceof SkybridgeFlyer flyer) { flyer.preview(form); if (!manual) pitch=form==0?-26:-51; }
                if (mob instanceof CryogenicBeast host) { host.preview(form); if (!manual) pitch=form==0?-22:form==1?-5:-38; }
                if (mob instanceof FlagSymbiont sym) { sym.preview(form); if (!manual) pitch=-22; }
                if (mob instanceof NightmareDrake drake) { drake.preview(form); if (!manual) pitch=form==0?-28:-8; }
                if (mob instanceof EchoMote mote) { mote.preview(form); if (!manual) pitch=form==0?-24:-18; }
                if (mob instanceof FractalDust dust) { dust.preview(form); if (!manual) pitch=-16; }
                if (mob instanceof MistFen fen) { fen.preview(form); if (!manual) pitch=form==3?-27:-7; }
                if (mob instanceof GlimmerSheet sheet) { sheet.preview(form); if (!manual) pitch=form==1?-22:-7; }
                if (mob instanceof Abyssfolk guest) { guest.preview(form); if (!manual) pitch=-16; }
                if (mob instanceof MillenniumBi bi) { bi.preview(form); if (!manual) pitch=form==0?-23:-9; }
                if (mob instanceof Ringeye guest) { guest.preview(form); if (!manual) pitch=-10; }
                if (mob instanceof Moonclack guest) { guest.preview(form); if (!manual) pitch=form==0?-49:-20; }
                if (mob instanceof MeltLink guest) { guest.preview(form); if (!manual) pitch=-9; }
                if (mob instanceof CrystalSoul link) { link.preview(form); if (!manual) pitch=form==0?-24:-9; }
                if (mob instanceof StringFlash tube) { tube.preview(form); if (!manual) pitch=form==4?-34:-19; }
                if (mob instanceof Eraser unit) { unit.preview(form); if (!manual) pitch=form==0?-14:-5; }
                if (mob instanceof LightExcavator guest) { guest.preview(form); if (!manual) pitch=-9; }
                if (mob instanceof ImitationVessel unit) { unit.preview(form); if (!manual) pitch=form==0?-8:-2; }
                if (mob instanceof Sightwright guest) { guest.preview(form); if (!manual) pitch=-10; }
                if (mob instanceof Trifocal unit) { unit.preview(form); if (!manual) pitch=form==0?-7:-1; }
                if (mob instanceof Ironspine guest) { guest.preview(form); if (!manual) pitch=-9; }
                if (mob instanceof IrisRecord guest) { guest.preview(form); if (!manual) pitch=-10; }
                if (mob instanceof RingworldOrb unit) { unit.preview(form); if (!manual) pitch=form==0?-5:-1; }
                if (mob instanceof DriftLens guest) { guest.preview(form); if (!manual) pitch=-9; }
                if (mob instanceof WakeRecord guest) { guest.preview(form); if (!manual) pitch=form==2?-28:-13; }
                if (mob instanceof OceanSquid squid && !squid.lantern()) {squid.preview(form); if(!manual)pitch=-14;}
                if (mob instanceof AggregateJelly jelly && form==1) {jelly.inspect();if(!manual)pitch=-15;}
                if (mob instanceof SkyConeSnail snail) {snail.preview(form);if(!manual)pitch=form==1?31:-11;}
                if (mob instanceof BlackMountainFolk guest) { guest.preview(form); if (!manual) pitch=-9; }
                if (mob instanceof Youhai guest) { guest.preview(form); if (!manual) pitch=-10; }
                if (mob instanceof Eversleeper unit) { unit.preview(form); if (!manual) pitch=form==2?-32:-7; }
                if (mob instanceof ColdflameMistbird bird) { bird.preview(form); if (!manual) pitch=form==1?-36:-15; }
                if (mob instanceof PrimordialOrigin guest) { guest.preview(form); if (!manual) pitch=form==2?-30:-18; }
                if (mob instanceof GildedCliffBird golden) {golden.preview(form);if (!manual) pitch=-18;}
                if (mob instanceof FoliageMimicInsect leaf) {leaf.preview(form);if (!manual) pitch=-40;}
                if (mob instanceof IrrigatorDrake drake) {
                    drake.preview(form);
                    if (!manual) pitch=-16;
                }
                if (mob instanceof RiffleGrappler grappler && form==1) {grappler.study();if(!manual)pitch=-9;}
                if (mob instanceof CascadeBarMouth maw) maw.preview(form);
                if (mob instanceof PrismaticReefShark shark) shark.preview(form);
                if (mob instanceof GreyRingCrane crane && form==1) { crane.setBaby(true); if (!manual) pitch=-17; }
                if (mob instanceof GreenBeacon beacon) beacon.preview(form);
                if (mob instanceof Noctiluca noctiluca) noctiluca.preview(form);
                if (mob instanceof HaloDrift halo) {halo.preview(form);if (!manual) pitch=form==2?-25:-12;}
                if (mob instanceof ShimmerMoteColony motes) {motes.preview(form);if (!manual) pitch=form==0?-31:-12;}
                if (mob instanceof SeaGlowSwarm swarm) swarm.preview(form);
                if (mob instanceof SeaCrow crow) crow.preview(form);
                if (mob instanceof SeaJetHunter hunter) hunter.preview(form);
                if (mob instanceof VineAnemone vineAnemone) vineAnemone.preview(form);
                if (mob instanceof SiltMimic mimic) mimic.preview(form);
                if (mob instanceof CavernMantisCrab crab && form==2) { crab.juvenile(24000); if(!manual) pitch=-18; }
                if (mob instanceof CavernMantisCrab crab && form==1) crab.domesticForm();
                if (mob instanceof SeaWhorlSwarm whorl) whorl.preview(form);
                if (mob instanceof SpearBeast drake) {
                    drake.preview(form);
                    if (!manual) pitch=-14;
                }
                if (mob instanceof GiantCentipede drake) {
                    drake.preview(form);
                    if (!manual) pitch=-14;
                }
                if (mob instanceof AzureRunner drake) {
                    drake.preview(form);
                    if (!manual) pitch=-14;
                }
                if (mob instanceof BurrowTrap drake) {
                    drake.preview(form);
                    if (!manual) pitch=-48;
                }
                if (mob instanceof Ironwing drake) {
                    drake.preview(form);
                    if (!manual) pitch=-18;
                }
                if (mob instanceof PairedArm drake) {
                    drake.preview(form);
                    if (!manual) pitch=-9;
                }
                if (mob instanceof LivingVine vine) {
                    vine.preview(form);
                    if (!manual) pitch=form<2?-33:form==2?-58:-12;
                }
                if (mob instanceof LureInsect beetle) {
                    beetle.preview(form);
                    if (!manual) pitch=-19;
                }
                if (mob instanceof PulseBeast beast) {beast.preview(form);if (!manual) pitch=-16;}
                if (mob instanceof HandInsect beetle) {
                    beetle.preview(form);
                    if (!manual) pitch=form==1?-12:-57;
                }
                if (mob instanceof FlutebeakCrane beast) {beast.preview(form);if (!manual) pitch=form==2?-36:-9;}
                if (mob instanceof PorcelainFurBeast beast) {beast.preview(form);if (!manual) pitch=-18;}
                if (mob instanceof SilkSpider spider) {spider.preview(form);if (!manual) pitch=-26;}
                if (mob instanceof WoodlandPlatedBeast beast) {beast.preview(form);if (!manual) pitch=-15;}
                if (mob instanceof AstralEyestalk beast) {beast.preview(form);if (!manual) pitch=form==2?-52:-16;}
                if (mob instanceof Darkeye runner) {runner.preview(form);if (!manual) pitch=-13;}
                if (mob instanceof FootmawDrake beast) {beast.preview(form);if (!manual) pitch=form==3?14:form==5?-38:-12;}
                if (mob instanceof MercuryWing wing) {wing.preview(form);if (!manual) pitch=form==1?-18:-46;}
                if (mob instanceof OriginSpore cloud) {cloud.preview(form);if (!manual) pitch=form==1?-12:-20;}
                if (mob instanceof Whisperer guest) {guest.preview(form);if (!manual) pitch=-16;}
                if (mob instanceof AuroraDrifter drifter) drifter.preview(form);
                if (mob instanceof Furball ball && key.equals("rare_furball"))
                    ball.applyTraits(form!=0,form!=1);
                if (AmbushAnimal.NEEDLE.equals(key) && !manual) pitch=-48;
                if (mob instanceof CurrentAnimal tube && tube.tube()){
                    tube.fullSize(form==1);
                    if(!manual)pitch=-31;
                }
                if (CurrentAnimal.SPIN.equals(key) && !manual) pitch=-46;
                if (MirrorSnake.ID.equals(key) && !manual) pitch=-55;
                if (SaltGrinder.ID.equals(key) && !manual) pitch=-42;
                if (GlowEyeVulture.ID.equals(key) && !manual) pitch=-27;
                if (TendrilButterfly.ID.equals(key) && !manual) pitch=-58;
                if (EclipseBee.ID.equals(key) && !manual) pitch=-25;
                if (PlainsHunter.ID.equals(key) && !manual) pitch=-21;
                if (IceBurrower.ID.equals(key) && !manual) pitch=-21;
                if (Frostblood.ID.equals(key) && !manual) pitch=-43;
                if (FrostShade.ID.equals(key) && !manual) pitch=-10;
                if (Whiplash.ID.equals(key) && !manual) pitch=-23;
                if (SkyReaper.ID.equals(key) && !manual) pitch=-26;
                if (StormBell.ID.equals(key) && !manual) pitch=-8;
                if (AncientDrillCrab.ID.equals(key) && !manual) pitch=-28;
                if (SpringDrake.ID.equals(key) && !manual) pitch=-28;
                if (MarineFurball.ID.equals(key) && !manual) pitch=-12;
                if (GreenBeacon.ID.equals(key) && !manual) pitch=form==1?-18:-43;
                if (Noctiluca.ID.equals(key) && !manual) pitch=form==1?-20:-43;
                if (Baitfish.ID.equals(key) && !manual) pitch=-12;
                if (AlgaRaft.ID.equals(key) && !manual) pitch=-46;
                if (CascadeBarMouth.ID.equals(key) && !manual) pitch=-16;
                if (PrismaticReefShark.ID.equals(key) && !manual) pitch=-18;
                if (VineAnemone.ID.equals(key) && !manual) pitch=-28;
                if (SeaGlowSwarm.ID.equals(key) && !manual) pitch=form==0?-32:-15;
                if (SeaCrow.ID.equals(key) && !manual) pitch=-16;
                if (SeaJetHunter.ID.equals(key) && !manual) pitch=-16;
                if (SiltMimic.ID.equals(key) && !manual) pitch=-14;
                if (SeaWhorlSwarm.ID.equals(key) && !manual) pitch=form==1?-55:-19;
                if (Bladefin.ID.equals(key) && !manual) pitch=-28;
                if (RockbedAnimal.DISC.equals(key) && !manual) pitch=-37;
                if (SeaDisc.ID.equals(key) && !manual) pitch=-54;
                if (SandFilter.ID.equals(key) && !manual) pitch=-49;
                if (Timewheel.ID.equals(key) && !manual) pitch=-56;
            }
            // 仅推进模型动画时钟，预览实例不进入任何世界实体列表
            if (mob instanceof Trileaf plant) plant.preview(form);
            if (mob instanceof Wildlife.Stonehide boar) boar.previewMolt(form,(int)time);
            mob.tickCount=(int)time;
            mob.setYRot(0);
            mob.yBodyRot=mob.yBodyRotO=mob.yHeadRot=mob.yHeadRotO=0;
            float size=switch(key) {
                case "abyssal_lantern_squid" -> 76f;
                case "shadow_fox" -> 68f;
                case "pinnacle_bird" -> 12f/PinnacleBird.SIZE;
                case "boat_lotus" -> 42f;
                case "wandering_prism_wisp" -> 39f;
                case SkyConeSnail.ID -> form==1?66f:form>=2?40f:44f;
                case "chaka_creature" -> 82f;
                case MercuryWing.ID -> form==1?375f:form==2?248f:300f;
                case OriginSpore.ID -> form==1?107f:120f;
                case Whisperer.ID -> 93f;
                case AuroraDrifter.ID -> form==2?15f:22f;
                // 巨型按实装比例生成，再缩小取景以留出旋转空间
                case "rare_furball" -> form==0?94f:23f;
                case OceanStock.LIZARD -> 47f;
                case OceanStock.BEAST -> 40f;
                case "shifting_hound","hakun_sky_drifter" -> 28f;
                case "celestial_demon","iceberg_turtle" -> 32f;
                case "stellar_migrant_avian" -> 7f;
                case "flowing_crystal" -> 75f;
                case "geothermal_drake" -> 15f;
                case "aurora_fish" -> 86f;
                case SpearBeast.ID -> 64f;
                case GiantCentipede.ID -> form==1?29f:24f;
                case AzureRunner.ID -> form==1?270f:175f;
                case BurrowTrap.ID -> form==1?104f:144f;
                case Ironwing.ID -> form==1?22f:31f;
                case PairedArm.ID -> 75f;
                case LivingVine.ID -> 77f;
                case LureInsect.ID -> 40f;
                case HandInsect.ID -> 196f;
                case TripodMantid.ID -> 36f;
                case Ridgeback.ID -> form==1?168f:51f;
                case AlgaRaft.ID -> 48f;
                case MistjawDrake.ID -> 33f;
                case PlainsHunter.ID -> 18f;
                case IceBurrower.ID -> 138f;
                case Frostblood.ID -> 124f;
                case SnowPuff.ID -> 99f;
                case FrostShade.ID -> 48f;
                case Whiplash.ID -> 57f;
                case SkyReaper.ID -> 330f;
                case StormBell.ID -> 3.86f;
                case Bladefin.ID -> 5.6f;
                case SeaDisc.ID -> 5.45f;
                case SandFilter.ID -> 39f;
                case DrapeWorm.ID -> 84f;
                case DuskFirefly.ID -> 155f;
                case NeedleParasite.ID -> 141f;
                case Branchstreamer.ID -> 92f;
                case ParachuteAnt.ID -> 196f;
                case MirageBeast.ID -> 535f;
                case LivingSpire.ID -> 64f;
                case HookedVine.ID -> 122f;
                case MirrorSnake.ID -> 31f;
                case SaltGrinder.ID -> 1540f;
                case GlowEyeVulture.ID -> 155f;
                case EclipseBee.ID -> 3220f;
                case EclipseColony.ID -> 1.46f;
                case TendrilButterfly.ID -> 54f;
                case BounceMimic.ID -> 87f;
                case GhostfireAnt.ID -> form==2?950f:535f;
                case RainbowDrake.ID -> 11.5f;
                case EmberMouse.ID -> 164f;
                case Silkfoot.ID -> 535f;
                case AmbushAnimal.GEL -> 28f;
                case AmbushAnimal.NEEDLE -> 685f;
                case CurrentAnimal.TUBE -> form==1?2.8f:10.6f;
                case CurrentAnimal.SPIN -> 83f;
                case RadiantScorpion.ID -> 105f;
                case Timewheel.ID -> 138f;
                case AbyssFish.TUBE -> 78f;
                case AbyssFish.EEL -> 46f;
                case RockbedAnimal.WORM -> 372f;
                case RockbedAnimal.DISC -> 410f;
                case TridentCrab.ID -> 245f;
                case "aggregate_jellyfish" -> form==0?23f:92f;
                case RockLizard.ID -> 385f;
                case IrrigatorDrake.ID -> form>=3?235f:99f;
                case BlueSpineDrake.ID -> 26f;
                case BonecrackerBird.ID -> 71f;
                case Conetooth.ID -> 10f;
                case CannonLobeFish.ID -> 175f;
                case SpiralHornDrake.ID -> 17f;
                case RiffleGrappler.ID -> form==1?82f:350f;
                case GreenVineSnake.ID -> 92f;
                case ThermocolorFish.ID -> 94f;
                case LuminousThreadworm.ID -> 725f;
                case FruitMimicBug.ID -> form==0?74f:form<3?216f:form==3?214f:218f;
                case CrookedTubeGnat.ID -> 400f;
                case GlowdanceInsect.ID -> 228f;
                case ShoalSandfish.ID -> 480f;
                case FishingBeast.ID -> 30f;
                case TwinSawSerpent.ID -> 64f;
                case SeaGlowSwarm.ID -> 30f;
                case SeaCrow.ID -> 103f;
                case SeaJetHunter.ID -> 38f;
                case PelagicWindDancer.ID -> 71f;
                case RockplateGiantDrake.ID -> 5.6f;
                case HongTurtle.ID -> 48f;
                case Drumwing.ID -> 148f;
                case Dragonbird.ID -> 21f;
                case LongneckRaptor.ID -> 45f;
                case GildedCliffBird.ID -> form==0?42f:65f;
                case FoliageMimicInsect.ID -> 126f;
                case LivingFlyingDisc.ID -> 112f;
                case PrismDancer.ID -> form==0?86f:39f;
                case WheelfaceBeast.ID -> 17.5f;
                case WhiskerDrake.ID -> 15.5f;
                case RosebandKit.ID -> 122f;
                case StrataWingDrake.ID -> 90f;
                case PulseBeast.ID -> 58f;
                case MistwingLuan.ID -> 64f;
                case FlutebeakCrane.ID -> form==2?34f:54f;
                case CanopyFanbackGiant.ID -> form==0?1.55f:form==1?12.5f:5.2f;
                case PorcelainFurBeast.ID -> 15.5f;
                case SilkSpider.ID -> 240f;
                case HaloDrift.ID -> form==1?112f:form==2?134f:226f;
                case ShimmerMoteColony.ID -> form==0?185f:146f;
                case SkyLightFilter.ID -> 32f;
                case WoodlandPlatedBeast.ID -> 18f;
                case AstralEyestalk.ID -> 78f;
                case Darkeye.ID -> 115f;
                case PhantomPlumeQiyi.ID -> form==2?25f:35f;
                case FootmawDrake.ID -> 17f;
                case AscendingCloud.ID -> 12.5f;
                case SilverCrystalVortex.ID -> form==0?129f:112f;
                case SkybridgeFlyer.WEAVER -> form==0?32f:16f;
                case SkybridgeFlyer.GLIDER -> 33f;
                case CryogenicBeast.ID -> 11.5f;
                case FlagSymbiont.ID -> 77f;
                case NightmareDrake.ID -> form==0?3.2f:3.6f;
                case EchoMote.ID -> form==0?171f:168f;
                case FractalDust.ID -> 32f;
                case MistFen.ID -> form==3?75f:form==1?42f:31f;
                case GlimmerSheet.ID -> form==1?48f:45f;
                case Abyssfolk.ID -> 50f;
                case MillenniumBi.ID -> form==0?7.4f:7.0f;
                case Ringeye.ID -> 29f;
                case Moonclack.ID -> form==0?41f:224f;
                case MeltLink.ID -> form==2?6.2f:4.1f;
                case CrystalSoul.ID -> form==0?94f:89f;
                case StringFlash.ID -> form==4?110f:62f;
                case Eraser.ID -> 38f;
                case LightExcavator.ID -> form==1?12f:14.3f;
                case ImitationVessel.ID -> 35.5f;
                case Sightwright.ID -> 35f;
                case Trifocal.ID -> 32f;
                case Ironspine.ID -> 22f;
                case IrisRecord.ID -> 32f;
                case RingworldOrb.ID -> 34f;
                case DriftLens.ID -> 34f;
                case WakeRecord.ID -> 36f;
                case BlackMountainFolk.ID -> 22f;
                case Youhai.ID -> 32f;
                case Eversleeper.ID -> form==0?6.3f:12.4f;
                case ColdflameMistbird.ID -> 96f;
                case PrimordialOrigin.ID -> 31f;
                case DarkLantern.ID -> 46f;
                case GoldscaleButterfly.ID -> 89f;
                case PrismBeetle.ID -> 428f;
                case MottledPlainVulture.ID -> 54f;
                case LacquerBorer.ID -> 332f;
                case BorderlandWisp.ID -> 72f;
                case Waveblade.ID -> 27f;
                case RotorwingGnat.ID -> 450f;
                case Trileaf.ID -> 93f;
                case CavernMantisCrab.ID -> form==2?30f:form==1?8.5f:4.8f;
                case GreyRingCrane.ID -> form==1?111f:70f;
                case JointclawMonkey.ID -> 70f;
                case RoamingReef.ID -> form==1?72f:form==2?17f:form==3?22f:54/Math.max(mob.getBbHeight(),mob.getBbWidth()*1.35f);
                case SwellbackWhale.ID -> 7.75f;
                case EchoBasinWhale.ID -> form==1?25f:8.5f;
                case AncientDrillCrab.ID -> 14f;
                case SpringDrake.ID -> 23f;
                case CliffBubble.ID -> 655f;
                case MarineFurball.ID -> 495f;
                case GreenBeacon.ID -> form==1?108f:122f;
                case Noctiluca.ID -> form==1?51f:88f;
                case Baitfish.ID -> 735f;
                case Sluicefish.ID -> 128f;
                case LibrarySpirit.ID -> 520f;
                case IceLittoralGel.ID -> 34f;
                case HoverSeed.ID -> form==2?530f:form==1?130f:108f;
                case StasisDecomposer.ID -> 85f;
                case QuasarGel.ID -> 58f;
                case Vinefolk.ID -> form==2?55f:43f;
                case Yixing.ID -> 39f;
                case RefugeLink.ID -> 33f;
                case CloudFolk.ID -> form==4?185f:58f;
                case HorizonFolk.ID -> 77f;
                case Endseer.ID -> 82f;
                case OceanStarFolk.ID -> form==1?31f:34f;
                case StarEnvoy.ID -> 36f;
                case StarElf.ID -> 25f;
                case QuartzEdgeButterfly.ID -> form==2?925f:221f;
                case StarGatherer.ID -> 5.65f;
                case Inkshade.ID -> 40f;
                case OrondeVillager.ID -> form==2?31f:37f;
                case CranialDome.ID -> 24f;
                case Lingting.ID -> form==2?39f:44f;
                case TianyuanRecord.ID -> 41f;
                case SeaChaffBug.ID -> 172f;
                case Knotfish.ID -> form==0 ? 124f : 220f;
                case CascadeBarMouth.ID -> 73f;
                case PrismaticReefShark.ID -> 39f;
                case VineAnemone.ID -> 75f;
                case SiltMimic.ID -> 118f;
                case SeaWhorlSwarm.ID -> form==1?.46f:780f;
                case CavitationEel.ID -> 13f;
                case SpiralSnail.ID -> 24f;
                case Ringfish.ID -> 13f;
                case "sigh_whale" -> form==1?8.1f:8.5f;
                case "taiji_bird" -> 42f;
                case "snow_crystal_rabbit" -> 89f;
                case "shatterbone_squid" -> form==0?15f:48f;
                case "roost" -> 1.02f;
                case "cloud_swallow" -> 2.75f/3;
                case "thunder_shock" -> 3.2f/2.75f;
                case "flicker_mist" -> 46f;
                case "fish","leaper" -> 61f;
                case "volt_runner","bellhart" -> 29f;
                default -> 54/Math.max(mob.getBbHeight(),mob.getBbWidth()*1.35f);
            };
            if (!manual) {
                // 细长或扁平的生物只在宽面附近摆动
                float sway=12*(float)Math.sin(time*.031);
                switch (key) {
                    case RockbedAnimal.WORM, "mudstripe_fish" -> { angle=yaw=104+sway; pitch=-12; }
                    case AmbushAnimal.GEL -> pitch=-13;
                    case AbyssFish.EEL -> pitch=-38;
                    case CliffBubble.ID -> { angle=yaw=35+sway; pitch=-16; }
                    case Knotfish.ID -> { angle=yaw=(form==0?105:123)+sway; pitch=form==0?-24:-55; }
                    case DrapeWorm.ID -> { angle=yaw=10+sway; pitch=-12; }
                    case LuminousThreadworm.ID, NeedleParasite.ID -> { angle=yaw=158+sway; pitch=-18; }
                    case LacquerBorer.ID -> { angle=yaw=118+sway; pitch=-26; }
                    case DuskFirefly.ID -> { angle=yaw=158+sway; pitch=-20; }
                    case Branchstreamer.ID -> { angle=yaw=155+sway; pitch=-16; }
                }
            }
            if (mob instanceof RoamingReef && form==2 && !manual) angle=155;
            if (mob instanceof RefugeLink && !manual) angle=form==1?180:167;
            if (mob instanceof Yixing && !manual) angle=form==2?164:152;
            if (mob instanceof Vinefolk && !manual) angle=form==2?135:158;
            if (mob instanceof CloudFolk && !manual) angle=switch(form){case 0->180;case 1->204;case 2->41;default->160;};
            if (mob instanceof HorizonFolk && !manual) angle=form==2?106:form==1?180:150;
            if (mob instanceof Endseer && !manual) angle=switch(form){case 1,2->180;case 3->147;case 4->56;default->151;};
            if (mob instanceof OceanStarFolk && !manual) angle=switch(form){case 1,2,3->180;case 4->24;case 5->112;default->152;};
            if (mob instanceof StarEnvoy && !manual) angle=switch(form){case 1->205;case 2->180;case 3->133;default->155;};
            if (mob instanceof StarElf && !manual) angle=switch(form){case 1->202;case 2->171;case 3->144;default->151;};
            if (mob instanceof StarGatherer && !manual) angle=form==0?152:form==1?180:204;
            if (mob instanceof Inkshade && !manual) angle=form==0?149:form==1?203:168;
            if (mob instanceof OrondeVillager && !manual) angle=form==0?149:form==1?243:160;
            if (mob instanceof CranialDome && !manual) angle=form==0?153:form==1?198:172;
            if (mob instanceof Lingting && !manual) angle=form==0?27:form==1?9:335;
            if (mob instanceof TianyuanRecord && !manual) angle=form==0?153:form==1?172:117;
            if (mob instanceof CanopyFanbackGiant && !manual) angle=form==0?87:form==1?148:68;
            if (mob instanceof PhantomPlumeQiyi && !manual) angle=form==2?180:146;
            if (mob instanceof AscendingCloud && !manual) angle=form==2?108:form==1?173:142;
            if (mob instanceof SilverCrystalVortex && !manual) angle=form==3?172:139;
            if (mob instanceof SkybridgeFlyer && !manual) angle=144;
            if (mob instanceof CryogenicBeast && !manual) angle=form==0?146:form==1?180:99;
            if (mob instanceof FlagSymbiont && !manual) angle=151;
            if (mob instanceof NightmareDrake && !manual) angle=form==0?142:98;
            if (mob instanceof EchoMote && !manual) angle=form==0?142:163;
            if (mob instanceof FractalDust && !manual) angle=147;
            if (mob instanceof MistFen && !manual) angle=form==3?141:150;
            if (mob instanceof GlimmerSheet && !manual) angle=form==1?130:157;
            if (mob instanceof Abyssfolk && !manual) angle=form==2?158:143;
            if (mob instanceof MillenniumBi && !manual) angle=form==0?132:111;
            if (mob instanceof Ringeye && !manual) angle=form==2?166:147;
            if (mob instanceof Moonclack && !manual) angle=form==0?145:155;
            if (mob instanceof MeltLink && !manual) angle=form==2?169:157;
            if (mob instanceof CrystalSoul && !manual) angle=form==0?152:318;
            if (mob instanceof StringFlash && !manual) angle=form==4?150:165;
            if (mob instanceof Wildlife.Stonehide && !manual && form>0) angle=yaw=-109;
            if (mob instanceof Eraser && !manual) angle=form==0?157:180;
            if (mob instanceof ImitationVessel && !manual) angle=form==0?157:180;
            if (mob instanceof Trifocal && !manual) angle=form==0?157:180;
            if (mob instanceof RingworldOrb && !manual) angle=form==0?157:180;
            if (mob instanceof Eversleeper && !manual) angle=form==0?157:180;
            if (mob instanceof ColdflameMistbird && !manual) angle=form==0?141:form==1?166:117;
            // Optical visitors look towards positive Z in world space. Keep their initial pose when dragging.
            boolean framed=switch(key) {
                case PrimordialOrigin.ID,BlackMountainFolk.ID,WakeRecord.ID,DriftLens.ID,Ironspine.ID,"mudstripe_fish",ColdflameMistbird.ID,StarElf.ID,Eversleeper.ID,RingworldOrb.ID,StarEnvoy.ID,Trifocal.ID,ImitationVessel.ID,HorizonFolk.ID,Endseer.ID,OceanStarFolk.ID,CloudFolk.ID,LightExcavator.ID,Eraser.ID,Vinefolk.ID,Yixing.ID,RefugeLink.ID,StarGatherer.ID,Inkshade.ID,OrondeVillager.ID,
                        CranialDome.ID,Lingting.ID,TianyuanRecord.ID,Abyssfolk.ID,Ringeye.ID,Youhai.ID,IrisRecord.ID,Sightwright.ID,Moonclack.ID,MeltLink.ID,CrystalSoul.ID,StringFlash.ID -> true;
                default -> false;
            };
            if (mob instanceof LightExcavator && !manual) angle=form==1?216:162;
            if (mob instanceof Sightwright && !manual) angle=form>=2?163:146;
            if (mob instanceof Ironspine && !manual) angle=form==3?196:form==0?152:174;
            if (mob instanceof IrisRecord && !manual) angle=form==1?118:form==2?158:146;
            if (mob instanceof DriftLens && !manual) angle=form==2?211:157;
            if (mob instanceof WakeRecord && !manual) angle=form==0?27:form==1?326:10;
            if (mob instanceof BlackMountainFolk && !manual) angle=form==4?123:form==0?165:174;
            if (mob instanceof Youhai && !manual) angle=form==1?162:form==2?112:149;
            if (mob instanceof PrimordialOrigin && !manual) angle=form==2?195:form==1?168:150;
            if (framed && !manual) yaw=angle;
            if (mob instanceof SighWhale && form==1 && !manual) angle=63;
            if (mob instanceof OceanSquid squid && squid.isBaby() && !manual) angle=form==1?48:122;
            if (mob instanceof SkyConeSnail && !manual) angle=22;
            if (mob instanceof RiffleGrappler && form==1 && !manual) angle=192;
            if (mob instanceof SaltGrinder || mob instanceof MirrorSnake) angle+=180;
            if (mob instanceof GlowEyeVulture) angle+=180;
            var rotation=new Quaternionf().rotateZ((float)Math.PI).rotateX((float)Math.toRadians(pitch))
                    .rotateY((float)Math.toRadians(angle));
            float center=key.equals(ParachuteAnt.ID)?.155f:mob.getBbHeight()*.5f;
            if (mob instanceof Bladefin || mob instanceof SandFilter || mob instanceof SaltGrinder || mob instanceof MirrorSnake || mob instanceof GlowEyeVulture || mob instanceof EclipseBee || mob instanceof EclipseColony || mob instanceof TendrilButterfly || mob instanceof AmbushAnimal || mob instanceof EmberMouse || mob instanceof Silkfoot || mob instanceof TripodMantid) center*=(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof RiffleGrappler && form==1) center=.275f;
            if (mob instanceof SeaWhorlSwarm) center*=(float)Math.cos(Math.toRadians(pitch));
            if (RockbedAnimal.DISC.equals(key)) center=.022f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof IceLittoralGel) center=(form==1?.91f:.46f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof HoverSeed) center=(form==2?0:form==1?.073f:.436f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof StasisDecomposer) center=(form==2?.305f:.515f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Whisperer) center=(form==0?.25f:.29f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof QuasarGel) center=QuasarGel.CENTER*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Vinefolk) center=(form==2?.415f:.86f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Yixing) center=.95f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Sightwright) center=.78f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Abyssfolk) center=.515f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof RefugeLink) center=.93f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof CloudFolk) center=(form==4?.085f:.39f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof HorizonFolk) center=.25f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Endseer) center=.323f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof OceanStarFolk) center=(form==1?.863f:.773f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof StarEnvoy) center=.60f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof StarElf) center=.94f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof QuartzEdgeButterfly) center=(form==2?mob.getBbHeight()*.5f:QuartzEdgeButterfly.LIFT)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof SkyConeSnail && form>=2) center=form==2?.54f:.68f;
            if (mob instanceof AggregateJelly && form==1) center=.875f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Moonclack) center=form==0?.32f*(float)Math.cos(Math.toRadians(pitch)):0;
            if (mob instanceof MeltLink) center=(form==2?7.16f:8.5f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof CrystalSoul) center=form==0?.46875f*(float)Math.cos(Math.toRadians(pitch)):0;
            if (mob instanceof StringFlash) center=form==4?0:.45f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Eraser) center=.99f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof ImitationVessel) center=.92f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Trifocal) center=.949f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof RingworldOrb) center=.94f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Eversleeper) center=2.6875f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof ColdflameMistbird) center=.25f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof StarGatherer) center=6f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Inkshade) center=.94f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof FruitMimicBug && form>0 && form!=3)
                center-=form<3?.099f:.036f;
            if (mob instanceof OrondeVillager) center=(form==2?1.115f:.70f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof CranialDome) center=1.425f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Lingting) center=.9375f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof WakeRecord) center=.589f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof IrisRecord) center=(form==2?.54f:.89f)*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof RoamingReef && form==1) center=.31f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof DriftLens) center=.9375f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Youhai) center=.87f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof DarkLantern) center=DarkLantern.HEIGHT*.5f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof TianyuanRecord) center=.9375f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof SeaChaffBug) center=.117f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof SaltGrinder) center=.005f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof LacquerBorer) center=.046f*(float)Math.cos(Math.toRadians(pitch));
            if (mob instanceof Knotfish && form==1) center=-.012f;
            int viewY=mob instanceof Eversleeper ? (form==2?108:113) : mob instanceof Youhai ? 114 : framed?120:114;
            InventoryScreen.renderEntityInInventory(g,237,viewY,size*zoom,new Vector3f(0,center,0),rotation,null,mob);
        } else {
            var pose=g.pose();
            pose.pushPose();
            pose.translate(237,forms(key)>1?120:114,70);
            float scale=key.equals(Thunderwood.ID)?4.65f:form>0?(key.equals(TridentCrab.ID)?56:70):key.equals(TramVine.ID)?11:key.equals(Forgewire.ID)?94:key.equals(Heartbind.ID)?18 : key.equals(StarLamp.ID)?70 : key.equals(CliffShadowTree.ID)?22:key.equals(CanyonSapling.ID)?94:key.equals(CliffSeedling.ID)?110:key.equals("snow_membrane")?76:key.equals(Starplate.ID)?92 : key.equals(SaltFlat.ID)?56 : key.equals(Chimepipe.ID)?11 : key.equals(DawnMist.ID)?8 : key.equals(Clearspace.ID)?10.5f : key.equals(LightPlatform.ID)?78 : key.equals(SkyPillar.ID)?18 : key.equals(Grove.ELDER)?2.65f : key.equals(InvertedRoot.ID)?17 : key.equals(Hostwood.ID)?8 : key.equals(MountainBristle.ID)?84:key.equals(Stormlink.ID)?34 : key.equals(Ghostface.ID)?8:key.equals(Firegod.ID)?9 : key.equals(Needlewood.ID)?9 : key.equals(Grove.LIGHT)?8 : key.equals(Grove.MOON)?11 : key.equals(Ironbark.ID) ? 11 : key.equals(ThawTree.ID) ? 15 : key.equals(Frontier.SAND) || key.equals(Frontier.GLOW) ? 15 : key.equals("starphantom_tree") ? 10 : key.equals("sea_salt_tree") ? 11 : key.equals("rain_canopy_tree") ? 8 : key.equals("stripe") ? 15 : key.equals("grove") ? 16 : 26;
            if (form>0 && form<3 && key.equals("stripe")) scale=form==1?6.4f:5.1f;
            if (key.equals(Clearspace.ID)) scale=switch(form) {
                case 1 -> 6.6f;
                case 2 -> 5.6f;
                case 3 -> 20;
                case 4 -> 15;
                default -> 7.5f;
            };
            if (key.equals(SpireTree.ID)) scale=switch(form) {
                case 0 -> 6f;
                case 1 -> 4.8f;
                case 2 -> 4.2f;
                default -> 6.5f;
            };
            if (key.equals(DullSedge.ID)) scale=92;
            if (key.equals(CurtainAnemone.ID)) scale=84;
            if (key.equals(PrimordialVine.ID)) scale=switch(form) { case 0 -> 61; case 1 -> 11; case 2 -> 40; case 3 -> 16; default -> 78; };
            if (key.equals(HollowVine.ID)) scale=15;
            if (key.equals(TallGrass.ID)) scale=44;
            if (key.equals("cloud_bloom_flower")) scale=form==0?60:form==1?69:94;
            if (key.equals(VaporTree.FRUIT)) scale=switch(form) { case 1 -> 8.25f; case 2 -> 7; case 3 -> 5.6f; default -> 70; };
            if (key.equals(Highforest.ID)) scale=form==0?3.6f:2.17f;
            if (key.equals(NeuralTree.ID)) scale=form==0?6.7f:form==1?1.76f:1.44f;
            if (key.equals(StasisTree.ID)) scale=form==3?18:9;
            if (key.equals(SpireSkein.ID)) scale=form==0?3.4f:form==1?4.9f:15;
            if (key.equals(SeafloorVelvet.ID)) scale=form==3?65:84;
            if (key.equals("hollow_gourd") && form==1) scale=83;
            if (key.equals(Geocarp.ID)) scale=form==0?53:39;
            if (key.equals(SnowMembrane.ID)) scale=form==0?52:21;
            if (key.equals(ThawTree.ID)) scale=form==0?11:21;
            if (key.equals(CoastalFlora.FELT)) scale=form==0?42:61;
            if (key.equals(ThawTree.ID) || key.equals(SnowMembrane.ID) || key.equals(CoastalFlora.FELT))
                pose.translate(0,key.equals(ThawTree.ID) && form==0?-11:-7,0);
            if (key.equals(Ironbark.ID) && form==1) pose.translate(0,-12,0);
            if (key.equals(Ironbark.ID) && form==0) {
                scale=7.05f;
                pose.translate(0,-11,0);
            }
            if (key.equals(Grove.MOON)) {
                scale=7.85f;
                pose.translate(0,-4,0);
            }
            if (key.equals(Thunderwood.ID)) pose.translate(0,-7,0);
            if (key.equals(Clearspace.ID)) pose.translate(0,-7,0);
            if (key.equals(DuskCarpet.ID)) scale=74;
            if (key.equals(DishBloom.ID)) scale=form==2?142:89;
            if (key.equals(WatermoonMat.ID)) scale=74;
            if (key.equals(SiphonAlgae.ID)) scale=86;
            if (key.equals(Bubblecap.ID)) scale=72;
            if (key.equals(Vinefruit.ID)) scale=form==3?132:form==4?101:78;
            if (key.equals(DreamPollen.ID)) scale=form>=3?36:5.6f-.6f*form;
            if (key.equals(Geocarp.ID)) pose.translate(0,form==0?-6:-7,0);
            if (key.equals("hollow_gourd") && form==1) pose.translate(0,-8,0);
            scale*=zoom;
            pose.scale(scale,-scale,scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(-.5,-.5,-.5);
            if (key.equals("hollow_gourd") && form==1) {
                pose.translate(0,.44,0);
                SpecimenModels.render(g,WingseedRenderer.MODEL);
            } else if (key.equals(Geocarp.ID)) {
                block(g,Geocarp.form(form),0,0,0);
            } else if (form==3 && key.equals("stripe")) {
                pose.translate(0,.32,0);
                SpecimenModels.render(g,SpecimenModels.WRECK);
            } else if (form>0 && key.equals("stripe"))
                StripeCrown.structure(BlockPos.ZERO.below(form==1?3:6),form==2,
                        (p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
            else if (form>0 && key.equals(Thornfruit.ID))
                SpecimenModels.render(g,SpecimenModels.INFLATED);
            else if (form>0 && key.equals(Ironbark.ID))
                SpecimenModels.render(g,SpecimenModels.RESIN);
            else if (form>0 && key.equals("snow_crystal_rabbit"))
                SpecimenModels.render(g,SpecimenModels.DEN);
            else if (form>0 && key.equals(TridentCrab.ID))
                SpecimenModels.render(g,SpecimenModels.PITS[form-1]);
            else if (form>0 && key.equals(TramVine.ID))
                SpecimenModels.render(g,form==1?SpecimenModels.ALOFT:SpecimenModels.LANDED);
            else if (form>0 && key.equals(LuminousColony.ID))
                block(g,Shore.block(RiftFossil.COLONY).defaultBlockState().setValue(RiftFossil.FACE,Direction.SOUTH),0,0,0);
            else if (key.equals(CurtainAnemone.ID))
                block(g,CurtainAnemone.curtain(form==1),0,0,0);
            else if (key.equals(PrimordialVine.ID))
                PrimordialVine.preview(form,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
            else if (key.equals(HollowVine.ID))
                HollowVine.structure(BlockPos.ZERO.below(2),form==1,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
            else if (key.equals(TallGrass.ID)) {
                pose.translate(0,-.25,0);
                var base=TallGrass.stem(Direction.SOUTH);
                block(g,base,0,0,0);
                block(g,base.setValue(TallGrass.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),0,1,0);
            }
            else if (key.equals(NeuralTree.ID)) NeuralView.draw(g,form);
            else if (key.equals(Highforest.ID)) {
                pose.translate(-.5,form==0?-2.5:-4,form==0?.5:1);
                var renderer=Minecraft.getInstance().getBlockRenderer();
                var vertices=g.bufferSource().getBuffer(net.minecraft.client.renderer.Sheets.cutoutBlockSheet());
                var random=net.minecraft.util.RandomSource.create(42);
                Highforest.preview(form).forEach((panel,positions)->{
                    var model=renderer.getBlockModel(panel.state());
                    var faces=model.getQuads(panel.state(),panel.normal(),random,
                            net.neoforged.neoforge.client.model.data.ModelData.EMPTY,null);
                    for (var q:positions) {
                        pose.pushPose();
                        pose.translate(q.getX(),q.getY(),q.getZ());
                        for (var face:faces) vertices.putBulkData(pose.last(),face,1,1,1,1,
                                15728880,OverlayTexture.NO_OVERLAY);
                        pose.popPose();
                    }
                });
            }
            else if (key.equals(StasisTree.ID)) {
                if (form==3) {
                    pose.translate(-.5,.5,0);
                    StasisTree.arch(new BlockPos(-1,-2,0),Direction.EAST,2,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
                } else StasisTree.structure(BlockPos.ZERO.below(3),form,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
            }
            else if (key.equals(SpireSkein.ID)) {
                pose.translate(form==0?.5:0,form==0?-11.5:form==1?-7.5:-2,form==0?.5:0);
                for (var c:SpireSkein.cells(form)) block(g,SpireSkein.state(c[3]),c[0],c[1],c[2]);
            }
            else if (key.equals(SeafloorVelvet.ID)) {
                if (form<2) {
                    pose.translate(0,.42,0);
                    block(g,SeafloorVelvet.mat(form),0,0,0);
                } else {
                    if (form==2) pose.translate(0,.22,0);
                    if (form==2) SpecimenModels.render(g,SpecimenModels.VELVET);
                    else SpecimenModels.erosion(g);
                }
            }
            else if (key.equals(DullSedge.ID)) block(g,Shore.block(key).defaultBlockState().setValue(DullSedge.OPEN,form==0),0,0,0);
            else if (key.equals(SnowMembrane.ID) && form>0) {
                for (int i=1;i<=3;i++) block(g,SnowMembrane.piece(i,i==3 && form==2),0,i-2,0);
            } else if (key.equals(ThawTree.ID) && form>0) {
                block(g,Shore.block(ThawTree.ID).defaultBlockState().setValue(ThawTree.PART,ThawLayout.ROOT),0,1,0);
                block(g,Shore.block(ThawTree.SOIL).defaultBlockState(),0,0,0);
                block(g,net.minecraft.world.level.block.Blocks.COAL_ORE.defaultBlockState(),0,-1,0);
            } else if (key.equals(CoastalFlora.FELT) && form>0) {
                pose.translate(0,.22,0);
                block(g,Shore.block(GhostfireAnt.NEST).defaultBlockState().setValue(GhostfireAnt.Mound.VEILED,true),0,0,0);
            }
            else if (key.equals(DuskCarpet.ID)) {pose.translate(0,.435,0);block(g,DuskCarpet.mat(form),0,0,0);}
            else if (key.equals(DishBloom.ID)) DishBloomRenderer.preview(g,form);
            else if (key.equals(WatermoonMat.ID)) {pose.translate(0,.50,0);block(g,WatermoonMat.film(form),0,0,0);}
            else if (key.equals(SiphonAlgae.ID)) {pose.translate(0,.41,0);block(g,SiphonAlgae.patch(Direction.UP,form),0,0,0);}
            else if (key.equals(Bubblecap.ID)) block(g,Bubblecap.colony(form),0,0,0);
            else if (key.equals(Vinefruit.ID)) {
                if (form>=3) pose.translate(0,.24,0);
                var state=form<3?Vinefruit.plant(Direction.SOUTH,form==0?2:form-1):
                        Shore.block(form==3?Vinefruit.WHOLE:Vinefruit.JUICE).defaultBlockState();
                block(g,state,0,0,0);
            }
            else if (form>0 && key.equals("cloud_bloom_flower")) {
                pose.translate(.5,.5,.5);
                var item=Wildlife.get(form==1?BloomSeed.PARASOL:BloomSeed.SHELL);
                mc.getItemRenderer().renderStatic(new net.minecraft.world.item.ItemStack(item),
                        net.minecraft.world.item.ItemDisplayContext.NONE,15728880,OverlayTexture.NO_OVERLAY,
                        pose,g.bufferSource(),mc.level,0);
            }
            else if (key.equals(VaporTree.FRUIT)) {
                if (form==0 || form==4) {
                    pose.translate(0,form==0?.125:.1875,0);
                    block(g,Shore.block(form==4?Shore.HUSK:VaporTree.FRUIT).defaultBlockState(),0,0,0);
                } else {
                    if (form==2) pose.translate(0,-.5,0);
                    if (form==3) pose.translate(0,0,-.5);
                    VaporTree.structure(BlockPos.ZERO.below(form==3?5:3),form-1,0,
                            (pos,state)->block(g,state,pos.getX(),pos.getY(),pos.getZ()));
                }
            }
            else if (key.equals(DreamPollen.ID)) pollenTree(g,time);
            else plant(g,key);
            g.flush();
            pose.popPose();
        }
        int count=forms(key);
        if (count>1) {
            var title=net.minecraft.network.chat.Component.translatable(roles==null
                    ? "specimen.miststar."+key+"."+form : "atlas.miststar."+roles.get(form).id);
            // Depth written by the inventory renderer must not cover the form selector at high zoom.
            g.pose().pushPose();
            g.pose().translate(0,0,400);
            g.fill(178,59,297,74,0xff153440);
            g.drawCenteredString(mc.font,"<",186,62,0xff86e7db);
            title.append("  "+(form+1)+"/"+count);
            g.pose().pushPose();
            g.pose().translate(237,66,0);
            float labelScale=roles==null?1:Math.min(1,94f/mc.font.width(title));
            g.pose().scale(labelScale,labelScale,1);
            g.drawCenteredString(mc.font,title,0,-4,0xffe8f4ff);
            g.pose().popPose();
            g.drawCenteredString(mc.font,">",288,62,0xff86e7db);
            g.pose().popPose();
        }
        g.disableScissor();
    }

    private void pollenTree(GuiGraphics g,float time) {
        boolean detail=form>=3;
        int tree=detail?form-3:form;
        var pose=g.pose();
        var origin=detail?DreamPollen.streamer(tree).multiply(-1):BlockPos.ZERO.below(7+tree);
        if (detail) pose.translate(0,-.5,0);
        DreamPollen.structure(origin,tree,0,(p,state)->{
            if (!detail || p.getY()==1 && p.getZ()==0 && Math.abs(p.getX())<=1)
                block(g,state,p.getX(),p.getY(),p.getZ());
        });
        if (tree==2) return;
        var flag=origin.offset(DreamPollen.streamer(tree));
        pose.pushPose();
        pose.translate(flag.getX()+.5,flag.getY()+1,flag.getZ()+.5);
        if (tree==1) pose.mulPose(Axis.YP.rotationDegrees(-90));
        pose.mulPose(Axis.ZP.rotationDegrees(8*(float)Math.sin(time*Math.PI/30)));
        pose.translate(-.5,-1,-.5);
        SpecimenModels.render(g,SpecimenModels.STREAMER);
        pose.popPose();
    }

    private void plant(GuiGraphics g,String key) {
        if (key.equals(Thunderwood.ID)) {
            if (form==1) DeadThunderwood.structure(BlockPos.ZERO.below(6),0,false,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
            else Thunderwood.structure(BlockPos.ZERO.below(6),0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(CliffShadowTree.ID)) {
            g.pose().translate(-.5,.5,.46);
            CliffShadowTree.structure(BlockPos.ZERO.below(2),Direction.SOUTH,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(SkyPillar.ID)) {
            for (int i=0;i<5;i++) block(g,SkyPillar.STONE.get().defaultBlockState().setValue(SkyPillar.SECTION,i),0,i-2,0);
        } else if (key.equals(Frontier.SAND) || key.equals(Frontier.GLOW)) {
            Frontier.structure(BlockPos.ZERO.below(2),key.equals(Frontier.SAND),(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals("starphantom_tree")) {
            PhantomTree.structure(BlockPos.ZERO.below(3),(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals("sea_salt_tree")) {
            SaltTree.structure(BlockPos.ZERO.below(3),(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(Grove.ELDER)) {
            ElderView.CELLS.forEach((p,state)->block(g,state,p.getX(),p.getY()-18,p.getZ()));
        } else if (key.equals(Heartbind.ID)) {
            for (int i=0;i<5;i++) block(g,Heartbind.section(i+1),0,i-2,0);
        } else if (key.equals(InvertedRoot.ID)) {
            DownrootView.render(g);
        } else if (key.equals(Hostwood.ID)) {
            Hostwood.structure(BlockPos.ZERO.below(5),0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(MountainBristle.ID)) {
            block(g,MountainBristle.plant(false,net.minecraft.core.Direction.SOUTH),0,0,0);
        } else if (key.equals(Stormlink.ID)) {
            Stormlink.preview((p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(SpireTree.ID)) {
            SpireTree.preview(form,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(Ghostface.ID)) {
            Ghostface.structure(BlockPos.ZERO.below(6),0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(Firegod.ID)) {
            Firegod.structure(BlockPos.ZERO.below(4),0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(Needlewood.ID)) {
            Needlewood.structure(BlockPos.ZERO.below(5),0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(DawnMist.ID)) {
            DawnMist.structure(BlockPos.ZERO.below(5),0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (Grove.TREES.contains(key)) {
            var center=BlockPos.ZERO.below(key.equals(Grove.LIGHT)?5:4);
            Grove.structure(key,0,center,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(TramVine.ID)) {
            for (int i=0;i<=8;i++) block(g,Shore.block(key).defaultBlockState().setValue(TramVine.PART,i),i-4,0,0);
        } else if (key.equals(Forgewire.ID)) {
            SpecimenModels.render(g,SpecimenModels.STUDY);
        } else if (key.equals(Ironbark.ID)) {
            g.pose().translate(0,-.5,0);
            Ironbark.structure(BlockPos.ZERO.below(3),net.minecraft.core.Direction.SOUTH,6,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(Clearspace.ID)) {
            if (form>=3) g.pose().translate(-.5,form==4?.5:0,form==4?.5:0);
            int center=switch(form) { case 1 -> 5; case 2 -> 6; case 3 -> 1; case 4 -> 2; default -> 4; };
            Clearspace.structure(BlockPos.ZERO.below(center),form,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(ThawTree.ID)) {
            g.pose().translate(-.5,0,.5);
            ThawTree.structure(BlockPos.ZERO.below(3),0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals("rain_canopy_tree")) {
            Shore.structure(BlockPos.ZERO.below(5),(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(StarLamp.ID)) {
            g.pose().translate(0,.2,0);
            block(g,Shore.block(key).defaultBlockState(),0,0,0);
        } else if (key.equals(Starplate.ID)) {
            starplate(g);
        } else if (key.equals(SaltFlat.ID) || key.equals("indigo_mat_soil") || Survey.PLANTS.contains(key)) {
            block(g,Shore.block(key).defaultBlockState(),0,0,0);
        } else if (key.equals("grove")) {
            for (int y=-2;y<=2;y++) block(g,Miststar.TREE.get().defaultBlockState().setValue(SeaLog.SECTION,
                    y==-2 ? SeaLog.Section.ROOT : y==2 ? SeaLog.Section.CROWN : SeaLog.Section.STEM),0,y,0);
            for (var side : Direction.Plane.HORIZONTAL) {
                int x=side.getStepX(),z=side.getStepZ(),y=Math.abs(x);
                block(g,Miststar.BRANCH.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,side),x,y,z);
                block(g,Miststar.POD.get().defaultBlockState(),x,y+1,z);
            }
        } else if (key.equals("stripe")) {
            for (int y=-2;y<=1;y++) block(g,Miststar.STRIPE_LOG.get().defaultBlockState(),0,y,0);
            for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {
                int d=Math.abs(x)+Math.abs(z);
                if (d>0 && d<=3) block(g,Miststar.STRIPE_LEAVES.get().defaultBlockState(),x,1,z);
                if (d<=1) block(g,Miststar.STRIPE_LEAVES.get().defaultBlockState(),x,2,z);
            }
        } else {
            for (int y=-1;y<=1;y++) {
                var part=Wildlife.get(key);
                var state=net.minecraft.world.level.block.Block.byItem(part).defaultBlockState();
                if (y<1 && (key.equals("anchorgrass") || key.equals("ribbonweed")))
                    state=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("miststar",key+"_stem")).defaultBlockState();
                if (state.hasProperty(WildPlants.Cane.TIP)) state=state.setValue(WildPlants.Cane.TIP,y==1);
                block(g,state,0,y,0);
            }
        }
    }

    static void starplateIcon(GuiGraphics g,int x,int y) {
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x+8,y+8,150);
        pose.scale(13,-13,13);
        pose.mulPose(Axis.XP.rotationDegrees(70));
        pose.mulPose(Axis.YP.rotationDegrees(15));
        pose.translate(-.5,-.5,-.5);
        starplate(g);
        g.flush();
        pose.popPose();
    }

    private static void starplate(GuiGraphics g) {
        var state=Shore.block(Starplate.ID).defaultBlockState().setValue(Starplate.SKY,2);
        var renderer=Minecraft.getInstance().getBlockRenderer();
        var model=renderer.getBlockModel(state);
        var data=model instanceof StarplateSurface surface ? surface.specimen(state) : net.neoforged.neoforge.client.model.data.ModelData.EMPTY;
        g.pose().translate(0,.4,0);
        renderer.renderSingleBlock(state,g.pose(),g.bufferSource(),15728880,OverlayTexture.NO_OVERLAY,data,null);
    }

    private static void block(GuiGraphics g,BlockState state,int x,int y,int z) {
        g.pose().pushPose();
        g.pose().translate(x,y,z);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state,g.pose(),g.bufferSource(),15728880,OverlayTexture.NO_OVERLAY);
        g.pose().popPose();
    }
}
