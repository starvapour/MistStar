package cn.miststar;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class StasisEchoRenderer extends EntityRenderer<StasisEcho> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StasisEcho.TYPE.get(),StasisEchoRenderer::new);
        NeoForge.EVENT_BUS.addListener(StasisEchoRenderer::hidePlayerName);
    }

    private static void hidePlayerName(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Projection) event.setCanRender(TriState.FALSE);
    }

    private StasisEchoRenderer(EntityRendererProvider.Context context) {super(context);}

    // 罐内与残影共用同一份姿态和装备，按玩家身份查找当前外观
    static AbstractClientPlayer preview(ClientLevel level,CompoundTag data) {
        var look=data.getCompound("PlayerLook");
        var id=look.hasUUID("SkinId")?look.getUUID("SkinId"):Util.NIL_UUID;
        var profile=new GameProfile(id,look.getString("Name"));
        if (look.contains("Texture")) {
            profile.getProperties().put("textures",new Property("textures",look.getString("Texture"),
                    look.contains("Signature")?look.getString("Signature"):null));
        }
        return new Projection(level,profile,look,data);
    }

    static void drawPlayer(AbstractClientPlayer player,float yaw,PoseStack pose,MultiBufferSource buffers,int light) {
        if (StasisAppearance.draw(player,yaw,pose,buffers,light)) return;
        var renderer=Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        var offset=renderer.getRenderOffset(player,1);
        pose.pushPose();
        pose.translate(offset.x,offset.y,offset.z);
        renderer.render(player,yaw,1,pose,buffers,light);
        pose.popPose();
    }

    private static AbstractClientPlayer projection(StasisEcho echo) {
        if (echo.projection==null) echo.projection=preview((ClientLevel)echo.level(),echo.appearance());
        return (AbstractClientPlayer)echo.projection;
    }

    @Override public ResourceLocation getTextureLocation(StasisEcho echo) {
        if (!echo.appearance().contains("PlayerLook")) return DefaultPlayerSkin.get(echo.getUUID()).texture();
        return projection(echo).getSkin().texture();
    }

    @Override public void render(StasisEcho echo,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (!echo.appearance().contains("PlayerLook")) return;
        var player=projection(echo);
        drawPlayer(player,player.yBodyRot,pose,buffers,light);
        super.render(echo,yaw,partial,pose,buffers,light);
    }

    private static final class Projection extends RemotePlayer {
        private final PlayerSkin fallback;
        private final CompletableFuture<PlayerSkin> skin;

        Projection(ClientLevel level,GameProfile profile,CompoundTag look,CompoundTag data) {
            super(level,profile);
            fallback=DefaultPlayerSkin.get(profile);
            skin=Minecraft.getInstance().getSkinManager().getOrLoad(profile).exceptionally(error->fallback);
            getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION,look.getByte("Layers"));
            setMainArm(look.getBoolean("Left")?HumanoidArm.LEFT:HumanoidArm.RIGHT);
            setPose(Pose.BY_ID.apply(look.getInt("Pose")));
            for (var slot:EquipmentSlot.values()) {
                if (!look.contains(slot.getName())) continue;
                var id=ResourceLocation.tryParse(look.getString(slot.getName()));
                if (id!=null) setItemSlot(slot,new ItemStack(BuiltInRegistries.ITEM.get(id)));
            }
            tickCount=data.getInt("StasisAge");
            yBodyRot=yBodyRotO=data.getFloat("StasisBody");
            yHeadRot=yHeadRotO=data.getFloat("StasisHead");
            moveTo(0,0,0,yHeadRot,data.getFloat("StasisPitch"));
            attackAnim=oAttackAnim=data.getFloat("StasisSwing");
            walkAnimation.update(data.getFloat("StasisWalk"),1);
            walkAnimation.setSpeed(data.getFloat("StasisSpeed"));
        }

        @Override public PlayerSkin getSkin() {
            var current=level().getPlayerByUUID(getUUID());
            if (current instanceof AbstractClientPlayer player && player!=this && !(player instanceof Projection))
                return player.getSkin();
            var connection=Minecraft.getInstance().getConnection();
            var info=connection==null?null:connection.getPlayerInfo(getUUID());
            if (info!=null && getGameProfile().getProperties().get("textures").isEmpty()) return info.getSkin();
            return skin==null?DefaultPlayerSkin.get(getGameProfile()):skin.getNow(fallback);
        }
        @Override public boolean isSpectator() {return false;}
        @Override public boolean isCreative() {return false;}
        @Override public float getSwimAmount(float partial) {return hasPose(Pose.SWIMMING)?1:0;}
        @Override public boolean isFallFlying() {return hasPose(Pose.FALL_FLYING);}
        @Override public int getFallFlyingTicks() {return isFallFlying()?10:0;}
    }
}
