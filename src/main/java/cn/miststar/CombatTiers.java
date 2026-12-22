package cn.miststar;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;

final class CombatTiers {
    private CombatTiers() {}

    // 只覆盖需要补强的属性，保留物种原有的体型、追踪距离与击退抗性
    static AttributeSupplier.Builder apply(String id,AttributeSupplier.Builder base) {
        return switch (id) {
            // T3
            case "ancient_drill_crab" -> base.add(Attributes.ATTACK_DAMAGE,14);
            case "cavern_mantis_crab" -> base.add(Attributes.ATTACK_DAMAGE,12);
            case "echo_basin_whale" -> base.add(Attributes.ATTACK_DAMAGE,12).add(Attributes.ARMOR,8);
            case "steppe_carapace_runner" -> base.add(Attributes.ATTACK_DAMAGE,12);
            case "groundshield_wing_beast" -> base.add(Attributes.MAX_HEALTH,72).add(Attributes.ATTACK_DAMAGE,15)
                    .add(Attributes.ARMOR,8);
            case "conetooth_cave_fish" -> base.add(Attributes.ATTACK_DAMAGE,13).add(Attributes.ARMOR,7);
            case "footmaw_drake" -> base.add(Attributes.MAX_HEALTH,68).add(Attributes.ATTACK_DAMAGE,13)
                    .add(Attributes.ARMOR,7).add(Attributes.MOVEMENT_SPEED,.22);
            case "wheelface_beast" -> base.add(Attributes.ATTACK_DAMAGE,12).add(Attributes.ARMOR,6)
                    .add(Attributes.MOVEMENT_SPEED,.21);
            // T2
            case "mistjaw_drake" -> base.add(Attributes.ATTACK_DAMAGE,8);
            case "stonehide" -> base.add(Attributes.MAX_HEALTH,36).add(Attributes.ATTACK_DAMAGE,8);
            case "blue_spine_drake" -> base.add(Attributes.MAX_HEALTH,28).add(Attributes.ARMOR,3);
            case "pale_hover_orb" -> base.add(Attributes.MAX_HEALTH,24).add(Attributes.ATTACK_DAMAGE,7)
                    .add(Attributes.ARMOR,2);
            case "crimson_ring_dragonbird" -> base.add(Attributes.MAX_HEALTH,30).add(Attributes.ATTACK_DAMAGE,9)
                    .add(Attributes.ARMOR,3);
            case "tripod_mantid" -> base.add(Attributes.MAX_HEALTH,28).add(Attributes.ATTACK_DAMAGE,7)
                    .add(Attributes.ARMOR,4);
            case "shatterbone_squid" -> base.add(Attributes.ATTACK_DAMAGE,9).add(Attributes.ARMOR,4);
            case "cavitation_eel" -> base.add(Attributes.ATTACK_DAMAGE,10).add(Attributes.ARMOR,3);
            case "prismatic_reef_shark" -> base.add(Attributes.MAX_HEALTH,32).add(Attributes.ATTACK_DAMAGE,8)
                    .add(Attributes.ARMOR,3);
            case "bladefin_pelagic_fish" -> base.add(Attributes.ATTACK_DAMAGE,10).add(Attributes.ARMOR,5);
            case "bipolar_eel" -> base.add(Attributes.MAX_HEALTH,26).add(Attributes.ATTACK_DAMAGE,7)
                    .add(Attributes.ARMOR,2);
            case "glacier_shadow_beast" -> base.add(Attributes.MAX_HEALTH,32).add(Attributes.ATTACK_DAMAGE,8)
                    .add(Attributes.ARMOR,3).add(Attributes.MOVEMENT_SPEED,.3);
            case "white_ridge" -> base.add(Attributes.MAX_HEALTH,26).add(Attributes.ATTACK_DAMAGE,6)
                    .add(Attributes.ARMOR,2);
            case "fishing_beast" -> base.add(Attributes.ATTACK_DAMAGE,7).add(Attributes.ARMOR,3)
                    .add(Attributes.MOVEMENT_SPEED,.25);
            case "ruststone_creature" -> base.add(Attributes.MOVEMENT_SPEED,.11);
            case "ember_roller" -> base.add(Attributes.MAX_HEALTH,24).add(Attributes.ATTACK_DAMAGE,6)
                    .add(Attributes.ARMOR,4);
            case "skeletal_hand_insect" -> base.add(Attributes.MAX_HEALTH,24).add(Attributes.ATTACK_DAMAGE,6)
                    .add(Attributes.ARMOR,3).add(Attributes.MOVEMENT_SPEED,.27);
            case "taiji_bird" -> base.add(Attributes.MAX_HEALTH,26).add(Attributes.ARMOR,2);
            case "snowdisc_quadruped" -> base.add(Attributes.MAX_HEALTH,28).add(Attributes.ARMOR,3)
                    .add(Attributes.ATTACK_DAMAGE,8);
            case "ice_burrower" -> base.add(Attributes.MAX_HEALTH,24).add(Attributes.ATTACK_DAMAGE,6)
                    .add(Attributes.ARMOR,2).add(Attributes.MOVEMENT_SPEED,.25);
            // T1
            case "silkbind_spider" -> base.add(Attributes.MAX_HEALTH,10).add(Attributes.ATTACK_DAMAGE,3)
                    .add(Attributes.MOVEMENT_SPEED,.26);
            case "darkeye_vault_runner" -> base.add(Attributes.ATTACK_DAMAGE,4);
            case "green_vine_snake" -> base.add(Attributes.MAX_HEALTH,10).add(Attributes.MOVEMENT_SPEED,.23);
            case "mirror_snake" -> base.add(Attributes.ATTACK_DAMAGE,4);
            case "abyssal_needle_swimmer" -> base.add(Attributes.MAX_HEALTH,10).add(Attributes.ATTACK_DAMAGE,3);
            case "prism_beetle" -> base.add(Attributes.MAX_HEALTH,10).add(Attributes.ATTACK_DAMAGE,4)
                    .add(Attributes.ARMOR,1).add(Attributes.MOVEMENT_SPEED,.15);
            case "crooked_tube_gnat" -> base.add(Attributes.MAX_HEALTH,10).add(Attributes.ATTACK_DAMAGE,3)
                    .add(Attributes.MOVEMENT_SPEED,.22);
            case "riffle_grappler" -> base.add(Attributes.MAX_HEALTH,12).add(Attributes.ARMOR,1)
                    .add(Attributes.MOVEMENT_SPEED,.2);
            case "cannon_lobe_fish" -> base.add(Attributes.MAX_HEALTH,14).add(Attributes.ATTACK_DAMAGE,5)
                    .add(Attributes.ARMOR,1);
            case "radiant_sea_scorpion" -> base.add(Attributes.MAX_HEALTH,12).add(Attributes.ATTACK_DAMAGE,3)
                    .add(Attributes.ARMOR,2);
            default -> base;
        };
    }

    static float damage(Mob mob) {
        var attack=mob.getAttribute(Attributes.ATTACK_DAMAGE);
        return attack!=null && attack.getValue()>0?(float)attack.getValue():2;
    }
}
