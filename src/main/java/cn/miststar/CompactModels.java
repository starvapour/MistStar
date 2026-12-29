package cn.miststar;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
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
    private static final Vector3f MIN=new Vector3f(),MAX=new Vector3f(16);
    private static volatile Map<String,TextureAtlasSprite> sprites=Map.of();
    private final TextureAtlasSprite[] stages;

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
        // 烘焙时新图集还没有上传，必须从本轮事件取图
        boolean wood=block instanceof Machines.Processor e && e.tier==0;
        boolean port=block instanceof Storage.PortBlock;
        var suffixes=wood?new String[]{"","_chipped","_damaged"}:port?new String[]{"","_in","_out"}:new String[]{""};
        stages=new TextureAtlasSprite[suffixes.length];
        for (int i=0;i<stages.length;i++) {
            var texture=Cocoon.id(PREFIX+id.getPath()+suffixes[i]);
            var sprite=event.getTextureGetter().apply(new Material(InventoryMenu.BLOCK_ATLAS,texture));
            if (sprite.contents().name().equals(texture)) stages[i]=sprite;
        }
        event.getModels().computeIfPresent(new ModelResourceLocation(id,"inventory"),(key,base)->{
            var variants=new BakedModel[wood?3:1];
            for (int i=0;i<variants.length;i++) variants[i]=cube(base,stages[i],Direction.SOUTH);
            return new ItemModel(base,variants);
        });
    }

    BakedModel block(BlockState state,BakedModel original) {
        boolean port=state.getBlock() instanceof Storage.PortBlock;
        var facing=port?state.getValue(Storage.NORMAL):state.getOptionalValue(Machines.FACING).orElse(Direction.SOUTH);
        int stage=stages.length==1?0:state.getValue(port?Storage.MODE:Machines.DAMAGE);
        return cube(original,stages[stage],facing);
    }

    // 正面朝南，顶图北向上，底图南向上，四边与顶底按原方块状态一起旋转
    private static BakedModel cube(BakedModel original,TextureAtlasSprite sprite,Direction facing) {
        if (sprite==null) return null;
        var rotation=switch (facing) {
            case UP -> BlockModelRotation.X90_Y0;
            case DOWN -> BlockModelRotation.X270_Y0;
            default -> BlockModelRotation.by(0,(int)facing.toYRot());
        };
        var builder=new SimpleBakedModel.Builder(true,true,true,original.getTransforms(),ItemOverrides.EMPTY).particle(sprite);
        for (int i=0;i<FACES.length;i++) {
            float u=i%3*16f/3,v=i/3*8;
            var uv=new BlockFaceUV(new float[]{u,v,u+16f/3,v+8},0);
            var face=new BlockElementFace(FACES[i],-1,"#skin",uv);
            var quad=BAKERY.bakeQuad(MIN,MAX,face,sprite,FACES[i],rotation,null,true);
            builder.addCulledFace(quad.getDirection(),quad);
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
