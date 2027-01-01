/*
 * Copyright (c) 2019-2027 GeyserMC. http://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author GeyserMC
 * @link https://github.com/GeyserMC/Geyser
 */

package org.geysermc.geyser.platform.spigot;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.event.server.ServerListPingEvent;
import org.bukkit.util.CachedServerIcon;
import org.checkerframework.checker.nullness.qual.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.List;

/**
 * A utility class for checking on the existence of classes, constructors, fields, methods
 */
public final class ReflectedNames {

    static boolean checkPaperPingEvent() {
        try {
            return PaperPingEventSignature.find(Class.forName("com.destroystokyo.paper.event.server.PaperServerListPingEvent")) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean newSpigotPingConstructorExists() {
        return getConstructor(ServerListPingEvent.class, InetAddress.class, String.class, boolean.class, int.class, int.class) != null;
    }

    // Ugly workaround that's necessary due to relocation of adventure components
    static Method motdGetter() {
        try {
            return Bukkit.class.getMethod("motd");
        } catch (Throwable e) {
            throw new RuntimeException("Could not find component motd method! Please report this issue.", e);
        }
    }

    static Method contactGetter() {
        try {
            return Server.class.getMethod("getContact");
        } catch (Throwable e) {
            throw new RuntimeException("Could not find server contact method! Please report this issue.", e);
        }
    }

    /**
     * The PaperServerListPingEvent constructors Geyser can call, newest first. Each lists the parameter types after
     * the client and the motd component, by name: adventure is relocated, so the component class can't be referenced.
     */
    enum PaperPingEventSignature {
        // Paper 26.4+
        CONTACT(int.class, int.class, String.class, int.class, CachedServerIcon.class, String.class),
        DEFAULT(int.class, int.class, String.class, int.class, CachedServerIcon.class),
        // 1.19 versions with chat previews
        CHAT_PREVIEWS(boolean.class, int.class, int.class, String.class, int.class, CachedServerIcon.class);

        private final List<String> parameters;

        PaperPingEventSignature(Class<?>... parameters) {
            this.parameters = Arrays.stream(parameters).map(Class::getName).toList();
        }

        /**
         * @return the newest signature the given PaperServerListPingEvent class has, or null if it has none of them
         */
        static @Nullable PaperPingEventSignature find(Class<?> eventClass) {
            for (PaperPingEventSignature signature : values()) {
                if (signature.constructor(eventClass) != null) {
                    return signature;
                }
            }
            return null;
        }

        @SuppressWarnings("unchecked")
        @Nullable <T> Constructor<T> constructor(Class<T> eventClass) {
            for (Constructor<?> constructor : eventClass.getConstructors()) {
                List<String> types = Arrays.stream(constructor.getParameterTypes()).map(Class::getName).toList();
                // Skips the constructors that take the motd as a String
                if (types.size() == parameters.size() + 2 && !types.get(1).equals(String.class.getName())
                    && types.subList(2, types.size()).equals(parameters)) {
                    return (Constructor<T>) constructor;
                }
            }
            return null;
        }
    }

    /**
     * @return if this class has a constructor with the specified arguments
     */
    @Nullable
    private static <T> Constructor<T> getConstructor(Class<T> clazz, Class<?>... args) {
        try {
            return clazz.getConstructor(args);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private ReflectedNames() {
    }
}
