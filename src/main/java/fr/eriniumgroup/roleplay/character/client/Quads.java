package fr.eriniumgroup.roleplay.character.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.eriniumgroup.roleplay.character.appearance.Cuboids;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;

/** Envoie des faces de cuboïdes (cheveux, vêtements) au rendu des entités. */
public final class Quads {

    private Quads() {
    }

    public static void draw(List<Cuboids.Quad> quads, PoseStack pose, VertexConsumer out, int light, int overlay) {
        Matrix4f position = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        for (Cuboids.Quad quad : quads) {
            float[] c = quad.corners();
            for (int i = 0; i < 4; i++) {
                out.vertex(position, c[i * 5], c[i * 5 + 1], c[i * 5 + 2]).color(255, 255, 255, 255)
                        .uv(c[i * 5 + 3], c[i * 5 + 4]).overlayCoords(overlay).uv2(light)
                        .normal(normal, quad.nx(), quad.ny(), quad.nz()).endVertex();
            }
        }
    }
}
