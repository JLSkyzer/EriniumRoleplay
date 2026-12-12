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
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin justifie (ARCHITECTURE.md section 7) : Hook manquant : MCEF doit faire avancer la boucle de messages de Chromium a chaque image rendue, avant le rendu. Cible : GameRenderer#render (Forge 47, Minecraft 1.20.1).
 * Source : MCEF 2.1.6 (CinemaMod), LGPL-2.1, modifie pour EriniumRoleplay.
 */
@Mixin(GameRenderer.class)
public class CefRenderUpdateMixin {
    @Inject(at = @At("HEAD"), method = "render")
    public void preRender(float partialTicks, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        if (MCEF.isInitialized()) {
            MCEF.pumpExternalFrames(System.nanoTime());
            MCEF.getApp().getHandle().N_DoMessageLoopWork();
        }
    }
}
