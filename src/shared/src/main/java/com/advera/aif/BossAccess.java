package com.advera.aif;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Cached, read-only fallback for the optional mods' no-argument methods and fields. */
public final class BossAccess {
    private BossAccess() {}

    private record Key(Class<?> type, String name) {}

    private static final ConcurrentHashMap<Key, Optional<Method>> CALL = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Key, Optional<Field>> DATA = new ConcurrentHashMap<>();

    public static Object get(Object owner, String name) {
        if (owner == null) return null;
        Key key = new Key(owner instanceof Class<?> c ? c : owner.getClass(), name);
        var method =
                CALL.computeIfAbsent(
                        key,
                        k -> {
                            try {
                                var methodFound = k.type.getMethod(k.name);
                                methodFound.trySetAccessible();
                                return Optional.of(methodFound);
                            } catch (ReflectiveOperationException
                                    | RuntimeException
                                    | LinkageError ignored) {
                                for (Class<?> c = k.type; c != null; c = c.getSuperclass()) {
                                    try {
                                        Method found = c.getDeclaredMethod(k.name);
                                        if (found.trySetAccessible()) return Optional.of(found);
                                    } catch (ReflectiveOperationException
                                            | RuntimeException
                                            | LinkageError unavailable) {
                                    }
                                }
                                return Optional.empty();
                            }
                        });
        try {
            if (method.isPresent()) return method.get().invoke(owner);
            var field =
                    DATA.computeIfAbsent(
                            key,
                            k -> {
                                for (Class<?> c = k.type; c != null; c = c.getSuperclass())
                                    try {
                                        var f = c.getDeclaredField(k.name);
                                        if (f.trySetAccessible()) return Optional.of(f);
                                    } catch (ReflectiveOperationException
                                            | RuntimeException
                                            | LinkageError ignored) {
                                    }
                                return Optional.empty();
                            });
            if (field.isPresent()) return field.get().get(owner);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        return null;
    }

    public static boolean bool(Object owner, String name) {
        return Boolean.TRUE.equals(get(owner, name));
    }

    public static int num(Object owner, String name) {
        return num(owner, name, 0);
    }

    public static int num(Object owner, String name, int fallback) {
        return get(owner, name) instanceof Number n ? n.intValue() : fallback;
    }
}
