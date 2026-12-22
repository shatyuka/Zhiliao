package com.shatyuka.zhiliao;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Structural resolution of R8-obfuscated classes by candidate name first,
 * then (for {@link URLClassLoader} fixtures) by scanning the jar entries.
 * No class name or version is hardcoded: candidates are generated from the
 * {@code cycleStart}/{@code cycleRound} window and every candidate must pass
 * the caller-supplied structural {@link ClassMatcher}.
 */
public final class TargetResolver {
    public interface ClassMatcher {
        boolean matches(Class<?> clazz) throws Exception;
    }

    // All ".class" entries per loader, so a failed probe does not rescan a
    // 160k-class jar for every caller. Weak keys: loaders die with their app.
    private static final Map<ClassLoader, List<String>> jarClassNames =
            Collections.synchronizedMap(new WeakHashMap<>());

    private TargetResolver() {
    }

    public static Class<?> findObfuscatedClass(ClassLoader classLoader, String prefix,
                                                int cycleStart, int cycleRound,
                                                ClassMatcher matcher) {
        int start = Math.max(0, cycleStart * 26);
        int end = Math.max(start, (cycleStart + cycleRound) * 26);
        for (int i = start; i < end; i++) {
            // Preserve the historical probe order: legacy (a..z, aa..) first,
            // then the compact (a0..z0, a1..) spelling for the same index.
            // The compact spelling only exists past the first round.
            LinkedHashSet<String> names = new LinkedHashSet<>();
            names.add(prefix + legacyNameAt(i));
            if (i > 26) {
                names.add(prefix + compactNameAt(i));
            }
            for (String name : names) {
                Class<?> clazz = tryLoad(classLoader, name);
                if (clazz != null && matches(matcher, clazz)) {
                    return clazz;
                }
            }
        }
        // Production class loaders (PathClassLoader) expose no entry list, so
        // this fallback only fires for URLClassLoader fixtures (HookTest).
        // It finds any obfuscation spelling, e.g. b1, without widening the
        // probe window for every production call.
        return findByJarEntries(classLoader, prefix, matcher);
    }

    private static Class<?> findByJarEntries(ClassLoader classLoader, String prefix,
                                             ClassMatcher matcher) {
        if (!(classLoader instanceof URLClassLoader)) {
            return null;
        }
        TreeSet<String> candidates = new TreeSet<>();
        for (String className : jarClassNames(classLoader)) {
            if (!className.startsWith(prefix)) {
                continue;
            }
            String simpleName = className.substring(className.lastIndexOf('.') + 1);
            // Probing only ever tried simple names; keep inner classes out
            // unless the caller is explicitly looking under a "$" prefix.
            if (!prefix.endsWith("$") && simpleName.indexOf('$') >= 0) {
                continue;
            }
            candidates.add(className);
        }
        for (String name : candidates) {
            Class<?> clazz = tryLoad(classLoader, name);
            if (clazz != null && matches(matcher, clazz)) {
                return clazz;
            }
        }
        return null;
    }

    private static List<String> jarClassNames(ClassLoader classLoader) {
        synchronized (jarClassNames) {
            List<String> cached = jarClassNames.get(classLoader);
            if (cached != null) {
                return cached;
            }
            List<String> names = new ArrayList<>();
            for (URL url : ((URLClassLoader) classLoader).getURLs()) {
                collectFrom(url, names);
            }
            jarClassNames.put(classLoader, names);
            return names;
        }
    }

    private static void collectFrom(URL url, List<String> names) {
        if (!"file".equals(url.getProtocol())) {
            return;
        }
        try {
            File file = new File(url.toURI());
            if (!file.isFile()) {
                return;
            }
            try (JarFile jar = new JarFile(file)) {
                java.util.Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    String entryName = entries.nextElement().getName();
                    if (entryName.endsWith(".class")) {
                        names.add(entryName.substring(0, entryName.length() - ".class".length())
                                .replace('/', '.'));
                    }
                }
            }
        } catch (IOException | RuntimeException | java.net.URISyntaxException ignored) {
            // An unreadable URL contributes no candidates; probing already ran.
        }
    }

    private static Class<?> tryLoad(ClassLoader classLoader, String name) {
        try {
            return classLoader.loadClass(name);
        } catch (ClassNotFoundException | LinkageError ignored) {
            return null;
        }
    }

    private static boolean matches(ClassMatcher matcher, Class<?> clazz) {
        try {
            return matcher.matches(clazz);
        } catch (Exception ignored) {
            return false;
        }
    }

    /** a, b, ..., z, aa, ab, ..., az, ba, ... (bijective base-26, 1-based). */
    static String legacyNameAt(int index) {
        if (index <= 0) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        int value = index;
        while (value > 0) {
            value--;
            result.insert(0, (char) ('a' + value % 26));
            value /= 26;
        }
        return result.toString();
    }

    /** a..z, then a0..z0, a1..z1, ... (index 27 -> "a0", 54 -> "b1"). */
    static String compactNameAt(int index) {
        if (index <= 0) {
            return "";
        }
        int value = index - 1;
        char letter = (char) ('a' + value % 26);
        int round = value / 26;
        return round == 0 ? String.valueOf(letter) : letter + String.valueOf(round - 1);
    }
}
