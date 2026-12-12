/*
 *     MCEF (Minecraft Chromium Embedded Framework)
 *     Copyright (C) 2023 CinemaMod Group
 *
 *     This library is free software; you can redistribute it and/or
 *     modify it under the terms of the GNU Lesser General Public
 *     License as published by the Free Software Foundation; either
 *     version 2.1 of the License, or (at your option) any later version.
 *
 *     This library is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 *     Lesser General Public License for more details.
 *
 *     You should have received a copy of the GNU Lesser General Public
 *     License along with this library; if not, write to the Free Software
 *     Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301
 *     USA
 */

package fr.eriniumgroup.roleplay.mixin.client;

import fr.eriniumgroup.roleplay.client.web.mcef.MCEF;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEFDownloader;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEFPlatform;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEFSettings;
import fr.eriniumgroup.roleplay.client.web.mcef.internal.MCEFDownloadListener;
import net.minecraft.client.resources.ClientPackSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.io.IOException;

/**
 * <p>
 * mcef.libraries.path is where MCEF will store any required binaries. By default,
 * /path/to/.minecraft/mods/mcef-libraries.
 * <p>
 * jcef.path is the location of the standard java-cef bundle. By default,
 * /path/to/mcef-libraries/<normalized platform name> where normalized platform name comes from
 * {@link MCEFPlatform#getNormalizedName()}. This is what java-cef uses internally to find the
 * installation. Also see {@link org.cef.CefApp}.
 */
/**
 * Mixin justifie (ARCHITECTURE.md section 7) : aucun evenement Forge n'est assez precoce pour fixer le dossier des natifs
 * de Chromium et lancer leur telechargement avant le chargement des ressources. Cible : le bloc statique de
 * ClientPackSource (Forge 47, Minecraft 1.20.1).
 * Source : MCEF 2.1.6 (CinemaMod), LGPL-2.1, modifie pour EriniumRoleplay.
 */
@Mixin(ClientPackSource.class)
public class CefDownloadMixin {
    @Unique
    private static void setupLibraryPath() throws IOException {
        final File mcefLibrariesDir;

        // Check for development environment
        // TODO: handle eclipse/others
        // i.e. mcef-repo/forge/build
        File buildDir = new File("../build");
        if (buildDir.exists() && buildDir.isDirectory()) {
            mcefLibrariesDir = new File(buildDir, "mcef-libraries/");
        } else {
            mcefLibrariesDir = new File("mods/mcef-libraries/");
        }

        mcefLibrariesDir.mkdirs();

        System.setProperty("mcef.libraries.path", mcefLibrariesDir.getCanonicalPath());
        System.setProperty("jcef.path", new File(mcefLibrariesDir, MCEFPlatform.getPlatform().getNormalizedName()).getCanonicalPath());
    }

    @Inject(at = @At("HEAD"), method = "<clinit>")
    private static void sinit(CallbackInfo callbackInfo) {
        try {
            setupLibraryPath();
        } catch (IOException e) {
            e.printStackTrace();
        }

        Thread downloadThread = new Thread(() -> {
            String javaCefCommit;

            try {
                javaCefCommit = MCEF.getJavaCefCommit();
            } catch (IOException e) {
                e.printStackTrace();
                return;
            }

            MCEF.getLogger().info("java-cef commit: " + javaCefCommit);

            MCEFSettings settings = MCEF.getSettings();

            // Erinium : « skip-download » ne touche plus au reseau. L'original telechargeait quand meme la somme de
            // controle et declarait MCEF en echec sans reseau ni miroir ; or ce reglage sert justement aux lancements
            // hors ligne (banc de cadence, essais) dont les natifs sont deja dans mcef-libraries.
            if (settings.isSkipDownload()) {
                MCEF.getLogger().info("skip-download : aucun telechargement de JCEF");
                MCEFDownloadListener.INSTANCE.setDone(true);
                return;
            }

            MCEFDownloader downloader = new MCEFDownloader(settings.getDownloadMirror(), javaCefCommit, MCEFPlatform.getPlatform());

            boolean downloadJcefBuild;

            // We always download the checksum for the java-cef build
            // We will compare this with mcef-libraries/<platform>.tar.gz.sha256
            // If the contents of the files differ (or it doesn't exist locally), we know we need to redownload JCEF
            try {
                downloadJcefBuild = !downloader.downloadJavaCefChecksum();
            } catch (IOException e) {
                MCEF.getLogger().error("Failed to download JCEF checksum.", e);
                MCEFDownloadListener.INSTANCE.setFailed(true);
                return;
            }

            // Ensure the mcef-libraries directory exists
            // If not, we want to try redownloading
            File mcefLibrariesDir = new File(System.getProperty("mcef.libraries.path"));
            downloadJcefBuild |= !mcefLibrariesDir.exists();

            if (downloadJcefBuild && !settings.isSkipDownload()) {
                try {
                    downloader.downloadJavaCefBuild();
                } catch (IOException e) {
                    MCEF.getLogger().error("Failed to download JCEF.", e);
                    MCEFDownloadListener.INSTANCE.setFailed(true);
                    return;
                }

                downloader.extractJavaCefBuild(true);
            }

            MCEFDownloadListener.INSTANCE.setDone(true);
        });
        downloadThread.start();
    }
}
