package cn.miststar;

import net.minecraft.nbt.CompoundTag;

record BossRespawn(long deadline,boolean waitForExit) {
    static final BossRespawn READY=new BossRespawn(0,false);

    static BossRespawn after(long now) {
        int seconds=FlowingCrystal.BOSS_RESPAWN_SECONDS.get();
        return seconds==0 ? new BossRespawn(0,true) : new BossRespawn(now+seconds*1000L,false);
    }

    static BossRespawn load(CompoundTag tag) {
        return new BossRespawn(tag.getLong("Deadline"),tag.getBoolean("WaitForExit"));
    }

    void save(CompoundTag tag) {
        tag.putLong("Deadline",deadline);
        tag.putBoolean("WaitForExit",waitForExit);
    }
}
