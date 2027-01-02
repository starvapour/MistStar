package cn.miststar;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class Specimen {
    // 需在图鉴内平滑过渡多动作的生物实现此接口，每刻更新一次过渡权重
    interface Animated {
        void previewTick(int tick);
    }

    static float approach(float current,float target,float step) {
        return current<target ? Math.min(target,current+step) : Math.max(target,current-step);
    }

    private Mob mob;
    private static final class NeuralView {
        record Panel(int bit,Direction normal){}
        private static java.util.Map<Panel,java.util.List<BlockPos>> surface() {
            var plan=NeuralTree.preview(2);
            var points=new java.util.LinkedHashSet<BlockPos>();
            plan.cells().forEach((q,s)->{
                int mask=s.getValue(NeuralTree.MASK);
                for (int i=0;i<8;i++) if ((mask&(1<<i))!=0)
                    points.add(q.multiply(2).offset(i&1,(i>>1)&1,i>>2));
            });
            var result=new java.util.LinkedHashMap<Panel,java.util.List<BlockPos>>();
            for (var p:points) {
                int bit=1<<((p.getX()&1)+((p.getY()&1)<<1)+((p.getZ()&1)<<2));
                var q=new BlockPos(p.getX()>>1,p.getY()>>1,p.getZ()>>1);
                for (var d:Direction.values()) if (!points.contains(p.relative(d)))
                    result.computeIfAbsent(new Panel(bit,d),k->new java.util.ArrayList<>()).add(q);
            }
            return result;
        }
        static final java.util.Map<Panel,java.util.List<BlockPos>> PANELS=surface();
        static void draw(GuiGraphics g) {
            var pose=g.pose();
            pose.translate(0,.5-NeuralTree.preview(2).height()*.5,0);
            var renderer=Minecraft.getInstance().getBlockRenderer();
            var vertices=g.bufferSource().getBuffer(net.minecraft.client.renderer.Sheets.cutoutBlockSheet());
            var random=net.minecraft.util.RandomSource.create(42);
            PANELS.forEach((panel,positions)->{
                var state=NeuralTree.SHELL.get().defaultBlockState().setValue(NeuralTree.MASK,panel.bit());
                var faces=renderer.getBlockModel(state).getQuads(state,null,random,
                        net.neoforged.neoforge.client.model.data.ModelData.EMPTY,null);
                for (var face:faces) if (face.getDirection()==panel.normal()) for (var q:positions) {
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
    private long echoStart=-1;
    private long startTick=-1;
    private int lastTick=-1;
    private static final java.util.Set<String> SKY_PLATES=java.util.Set.of(
            StellarSpot.ID,Flyby.ID,Architect.ID,PulsarTree.ID,CanopyPassage.ID,SoulModulator.ID,
            VelocityFold.ID,FalseStar.ID,DormantSentinel.ID,TianyuanNexus.ID,
            DarkVoice.ID,"universe_end");
    private String plateKey;
    private ResourceLocation plateTexture;

    private static final java.util.Map<String,NpcRole> NPC_PREVIEW=new java.util.HashMap<>();
    static {
        for (var role:NpcRole.values()) NPC_PREVIEW.put(role.id,role);
        for (var job:Bank.CLERKS) NPC_PREVIEW.put(job,CityResidents.role(job));
        NPC_PREVIEW.putAll(NpcDirectory.JOBS);
        NPC_PREVIEW.put("race_xihai",NpcRole.XIHAI_WANDERER);
        NPC_PREVIEW.put("race_qiyue",NpcRole.QIYUE_PRIEST);
        NPC_PREVIEW.put("race_xinyu",NpcRole.XINYU_RESIDENT);
        NPC_PREVIEW.put("race_hengguang",NpcRole.HENGGUANG_TRAVELER);
    }

    static boolean hasNpcPreview(String key) { return NPC_PREVIEW.containsKey(key); }

    private void drawNpc(GuiGraphics g,String key,NpcRole role,float time) {
        if (mob==null) {
            var npc=role.type.get().create(Minecraft.getInstance().level);
            if (key.startsWith("angler_")) npc.bindAngler();
            else if (Bank.CLERKS.contains(key) || NpcDirectory.JOBS.containsKey(key)) npc.bindCity(key,BlockPos.ZERO);
            mob=npc;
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
                // 窗口内为行员后方展开的长发留白，随视角一起转动
                if (key.equals("banker_hengguang")) {
                    if (!manual) yaw=180;
                    center=1.00f;
                    depth=1.20f;
                    size=25;
                }
            }
        }
        if (key.startsWith("chef_")) {
            center+=.07f;
            size*=.92f;
        } else if (key.startsWith("angler_")) {
            // 独立站姿只展示钓者与收拢的钓具，保留后发和竿梢的旋转余量。
            if (!manual) yaw=role.race.equals("hengguang") ? 150 : 210;
            center+=.06f;
            size*=.84f;
        }
        var rotation=new Quaternionf().rotateZ((float)Math.PI).rotateX((float)Math.toRadians(pitch))
                .rotateY((float)Math.toRadians(yaw));
        var offset=rotation.transform(new Vector3f(0,-center,depth));
        InventoryScreen.renderEntityInInventory(g,237,114,size*zoom,offset,rotation,null,mob);
    }

    // 仅驱动支持平滑连续过渡的图鉴动画，杜绝离散姿态硬切
    private static void stepPreview(Mob mob,int tick) {
        if (mob instanceof Animated animated) animated.previewTick(tick);
    }

    void reset() {
        echoStart=-1;
        startTick=-1;
        lastTick=-1;
        plateKey=null;
        plateTexture=null;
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

    // 仅在打开天穹词条时查一次资源，缺图时正文仍可用全宽阅读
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
        // 完整保留 4:3 画幅，下缘避开侍卫副页的翻页栏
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

    private static final java.util.Map<String,java.util.List<ResourceLocation>> FARM_SAMPLES;
    static {
        var samples=new java.util.HashMap<String,java.util.List<ResourceLocation>>();
        samples.put(Survey.INDIGO_FARMING,java.util.List.of(Cocoon.id("indigo_mat_grass"),Cocoon.id("indigo_mat_soil")));
        samples.put(Survey.GIANT_FRUIT,java.util.List.of(Cocoon.id(NativeCrops.GIANT),Cocoon.id(NativeCrops.GIANT_VINE),
                Cocoon.id(NativeCrops.GIANT_CRACKLE),Cocoon.id(NativeCrops.GIANT_GOURD)));
        for (var field:Survey.CULTIVARS)
            samples.put(field.entry(),java.util.List.of(Cocoon.id(field.seed()),Cocoon.id(field.sample())));
        FARM_SAMPLES=java.util.Map.copyOf(samples);
    }

    static java.util.List<ResourceLocation> farmSamples(String key) {
        return FARM_SAMPLES.getOrDefault(key,java.util.List.of());
    }

    // 作物没有独立物品时，成熟株上的配方查询仍指向实际播种材料。
    private static BlockState matureCrop(String crop) {
        var state=Shore.block(crop).defaultBlockState();
        return switch (crop) {
            case FieldCrackle.TRELLIS -> state.setValue(FieldCrackle.AGE,FieldCrackle.MATURE);
            case FieldMushrooms.BED -> state.setValue(CropBlock.AGE,7);
            case FieldBlooms.CROP -> state.setValue(CropBlock.AGE,7).setValue(Shore.Bloom.TONE,2);
            default -> state.setValue(BlockStateProperties.AGE_3,3);
        };
    }

    // 同组标本共享视角和倍率，方便并排比对
    private void drawSamples(GuiGraphics g,String key,java.util.List<ResourceLocation> samples,float time,int left,int top,PdaIcons areas) {
        if (!manual) {
            pitch=27;
            yaw=35+time*.4f;
        }
        Survey.Cultivar field=null;
        if (FARM_SAMPLES.containsKey(key))
            for (var candidate:Survey.CULTIVARS) if (candidate.entry().equals(key)) field=candidate;
        var pose=g.pose();
        int count=samples.size();
        for (int i=0;i<count;i++) {
            boolean single=count==1 || count==3 && i==0;
            int x=single?237:(count-i)%2==0?208:266;
            int y=count<3?113:i<count-2?87:139;
            // 放大后各自裁切，避免相邻标本穿插
            if (count>1) g.enableScissor(left+(x>237?237:178),top+(y>113?113:59),
                    left+(x<237?237:297),top+(y<113?113:167));
            var item=BuiltInRegistries.ITEM.get(samples.get(i));
            BlockState state=item instanceof net.minecraft.world.item.BlockItem host?host.getBlock().defaultBlockState():null;
            if (field!=null && i==(field.crop().equals(field.sample())?1:0)) state=matureCrop(field.crop());
            boolean tall=field!=null && state!=null && state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
            int size=state==null?(field==null?64:40):count==1?50:count==2?35:29;
            if (areas!=null && PdaIcons.enabled) {
                int radius=(int)Math.ceil(size*zoom*.65f);
                int height=tall?radius*2:radius;
                areas.clip(left+(x>237?237:178),top+(y>113?113:59),left+(x<237?237:297),top+(y<113?113:167));
                areas.mark(g,item.getDefaultInstance(),x-radius,y-height,2*radius,2*height);
                areas.unclip();
            }
            pose.pushPose();
            pose.translate(x,y,70);
            if (state!=null) {
                pose.scale(size*zoom,-size*zoom,size*zoom);
                pose.mulPose(Axis.XP.rotationDegrees(pitch));
                pose.mulPose(Axis.YP.rotationDegrees(yaw));
                pose.translate(-.5,tall?-1:-.5,-.5);
                block(g,state,0,0,0);
                if (tall) block(g,state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER),0,1,0);
            } else {
                pose.scale(size*zoom/16,size*zoom/16,1);
                g.renderItem(item.getDefaultInstance(),-8,-8);
            }
            pose.popPose();
            g.flush();
            if (count>1) g.disableScissor();
        }
    }

    void draw(GuiGraphics g,String key,int left,int top) {
        draw(g,key,left,top,null);
    }

    void draw(GuiGraphics g,String key,int left,int top,PdaIcons areas) {
        var mc=Minecraft.getInstance();
        long gameTick=mc.level.getGameTime();
        float partial=mc.getTimer().getGameTimeDeltaPartialTick(false);
        if (startTick<0 || gameTick<startTick) {
            startTick=gameTick;
            lastTick=-1;
        }
        int elapsed=(int)(gameTick-startTick);
        float time=elapsed+partial;
        if (SentinelEcho.PAGE.equals(key)) {
            if (echoStart<0 || gameTick<echoStart) echoStart=gameTick;
            float age=(gameTick-echoStart)%144+partial;
            if (!manual) {
                pitch=15;
                yaw=23+7*(float)Math.sin(age*Math.PI/72);
            }
            SentinelEcho.draw(g,left,top,zoom,pitch,yaw,age);
            return;
        }
        if (key.equals(Geocarp.ID) && !manual) pitch=46;
        if (key.equals(SnowMembrane.ID) && !manual) pitch=28;
        if (key.equals(CoastalFlora.FELT) && !manual) pitch=34;
        if (key.equals(DuskCarpet.ID) && !manual) pitch=38;
        if (key.equals(DishBloom.ID) && !manual) pitch=26;
        if (key.equals(WatermoonMat.ID) && !manual) pitch=38;
        if (key.equals(SiphonAlgae.ID) && !manual) pitch=47;
        if (key.equals(BoatLotus.ID) && !manual) pitch=-36;
        if (key.equals(SeafloorVelvet.ID) && !manual) pitch=54;
        if (!manual && key.equals("cloud_bloom_flower")) pitch=18;
        if (!manual && key.equals(VaporTree.FRUIT)) pitch=22;
        if (key.equals(Highforest.ID) && !manual) pitch=22;
        if (key.equals(NeuralTree.ID) && !manual) pitch=14;
        if (key.equals(Starplate.ID) && !manual) pitch=52;
        float angle=manual ? yaw : yaw+time*.4f;
        // 土层标本只有单面剖开，自动展示在剖面两侧摆动，手动拖动仍可翻看背面
        if (InvertedRoot.ID.equals(key) && !manual) {
            yaw=22f*(float)Math.sin(time*Math.PI/180);
            angle=yaw;
        }
        g.fill(178,59,297,167,0xff081923);
        var samples=LunarJournal.ROCKS.contains(key) ? java.util.List.of(Cocoon.id(key)) : MineralGuide.specimens(key,Minecraft.getInstance().level);
        if (samples.isEmpty()) samples=AlloyGuide.specimens(key);
        if (samples.isEmpty()) samples=farmSamples(key);
        if (samples.isEmpty() && !AccidentGuide.PAGE.equals(key)) g.hLine(186,288,153,0xff194456);
        g.enableScissor(left+178,top+59,left+297,top+167);
        var role=NPC_PREVIEW.get(key);
        if (AccidentGuide.PAGE.equals(key)) {
            if (!manual) {
                pitch=28;
                yaw=-35+time*.4f;
            }
            var pose=g.pose();
            pose.pushPose();
            pose.translate(237,113,70);
            float scale=30*zoom;
            pose.scale(scale,-scale,scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.translate(-1,-.42,-1.5);
            block(g,MoltenCore.connected(4),1,0,0);
            block(g,MoltenCore.connected(9),1,0,1);
            block(g,MoltenCore.connected(6),0,0,1);
            block(g,MoltenCore.connected(1),0,0,2);
            pose.popPose();
            g.flush();
        } else if (!samples.isEmpty()) {
            drawSamples(g,key,samples,time,left,top,areas);
        } else if (role!=null) {
            drawNpc(g,key,role,time);
        } else if (key.equals("planet") || Survey.SKY.contains(key)) {
            g.pose().pushPose();
            g.pose().translate(237,113,0);
            g.pose().scale(zoom,zoom,1);
            g.pose().translate(-237,-113,0);
            sky(g,key,189,64,96);
            g.pose().popPose();
        } else if (Wildlife.SPECIES.containsKey(key) || key.equals("fish") || key.equals("furball") || key.equals("rare_furball")) {
            if (mob==null) {
                var type=switch(key) {
                    case "fish" -> Miststar.FISH.get();
                    case "furball","rare_furball" -> Miststar.FURBALL.get();
                    default -> Wildlife.SPECIES.get(key).get();
                };
                mob=type.create(mc.level);
                if (mob instanceof Furball ball && key.equals("rare_furball")) ball.applyTraits(true,true);
                if (mob instanceof AzureRunner runner) runner.preview(0);
                if (mob instanceof BlackMountainFolk guest) guest.preview(0);
                if (mob instanceof CanopyFanbackGiant drake) drake.preview(0);
                if (mob instanceof CloudFolk guest) guest.preview(0);
                if (mob instanceof CranialDome guest) guest.preview(0);
                if (mob instanceof CrystalSoul link) link.preview(0);
                if (mob instanceof Darkeye runner) runner.preview(1);
                if (mob instanceof DriftLens guest) guest.preview(0);
                if (mob instanceof Endseer guest) guest.preview(0);
                if (mob instanceof Eversleeper unit) unit.preview(0);
                if (mob instanceof HorizonFolk guest) guest.preview(0);
                if (mob instanceof HoverSeed sprout) sprout.preview(0);
                if (mob instanceof ImitationVessel unit) unit.preview(0);
                if (mob instanceof IrisRecord guest) guest.preview(0);
                if (mob instanceof Ironspine guest) guest.preview(0);
                if (mob instanceof LightExcavator guest) guest.preview(0);
                if (mob instanceof MeltLink guest) guest.preview(0);
                if (mob instanceof MistFen fen) fen.preview(0);
                if (mob instanceof Moonclack guest) guest.preview(0);
                if (mob instanceof OceanStarFolk guest) guest.preview(0);
                if (mob instanceof PrismDancer dancer) dancer.preview(1);
                if (mob instanceof RingworldOrb unit) unit.preview(0);
                if (mob instanceof SeaChaffBug bug) bug.preview(0);
                if (mob instanceof Sightwright guest) guest.preview(0);
                if (mob instanceof SilkSpider spider) spider.preview(1);
                if (mob instanceof SilverCrystalVortex vortex) vortex.preview(1);
                if (mob instanceof SkybridgeFlyer flyer) flyer.preview(0);
                if (mob instanceof StarElf guest) guest.preview(0);
                if (mob instanceof StarEnvoy guest) guest.preview(0);
                if (mob instanceof StringFlash tube) tube.preview(0);
                if (mob instanceof TianyuanRecord guest) guest.preview(0);
                if (mob instanceof Trifocal unit) unit.preview(0);
                if (mob instanceof VineAnemone anemone) anemone.preview(0);
                if (mob instanceof WakeRecord guest) guest.preview(0);
                if (mob instanceof Whisperer guest) guest.preview(1);
                if (mob instanceof Youhai guest) guest.preview(0);
                if (!manual) defaultPitch(key);
            }
            if (elapsed!=lastTick) {
                lastTick=elapsed;
                stepPreview(mob,elapsed);
            }
            // 仅推进模型动画时钟，预览实例不进入任何世界实体列表
            mob.tickCount=elapsed;
            mob.setYRot(0);
            mob.yBodyRot=mob.yBodyRotO=mob.yHeadRot=mob.yHeadRotO=0;
            float size=previewSize(key,mob);
            if (!manual) {
                // 细长或扁平的生物只在宽面附近摆动
                float sway=12*(float)Math.sin(time*.031);
                switch (key) {
                    case RockbedAnimal.WORM,"mudstripe_fish" -> { angle=yaw=104+sway; pitch=-12; }
                    case AmbushAnimal.GEL -> pitch=-13;
                    case AbyssFish.EEL -> pitch=-38;
                    case CliffBubble.ID -> { angle=yaw=35+sway; pitch=-16; }
                    case Knotfish.ID -> { angle=yaw=105+sway; pitch=-24; }
                    case DrapeWorm.ID -> { angle=yaw=10+sway; pitch=-12; }
                    case LuminousThreadworm.ID,NeedleParasite.ID -> { angle=yaw=158+sway; pitch=-18; }
                    case LacquerBorer.ID -> { angle=yaw=118+sway; pitch=-26; }
                    case DuskFirefly.ID -> { angle=yaw=158+sway; pitch=-20; }
                    case Branchstreamer.ID -> { angle=yaw=155+sway; pitch=-16; }
                }
            }
            if (!manual) {
                float fixed=fixedYaw(mob);
                if (!Float.isNaN(fixed)) angle=fixed;
            }
            boolean framed=isFramed(key);
            if (framed && !manual) yaw=angle;
            if (mob instanceof SaltGrinder || mob instanceof MirrorSnake || mob instanceof GlowEyeVulture) angle+=180;
            var rotation=new Quaternionf().rotateZ((float)Math.PI).rotateX((float)Math.toRadians(pitch))
                    .rotateY((float)Math.toRadians(angle));
            float center=previewCenter(key,mob,pitch);
            int viewY=mob instanceof Eversleeper ? 113 : mob instanceof Youhai ? 114 : framed?120:114;
            InventoryScreen.renderEntityInInventory(g,237,viewY,size*zoom,new Vector3f(0,center,0),rotation,null,mob);
        } else {
            var pose=g.pose();
            pose.pushPose();
            pose.translate(237,114,70);
            float scale=plantScale(key);
            if (key.equals(ThawTree.ID) || key.equals(SnowMembrane.ID) || key.equals(CoastalFlora.FELT))
                pose.translate(0,key.equals(ThawTree.ID)?-11:-7,0);
            if (key.equals(Ironbark.ID)) {
                scale=7.05f;
                pose.translate(0,-11,0);
            }
            if (key.equals(Grove.MOON)) {
                scale=7.85f;
                pose.translate(0,-4,0);
            }
            if (key.equals(Thunderwood.ID) || key.equals(Clearspace.ID)) pose.translate(0,-7,0);
            if (key.equals(Geocarp.ID)) pose.translate(0,-7,0);
            scale*=zoom;
            pose.scale(scale,-scale,scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(angle));
            pose.translate(-.5,-.5,-.5);
            renderPlant(g,key,time);
            g.flush();
            pose.popPose();
        }
        g.disableScissor();
    }

    private void defaultPitch(String key) {
        pitch=switch (key) {
            case SwellbackWhale.ID,LibrarySpirit.ID,StrataWingDrake.ID,MistwingLuan.ID,MillenniumBi.ID,Whiplash.ID -> -23;
            case MistjawDrake.ID,OceanSquid.SHATTER_ID,SpearBeast.ID,GiantCentipede.ID,AzureRunner.ID,SiltMimic.ID -> -14;
            case GhostfireAnt.ID,SeaGlowSwarm.ID -> -32;
            case RainbowDrake.ID,QuasarGel.ID,StasisDecomposer.ID,RosebandKit.ID,HaloDrift.ID,FootmawDrake.ID,MarineFurball.ID,Baitfish.ID -> -12;
            case Sluicefish.ID,HoverSeed.ID,FractalDust.ID,Abyssfolk.ID,IrrigatorDrake.ID,CascadeBarMouth.ID,SeaCrow.ID,SeaJetHunter.ID,PulseBeast.ID,AstralEyestalk.ID,Whisperer.ID -> -16;
            case IceLittoralGel.ID,SilkSpider.ID,SkyReaper.ID,SkybridgeFlyer.WEAVER,SkybridgeFlyer.GLIDER -> -26;
            case Vinefolk.ID,Darkeye.ID,StarEnvoy.ID,PhantomPlumeQiyi.ID,WakeRecord.ID -> -13;
            case Yixing.ID,CranialDome.ID,Lingting.ID,TianyuanRecord.ID,StarElf.ID,CanopyFanbackGiant.ID,ImitationVessel.ID,StormBell.ID -> -8;
            case RefugeLink.ID -> -3;
            case CloudFolk.ID,HorizonFolk.ID,SilverCrystalVortex.ID,WoodlandPlatedBeast.ID,ColdflameMistbird.ID -> -15;
            case Endseer.ID,MeltLink.ID,LightExcavator.ID,Ironspine.ID,DriftLens.ID,BlackMountainFolk.ID,PairedArm.ID,FlutebeakCrane.ID -> -9;
            case OceanStarFolk.ID,Ringeye.ID,Sightwright.ID,IrisRecord.ID,Youhai.ID,FrostShade.ID -> -10;
            case QuartzEdgeButterfly.ID,EchoMote.ID,CrystalSoul.ID -> -24;
            case StarGatherer.ID,Inkshade.ID,OrondeVillager.ID,SkyConeSnail.ID -> -11;
            case SeaChaffBug.ID,CryogenicBeast.ID,FlagSymbiont.ID -> -22;
            case PrismDancer.ID,ShimmerMoteColony.ID,CurrentAnimal.TUBE -> -31;
            case WhiskerDrake.ID,GildedCliffBird.ID,PrimordialOrigin.ID,Ironwing.ID,PorcelainFurBeast.ID,PrismaticReefShark.ID -> -18;
            case SkyLightFilter.ID,StringFlash.ID,LureInsect.ID,SeaWhorlSwarm.ID -> -19;
            case AscendingCloud.ID -> -30;
            case NightmareDrake.ID,AncientDrillCrab.ID,SpringDrake.ID,VineAnemone.ID,Bladefin.ID -> -28;
            case MistFen.ID,GlimmerSheet.ID,Trifocal.ID,Eversleeper.ID -> -7;
            case Moonclack.ID,SandFilter.ID -> -49;
            case Eraser.ID -> -14;
            case RingworldOrb.ID -> -5;
            case FoliageMimicInsect.ID -> -40;
            case BurrowTrap.ID,AmbushAnimal.NEEDLE -> -48;
            case LivingVine.ID -> -33;
            case HandInsect.ID -> -57;
            case MercuryWing.ID,CurrentAnimal.SPIN,AlgaRaft.ID -> -46;
            case OriginSpore.ID -> -20;
            case MirrorSnake.ID -> -55;
            case SaltGrinder.ID -> -42;
            case GlowEyeVulture.ID -> -27;
            case TendrilButterfly.ID -> -58;
            case EclipseBee.ID -> -25;
            case PlainsHunter.ID,IceBurrower.ID -> -21;
            case Frostblood.ID,GreenBeacon.ID,Noctiluca.ID -> -43;
            case RockbedAnimal.DISC -> -37;
            case SeaDisc.ID -> -54;
            case Timewheel.ID -> -56;
            default -> pitch;
        };
    }

    private static float fixedYaw(Mob mob) {
        if (mob instanceof RefugeLink) return 167;
        if (mob instanceof Yixing) return 152;
        if (mob instanceof Vinefolk) return 158;
        if (mob instanceof CloudFolk) return 180;
        if (mob instanceof HorizonFolk) return 150;
        if (mob instanceof Endseer) return 151;
        if (mob instanceof OceanStarFolk) return 152;
        if (mob instanceof StarEnvoy) return 155;
        if (mob instanceof StarElf) return 151;
        if (mob instanceof StarGatherer) return 152;
        if (mob instanceof Inkshade || mob instanceof OrondeVillager || mob instanceof Youhai) return 149;
        if (mob instanceof CranialDome || mob instanceof TianyuanRecord) return 153;
        if (mob instanceof Lingting || mob instanceof WakeRecord) return 27;
        if (mob instanceof CanopyFanbackGiant) return 87;
        if (mob instanceof PhantomPlumeQiyi || mob instanceof Sightwright || mob instanceof IrisRecord || mob instanceof CryogenicBeast) return 146;
        if (mob instanceof AscendingCloud || mob instanceof NightmareDrake || mob instanceof EchoMote) return 142;
        if (mob instanceof SilverCrystalVortex) return 139;
        if (mob instanceof SkybridgeFlyer) return 144;
        if (mob instanceof FlagSymbiont) return 151;
        if (mob instanceof FractalDust || mob instanceof Ringeye) return 147;
        if (mob instanceof MistFen || mob instanceof PrimordialOrigin) return 150;
        if (mob instanceof GlimmerSheet || mob instanceof MeltLink || mob instanceof DriftLens || mob instanceof Eraser || mob instanceof ImitationVessel || mob instanceof Trifocal || mob instanceof RingworldOrb || mob instanceof Eversleeper) return 157;
        if (mob instanceof Abyssfolk) return 143;
        if (mob instanceof MillenniumBi) return 132;
        if (mob instanceof Moonclack) return 145;
        if (mob instanceof CrystalSoul || mob instanceof Ironspine) return 152;
        if (mob instanceof StringFlash || mob instanceof BlackMountainFolk) return 165;
        if (mob instanceof ColdflameMistbird) return 141;
        if (mob instanceof LightExcavator) return 162;
        if (mob instanceof SkyConeSnail) return 22;
        return Float.NaN;
    }

    private static boolean isFramed(String key) {
        return switch (key) {
            case PrimordialOrigin.ID,BlackMountainFolk.ID,WakeRecord.ID,DriftLens.ID,Ironspine.ID,"mudstripe_fish",ColdflameMistbird.ID,StarElf.ID,Eversleeper.ID,RingworldOrb.ID,StarEnvoy.ID,Trifocal.ID,ImitationVessel.ID,HorizonFolk.ID,Endseer.ID,OceanStarFolk.ID,CloudFolk.ID,LightExcavator.ID,Eraser.ID,Vinefolk.ID,Yixing.ID,RefugeLink.ID,StarGatherer.ID,Inkshade.ID,OrondeVillager.ID,
                    CranialDome.ID,Lingting.ID,TianyuanRecord.ID,Abyssfolk.ID,Ringeye.ID,Youhai.ID,IrisRecord.ID,Sightwright.ID,Moonclack.ID,MeltLink.ID,CrystalSoul.ID,StringFlash.ID -> true;
            default -> false;
        };
    }

    private static float previewSize(String key,Mob mob) {
        return switch (key) {
            case "abyssal_lantern_squid" -> 76f;
            case "shadow_fox" -> 68f;
            case "pinnacle_bird" -> 12f/PinnacleBird.SIZE;
            case "boat_lotus" -> 42f;
            case "wandering_prism_wisp" -> 39f;
            case SkyConeSnail.ID -> 44f;
            case "chaka_creature" -> 82f;
            case MercuryWing.ID -> 248f;
            case OriginSpore.ID -> 107f;
            case Whisperer.ID -> 93f;
            case AuroraDrifter.ID -> 22f;
            // 炫彩巨大毛球按巨型实装比例生成，缩小取景留出旋转空间
            case "rare_furball" -> 23f;
            case OceanStock.LIZARD -> 47f;
            case OceanStock.BEAST -> 40f;
            case "shifting_hound","hakun_sky_drifter" -> 28f;
            case "celestial_demon","iceberg_turtle" -> 32f;
            case "stellar_migrant_avian" -> 7f;
            case "flowing_crystal" -> 75f;
            case "geothermal_drake" -> 15f;
            case "aurora_fish" -> 86f;
            case SpearBeast.ID -> 64f;
            case GiantCentipede.ID -> 24f;
            case AzureRunner.ID -> 175f;
            case BurrowTrap.ID -> 104f;
            case Ironwing.ID -> 22f;
            case PairedArm.ID -> 75f;
            case LivingVine.ID -> 77f;
            case LureInsect.ID -> 40f;
            case HandInsect.ID -> 196f;
            case TripodMantid.ID -> 36f;
            case Ridgeback.ID -> 51f;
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
            case GhostfireAnt.ID -> 535f;
            case RainbowDrake.ID -> 11.5f;
            case EmberMouse.ID -> 164f;
            case Silkfoot.ID -> 535f;
            case AmbushAnimal.GEL -> 28f;
            case AmbushAnimal.NEEDLE -> 685f;
            case CurrentAnimal.TUBE -> 10.6f;
            case CurrentAnimal.SPIN -> 83f;
            case RadiantScorpion.ID -> 105f;
            case Timewheel.ID -> 138f;
            case AbyssFish.TUBE -> 78f;
            case AbyssFish.EEL -> 46f;
            case RockbedAnimal.WORM -> 372f;
            case RockbedAnimal.DISC -> 410f;
            case TridentCrab.ID -> 245f;
            case "aggregate_jellyfish" -> 23f;
            case RockLizard.ID -> 385f;
            case IrrigatorDrake.ID -> 99f;
            case BlueSpineDrake.ID -> 26f;
            case BonecrackerBird.ID -> 71f;
            case Conetooth.ID -> 10f;
            case CannonLobeFish.ID -> 175f;
            case SpiralHornDrake.ID -> 17f;
            case RiffleGrappler.ID -> 350f;
            case GreenVineSnake.ID -> 92f;
            case ThermocolorFish.ID -> 94f;
            case LuminousThreadworm.ID -> 725f;
            case FruitMimicBug.ID -> 74f;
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
            case GildedCliffBird.ID -> 42f;
            case FoliageMimicInsect.ID -> 126f;
            case LivingFlyingDisc.ID -> 112f;
            case PrismDancer.ID -> 39f;
            case WheelfaceBeast.ID -> 17.5f;
            case WhiskerDrake.ID -> 15.5f;
            case RosebandKit.ID -> 122f;
            case StrataWingDrake.ID -> 90f;
            case PulseBeast.ID -> 58f;
            case MistwingLuan.ID -> 64f;
            case FlutebeakCrane.ID -> 34f;
            case CanopyFanbackGiant.ID -> 1.55f;
            case PorcelainFurBeast.ID -> 15.5f;
            case SilkSpider.ID -> 240f;
            case HaloDrift.ID -> 112f;
            case ShimmerMoteColony.ID -> 146f;
            case SkyLightFilter.ID -> 32f;
            case WoodlandPlatedBeast.ID -> 18f;
            case AstralEyestalk.ID -> 78f;
            case Darkeye.ID -> 115f;
            case PhantomPlumeQiyi.ID -> 25f;
            case FootmawDrake.ID -> 17f;
            case AscendingCloud.ID -> 12.5f;
            case SilverCrystalVortex.ID -> 112f;
            case SkybridgeFlyer.WEAVER -> 32f;
            case SkybridgeFlyer.GLIDER -> 33f;
            case CryogenicBeast.ID -> 11.5f;
            case FlagSymbiont.ID -> 77f;
            case NightmareDrake.ID -> 3.2f;
            case EchoMote.ID -> 168f;
            case FractalDust.ID -> 32f;
            case MistFen.ID -> 31f;
            case GlimmerSheet.ID -> 45f;
            case Abyssfolk.ID -> 50f;
            case MillenniumBi.ID -> 7.0f;
            case Ringeye.ID -> 29f;
            case Moonclack.ID -> 41f;
            case MeltLink.ID -> 4.1f;
            case CrystalSoul.ID -> 94f;
            case StringFlash.ID -> 62f;
            case Eraser.ID -> 38f;
            case LightExcavator.ID -> 12f;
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
            case Eversleeper.ID -> 6.3f;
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
            case CavernMantisCrab.ID -> 4.8f;
            case GreyRingCrane.ID -> 70f;
            case JointclawMonkey.ID -> 70f;
            case SwellbackWhale.ID -> 7.75f;
            case EchoBasinWhale.ID -> 8.5f;
            case AncientDrillCrab.ID -> 14f;
            case SpringDrake.ID -> 23f;
            case CliffBubble.ID -> 655f;
            case MarineFurball.ID -> 495f;
            case GreenBeacon.ID -> 122f;
            case Noctiluca.ID -> 88f;
            case Baitfish.ID -> 735f;
            case Sluicefish.ID -> 128f;
            case LibrarySpirit.ID -> 520f;
            case IceLittoralGel.ID -> 34f;
            case HoverSeed.ID -> 108f;
            case StasisDecomposer.ID -> 85f;
            case QuasarGel.ID -> 58f;
            case Vinefolk.ID -> 43f;
            case Yixing.ID -> 39f;
            case RefugeLink.ID -> 33f;
            case CloudFolk.ID -> 58f;
            case HorizonFolk.ID -> 77f;
            case Endseer.ID -> 82f;
            case OceanStarFolk.ID -> 31f;
            case StarEnvoy.ID -> 36f;
            case StarElf.ID -> 25f;
            case QuartzEdgeButterfly.ID -> 221f;
            case StarGatherer.ID -> 5.65f;
            case Inkshade.ID -> 40f;
            case OrondeVillager.ID -> 31f;
            case CranialDome.ID -> 24f;
            case Lingting.ID -> 39f;
            case TianyuanRecord.ID -> 41f;
            case SeaChaffBug.ID -> 172f;
            case Knotfish.ID -> 124f;
            case CascadeBarMouth.ID -> 73f;
            case PrismaticReefShark.ID -> 39f;
            case VineAnemone.ID -> 75f;
            case SiltMimic.ID -> 118f;
            case SeaWhorlSwarm.ID -> 780f;
            case CavitationEel.ID -> 13f;
            case SpiralSnail.ID -> 24f;
            case Ringfish.ID -> 13f;
            case "sigh_whale" -> 8.5f;
            case "taiji_bird" -> 42f;
            case "snow_crystal_rabbit" -> 89f;
            case "shatterbone_squid" -> 15f;
            case "roost" -> 1.02f;
            case "cloud_swallow" -> 2.75f/3;
            case "thunder_shock" -> 3.2f/2.75f;
            case "flicker_mist" -> 46f;
            case "fish","leaper" -> 61f;
            case "volt_runner","bellhart" -> 29f;
            default -> 54/Math.max(mob.getBbHeight(),mob.getBbWidth()*1.35f);
        };
    }

    private static float previewCenter(String key,Mob mob,float pitch) {
        float cos=(float)Math.cos(Math.toRadians(pitch));
        float center=key.equals(ParachuteAnt.ID)?.155f:mob.getBbHeight()*.5f;
        if (mob instanceof Bladefin || mob instanceof SandFilter || mob instanceof SaltGrinder || mob instanceof MirrorSnake || mob instanceof GlowEyeVulture || mob instanceof EclipseBee || mob instanceof EclipseColony || mob instanceof TendrilButterfly || mob instanceof AmbushAnimal || mob instanceof EmberMouse || mob instanceof Silkfoot || mob instanceof TripodMantid || mob instanceof SeaWhorlSwarm)
            center*=cos;
        if (RockbedAnimal.DISC.equals(key)) return .022f*cos;
        if (mob instanceof IceLittoralGel) return .46f*cos;
        if (mob instanceof HoverSeed) return .436f*cos;
        if (mob instanceof StasisDecomposer) return .515f*cos;
        if (mob instanceof Whisperer) return .25f*cos;
        if (mob instanceof QuasarGel) return QuasarGel.CENTER*cos;
        if (mob instanceof Vinefolk) return .86f*cos;
        if (mob instanceof Yixing) return .95f*cos;
        if (mob instanceof Sightwright) return .78f*cos;
        if (mob instanceof Abyssfolk) return .515f*cos;
        if (mob instanceof RefugeLink) return .93f*cos;
        if (mob instanceof CloudFolk) return .39f*cos;
        if (mob instanceof HorizonFolk) return .25f*cos;
        if (mob instanceof Endseer) return .323f*cos;
        if (mob instanceof OceanStarFolk) return .773f*cos;
        if (mob instanceof StarEnvoy) return .60f*cos;
        if (mob instanceof StarElf || mob instanceof RingworldOrb || mob instanceof Inkshade) return .94f*cos;
        if (mob instanceof QuartzEdgeButterfly) return QuartzEdgeButterfly.LIFT*cos;
        if (mob instanceof Moonclack) return .32f*cos;
        if (mob instanceof MeltLink) return 8.5f*cos;
        if (mob instanceof CrystalSoul) return .46875f*cos;
        if (mob instanceof StringFlash) return .45f*cos;
        if (mob instanceof Eraser) return .99f*cos;
        if (mob instanceof ImitationVessel) return .92f*cos;
        if (mob instanceof Trifocal) return .949f*cos;
        if (mob instanceof Eversleeper) return 2.6875f*cos;
        if (mob instanceof ColdflameMistbird) return .25f*cos;
        if (mob instanceof StarGatherer) return 6f*cos;
        if (mob instanceof OrondeVillager) return .70f*cos;
        if (mob instanceof CranialDome) return 1.425f*cos;
        if (mob instanceof Lingting || mob instanceof DriftLens || mob instanceof TianyuanRecord) return .9375f*cos;
        if (mob instanceof WakeRecord) return .589f*cos;
        if (mob instanceof IrisRecord) return .89f*cos;
        if (mob instanceof Youhai) return .87f*cos;
        if (mob instanceof DarkLantern) return DarkLantern.HEIGHT*.5f*cos;
        if (mob instanceof SeaChaffBug) return .117f*cos;
        if (mob instanceof SaltGrinder) return .005f*cos;
        if (mob instanceof LacquerBorer) return .046f*cos;
        return center;
    }

    private static float plantScale(String key) {
        return switch (key) {
            case Thunderwood.ID -> 4.65f;
            case TramVine.ID,Chimepipe.ID,Grove.MOON,Ironbark.ID,"sea_salt_tree" -> 11f;
            case Forgewire.ID,CanyonSapling.ID -> 94f;
            case Heartbind.ID,SkyPillar.ID -> 18f;
            case StarLamp.ID -> 70f;
            case VaporTree.FRUIT -> 8.25f;
            case CliffShadowTree.ID -> 22f;
            case CliffSeedling.ID -> 110f;
            case "snow_membrane" -> 52f;
            case Starplate.ID,DullSedge.ID -> 92f;
            case SaltFlat.ID -> 56f;
            case DawnMist.ID,Hostwood.ID,Ghostface.ID,Grove.LIGHT,"rain_canopy_tree" -> 8f;
            case Clearspace.ID -> 7.5f;
            case LightPlatform.ID,Vinefruit.ID -> 78f;
            case Grove.ELDER -> 2.65f;
            case InvertedRoot.ID -> 17f;
            case MountainBristle.ID,CurtainAnemone.ID,SeafloorVelvet.ID -> 84f;
            case Stormlink.ID -> 34f;
            case Firegod.ID,Needlewood.ID,StasisTree.ID -> 9f;
            case ThawTree.ID -> 11f;
            case Frontier.SAND,Frontier.GLOW,HollowVine.ID,"stripe" -> 15f;
            case "starphantom_tree" -> 10f;
            case "grove" -> 16f;
            case SpireTree.ID -> 6f;
            case PrimordialVine.ID -> 17f;
            case TallGrass.ID -> 44f;
            case "cloud_bloom_flower" -> 60f;
            case Highforest.ID -> 2.17f;
            case NeuralTree.ID -> 1.44f;
            case SpireSkein.ID -> 3.4f;
            case Geocarp.ID -> 39f;
            case CoastalFlora.FELT -> 42f;
            case DuskCarpet.ID,WatermoonMat.ID -> 74f;
            case DishBloom.ID -> 89f;
            case SiphonAlgae.ID -> 86f;
            case Bubblecap.ID -> 72f;
            case DreamPollen.ID -> 5.6f;
            default -> 26f;
        };
    }

    private void renderPlant(GuiGraphics g,String key,float time) {
        var pose=g.pose();
        if (key.equals(Geocarp.ID)) block(g,Geocarp.form(1),0,0,0);
        else if (key.equals(CurtainAnemone.ID)) block(g,CurtainAnemone.curtain(false),0,0,0);
        else if (key.equals(PrimordialVine.ID)) {
            pose.translate(-.5,.5,0);
            PrimordialVine.layout(new BlockPos(-2,-1,0),1,1,false,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        }
        else if (key.equals(HollowVine.ID)) HollowVine.structure(BlockPos.ZERO.below(2),false,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        else if (key.equals(TallGrass.ID)) {
            pose.translate(0,-.25,0);
            var base=TallGrass.stem(Direction.SOUTH);
            block(g,base,0,0,0);
            block(g,base.setValue(TallGrass.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),0,1,0);
        }
        else if (key.equals(NeuralTree.ID)) NeuralView.draw(g);
        else if (key.equals(Highforest.ID)) {
            pose.translate(-.5,-4,1);
            var renderer=Minecraft.getInstance().getBlockRenderer();
            var vertices=g.bufferSource().getBuffer(net.minecraft.client.renderer.Sheets.cutoutBlockSheet());
            var random=net.minecraft.util.RandomSource.create(42);
            Highforest.preview(1).forEach((panel,positions)->{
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
        else if (key.equals(StasisTree.ID)) StasisTree.structure(BlockPos.ZERO.below(3),0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        else if (key.equals(SpireSkein.ID)) {
            pose.translate(.5,-11.5,.5);
            for (var c:SpireSkein.cells(0)) block(g,SpireSkein.state(c[3]),c[0],c[1],c[2]);
        }
        else if (key.equals(SeafloorVelvet.ID)) {
            pose.translate(0,.42,0);
            block(g,SeafloorVelvet.mat(0),0,0,0);
        }
        else if (key.equals(DullSedge.ID)) block(g,Shore.block(key).defaultBlockState().setValue(DullSedge.OPEN,true),0,0,0);
        else if (key.equals(DuskCarpet.ID)) { pose.translate(0,.435,0); block(g,DuskCarpet.mat(1),0,0,0); }
        else if (key.equals(DishBloom.ID)) DishBloomRenderer.preview(g,0);
        else if (key.equals(WatermoonMat.ID)) { pose.translate(0,.50,0); block(g,WatermoonMat.film(2),0,0,0); }
        else if (key.equals(SiphonAlgae.ID)) { pose.translate(0,.41,0); block(g,SiphonAlgae.patch(Direction.UP,2),0,0,0); }
        else if (key.equals(Bubblecap.ID)) block(g,Bubblecap.colony(2),0,0,0);
        else if (key.equals(Vinefruit.ID)) block(g,Vinefruit.plant(Direction.SOUTH,2),0,0,0);
        else if (key.equals(VaporTree.FRUIT)) {
            VaporTree.structure(BlockPos.ZERO.below(3),0,0,(pos,state)->block(g,state,pos.getX(),pos.getY(),pos.getZ()));
        }
        else if (key.equals(DreamPollen.ID)) pollenTree(g,time);
        else plant(g,key);
    }

    private void pollenTree(GuiGraphics g,float time) {
        var pose=g.pose();
        var origin=BlockPos.ZERO.below(7);
        DreamPollen.structure(origin,0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        var flag=origin.offset(DreamPollen.streamer(0));
        pose.pushPose();
        pose.translate(flag.getX()+.5,flag.getY()+1,flag.getZ()+.5);
        pose.mulPose(Axis.ZP.rotationDegrees(8*(float)Math.sin(time*Math.PI/30)));
        pose.translate(-.5,-1,-.5);
        SpecimenModels.render(g,SpecimenModels.STREAMER);
        pose.popPose();
    }

    private void plant(GuiGraphics g,String key) {
        if (key.equals(Thunderwood.ID)) {
            Thunderwood.structure(BlockPos.ZERO.below(6),0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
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
            block(g,MountainBristle.plant(false,Direction.SOUTH),0,0,0);
        } else if (key.equals(Stormlink.ID)) {
            Stormlink.preview((p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(SpireTree.ID)) {
            SpireTree.preview(0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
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
            Ironbark.structure(BlockPos.ZERO.below(3),Direction.SOUTH,6,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
        } else if (key.equals(Clearspace.ID)) {
            Clearspace.structure(BlockPos.ZERO.below(4),0,0,(p,state)->block(g,state,p.getX(),p.getY(),p.getZ()));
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
