package fr.eriniumgroup.roleplay.dev;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEFBrowser;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.IntBuffer;
import java.util.Locale;
import javax.imageio.ImageIO;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * Developpement seulement. Capture la texture d'un navigateur MCEF (fil de rendu) et compose une image « avant / apres »
 * (deux pages cote a cote, legendees) ecrite en PNG par un autre fil. Les images sont prises a une cadence fixe de
 * 60 par seconde : relues a 60 images par seconde, la page limitee a 30 se voit changer une image sur deux.
 */
final class FilmCapture {
    private static final int ENTETE = 56;

    private FilmCapture() {
    }

    /** Pixels ARGB de la texture du navigateur (a appeler sur le fil de rendu). */
    static Pixels lire(MCEFBrowser b) {
        RenderSystem.bindTexture(b.getRenderer().getTextureID());
        int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        IntBuffer buf = BufferUtils.createIntBuffer(w * h);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buf);
        int[] px = new int[w * h];
        buf.get(px);
        return new Pixels(w, h, px);
    }

    record Pixels(int w, int h, int[] argb) {
    }

    /** Compose et ecrit l'image numero {@code index} (fil d'ecriture). */
    static void ecrire(File dossier, int index, Pixels a, Pixels b, String legendeA, String legendeB, String temps) {
        int w = a.w();
        int h = a.h();
        BufferedImage img = new BufferedImage(2 * w, h + ENTETE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setColor(new Color(24, 24, 28));
            g.fillRect(0, 0, img.getWidth(), img.getHeight());
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            g.setColor(Color.WHITE);
            g.drawString(legendeA, 12, 36);
            g.drawString(legendeB, w + 12, 36);
            g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
            g.setColor(new Color(170, 170, 180));
            g.drawString(temps, 2 * w - 120, 50);
        } finally {
            g.dispose();
        }
        img.setRGB(0, ENTETE, w, h, opaque(a.argb()), 0, w);
        img.setRGB(w, ENTETE, w, h, opaque(b.argb()), 0, w);
        try {
            ImageIO.write(img, "png", new File(dossier, String.format(Locale.ROOT, "f%05d.png", index)));
        } catch (IOException e) {
            throw new IllegalStateException("ecriture de l'image " + index, e);
        }
    }

    private static int[] opaque(int[] argb) {
        int[] rgb = new int[argb.length];
        for (int i = 0; i < argb.length; i++) {
            rgb[i] = argb[i] | 0xFF000000;
        }
        return rgb;
    }
}
