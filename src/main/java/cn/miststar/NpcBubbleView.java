package cn.miststar;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

@EventBusSubscriber(modid = "miststar", value = Dist.CLIENT)
public final class NpcBubbleView {
    private record Speech(long end, List<String> lines) {}
    private static final WeakHashMap<LanxingNpc, Speech> publicLines = new WeakHashMap<>();
    private static final WeakHashMap<LanxingNpc, ArrayDeque<Speech>> privateLines = new WeakHashMap<>();
    private static final WeakHashMap<LanxingNpc, Long> heard = new WeakHashMap<>();

    private static void chat(Component name, Component text) {
        Minecraft.getInstance().gui.getChat().addMessage(Component.literal("[").append(name).append("] ").append(text));
    }

    static void receive(NpcBubble.Message msg) {
        var mc = Minecraft.getInstance();
        if (NpcBubble.mode.get() == NpcBubble.Mode.bubble_only && mc.level != null
                && mc.level.getEntity(msg.id()) instanceof LanxingNpc npc && npc.distanceToSqr(mc.player) <= 144) {
            // 同一次互动可以同时收到闲聊、服务与方向反馈，每页独立计时
            var queue = privateLines.computeIfAbsent(npc, key -> new ArrayDeque<>());
            var lines = wrap(msg.text());
            long time = mc.level.getGameTime();
            if (!queue.isEmpty()) time = Math.max(time, queue.getLast().end);
            for (int i = 0; i < lines.size(); i += 2) {
                time += 80;
                queue.addLast(new Speech(time, lines.subList(i, Math.min(i + 2, lines.size()))));
            }
        } else chat(msg.name(), msg.text());
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused() || NpcBubble.mode.get() != NpcBubble.Mode.chat_only) return;
        // 即使说话者在镜头外也能收到短句，交互产生的聊天记录只给当事人
        for (var npc : mc.level.getEntitiesOfClass(LanxingNpc.class, mc.player.getBoundingBox().inflate(12))) {
            var data = npc.getEntityData();
            long end = data.get(LanxingNpc.BUBBLE_END);
            if (end <= mc.level.getGameTime() || end == heard.getOrDefault(npc, 0L) || npc.distanceToSqr(mc.player) > 144) continue;
            int listener = data.get(LanxingNpc.BUBBLE_LISTENER);
            if (listener != 0 && listener != mc.player.getId()) continue;
            heard.put(npc, end);
            chat(npc.getDisplayName(), data.get(LanxingNpc.BUBBLE_TEXT));
        }
    }

    private static List<String> wrap(Component text) {
        String s = text.getString();
        List<String> lines = new ArrayList<>();
        // 中文按字数，英文优先按词间空白换行，长句分页保留全部原文
        int limit = s.chars().anyMatch(c -> c >= 0x3000) ? 22 : 58;
        for (int i = 0; i < s.length();) {
            int end = Math.min(s.length(), i + limit);
            if (limit == 58 && end < s.length()) {
                int space = s.lastIndexOf(' ', end - 1);
                if (space > i) end = space + 1;
            }
            lines.add(s.substring(i, end));
            i = end;
        }
        return lines;
    }

    private static boolean camouflageCall(LanxingNpc npc) {
        if (npc.role() != NpcRole.QIYUE_PRIEST && npc.role() != NpcRole.QIYUE_FORAGER) return false;
        return npc.getEntityData().get(LanxingNpc.BUBBLE_TEXT).getContents()
                instanceof net.minecraft.network.chat.contents.TranslatableContents line
                && (line.getKey().endsWith(".counter") || line.getKey().endsWith(".evade") || line.getKey().endsWith(".protect_young"));
    }

    static void draw(LanxingNpc npc, float partial, PoseStack pose, MultiBufferSource buffers, Quaternionf camera, float lift) {
        var mc = Minecraft.getInstance();
        var mode = NpcBubble.mode.get();
        if (mode == NpcBubble.Mode.chat_only || mc.options.hideGui || npc.distanceToSqr(mc.player) > 144
                || npc.isInvisibleTo(mc.player) && !camouflageCall(npc)) return;
        long now = npc.level().getGameTime();
        var queue = mode == NpcBubble.Mode.bubble_only ? privateLines.get(npc) : null;
        if (queue != null) while (!queue.isEmpty() && queue.getFirst().end <= now) queue.removeFirst();
        Speech speech = queue == null ? null : queue.peekFirst();
        if (speech == null) {
            long end = npc.getEntityData().get(LanxingNpc.BUBBLE_END);
            if (end <= now) return;
            speech = publicLines.get(npc);
            if (speech == null || speech.end != end) {
                speech = new Speech(end, wrap(npc.getEntityData().get(LanxingNpc.BUBBLE_TEXT)));
                publicLines.put(npc, speech);
            }
        }
        float remaining = speech.end - now - partial;
        float fade = Mth.clamp(remaining / 10, 0, 1);
        if (fade < .02F) return;
        var lines = speech.lines;
        int first = 2 * (int)(Math.max(0, 80 - remaining) * ((lines.size() + 1) / 2) / 80);
        int count = Math.min(2, lines.size() - first);
        int width = 0;
        for (int i = 0; i < count; i++) width = Math.max(width, mc.font.width(lines.get(first + i)));
        int half = (width + 1) / 2 + 5, top = -count * 11 - 4;
        String id = npc.role().id;
        int tint = id.startsWith("xihai_") ? 0x5CC8D8 : id.startsWith("qiyue_") ? 0xDDE7F5
                : id.startsWith("xinyu_") ? 0x74B6FF : 0xE6F3EA;
        int edge = (int)(200 * fade) << 24 | tint, fill = (int)(168 * fade) << 24 | 0x101820;
        pose.pushPose();
        pose.translate(0, npc.getBbHeight() + lift + .35, 0);
        pose.mulPose(camera);
        float scale = Math.min(.018F, 3.8F / half / 2);
        pose.scale(scale, -scale, scale);
        Matrix4f matrix = pose.last().pose();
        var out = buffers.getBuffer(RenderType.textBackground());
        // 同一平面拼接圆角与内底，透明边缘不重复混色
        for (int y : new int[] {top, -1}) rect(out, matrix, -half + 2, y, half - 2, y + 1, edge);
        for (int y : new int[] {top + 1, -2}) {
            rect(out, matrix, -half + 1, y, -half + 2, y + 1, edge);
            rect(out, matrix, half - 2, y, half - 1, y + 1, edge);
            rect(out, matrix, -half + 2, y, half - 2, y + 1, fill);
        }
        rect(out, matrix, -half, top + 2, -half + 1, -2, edge);
        rect(out, matrix, half - 1, top + 2, half, -2, edge);
        rect(out, matrix, -half + 1, top + 2, half - 1, -2, fill);
        pose.translate(0, 0, .1);
        for (int i = 0; i < count; i++) {
            String line = lines.get(first + i);
            mc.font.drawInBatch(line, -mc.font.width(line) / 2F, top + 4 + i * 11, (int)(255 * fade) << 24 | 0xFFFFFF,
                    false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }

    private static void rect(VertexConsumer out, Matrix4f matrix, int x, int y, int right, int bottom, int color) {
        out.addVertex(matrix, x, y, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(matrix, x, bottom, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(matrix, right, bottom, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(matrix, right, y, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
    }
}
