package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.NamedRenderTypeManager;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class CompactModels {
    private static final String PREFIX="block/compact/";
    private static final Direction[] FACES={Direction.SOUTH,Direction.EAST,Direction.NORTH,Direction.WEST,Direction.UP,Direction.DOWN};
    private static final FaceBakery BAKERY=new FaceBakery();
    private static final List<Panel> CUBE=panels(box(0,0,0,16,16,16));
    private static volatile Map<String,TextureAtlasSprite> sprites=Map.of();
    private final TextureAtlasSprite[] stages;
    private final List<Panel> panels;

    // 整机和机柜的额外分片与物品共用方块图集，资源重载时整表替换
    @SubscribeEvent public static void stitched(TextureAtlasStitchedEvent event) {
        var atlas=event.getAtlas();
        if (!atlas.location().equals(InventoryMenu.BLOCK_ATLAS)) return;
        var next=new HashMap<String,TextureAtlasSprite>();
        atlas.getTextures().forEach((id,sprite)->{
            if (id.getNamespace().equals("miststar") && id.getPath().startsWith(PREFIX))
                next.put(id.getPath().substring(PREFIX.length()),sprite);
        });
        sprites=next;
    }

    static TextureAtlasSprite sprite(String name) { return sprites.get(name); }

    static boolean available(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state) instanceof FactorySkin skin && skin.compact!=null;
    }

    static boolean simple(BlockPos pos) { return ModelPreferences.simpleMachines() || MachineDetail.distant(pos); }

    static boolean active(BlockState state,BlockPos pos) { return simple(pos) && available(state); }

    CompactModels(ModelEvent.ModifyBakingResult event,Block block,ResourceLocation id) {
        panels=shell(block);
        // 烘焙时新图集还没有上传，必须从本轮事件取图
        boolean wood=block instanceof Machines.Processor e && e.tier==0;
        boolean port=block instanceof Storage.PortBlock;
        var suffixes=wood?new String[]{"","_chipped","_damaged"}:port?new String[]{"","_in","_out","_both"}:new String[]{""};
        stages=new TextureAtlasSprite[suffixes.length];
        for (int i=0;i<stages.length;i++) {
            var texture=Cocoon.id(PREFIX+id.getPath()+suffixes[i]);
            var sprite=event.getTextureGetter().apply(new Material(InventoryMenu.BLOCK_ATLAS,texture));
            if (sprite.contents().name().equals(texture)) stages[i]=sprite;
        }
        event.getModels().computeIfPresent(new ModelResourceLocation(id,"inventory"),(key,base)->{
            var variants=new BakedModel[wood?3:1];
            for (int i=0;i<variants.length;i++) variants[i]=bake(base,stages[i],Direction.SOUTH);
            return new ItemModel(base,variants);
        });
    }

    BakedModel block(BlockState state,BakedModel original) {
        boolean port=state.getBlock() instanceof Storage.PortBlock;
        var facing=port?state.getValue(Storage.NORMAL):state.getOptionalValue(Machines.FACING).orElse(Direction.SOUTH);
        int stage=stages.length==1?0:state.getValue(port?Storage.MODE:Machines.DAMAGE);
        return bake(original,stages[stage],facing);
    }

    // 散件保留原坐标系内的主轮廓，整机、机头和带端口的设备沿用完整外壳
    private static List<Panel> shell(Block block) {
        if (block instanceof Factories.Module part) {
            boolean base=part.ice || part.tier==Factories.minimum(part.part);
            return switch (part.part) {
                case "coil" -> panels(square(base?4.5f:2.5f,0,12),square(5,12,14));
                case "duct" -> panels(square(base?4:3.5f,0,2),square(5,2,16));
                case "drive" -> panels(box(base?1:0,0,1,base?15:16,10,15),box(5,10,1,11,13,15));
                case "catch" -> panels(box(base?1:.5f,0,1,base?15:15.5f,12.5f,16));
                case "enrich" -> panels(square(.5f,0,5.5f),
                        box(.5f,5.5f,5,3,11,11),box(13,5.5f,5,15.5f,11,11),
                        box(3.5f,5.5f,4,5.5f,15.5f,12),box(10.5f,5.5f,4,12.5f,15.5f,12),
                        box(6.5f,8,6.5f,9.5f,13,9.5f));
                case "mast" -> mast();
                case "prism" -> panels(square(.5f,0,3),square(5.5f,3,16),
                        box(.5f,3,6.5f,3,12,9.5f),box(13,3,6.5f,15.5f,12,9.5f),
                        box(6.5f,3,.5f,9.5f,12,3),box(6.5f,3,13,9.5f,12,15.5f));
                case "return" -> panels(square(.5f,0,15.5f));
                default -> CUBE;
            };
        }
        if (block instanceof ComputeServer.Unit unit) {
            int tier=unit.tier;
            return switch (unit.kind) {
                case ComputeServer.RACK -> {
                    float x=tier==0 || tier==2 || tier==3?1:.5f;
                    yield panels(box(x,0,tier==1 || tier==5?1:1.5f,16-x,15.5f,15.5f));
                }
                case ComputeServer.HEAT -> panels(box(.5f,0,1.5f,15.5f,15.5f,15));
                case ComputeServer.TRAY -> {
                    float x=tier==0 || tier==1 || tier==6?0:.05f,z=tier==5?1.5f:2;
                    yield panels(box(x,9,z,16-x,15,16-z),box(1,0,6.5f,3.5f,9,9.5f),box(12.5f,0,6.5f,15,9,9.5f));
                }
                default -> CUBE;
            };
        }
        return CUBE;
    }

    private static BlockElement square(float inset,float y,float top) {
        return box(inset,y,inset,16-inset,top,16-inset);
    }

    private static BlockElement box(float x,float y,float z,float right,float top,float back) {
        return new BlockElement(new Vector3f(x,y,z),new Vector3f(right,top,back),Map.of(),null,true);
    }

    private record Panel(BlockElement part,int tile) {
        boolean boundary() {
            return switch (FACES[tile]) {
                case SOUTH -> part.to.z==16;
                case EAST -> part.to.x==16;
                case NORTH -> part.from.z==0;
                case WEST -> part.from.x==0;
                case UP -> part.to.y==16;
                case DOWN -> part.from.y==0;
            };
        }
    }

    // 四根角柱以一道方箍相连，内侧接触面止于横梁，顶底中央留空
    private static List<Panel> mast() {
        var result=new ArrayList<Panel>();
        for (int x=0;x<=13;x+=13) for (int z=0;z<=13;z+=13) {
            var post=box(x,0,z,x+3,16,z+3);
            var stem=box(x,0,z,x+3,13,z+3);
            for (int i=0;i<6;i++) {
                var face=new Panel(post,i);
                result.add(i<4 && !face.boundary()?new Panel(stem,i):face);
            }
        }
        for (int p=0;p<=13;p+=13) {
            var cross=box(3,13,p,13,16,p+3);
            var rail=box(p,13,3,p+3,16,13);
            for (int i=0;i<6;i++) {
                if (i>=4 || i%2==0) result.add(new Panel(cross,i));
                if (i>=4 || i%2==1) result.add(new Panel(rail,i));
            }
        }
        return result;
    }

    // 同层盒体彼此分离，只在上下层交接处裁掉相互遮住的部分
    private static List<Panel> panels(BlockElement... parts) {
        var result=new ArrayList<Panel>();
        for (var part:parts) {
            for (int i=0;i<4;i++) result.add(new Panel(part,i));
            cap(result,part,4,parts);
            cap(result,part,5,parts);
        }
        return result;
    }

    private static void cap(List<Panel> result,BlockElement part,int tile,BlockElement[] parts) {
        var a=part.from;
        var b=part.to;
        for (var other:parts) {
            if (tile==4?b.y!=other.from.y:a.y!=other.to.y) continue;
            float x=Math.max(a.x,other.from.x),z=Math.max(a.z,other.from.z);
            float right=Math.min(b.x,other.to.x),back=Math.min(b.z,other.to.z);
            if (right<=x || back<=z) continue;
            if (a.x<x) cap(result,box(a.x,a.y,a.z,x,b.y,b.z),tile,parts);
            if (b.x>right) cap(result,box(right,a.y,a.z,b.x,b.y,b.z),tile,parts);
            if (a.z<z) cap(result,box(x,a.y,a.z,right,b.y,z),tile,parts);
            if (b.z>back) cap(result,box(x,a.y,back,right,b.y,b.z),tile,parts);
            return;
        }
        result.add(new Panel(part,tile));
    }

    // 正面朝南，顶图北向上，底图南向上，四边与顶底按原方块状态一起旋转
    private BakedModel bake(BakedModel original,TextureAtlasSprite sprite,Direction facing) {
        if (sprite==null) return null;
        var rotation=switch (facing) {
            case UP -> BlockModelRotation.X90_Y0;
            case DOWN -> BlockModelRotation.X270_Y0;
            default -> BlockModelRotation.by(0,(int)facing.toYRot());
        };
        var builder=new SimpleBakedModel.Builder(true,true,true,original.getTransforms(),ItemOverrides.EMPTY).particle(sprite);
        for (var panel:panels) {
            int i=panel.tile;
            var part=panel.part;
            var uv=part.uvsByFace(FACES[i]);
            for (int j=0;j<4;j+=2) {
                uv[j]=i%3*16f/3+uv[j]/3;
                uv[j+1]=i/3*8+uv[j+1]/2;
            }
            boolean cull=panel.boundary();
            var face=new BlockElementFace(cull?FACES[i]:null,-1,"#skin",new BlockFaceUV(uv,0));
            var quad=BAKERY.bakeQuad(part.from,part.to,face,sprite,FACES[i],rotation,null,true);
            if (cull) builder.addCulledFace(quad.getDirection(),quad);
            else builder.addUnculledFace(quad);
        }
        return builder.build(NamedRenderTypeManager.get(ResourceLocation.withDefaultNamespace("solid")));
    }

    private static final class ItemModel extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides;

        ItemModel(BakedModel original,BakedModel[] variants) {
            super(original);
            overrides=new ItemOverrides() {
                @Override public BakedModel resolve(BakedModel model,ItemStack stack,ClientLevel level,LivingEntity entity,int seed) {
                    if (ModelPreferences.simpleMachines()) {
                        var compact=variants[variants.length==1?0:Machines.wear(stack)/3];
                        if (compact!=null) return compact;
                    }
                    return original.getOverrides().resolve(original,stack,level,entity,seed);
                }
            };
        }

        @Override public ItemOverrides getOverrides() { return overrides; }
    }
}
