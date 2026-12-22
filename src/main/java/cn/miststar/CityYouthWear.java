package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class CityYouthWear {
    final ModelPart head, body;
    final ResourceLocation texture;

    CityYouthWear(String id, int atlas) {
        texture = Cocoon.id("textures/entity/npc/" + id + ".png");
        var crown = new Detail(atlas);
        var coat = new Detail(atlas);
        boolean second = id.endsWith("_b");
        switch (id) {
            case "xihai_child", "xihai_child_b" -> {
                // 颅甲沿两侧上翻，短鳍在鳃叶后面，不遮住开合的鳃缝
                for (int s : new int[]{-1, 1}) {
                    for (int i = 0; i < 3; i++) {
                        crown.box(1, s*(4.13F+i*.46F), -7.2F+i*.86F, -2.32F+i*.68F, 1.52F, 1.12F, 3.78F, s*.31F);
                        crown.box(i == 1 ? 2 : 5, s*(4.38F+i*.46F), -7.51F+i*.86F, -2.49F+i*.68F, 1.15F, .64F, 3.59F, s*.31F);
                    }
                    crown.box(2, s*4.88F, -2.7F, 1.56F, .76F, 2.84F, 2.17F, s*.32F);
                    crown.box(0, s*5.26F, -2.12F, 1.84F, .44F, 1.95F, 1.79F, s*.32F);
                }
                if (second) {
                    coat.book(-3.55F, -3.18F, -6.35F, 1.42F);
                    crown.box(7, 0, -7.82F, -5.58F, 1.5F, 1.03F, .55F, .78F);
                } else {
                    coat.loop(-3.5F, -3.7F, -6.37F, 1.55F);
                    coat.box(2, -3.14F, -1.65F, -6.47F, .46F, 2.68F, .47F, -.3F);
                }
            }
            case "xinyu_child", "xinyu_child_b" -> {
                for (int s : new int[]{-1, 1}) {
                    crown.bow(s*2.27F, -3.61F, -.99F, second ? .8F : .61F);
                    crown.box(2, s*2.53F, -2.18F, -.80F, .24F, s == 1 ? 2.65F : 1.86F, .3F, -.16F*s);
                }
                coat.box(1, 0, -3.64F, 0, 3.12F, .68F, 2.72F, .07F);
                coat.box(2, -.36F, -3.26F, -1.35F, 1.92F, .22F, .21F, .27F);
                coat.box(3, .72F, -2.06F, -1.45F, .58F, 2.94F, .23F, -.23F);
                if (second) coat.scroll(-1.4F, -.52F, -1.41F, .73F);
                else coat.bag(-1.12F, -.08F, -1.39F, .81F);
            }
            case "qiyue_child", "qiyue_child_b" -> {
                crown.bow(second ? -2.17F : 2.17F, -3.85F, -1.12F, .68F);
                if (second) {
                    coat.box(4, 0, -2.36F, -1.46F, .52F, 5.08F, .18F, -.57F);
                    coat.bag(1.06F, -.06F, -1.64F, .89F);
                } else {
                    coat.book(.48F, -1.56F, -1.88F, .97F);
                    coat.box(4, -.88F, -1.81F, -2.15F, .19F, 2.48F, .21F, .17F);
                }
            }
            case "hengguang_young", "hengguang_young_b" -> {
                if (second) {
                    for (int s : new int[]{-1, 1}) {
                        crown.box(2, 1.96F+s*.54F, -3.44F, -1.95F, .23F, 1.18F, .31F, 0);
                        crown.box(3, 1.96F, -3.44F+s*.54F, -1.95F, .98F, .23F, .3F, 0);
                    }
                    coat.bow(0, -2.11F, -1.52F, .83F);
                } else {
                    crown.leaves(-2.12F, -3.15F, -1.83F, .92F);
                    coat.leaves(.49F, -1.86F, -1.49F, .63F);
                }
            }
            case "city_teacher" -> coat.book(-3.55F, -5.44F, -6.72F, 1.63F);
            case "city_scholar" -> {
                coat.scroll(-4.18F, -4.44F, -6.41F, 1.32F);
                coat.scroll(-2.72F, -4.95F, -6.59F, 1.16F);
            }
            case "city_engineer" -> {
                coat.loop(3.11F, -6.14F, -6.62F, 1.69F);
                coat.box(7, 3.32F, -6.52F, -7.03F, .32F, 1.42F, .32F, .68F);
            }
            case "city_pilgrim" -> {
                coat.loop(0, -2.05F, -3.16F, 1.13F);
                coat.box(7, 0, -1.19F, -3.27F, .58F, .58F, .35F, .78F);
            }
            case "city_tailor" -> {
                coat.scroll(1.44F, -.13F, -2.14F, .97F);
                coat.box(7, .81F, -.18F, -2.5F, .13F, 2.74F, .12F, -.17F);
                coat.box(2, .61F, -1.43F, -2.53F, .36F, .38F, .28F, 0);
            }
            case "city_innkeeper" -> {
                coat.box(3, 0, 1.13F, -2.11F, 3.74F, 2.91F, .36F, 0);
                coat.box(4, 0, .26F, -2.33F, 3.73F, .43F, .17F, 0);
                coat.bow(-1.39F, .33F, -2.45F, .78F);
            }
            case "city_trader" -> coat.bag(-1.56F, .38F, -2.24F, 1.08F);
            case "city_fisher" -> {
                coat.loop(-1.16F, -.36F, -2.24F, .89F);
                coat.box(5, -.27F, .66F, -2.52F, .37F, .81F, .36F, -.24F);
                coat.box(7, -.15F, 1.04F, -2.53F, .31F, .34F, .34F, -.24F);
            }
            case "city_shipwright" -> {
                coat.box(4, -1.41F, -1.51F, -1.63F, .33F, 3.19F, .31F, .15F);
                coat.box(2, -.91F, -.11F, -1.63F, 1.67F, .31F, .3F, .15F);
                coat.box(6, -.74F, -.14F, -1.81F, .2F, .23F, .12F, .15F);
            }
            case "city_researcher" -> {
                coat.box(3, -.94F, -1.52F, -1.72F, 1.28F, 1.55F, .29F, .12F);
                coat.loop(-.73F, -1.89F, -1.93F, .56F);
                coat.box(4, -.23F, -1.19F, -2.05F, .24F, 1.05F, .19F, -.58F);
            }
            case "city_machinist" -> {
                coat.loop(.77F, -2.03F, -1.63F, .77F);
                coat.box(7, .65F, -2.23F, -1.82F, .15F, .66F, .16F, -.51F);
                coat.box(4, .77F, -.86F, -1.62F, .41F, 1.08F, .29F, 0);
            }
            case "city_botanist" -> {
                coat.bag(-1.05F, -.49F, -1.68F, .86F);
                coat.leaves(-1.17F, -1.24F, -1.84F, 1.15F);
            }
        }
        head = crown.bake();
        body = coat.bake();
    }

    private static final class Detail {
        private final MeshDefinition mesh = new MeshDefinition();
        private final int atlas;
        private final List<float[]> scales = new ArrayList<>();

        Detail(int atlas) { this.atlas = atlas; }

        private void box(int color, float x, float y, float z, float width, float height, float depth, float tilt) {
            // 与 city_youth.py 图集底部八种独立材质对应
            mesh.getRoot().addOrReplaceChild("piece" + scales.size(),
                    CubeListBuilder.create().texOffs(color*24, atlas-24).addBox(-2, -4, -2, 4, 8, 4),
                    PartPose.offsetAndRotation(x, y, z, 0, 0, tilt));
            scales.add(new float[]{width/4, height/8, depth/4});
        }

        private ModelPart bake() {
            ModelPart part = LayerDefinition.create(mesh, atlas, atlas).bakeRoot();
            for (int i = 0; i < scales.size(); i++) {
                ModelPart piece = part.getChild("piece" + i);
                float[] scale = scales.get(i);
                piece.xScale = scale[0];
                piece.yScale = scale[1];
                piece.zScale = scale[2];
            }
            return part;
        }

        private void bow(float x, float y, float z, float r) {
            for (int side : new int[]{-1, 1}) {
                box(5, x+side*.67F*r, y, z, 1.09F*r, .82F*r, .53F*r, -side*.48F);
                box(3, x+side*.39F*r, y+.56F*r, z, .41F*r, 1.24F*r, .28F*r, -side*.4F);
            }
            box(2, x, y, z-.18F*r, .73F*r, .67F*r, .58F*r, .35F);
        }

        private void leaves(float x, float y, float z, float r) {
            box(5, x-.46F*r, y-.38F*r, z, .62F*r, 1.27F*r, .29F*r, -.64F);
            box(3, x+.37F*r, y-.61F*r, z, .48F*r, 1.32F*r, .34F*r, .56F);
            box(2, x, y, z-.14F*r, .44F*r, .51F*r, .39F*r, .74F);
        }

        private void book(float x, float y, float z, float r) {
            box(6, x, y, z, 2.4F*r, 2.85F*r, .64F*r, 0);
            box(3, x+.07F*r, y, z-.2F*r, 2.02F*r, 2.58F*r, .48F*r, 0);
            box(0, x, y, z-.48F*r, 2.37F*r, 2.78F*r, .17F*r, 0);
            box(2, x-.83F*r, y, z-.59F*r, .28F*r, 2.81F*r, .18F*r, 0);
            box(7, x+.28F*r, y-.3F*r, z-.59F*r, .83F*r, .49F*r, .13F*r, 0);
        }

        private void bag(float x, float y, float z, float r) {
            box(1, x, y, z, 2.19F*r, 1.94F*r, 1.1F*r, 0);
            box(4, x, y-.53F*r, z-.37F*r, 2.37F*r, 1.01F*r, .62F*r, 0);
            box(2, x, y+.03F*r, z-.68F*r, .49F*r, .57F*r, .23F*r, 0);
        }

        private void loop(float x, float y, float z, float r) {
            for (int i = 0; i < 8; i++) {
                float t = i*Mth.PI/4;
                box(i < 4 ? 2 : 4, x + r*Mth.cos(t), y + r*Mth.sin(t), z, .38F*r, .85F*r, .44F*r, t);
            }
        }

        private void scroll(float x, float y, float z, float r) {
            box(3, x, y, z, .93F*r, 2.69F*r, .89F*r, 0);
            box(5, x, y, z, 1.01F*r, .43F*r, 1.02F*r, 0);
            for (int s : new int[]{-1, 1}) box(4, x, y+s*1.42F*r, z, 1.18F*r, .29F*r, 1.13F*r, 0);
        }
    }
}
