package cn.miststar;

import appeng.api.behaviors.StackImportStrategy;
import appeng.api.behaviors.StackTransferContext;
import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.api.parts.PartModels;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.MEStorage;
import appeng.api.util.KeyTypeSelection;
import appeng.core.definitions.AEItems;
import appeng.parts.PartModel;
import appeng.parts.automation.ExportBusPart;
import appeng.parts.automation.ImportBusPart;
import appeng.parts.automation.StorageImportStrategy;
import appeng.parts.storagebus.StorageBusPart;
import appeng.util.prioritylist.IPartitionList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

// 复用 AE2 的总线通道、配置菜单、优先级、红石和升级卡，只在 ME 与相邻设备之间限定气相
final class AeGasBus {
    private static final Lights IN=new Lights(AeGas.IN),OUT=new Lights(AeGas.OUT),STORAGE=new Lights(AeGas.STORAGE);

    private AeGasBus() {}

    static void registerModels() {
        IN.register();
        OUT.register();
        STORAGE.register();
    }

    private record Lights(IPartModel off,IPartModel idle,IPartModel on) {
        Lights(String id) { this(model(id+"_off"),model(id+"_idle"),model(id+"_on")); }
        private static IPartModel model(String name) {
            return new PartModel(ResourceLocation.fromNamespaceAndPath("miststar","part/"+name));
        }
        void register() {
            PartModels.registerModels(off.getModels());
            PartModels.registerModels(idle.getModels());
            PartModels.registerModels(on.getModels());
        }
        IPartModel select(boolean powered,boolean active) { return !powered?off:active?on:idle; }
    }

    static final class Intake extends ImportBusPart {
        private final KeyTypeSelection fluids=new KeyTypeSelection(()->{},type->type==AEKeyType.fluids());
        private StackImportStrategy transfer;

        Intake(IPartItem<?> item) { super(item); }
        @Override public IPartModel getStaticModels() { return IN.select(isPowered(),isActive()); }
        @Override public KeyTypeSelection getKeyTypeSelection() { return fluids; }

        @Override protected boolean doBusWork(IGrid grid) {
            if (transfer==null) transfer=StorageImportStrategy.createFluid((ServerLevel)getLevel(),
                    getHost().getBlockEntity().getBlockPos().relative(getSide()),getSide().getOpposite());
            var request=new IntakeRequest(grid);
            transfer.transfer(request);
            return request.hasDoneWork();
        }

        // 反相卡仅反转气体名单，不能把相邻设备中的物品与液体也选入
        private final class IntakeRequest implements StackTransferContext {
            private final IGrid grid;
            private final IPartitionList filter=Intake.this.getFilter();
            private final int budget=getOperationsPerTick();
            private int remaining=budget;
            private boolean invert=isUpgradedWith(AEItems.INVERTER_CARD);

            IntakeRequest(IGrid grid) { this.grid=grid; }
            @Override public IStorageService getInternalStorage() { return grid.getStorageService(); }
            @Override public IEnergySource getEnergySource() { return grid.getEnergyService(); }
            @Override public IActionSource getActionSource() { return source; }
            @Override public int getOperationsRemaining() { return remaining; }
            @Override public void setOperationsRemaining(int count) { remaining=count; }
            @Override public void reduceOperationsRemaining(long count) { remaining-=count; }
            @Override public boolean hasOperationsLeft() { return remaining>0; }
            @Override public boolean hasDoneWork() { return remaining<budget; }
            @Override public boolean isKeyTypeEnabled(AEKeyType type) { return type==AEKeyType.fluids(); }
            @Override public boolean canInsert(AEItemKey key,long amount) { return false; }
            @Override public IPartitionList getFilter() { return filter; }
            @Override public boolean isInFilter(AEKey key) {
                // AE2 仅在此返回值不同于 isInverted() 时执行抽取。
                if (!hasOperationsLeft() || !AeGas.accepts(key)) return isInverted();
                return filter.isEmpty() || filter.isListed(key);
            }
            @Override public boolean isInverted() { return invert && !filter.isEmpty(); }
            @Override public void setInverted(boolean value) { invert=value; }
        }
    }

    static final class Outlet extends ExportBusPart {
        Outlet(IPartItem<?> item) { super(item); }
        @Override public IPartModel getStaticModels() { return OUT.select(isPowered(),isActive()); }

        @Override protected boolean doBusWork(IGrid grid) {
            // 通过存储卡复制来的通用总线配置也要校验，不能把普通流体交给输出策略
            for (int slot=0,count=availableSlots();slot<count;slot++) {
                var key=getConfig().getKey(slot);
                if (key!=null && !AeGas.accepts(key)) return false;
            }
            return super.doBusWork(grid);
        }

        @Override public long insertCraftedItems(ICraftingLink link,AEKey key,long count,Actionable mode) {
            return AeGas.accepts(key)?super.insertCraftedItems(link,key,count,mode):0;
        }
    }

    static final class Storage extends StorageBusPart {
        Storage(IPartItem<?> item) { super(item); }
        @Override public IPartModel getStaticModels() { return AeGasBus.STORAGE.select(isPowered(),isActive()); }

        @Override public void mountInventories(IStorageMounts mounts) {
            super.mountInventories((store,priority)->mounts.mount(new GasInventory(store),priority));
        }
    }

    // 枚举、优先选仓、模拟和实际收发都使用同一气相判定
    record GasInventory(MEStorage store) implements MEStorage {
        @Override public boolean isPreferredStorageFor(AEKey key,IActionSource source) {
            return AeGas.accepts(key) && store.isPreferredStorageFor(key,source);
        }
        @Override public long insert(AEKey key,long count,Actionable mode,IActionSource source) {
            return AeGas.accepts(key)?store.insert(key,count,mode,source):0;
        }
        @Override public long extract(AEKey key,long count,Actionable mode,IActionSource source) {
            return AeGas.accepts(key)?store.extract(key,count,mode,source):0;
        }
        @Override public void getAvailableStacks(KeyCounter out) {
            for (var entry:store.getAvailableStacks())
                if (AeGas.accepts(entry.getKey())) out.add(entry.getKey(),entry.getLongValue());
        }
        @Override public Component getDescription() { return store.getDescription(); }
    }
}
