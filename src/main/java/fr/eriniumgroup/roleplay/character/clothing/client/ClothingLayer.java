package fr.eriniumgroup.roleplay.character.clothing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.eriniumgroup.roleplay.character.appearance.Cuboids;
import fr.eriniumgroup.roleplay.character.client.Dresser;
import fr.eriniumgroup.roleplay.character.client.Quads;
import fr.eriniumgroup.roleplay.character.clothing.look.ArmorCover;
import fr.eriniumgroup.roleplay.character.clothing.look.Bone;
import fr.eriniumgroup.roleplay.character.clothing.look.Look;
import fr.eriniumgroup.roleplay.character.clothing.look.SkirtLaw;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Dessine les volumes des vêtements, chacun attaché à son os, et les pans des jupes et des manteaux d'après la pose des
 * jambes. Une pièce d'armure masque ceux du membre qu'elle couvre.
 */
public final class ClothingLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public ClothingLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (player.isInvisible()) {
            return;
        }
        Dresser.Dressed dressed = Dresser.of(player);
        if (dressed == null || dressed.look().volumes().isEmpty()) {
            return;
        }
        boolean head = armored(player, EquipmentSlot.HEAD), chest = armored(player, EquipmentSlot.CHEST);
        boolean legs = armored(player, EquipmentSlot.LEGS), feet = armored(player, EquipmentSlot.FEET);
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0);
        List<Look.Volume> volumes = dressed.look().volumes();
        for (int i = 0; i < volumes.size(); i++) {
            Look.Volume volume = volumes.get(i);
            ResourceLocation texture = dressed.volumes()[i];
            if (texture == null) {
                continue;
            }
            for (Map.Entry<Bone, List<Cuboids.Quad>> quads : volume.quads().entrySet()) {
                if (ArmorCover.hides(quads.getKey(), volume.piece().slot(), head, chest, legs, feet)) {
                    continue;
                }
                pose.pushPose();
                if (place(pose, model, quads.getKey(), dressed.look().skirt())) {
                    Quads.draw(quads.getValue(), pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light,
                            overlay);
                }
                pose.popPose();
            }
        }
    }

    private static boolean armored(AbstractClientPlayer player, EquipmentSlot slot) {
        return player.getItemBySlot(slot).getItem() instanceof ArmorItem;
    }

    /** Place le repère d'un os ; {@code false} si le membre n'est pas dessiné. */
    private static boolean place(PoseStack pose, PlayerModel<?> model, Bone bone, @Nullable SkirtLaw law) {
        ModelPart part = switch (bone) {
            case HEAD -> model.head;
            case BODY -> model.body;
            case RIGHT_ARM -> model.rightArm;
            case LEFT_ARM -> model.leftArm;
            case RIGHT_LEG -> model.rightLeg;
            case LEFT_LEG -> model.leftLeg;
            case SKIRT_FRONT, SKIRT_BACK -> null;
        };
        if (part != null) {
            if (!part.visible) {
                return false;
            }
            part.translateAndRotate(pose);
            return true;
        }
        if (!model.body.visible) {
            return false;
        }
        // La hanche suit les jambes (accroupi, elles reculent).
        pose.translate(0, (model.rightLeg.y + model.leftLeg.y) / 32, (model.rightLeg.z + model.leftLeg.z) / 32);
        if (model.riding) {
            // Assis, les deux pans suivent les cuisses.
            pose.mulPose(Axis.XP.rotation((model.rightLeg.xRot + model.leftLeg.xRot) / 2));
        } else {
            double forward = (law != null ? law : new SkirtLaw(0, 12))
                    .panel(-Math.toDegrees(model.rightLeg.xRot), -Math.toDegrees(model.leftLeg.xRot));
            pose.mulPose(Axis.XP.rotationDegrees((float) (bone == Bone.SKIRT_FRONT ? -forward : forward)));
        }
        return true;
    }

    /**
     * Ce qu'une jupe impose aux jambes : un pas plus court à la marche, et assis les genoux joints. Écartées comme le jeu
     * les met sur un siège, elles sortiraient par les côtés de la jupe et montreraient la peau peinte en sombre dessous.
     * Les jambières l'emportent : sans les pans, rien de cela ne se justifie.
     */
    public static void fitLegs(PlayerModel<?> model, AbstractClientPlayer player) {
        Dresser.Dressed dressed = Dresser.of(player);
        if (dressed == null || dressed.look().skirt() == null || armored(player, EquipmentSlot.LEGS)) {
            return;
        }
        if (model.riding) {
            model.rightLeg.yRot = model.leftLeg.yRot = 0;
            model.rightLeg.zRot = model.leftLeg.zRot = 0;
        } else {
            float stride = (float) dressed.look().skirt().stride();
            model.rightLeg.xRot *= stride;
            model.leftLeg.xRot *= stride;
        }
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    /** À la première personne : les manches et les gants sur le bras que le jeu vient de dessiner. */
    public static void arm(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           ModelPart arm, boolean right) {
        Dresser.Dressed dressed = Dresser.of(player);
        if (dressed == null) {
            return;
        }
        List<Look.Volume> volumes = dressed.look().volumes();
        for (int i = 0; i < volumes.size(); i++) {
            List<Cuboids.Quad> quads = volumes.get(i).quads().get(right ? Bone.RIGHT_ARM : Bone.LEFT_ARM);
            ResourceLocation texture = dressed.volumes()[i];
            if (quads == null || texture == null) {
                continue;
            }
            pose.pushPose();
            arm.translateAndRotate(pose);
            Quads.draw(quads, pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light,
                    OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
}
