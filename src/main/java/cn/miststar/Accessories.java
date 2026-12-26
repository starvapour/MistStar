package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Supplier;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

final class Accessories {
    private static final boolean BUILTIN=!ModList.get().isLoaded("curios");
    private static final String AVAILABLE="miststar:builtin_accessories";
    private static final DeferredRegister<AttachmentType<?>> DATA=
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES,"miststar");
    // 物品与可见性随同一位玩家存读。隐藏仅影响外观，不改变功能或物品组件
    static final class Gear extends SimpleContainer {
        private static final Codec<Gear> CODEC=RecordCodecBuilder.create(instance->instance.group(
                ItemContainerContents.CODEC.fieldOf("items").forGetter(g->ItemContainerContents.fromItems(g.getItems())),
                Codec.INT.optionalFieldOf("hidden",0).forGetter(g->g.hidden)
        ).apply(instance,Gear::new));
        int hidden;

        Gear() { super(AccessoryMenu.COUNT); }

        private Gear(ItemContainerContents items,int hidden) {
            this();
            items.copyInto(getItems());
            this.hidden=hidden;
        }

        boolean visible(int i) { return (hidden & 1<<i)==0; }
    }

    private static final Supplier<AttachmentType<Gear>> EQUIPMENT=DATA.register("accessories",
            ()->AttachmentType.builder(Gear::new).serialize(Gear.CODEC,g->!g.isEmpty() || g.hidden!=0)
                    .copyOnDeath().build());

    private record Open() implements CustomPacketPayload {
        static final Type<Open> TYPE=MiststarPayloads.type("open_accessories");
        @Override public Type<Open> type() { return TYPE; }
    }

    private record Mode(boolean builtin) implements CustomPacketPayload {
        static final Type<Mode> TYPE=MiststarPayloads.type("accessory_mode");
        @Override public Type<Mode> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToServer(Open.TYPE,StreamCodec.unit(new Open()),(msg,ctx)->open((ServerPlayer)ctx.player()));
        registrar.playToClient(Mode.TYPE,ByteBufCodecs.BOOL.map(Mode::new,Mode::builtin),
                (msg,ctx)->ctx.player().getPersistentData().putBoolean(AVAILABLE,msg.builtin));
    }

    static void register(IEventBus bus) {
        DATA.register(bus);
        AccessoryMenu.register(bus);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event)->sync(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event)->sync(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event)->sync(event));
        NeoForge.EVENT_BUS.addListener(Accessories::drop);
        NeoForge.EVENT_BUS.addListener(Accessories::tick);
    }

    static boolean builtin() { return BUILTIN; }
    static boolean available(Player p) {
        return BUILTIN && (!p.level().isClientSide || p.getPersistentData().getBoolean(AVAILABLE));
    }

    static Gear storage(ServerPlayer p) { return p.getData(EQUIPMENT); }
    static void requestOpen() { PacketDistributor.sendToServer(new Open()); }

    static boolean allowed(Player p) {
        return available(p) && p.isAlive() && !p.isRemoved() && !p.isSpectator()
                && (!(p instanceof ServerPlayer server) || !RingTravel.active(server));
    }

    static void open(ServerPlayer p) {
        if (!allowed(p) || p.containerMenu!=p.inventoryMenu || !p.inventoryMenu.getCarried().isEmpty()) return;
        p.openMenu(new SimpleMenuProvider((id,inventory,owner)->new AccessoryMenu(id,inventory),
                Component.translatable("menu.miststar.accessories")));
    }

    private static void sync(PlayerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        PacketDistributor.sendToPlayer(p,new Mode(BUILTIN));
        migrate(p);
    }

    // Curios 自行结算已接管的物品。这里只处理内置装备和等待退回的实物
    private static void drop(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.hasData(EQUIPMENT)
                || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        var bag=storage(p);
        for (int i=0;i<bag.getContainerSize();i++) {
            var stack=bag.removeItemNoUpdate(i);
            if (stack.isEmpty() || EnchantmentHelper.has(stack,EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) continue;
            var drop=new ItemEntity(p.level(),p.getX(),p.getEyeY()-0.3,p.getZ(),stack);
            drop.setPickUpDelay(40);
            event.getDrops().add(drop);
        }
    }

    // 按部位逐件移交，源容器与 Curios 槽在同一玩家的数据文件中保存
    static void migrate(ServerPlayer p) {
        if (BUILTIN || !p.hasData(EQUIPMENT) || !p.isAlive() || p.isSpectator()) return;
        var bag=storage(p);
        boolean equipped=false,returned=false;
        for (int i=0;i<bag.getContainerSize();i++) {
            var item=bag.getItem(i);
            if (item.isEmpty()) continue;
            if (WornRing.equip(p,AccessoryMenu.type(i),AccessoryMenu.ordinal(i),item,bag.visible(i))) {
                bag.removeItemNoUpdate(i);
                equipped=true;
            } else {
                int slot=p.getInventory().getFreeSlot();
                if (slot<0) continue;
                p.getInventory().setItem(slot,bag.removeItemNoUpdate(i));
                p.getInventory().setChanged();
                returned=true;
            }
        }
        if (equipped) p.sendSystemMessage(Component.translatable("accessories.miststar.equipped"));
        if (returned) p.sendSystemMessage(Component.translatable("accessories.miststar.returned"));
        if (!bag.isEmpty()) p.sendSystemMessage(Component.translatable("accessories.miststar.full"));
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.hasData(EQUIPMENT)
                || !p.isAlive() || p.isSpectator()) return;
        if (!BUILTIN) {
            if (p.tickCount%20==0 && p.containerMenu==p.inventoryMenu && !storage(p).isEmpty()
                    && p.getInventory().getFreeSlot()>=0) migrate(p);
            return;
        }
        var bag=storage(p);
        for (int i=0;i<bag.getContainerSize();i++) {
            var item=bag.getItem(i);
            if (item.isEmpty()) continue;
            if (AccessoryMenu.accepts(i,item)) item.inventoryTick(p.level(),p,-1,false);
            else if (p.containerMenu==p.inventoryMenu && p.getInventory().getFreeSlot()>=0)
                p.getInventory().placeItemBackInInventory(bag.removeItemNoUpdate(i));
        }
    }
}
