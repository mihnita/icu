// © 2026 and later: Unicode, Inc. and others.
// License & terms of use: https://www.unicode.org/copyright.html

package com.ibm.icu.dev.tool.slicer;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds the classes and methods that the config file lists, and creates ProGuard rules for them.
 */
final class EntryPoints {
    private final List<Path> icuJars;
    private final SliceConfig config;

    /** Public types in the signatures of what is kept, that the config file does not list. */
    final Set<String> unlistedTypes = new TreeSet<>();

    EntryPoints(List<Path> icuJars, SliceConfig config) {
        this.icuJars = icuJars;
        this.config = config;
    }

    /** ProGuard rules that keep what the config file lists. */
    List<String> rules() throws IOException, ClassNotFoundException {
        Set<String> all = new TreeSet<>();
        List<URL> urls = new ArrayList<>();
        for (Path jar : icuJars) {
            all.addAll(Jars.classNames(jar));
            urls.add(jar.toUri().toURL());
        }
        List<String> rules = new ArrayList<>();
        Set<Class<?>> listed = new LinkedHashSet<>();
        Set<Class<?>> mentioned = new LinkedHashSet<>(); // in signatures
        try (URLClassLoader loader =
                new URLClassLoader(
                        urls.toArray(new URL[0]), ClassLoader.getPlatformClassLoader())) {
            for (SliceConfig.Entry entry : config.keep) {
                // Nested classes can be written with "." or "$".
                // A whole class includes its nested classes.
                Pattern p =
                        Pattern.compile(
                                SliceConfig.glob(entry.className.replace('$', '.'), "[^.]*")
                                                .pattern()
                                        + (entry.methods == null ? "(\\..*)?" : ""));
                Set<Class<?>> matches = new LinkedHashSet<>();
                for (String c : all) {
                    if (p.matcher(c.replace('$', '.')).matches()) {
                        Class<?> cls = Class.forName(c, false, loader);
                        if (isAccessible(cls)) {
                            matches.add(cls);
                        }
                    }
                }
                if (matches.isEmpty()) {
                    throw new SlicerException(
                            "no public class matches '"
                                    + entry.className
                                    + "'; is the right --icu jar given?");
                }
                listed.addAll(matches);
                if (entry.methods == null) {
                    for (Class<?> c : withSupertypes(matches)) {
                        rules.add("-keep class " + c.getName() + " { public protected *; }");
                        for (Executable e : apiMethods(c)) {
                            addSignatureTypes(e, mentioned);
                        }
                        for (Field f : c.getDeclaredFields()) {
                            if (isApi(f.getModifiers())) {
                                collect(f.getGenericType(), mentioned);
                            }
                        }
                    }
                } else {
                    methodRules(entry, matches, rules, mentioned);
                }
            }
            // Before the loader is closed, because this loads more classes.
            mentioned.removeIf(t -> !isIcuApi(t) || !isAccessible(t) || listed.contains(t));
            mentioned.forEach(t -> unlistedTypes.add(t.getName()));
        }
        return rules;
    }

    private void methodRules(
            SliceConfig.Entry entry,
            Set<Class<?>> matches,
            List<String> rules,
            Set<Class<?>> mentioned) {
        // The methods can be inherited, so look at the supertypes too.
        Set<Class<?>> family = withSupertypes(matches);
        Map<Class<?>, StringBuilder> members = new LinkedHashMap<>();
        for (Class<?> c : matches) {
            members.put(c, new StringBuilder("public protected <fields>; "));
        }
        for (String method : entry.methods) {
            boolean found = false;
            Set<String> similar = new TreeSet<>();
            for (Class<?> c : family) {
                for (Executable e : apiMethods(c)) {
                    if (e instanceof Constructor && !matches.contains(c)) {
                        continue; // Constructors are not inherited.
                    }
                    if (matches(method, e)) {
                        found = true;
                        members.computeIfAbsent(c, k -> new StringBuilder()).append(rule(e));
                        addSignatureTypes(e, mentioned);
                    } else if (methodName(e).equals(method.replaceFirst("\\(.*", "").trim())) {
                        similar.add(methodName(e) + '(' + parameters(e) + ')');
                    }
                }
            }
            for (Class<?> c : matches) {
                // Inherited from the JDK, such as Format.format(Object). ProGuard keeps those.
                found |= Arrays.stream(c.getMethods()).anyMatch(m -> matches(method, m));
            }
            if (!found) {
                throw new SlicerException(
                        "no public method '"
                                + method
                                + "' in "
                                + entry.className
                                + (similar.isEmpty() ? "" : "; there is " + similar));
            }
        }
        members.forEach((c, m) -> rules.add("-keep class " + c.getName() + " { " + m + "}"));
    }

    /** Compares with "name", or "name(type, type)" where the types can omit the package. */
    static boolean matches(String wanted, Executable e) {
        int paren = wanted.indexOf('(');
        if (paren < 0) {
            return wanted.trim().equals(methodName(e));
        }
        if (!wanted.substring(0, paren).trim().equals(methodName(e))
                || !wanted.trim().endsWith(")")) {
            return false;
        }
        String list = wanted.substring(paren + 1, wanted.lastIndexOf(')')).trim();
        String[] types = list.isEmpty() ? new String[0] : list.split("\\s*,\\s*");
        Class<?>[] actual = e.getParameterTypes();
        if (types.length != actual.length) {
            return false;
        }
        for (int i = 0; i < types.length; i++) {
            String type = '.' + types[i].replace("...", "[]").replace('$', '.');
            if (!('.' + actual[i].getTypeName().replace('$', '.')).endsWith(type)) {
                return false;
            }
        }
        return true;
    }

    private static String methodName(Executable e) {
        return e instanceof Constructor ? "new" : e.getName();
    }

    private static String rule(Executable e) {
        String name =
                e instanceof Constructor
                        ? "<init>"
                        : ((Method) e).getReturnType().getTypeName() + ' ' + e.getName();
        return name + '(' + parameters(e) + "); ";
    }

    private static List<Executable> apiMethods(Class<?> c) {
        List<Executable> result = new ArrayList<>(Arrays.asList(c.getDeclaredConstructors()));
        Collections.addAll(result, c.getDeclaredMethods());
        result.removeIf(e -> !isApi(e.getModifiers()));
        // Reflection has no fixed order. Sort, for reproducible output.
        result.sort(Comparator.comparing(Executable::toString));
        return result;
    }

    private static boolean isIcuApi(Class<?> c) {
        return c.getName().startsWith("com.ibm.icu.")
                && !c.getName().startsWith("com.ibm.icu.impl.");
    }

    private static boolean isAccessible(Class<?> c) {
        for (; c != null; c = c.getDeclaringClass()) {
            if ((c.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) == 0) {
                return false;
            }
        }
        return true;
    }

    private static Set<Class<?>> withSupertypes(Set<Class<?>> classes) {
        Set<Class<?>> result = new LinkedHashSet<>();
        classes.forEach(c -> addWithSupertypes(c, result));
        return result;
    }

    private static void addWithSupertypes(Class<?> c, Set<Class<?>> result) {
        if (c == null || !c.getName().startsWith("com.ibm.icu.") || !result.add(c)) {
            return;
        }
        addWithSupertypes(c.getSuperclass(), result);
        for (Class<?> i : c.getInterfaces()) {
            addWithSupertypes(i, result);
        }
    }

    private static void addSignatureTypes(Executable e, Set<Class<?>> result) {
        if (e instanceof Method) {
            collect(((Method) e).getGenericReturnType(), result);
        }
        for (Type t : e.getGenericParameterTypes()) {
            collect(t, result);
        }
        for (Type t : e.getGenericExceptionTypes()) {
            collect(t, result);
        }
    }

    private static void collect(Type t, Set<Class<?>> result) {
        if (t instanceof Class) {
            Class<?> c = (Class<?>) t;
            while (c.isArray()) {
                c = c.getComponentType();
            }
            result.add(c);
        } else if (t instanceof ParameterizedType) {
            collect(((ParameterizedType) t).getRawType(), result);
            for (Type a : ((ParameterizedType) t).getActualTypeArguments()) {
                collect(a, result);
            }
        } else if (t instanceof GenericArrayType) {
            collect(((GenericArrayType) t).getGenericComponentType(), result);
        } else if (t instanceof WildcardType) {
            for (Type a : ((WildcardType) t).getUpperBounds()) {
                collect(a, result);
            }
            for (Type a : ((WildcardType) t).getLowerBounds()) {
                collect(a, result);
            }
        }
    }

    private static boolean isApi(int modifiers) {
        return (modifiers & (Modifier.PUBLIC | Modifier.PROTECTED)) != 0;
    }

    private static String parameters(Executable e) {
        return Arrays.stream(e.getParameterTypes())
                .map(Class::getTypeName)
                .collect(Collectors.joining(","));
    }
}
