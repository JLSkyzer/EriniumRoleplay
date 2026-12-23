package fr.eriniumgroup.roleplay.protection.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.protection.logic.LabelLayout;
import fr.eriniumgroup.roleplay.protection.logic.RegionOutline;
import fr.eriniumgroup.roleplay.protection.logic.RegionShape;
import fr.eriniumgroup.roleplay.protection.logic.RegionViewRules;
import fr.eriniumgroup.roleplay.protection.network.RegionViewPacket;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Dessine les régions reçues : des traits visibles à travers les murs, le nom de chacune sur sa paroi la plus proche,
 * et en haut à gauche celles où l'on se trouve (leur paroi la plus proche est souvent dans le dos). Tout est calculé
 * par rapport à la caméra en double précision, pour que les traits ne tremblent pas loin de l'origine.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Dist.CLIENT)
public final class RegionViewRenderer {

    /** La région où l'on se trouve, puis les autres. */
    private static final int INSIDE = 0xFFFFD933;
    private static final int OUTSIDE = 0xFF33E6FF;

    private RegionViewRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        RegionViewPacket view = visible(minecraft);
        if (view == null) {
            return;
        }
        Vec3 player = minecraft.player.getPosition(event.getPartialTick());
        lines(view.regions(), player, event.getPoseStack(), event.getCamera().getPosition());
        labels(view.regions(), player, event.getPoseStack(), event.getCamera(), minecraft);
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        RegionViewPacket view = visible(minecraft);
        if (view == null || minecraft.options.renderDebug) {
            return;
        }
        Vec3 player = minecraft.player.getPosition(event.getPartialTick());
        GuiGraphics graphics = event.getGuiGraphics();
        int y = 4;
        for (RegionShape shape : RegionViewRules.around(view.regions(), player.x, player.y, player.z)) {
            graphics.drawString(minecraft.font, Component.translatable("protection.view.here", name(shape)), 4, y, INSIDE);
            y += 10;
        }
    }

    /** La liste à dessiner : il y en a une, non vide, et elle est celle de la dimension affichée. */
    @Nullable
    private static RegionViewPacket visible(Minecraft minecraft) {
        RegionViewPacket view = ClientRegionView.view();
        return view == null || view.regions().isEmpty() || minecraft.level == null || minecraft.player == null
                || !minecraft.level.dimension().location().equals(view.dimension()) ? null : view;
    }

    private static Component name(RegionShape shape) {
        return Component.translatable("protection.view.name", shape.id(), shape.priority());
    }

    private static int color(RegionShape shape, Vec3 player) {
        return shape.contains(player.x, player.y, player.z) ? INSIDE : OUTSIDE;
    }

    private static void lines(List<RegionShape> shapes, Vec3 player, PoseStack pose, Vec3 camera) {
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.lineWidth(2.5F);
        // Sans brouillard : les parois d'une grande région sont bien au-delà de la distance d'affichage.
        float fogStart = RenderSystem.getShaderFogStart();
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();
        buffer.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        for (RegionShape shape : shapes) {
            int color = color(shape, player);
            // La ceinture est tracée à la taille du joueur.
            for (RegionOutline.Segment segment : RegionOutline.segments(shape, player.y + 1)) {
                float x1 = (float) (segment.x1() - camera.x);
                float y1 = (float) (segment.y1() - camera.y);
                float z1 = (float) (segment.z1() - camera.z);
                float x2 = (float) (segment.x2() - camera.x);
                float y2 = (float) (segment.y2() - camera.y);
                float z2 = (float) (segment.z2() - camera.z);
                Vector3f direction = new Vector3f(x2 - x1, y2 - y1, z2 - z1);
                if (direction.lengthSquared() == 0) {
                    continue;
                }
                direction.normalize();
                buffer.vertex(pose.last().pose(), x1, y1, z1).color(color)
                        .normal(pose.last().normal(), direction.x(), direction.y(), direction.z()).endVertex();
                buffer.vertex(pose.last().pose(), x2, y2, z2).color(color)
                        .normal(pose.last().normal(), direction.x(), direction.y(), direction.z()).endVertex();
            }
        }
        tesselator.end();
        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.lineWidth(1.0F);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    /** La taille d'un pixel de texte, par bloc de distance. */
    private static final float TEXT_PIXEL = 0.025F / 8;

    /** Un nom devant la caméra : où le poser, et sa place à l'écran. */
    private record Name(RegionShape shape, Vec3 offset, LabelLayout.Box box) {
    }

    private static void labels(List<RegionShape> shapes, Vec3 player, PoseStack pose, Camera camera,
                               Minecraft minecraft) {
        List<RegionOutline.Label> labels = RegionOutline.labels(shapes, player.x,
                player.y + minecraft.player.getEyeHeight(), player.z);
        List<Name> names = new ArrayList<>();
        for (int i = 0; i < shapes.size(); i++) {
            RegionOutline.Label label = labels.get(i);
            Vec3 offset = new Vec3(label.x(), label.y(), label.z()).subtract(camera.getPosition());
            double ahead = dot(offset, camera.getLookVector());
            if (ahead <= 0.1) {
                continue; // Dans le dos.
            }
            // Ramené sur un écran à un bloc de la caméra, en pixels de texte.
            double size = Math.max(offset.length(), 3) / ahead;
            double x = -dot(offset, camera.getLeftVector()) / ahead / TEXT_PIXEL;
            double top = -dot(offset, camera.getUpVector()) / ahead / TEXT_PIXEL;
            double width = (minecraft.font.width(name(shapes.get(i))) + 2) * size;
            names.add(new Name(shapes.get(i), offset, new LabelLayout.Box(x, top, width, 10 * size)));
        }
        // Le plus proche garde sa place ; le tri est stable, les régions confondues restent par priorité.
        names.sort(Comparator.comparingDouble(name -> name.offset().lengthSqr()));
        double[] lines = LabelLayout.lines(names.stream().map(Name::box).toList());
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        // SEE_THROUGH ne coupe pas le test de profondeur, il garde l'état en cours : sans ça, les murs cachent les noms.
        RenderSystem.disableDepthTest();
        for (int i = 0; i < names.size(); i++) {
            Name name = names.get(i);
            Vec3 offset = name.offset();
            // La même taille à l'écran à toute distance, sans jamais remplir la vue de près.
            float scale = TEXT_PIXEL * (float) Math.max(offset.length(), 3);
            Component text = name(name.shape());
            pose.pushPose();
            pose.translate(offset.x, offset.y, offset.z);
            pose.mulPose(camera.rotation());
            pose.scale(-scale, -scale, scale);
            float x = -minecraft.font.width(text) / 2.0F;
            float y = (float) lines[i] * 10.0F;
            // Le fond d'abord, les lettres ensuite : dessinés ensemble, le fond recouvre les lettres.
            minecraft.font.drawInBatch(text, x, y, 0x20FFFFFF, false, pose.last().pose(), buffers,
                    Font.DisplayMode.SEE_THROUGH, 0x90000000, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
            minecraft.font.drawInBatch(text, x, y, color(name.shape(), player), false, pose.last().pose(), buffers,
                    Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
            pose.popPose();
        }
        RenderSystem.enableDepthTest();
    }

    private static double dot(Vec3 offset, Vector3f axis) {
        return offset.x * axis.x() + offset.y * axis.y() + offset.z * axis.z();
    }
}
