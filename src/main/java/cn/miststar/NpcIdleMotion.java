package cn.miststar;

import cn.miststar.client.model.npc.NpcMotion;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import static net.minecraft.util.Mth.cos;
import static net.minecraft.util.Mth.sin;

final class NpcIdleMotion {
    private interface Motion {
        void apply(ModelPart part, float phase, float weight);
    }

    private record Track(ModelPart part, Motion motion) {}

    private final NpcMotion rig;
    private final List<Track> tracks = new ArrayList<>();
    private final List<Track> gills = new ArrayList<>();
    private final float rate;

    NpcIdleMotion(NpcMotion rig, NpcRole role) {
        this.rig = rig;
        boolean xihai = role.race.equals("xihai"), xinyu = role.race.equals("xinyu");
        boolean qiyue = role.race.equals("qiyue"), hengguang = role.race.equals("hengguang");
        // 昕羽随实际悬浮起伏，其余族与手办一样每八秒顾盼一次、呼吸两次
        rate = xinyu ? .045F : Mth.PI / 80F;
        float look = xinyu ? .23F : hengguang ? .08F : .15F;
        add("body", (p, t, w) -> {
            p.xRot += w * (xinyu ? .055F : .03F) * sin(2*t);
            p.yRot += w * .018F * sin(t);
            p.zRot += w * (xinyu ? .045F : .025F) * sin(t);
        });
        if (!xinyu) add("neck", (p, t, w) -> {
            p.yRot += w * (hengguang ? .02F : .04F) * sin(t - .4F);
            p.xRot += w * .018F * sin(2*t - .4F);
            p.zRot -= w * .018F * sin(t - .3F);
        });
        add("head", (p, t, w) -> {
            p.yRot += w * look * sin(t - .6F);
            p.xRot += w * ((qiyue ? -.038F : 0F) + .045F * sin(2*t - .8F));
            p.zRot += w * (xinyu ? .09F : .04F) * sin(t - .9F);
        });
        for (int side : new int[]{1, -1}) {
            String prefix = side == 1 ? "left_" : "right_";
            String suffix = side == 1 ? "L" : "R";
            int outward = hengguang ? -side : side;
            add(xihai ? "arm" + suffix : prefix + "arm", (p, t, w) -> {
                float phase = 2*t + side * .45F;
                p.xRot += w * (xinyu ? -.075F * sin(phase) : -.06F + .09F * sin(phase));
                p.zRot -= w * outward * (xinyu ? .03F + .115F * sin(phase - .6F) : .055F + .045F * sin(phase - .6F));
            });
            add(xihai ? "forearm" + suffix : prefix + (qiyue ? "elbow" : xinyu ? "sleeve" : "forearm"), (p, t, w) -> {
                float phase = 2*t + side * .45F;
                float bend = sin(phase - .55F);
                p.xRot += w * (xinyu ? -.09F * bend : -.07F + .06F * bend);
                if (xinyu) p.zRot -= w * outward * .085F * sin(phase - 1F);
                else p.yRot += w * outward * .04F * cos(phase);
            });
            add(xihai ? "hand" + suffix : prefix + "hand", (p, t, w) -> {
                float phase = 2*t + side * .45F;
                p.xRot += w * .09F * sin(phase - 1F);
                p.yRot += w * outward * .11F * cos(phase - .8F);
                p.zRot += w * outward * .055F * sin(phase - .7F);
            });
            if (xihai) fins(suffix, side);
            if (xinyu) floating(prefix, side);
            if (qiyue) locks(prefix, side, role == NpcRole.QIYUE_APPRENTICE);
        }
        if (qiyue && role != NpcRole.QIYUE_APPRENTICE) fall("center_fall", 6, 0);
        if (xihai) {
            add("nape0", (p, t, w) -> p.xRot += w * .16F * sin(2*t - .4F));
            add("nape1", (p, t, w) -> p.xRot += w * .22F * sin(2*t - .95F));
        }
        clothing(role);
    }

    private void add(String name, Motion motion) {
        tracks.add(new Track(rig.bone(name), motion));
    }

    private void fins(String side, int sign) {
        for (int i = 0; i < 3; i++) {
            float delay = i * .35F, curl = .9F + i * .2F, spread = sign * (i - 1) * .05F;
            gills.add(new Track(rig.bone("gill" + side + i), (p, t, w) -> {
                float open = w * sign * (.55F + .45F * sin(2*t - delay));
                p.xRot += sign * .08F * open;
                p.yRot += .28F * open;
                p.zRot -= .31F * open;
            }));
            add("finger" + side + i, (p, t, w) -> {
                float phase = 2*t + sign * .45F;
                p.xRot += w * .1F * sin(phase - curl);
                p.zRot += w * spread * sin(phase);
            });
        }
        add("thumb" + side, (p, t, w) -> {
            p.xRot += w * .08F * sin(2*t + sign * .45F - .6F);
            p.yRot += w * sign * .1F * sin(2*t + sign * .45F - .8F);
        });
    }

    private void floating(String prefix, int sign) {
        add(prefix + "leg", (p, t, w) -> p.xRot += sign * w * .105F * sin(2*t - .3F));
        add(prefix + "calf", (p, t, w) -> p.xRot += w * (.075F + sign * .09F * sin(2*t - .95F)));
        int i = 0;
        for (String name : new String[]{"cheeklock", "sidefall", "flare", "filament", "wave", "mantle"}) {
            float delay = .32F * i++ - sign * .45F;
            add(prefix + name + "_tip", (p, t, w) -> {
                p.xRot += w * .09F * sin(2*t - delay);
                p.zRot += w * .15F * sin(2*t - delay - .6F);
            });
        }
    }

    private void locks(String prefix, int sign, boolean apprentice) {
        for (int i = 0; i < (apprentice ? 1 : 3); i++) {
            int n = i;
            add(prefix + "forelock" + (i == 0 ? "" : i == 1 ? "_bend" : "_tip"), (p, t, w) -> {
                p.xRot -= w * (.024F + n * .014F) * (1 + sin(2*t + sign * .45F - n * .4F));
                p.zRot += w * (-sign * (.035F + n * .018F) + (.025F + n * .012F) * sin(2*t - n * .45F));
            });
        }
        if (apprentice) return;
        fall(prefix + "outer", 5, -sign * .2F);
        fall(prefix + "middle", 5, .31F - sign * .2F);
        fall(prefix + "inner", 5, .62F - sign * .2F);
    }

    private void fall(String prefix, int count, float phase) {
        for (int i = 0; i < count; i++) {
            float delay = i * .48F + phase, amplitude = .019F + .009F * i;
            add(prefix + i, (p, t, w) -> {
                p.xRot += w * (.018F + .016F * sin(2*t - delay));
                p.zRot += w * amplitude * sin(2*t - delay - .5F);
            });
        }
    }

    private void clothing(NpcRole role) {
        // 各职业只绑定自己的服饰和发型，所有名称解析都在模型初始化时完成
        switch (role) {
            case QIYUE_PRIEST, QIYUE_SENTINEL -> {
                boolean priest = role == NpcRole.QIYUE_PRIEST;
                add(priest ? "cloak" : "travel_cloak", (p, t, w) -> {
                    p.xRot += w * (.018F + .018F * sin(2*t - .6F));
                    p.yRot += w * .03F * sin(t);
                    p.zRot += w * .016F * sin(2*t - 1F);
                });
                ring(priest ? "drape_" : "hide_", 16, .03F, .4F);
            }
            case QIYUE_FORAGER, QIYUE_SCOUT -> ring("panels", 12, .04F, 0);
            case QIYUE_APPRENTICE -> {
                for (int i = 0; i < 3; i++) fall("ponytail_" + i + "_", 5, i * .4F);
            }
            case HENGGUANG_TRAVELER -> {
                for (int i = 0; i < 3; i++) ring("flounce_" + i + "_", 12, .07F, i * .6F);
            }
            case HENGGUANG_CHILD -> ring("fan_", 16, .07F, 0);
            case HENGGUANG_GUIDE -> ring("coat_", 14, .045F, 0);
            case HENGGUANG_PHYSICIAN -> {
                add("left_coat", (p, t, w) -> p.zRot += w * .04F * sin(2*t));
                add("right_coat", (p, t, w) -> p.zRot -= w * .04F * sin(2*t - .6F));
            }
            case XINYU_RESIDENT, XINYU_CHILD -> {
                ring("fold0_", 12, .12F, 0);
                ring("fold1_", 12, .12F, .65F);
            }
        }
        if (role.race.equals("xinyu")) add("spine_tip", (p, t, w) -> {
            p.xRot += w * .13F * sin(2*t - .6F);
            p.zRot += w * .18F * sin(2*t - 1F);
        });
    }

    private void ring(String prefix, int count, float amplitude, float delay) {
        for (int i = 0; i < count; i++) {
            float angle = 2 * Mth.PI * i / count;
            float x = -cos(angle), z = -sin(angle);
            add(prefix + i, (p, t, w) -> {
                float wave = w * amplitude * (.6F + sin(2*t - angle - delay));
                p.xRot += x * wave;
                p.zRot += z * wave;
            });
        }
    }

    void reset() {
        // pose 仅重写关键帧轨道，未录制的关节须先归位，防止连续渲染累加
        for (int i = 0; i < tracks.size(); i++) tracks.get(i).part.resetPose();
    }

    void animate(float time, float weight, float expression) {
        float phase = time * rate;
        if (weight > 0) {
            for (int i = 0; i < tracks.size(); i++) {
                Track track = tracks.get(i);
                track.motion.apply(track.part, phase, weight);
            }
        }
        // 鳃由原生咧腮轨道逐帧复位，行走时也持续换气
        for (int i = 0; i < gills.size(); i++) {
            Track track = gills.get(i);
            track.motion.apply(track.part, phase, 1F - expression);
        }
    }
}
