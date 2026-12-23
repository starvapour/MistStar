package cn.miststar;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Wallet extends Item {
    static final String ID = "furball_wallet";
    static final int CAPACITY = 1024;
    static final int TYPES = 4;
    private static final String[] KEYS = {"miststar:white_coin", "miststar:blue_coin", "miststar:purple_coin", "miststar:red_coin"};
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "miststar");
    static final DeferredHolder<MenuType<?>, MenuType<WalletMenu>> MENU = MENUS.register(ID,
            () -> new MenuType<>(WalletMenu::new, FeatureFlags.VANILLA_SET));

    private Wallet() { super(new Properties().stacksTo(1)); }

    static void register(IEventBus bus) {
        MENUS.register(bus);
        Wildlife.item(ID, Wallet::new);
    }

    static Item coin(int index) {
        return switch (index) {
            case 0 -> Miststar.WHITE_COIN.get();
            case 1 -> Miststar.BLUE_COIN.get();
            case 2 -> Miststar.PURPLE_COIN.get();
            case 3 -> Miststar.RED_COIN.get();
            default -> throw new IndexOutOfBoundsException(index);
        };
    }

    private static int index(Item item) {
        for (int i = 0; i < TYPES; i++) if (item == coin(i)) return i;
        return -1;
    }

    static boolean isCoin(Item item) { return index(item) >= 0; }

    static int count(ItemStack wallet, Item coin) {
        if (!(wallet.getItem() instanceof Wallet)) return 0;
        int i = index(coin);
        if (i < 0) return 0;
        return wallet.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt(KEYS[i]);
    }

    // 余额随钱包物品保存，手动存取和商人结算共用同一处限额
    private static int move(ItemStack wallet, Item coin, int requested, boolean into) {
        if (requested <= 0 || !(wallet.getItem() instanceof Wallet)) return 0;
        int i = index(coin);
        if (i < 0) return 0;
        int balance = count(wallet, coin);
        int amount = Math.min(requested, into ? CAPACITY - balance : balance);
        if (amount <= 0) return 0;
        int updated = into ? balance + amount : balance - amount;
        CustomData.update(DataComponents.CUSTOM_DATA, wallet, tag -> {
            if (updated == 0) tag.remove(KEYS[i]);
            else tag.putInt(KEYS[i], updated);
        });
        return amount;
    }

    static int deposit(ItemStack wallet, Item coin, int requested) { return move(wallet, coin, requested, true); }
    static int withdraw(ItemStack wallet, Item coin, int requested) { return move(wallet, coin, requested, false); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var wallet = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server && !player.isSpectator()) {
            server.openMenu(new SimpleMenuProvider((id, inv, owner) -> new WalletMenu(id, inv, hand), wallet.getHoverName()));
        }
        return InteractionResultHolder.sidedSuccess(wallet, level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        for (int i = 0; i < TYPES; i++) {
            lines.add(Component.translatable("tooltip.miststar.furball_wallet." + i, data.getInt(KEYS[i]), CAPACITY)
                    .withStyle(switch (i) {
                        case 1 -> ChatFormatting.AQUA;
                        case 2 -> ChatFormatting.LIGHT_PURPLE;
                        case 3 -> ChatFormatting.RED;
                        default -> ChatFormatting.WHITE;
                    }));
        }
        lines.add(Component.translatable("tooltip.miststar.furball_wallet.use").withStyle(ChatFormatting.GRAY));
    }
}
