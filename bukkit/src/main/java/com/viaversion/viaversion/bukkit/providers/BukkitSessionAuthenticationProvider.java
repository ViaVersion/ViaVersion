/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.viaversion.viaversion.bukkit.providers;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.protocols.v26_3to26_4.provider.SessionAuthenticationProvider;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;

/**
 * Redirects session checks by wrapping the server's session service.
 */
public final class BukkitSessionAuthenticationProvider implements SessionAuthenticationProvider {

    // Renamed in authlib 10
    private static final Set<String> SESSION_SERVICE_CLASSES = Set.of("com.mojang.authlib.minecraft.MinecraftSessionService", "com.mojang.authlib.minecraft.SessionService");
    private final Map<String, String> redirects = new ConcurrentHashMap<>();
    private Boolean installed;

    @Override
    public synchronized boolean isSupported() {
        if (installed == null) {
            try {
                install();
                installed = true;
            } catch (final ReflectiveOperationException | RuntimeException e) {
                Via.getPlatform().getLogger().log(Level.SEVERE, "Failed to hook into the session service, 26.4+ clients can't join this server in online mode", e);
                installed = false;
            }
        }
        return installed;
    }

    @Override
    public void redirectSessionCheck(final UserConnection connection, final String serverHash, final String sessionHash) {
        redirects.put(serverHash, sessionHash);
        connection.getChannel().closeFuture().addListener(future -> redirects.remove(serverHash));
    }

    private void install() throws ReflectiveOperationException {
        final Object server = Bukkit.getServer().getClass().getMethod("getServer").invoke(Bukkit.getServer());
        for (Class<?> clazz = server.getClass(); clazz != null && clazz != Object.class; clazz = clazz.getSuperclass()) {
            for (final Field field : clazz.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }

                if (SESSION_SERVICE_CLASSES.contains(field.getType().getName())) {
                    // Before 1.19, stored directly in the server
                    field.setAccessible(true);
                    field.set(server, wrap(field.getType(), field.get(server)));
                    return;
                }
                if (field.getType().isRecord() && sessionServiceComponent(field.getType()) != null) {
                    // Part of the services record
                    field.setAccessible(true);
                    field.set(server, wrapRecord(field.get(server)));
                    return;
                }
            }
        }
        throw new NoSuchFieldException("Session service not found in " + server.getClass().getName());
    }

    private Object wrapRecord(final Object services) throws ReflectiveOperationException {
        final Class<?> sessionServiceClass = sessionServiceComponent(services.getClass());
        // Read the fields directly, record component accessors are null on Spigot-mapped servers
        final Field[] fields = Arrays.stream(services.getClass().getDeclaredFields()).filter(field -> !Modifier.isStatic(field.getModifiers())).toArray(Field[]::new);
        final Class<?>[] types = new Class<?>[fields.length];
        final Object[] values = new Object[fields.length];
        for (int i = 0; i < fields.length; i++) {
            fields[i].setAccessible(true);
            types[i] = fields[i].getType();
            values[i] = types[i] == sessionServiceClass ? wrap(sessionServiceClass, fields[i].get(services)) : fields[i].get(services);
        }

        final Constructor<?> constructor = services.getClass().getDeclaredConstructor(types);
        constructor.setAccessible(true);
        return constructor.newInstance(values);
    }

    private Object wrap(final Class<?> sessionServiceClass, final Object sessionService) {
        return Proxy.newProxyInstance(sessionServiceClass.getClassLoader(), new Class<?>[]{sessionServiceClass}, (proxy, method, args) -> {
            // hasJoinedServer(String/GameProfile, String serverHash, ...)
            if (method.getName().equals("hasJoinedServer") && args != null && args.length >= 2 && args[1] instanceof final String serverHash) {
                final String sessionHash = redirects.remove(serverHash);
                if (sessionHash != null) {
                    args = args.clone();
                    args[1] = sessionHash;
                }
            }

            try {
                return method.invoke(sessionService, args);
            } catch (final InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }

    private static Class<?> sessionServiceComponent(final Class<?> recordClass) {
        for (final RecordComponent component : recordClass.getRecordComponents()) {
            if (SESSION_SERVICE_CLASSES.contains(component.getType().getName())) {
                return component.getType();
            }
        }
        return null;
    }
}
