package cn.miststar;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

final class StarEnchanting extends EnchantingTableBlock {
    static final String ID="star_enchanting_table";
    static final DeferredHolder<Block, StarEnchanting> BLOCK=Miststar.BLOCKS.register(ID,()->
            new StarEnchanting(Properties.ofFullCopy(Blocks.ENCHANTING_TABLE).lightLevel(s->4)));
    static final DeferredHolder<Item, BlockItem> ITEM=Miststar.ITEMS.register(ID,()->new BlockItem(BLOCK.get(),new Item.Properties()));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Tome>> TOME=Miststar.ANCHORS.register(ID,()->
            BlockEntityType.Builder.of(Tome::new,BLOCK.get()).build(null));
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>, MenuType<StarEnchantMenu>> MENU=MENUS.register(ID,()->
            new MenuType<>(StarEnchantMenu::new,FeatureFlags.VANILLA_SET));
    private static final MapCodec<EnchantingTableBlock> STAR_CODEC=simpleCodec(StarEnchanting::new);

    static void register(IEventBus bus) { MENUS.register(bus); }
    private StarEnchanting(Properties properties) { super(properties); }
    @Override public MapCodec<EnchantingTableBlock> codec() { return STAR_CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Tome(pos,state); }
    @Override protected MenuProvider getMenuProvider(BlockState state,Level level,BlockPos pos) {
        return new SimpleMenuProvider((id,inv,p)->new StarEnchantMenu(id,inv,ContainerLevelAccess.create(level,pos)),getName());
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        return level.isClientSide?createTickerHelper(type,TOME.get(),Tome::tick):null;
    }

    static int shelves(Level level,BlockPos pos) {
        int count=0;
        for (var offset:BOOKSHELF_OFFSETS) if (isValidBookShelf(level,pos,offset) && ++count==15) break;
        return count;
    }

    static final class Tome extends BlockEntity {
        float yaw,lastYaw,open,lastOpen,page,lastPage;
        int ticks,power;
        Tome(BlockPos pos,BlockState state) { super(TOME.get(),pos,state); }

        private static void tick(Level level,BlockPos pos,BlockState state,Tome book) {
            if (book.ticks++%20==0) book.power=shelves(level,pos);
            var center=pos.getCenter();
            var player=level.getNearestPlayer(center.x,center.y,center.z,3,false);
            book.lastYaw=book.yaw;
            book.lastOpen=book.open;
            book.lastPage=book.page;
            if (player==null) book.yaw+=1.1f;
            else {
                float target=(float)Math.toDegrees(Mth.atan2(player.getZ()-center.z,player.getX()-center.x));
                book.yaw+=Mth.wrapDegrees(target-book.yaw)*.25f;
            }
            // 有人接近时展开书页，书架越多翻页越快
            book.open=Mth.approach(book.open,player==null?0:1,.08f);
            book.page+=book.open*(.012f+book.power*.0015f);
            if (book.open>0 && book.power>0 && book.ticks%6==0) {
                var d=BOOKSHELF_OFFSETS.get(level.random.nextInt(BOOKSHELF_OFFSETS.size()));
                // 星点从书脊向星典收拢，补偿末地烛粒子每刻的阻尼和下沉
                if (isValidBookShelf(level,pos,d))
                    level.addParticle(ParticleTypes.END_ROD,center.x+d.getX(),center.y+d.getY(),center.z+d.getZ(),
                            -.09*d.getX(),.066-.09*d.getY(),-.09*d.getZ());
            }
        }
    }
}
