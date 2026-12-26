package cn.miststar;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class AccessoryMenu extends RecipeBookMenu<CraftingInput,CraftingRecipe> {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    private static final DeferredHolder<MenuType<?>,MenuType<AccessoryMenu>> MENU=MENUS.register("accessories",
            ()->new MenuType<>(AccessoryMenu::new,FeatureFlags.VANILLA_SET));
    private static final List<String> TYPES=List.of("curio","head","necklace","back","body","bracelet",
            "hands","ring","ring","belt","charm","charm");
    private static final List<TagKey<Item>> TAGS=TYPES.stream().map(name->TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("curios",name))).toList();
    static final int COUNT=TYPES.size(), FIRST=46;
    private final Player owner;
    private final InventoryMenu base;
    private final Accessories.Gear gear;

    static void register(IEventBus bus) { MENUS.register(bus); }
    static MenuType<AccessoryMenu> menu() { return MENU.get(); }
    static String type(int index) { return TYPES.get(index); }
    static int ordinal(int index) { return index-TYPES.indexOf(type(index)); }

    static boolean accepts(int index,ItemStack item) {
        if (item.isEmpty()) return false;
        if (index!=0) return item.is(TAGS.get(index)) || item.is(TAGS.getFirst());
        for (var tag:TAGS) if (item.is(tag)) return true;
        return false;
    }

    static List<String> categories(ItemStack item) {
        if (item.is(TAGS.getFirst())) return List.of(type(0));
        return item.getTags().filter(key->key.location().getNamespace().equals("curios"))
                .map(key->key.location().getPath()).filter(TYPES::contains).distinct().sorted().toList();
    }

    AccessoryMenu(int id,Inventory inventory) {
        super(menu(),id);
        owner=inventory.player;
        base=owner.inventoryMenu;
        gear=owner instanceof ServerPlayer server?Accessories.storage(server):new Accessories.Gear();
        // 沿用玩家原有的装备、合成格和结果槽，原版槽号及其回调保持一致
        base.slots.forEach(this::addSlot);
        for (int i=0;i<COUNT;i++) {
            addSlot(new Slot(gear,i,-43+18*(i%2),8+18*(i/2)) {
                @Override public boolean mayPlace(ItemStack stack) { return accepts(getContainerSlot(),stack); }
                @Override public int getMaxStackSize() { return 1; }
                @Override public boolean mayPickup(Player p) {
                    return p.isCreative() || !EnchantmentHelper.has(getItem(),EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
                }
            });
        }
        addDataSlot(new DataSlot() {
            @Override public int get() { return gear.hidden; }
            @Override public void set(int mask) { gear.hidden=mask; }
        });
    }

    boolean visible(int index) { return gear.visible(index); }

    @Override public boolean clickMenuButton(Player player,int index) {
        if (!stillValid(player) || index<0 || index>=COUNT || !getCarried().isEmpty()) return false;
        gear.hidden^=1<<index;
        return true;
    }

    @Override public boolean stillValid(Player player) { return player==owner && Accessories.allowed(player); }

    @Override public void clicked(int index,int button,ClickType type,Player player) {
        if (stillValid(player)) super.clicked(index,button,type,player);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index<0 || index>=slots.size()) return ItemStack.EMPTY;
        Slot slot=slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var original=stack.copy();
        if (index>=FIRST) {
            if (!moveItemStackTo(stack,9,45,false)) return ItemStack.EMPTY;
        } else {
            if (index<9 || index>=45) return base.quickMoveStack(player,index);
            var equipment=player.getEquipmentSlotForItem(stack);
            if (equipment.getType()==EquipmentSlot.Type.HUMANOID_ARMOR && !getSlot(8-equipment.getIndex()).hasItem())
                return base.quickMoveStack(player,index);
            int target=target(stack);
            if (target<0) return base.quickMoveStack(player,index);
            getSlot(FIRST+target).setByPlayer(stack.split(1));
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return original;
    }

    private int target(ItemStack stack) {
        // 与 Curios 相同，Shift 按面板顺序选择首个允许放入的空位
        for (int i=0;i<COUNT;i++) if (gear.getItem(i).isEmpty() && accepts(i,stack)) return i;
        return -1;
    }

    @Override public void removed(Player p) {
        super.removed(p);
        if (!p.level().isClientSide) base.removed(p);
    }

    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot) { return base.canTakeItemForPickAll(stack,slot); }
    @Override public void fillCraftSlotsStackedContents(StackedContents contents) { base.fillCraftSlotsStackedContents(contents); }
    @Override public void clearCraftingContent() { base.clearCraftingContent(); }
    @Override public boolean recipeMatches(RecipeHolder<CraftingRecipe> recipe) { return base.recipeMatches(recipe); }
    @Override public int getResultSlotIndex() { return base.getResultSlotIndex(); }
    @Override public int getGridWidth() { return base.getGridWidth(); }
    @Override public int getGridHeight() { return base.getGridHeight(); }
    @Override public int getSize() { return base.getSize(); }
    @Override public RecipeBookType getRecipeBookType() { return base.getRecipeBookType(); }
    @Override public boolean shouldMoveToInventory(int index) { return base.shouldMoveToInventory(index); }
}
