package cn.miststar;

import net.minecraft.server.level.ServerPlayer;

final class AccidentGuide {
    static final String PAGE="nuclear_accident";

    private AccidentGuide() {}

    static void expose(ServerPlayer player) { Survey.unlock(player,PAGE); }

    static void witness(ServerPlayer player) { Wildlife.award(player,PAGE); }
}
