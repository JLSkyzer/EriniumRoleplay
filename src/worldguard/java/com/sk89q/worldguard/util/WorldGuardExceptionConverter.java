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

package com.sk89q.worldguard.util;

import com.sk89q.worldguard.util.Texts;

import com.google.common.collect.ImmutableList;
import com.sk89q.minecraft.util.commands.CommandException;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.internal.command.exception.ExceptionConverterHelper;
import com.sk89q.worldedit.internal.command.exception.ExceptionMatch;
import com.sk89q.worldedit.util.auth.AuthorizationException;
import com.sk89q.worldedit.util.formatting.component.InvalidComponentException;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.managers.storage.StorageException;
import com.sk89q.worldguard.protection.util.UnresolvedNamesException;

import java.util.concurrent.CancellationException;
import java.util.concurrent.RejectedExecutionException;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WorldGuardExceptionConverter extends ExceptionConverterHelper {

    private static final Pattern numberFormat = Pattern.compile("^For input string: \"(.*)\"$");

    private CommandException newCommandException(String message, Throwable cause) {
        return new CommandException(message, cause);
    }

    /* Erinium : une erreur dite par une clé garde son composant. getMessage non vide, sinon WorldEdit écrit
       « Unknown error. » à sa place. */
    @ExceptionMatch
    public void convert(TranslatedCommandException e) {
        String key = e.getMessage();
        throw new org.enginehub.piston.exception.CommandException(e.component(), ImmutableList.of()) {
            @Override
            public String getMessage() {
                return key;
            }
        };
    }

    /* Erinium : une erreur dite par une clé, telle que WorldEdit sait l'afficher, tâche de fond comprise. */
    private void say(String key, Object... args) {
        convert(Texts.error(key, args));
    }

    @ExceptionMatch
    public void convert(NumberFormatException e) {
        final Matcher matcher = numberFormat.matcher(e.getMessage());

        if (matcher.matches()) {
            say("wg.number_expected_value", matcher.group(1));
        } else {
            say("wg.number_expected");
        }
    }

    @ExceptionMatch
    public void convert(InvalidComponentException e) throws CommandException {
        throw newCommandException(e.getMessage(), e);
    }

    @ExceptionMatch
    public void convert(StorageException e) {
        WorldGuard.logger.log(Level.WARNING, "Error loading/saving regions", e);
        say("wg.storage", String.valueOf(e.getMessage()));
    }

    @ExceptionMatch
    public void convert(RejectedExecutionException e) {
        say("wg.too_many_tasks");
    }

    @ExceptionMatch
    public void convert(CancellationException e) {
        say("wg.task_cancelled");
    }

    @ExceptionMatch
    public void convert(InterruptedException e) {
        say("wg.task_interrupted");
    }

    @ExceptionMatch
    public void convert(WorldEditException e) throws CommandException {
        throw newCommandException(e.getMessage(), e);
    }

    @ExceptionMatch
    public void convert(UnresolvedNamesException e) {
        convert(new TranslatedCommandException(e.component()));
    }

    @ExceptionMatch
    public void convert(AuthorizationException e) {
        say("wg.no_permission");
    }
}
