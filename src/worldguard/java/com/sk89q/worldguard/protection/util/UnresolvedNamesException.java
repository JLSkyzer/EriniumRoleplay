/*
 * WorldGuard, a suite of tools for Minecraft
 * Copyright (C) sk89q <http://www.sk89q.com>
 * Copyright (C) WorldGuard team and contributors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License
 * for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package com.sk89q.worldguard.protection.util;

import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldguard.util.Texts;

/**
 * Thrown when there are unresolved names.
 */
public class UnresolvedNamesException extends Exception {

    /* Erinium : la faute dite par une clé de traduction. */
    private transient Component component;

    public UnresolvedNamesException() {
    }

    public static UnresolvedNamesException of(String key, Object... args) {
        UnresolvedNamesException unresolved = new UnresolvedNamesException(key);
        unresolved.component = Texts.of(key, args);
        return unresolved;
    }

    public Component component() {
        return component != null ? component : TextComponent.of(String.valueOf(getMessage()));
    }

    public UnresolvedNamesException(String message) {
        super(message);
    }

    public UnresolvedNamesException(String message, Throwable cause) {
        super(message, cause);
    }

    public UnresolvedNamesException(Throwable cause) {
        super(cause);
    }
}
