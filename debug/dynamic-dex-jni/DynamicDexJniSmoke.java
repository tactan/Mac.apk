package com.macapk.loader;

import com.macapk.dex.GuestRepoint;
import dalvik.system.DexClassLoader;
import dalvik.system.VMRuntime;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/** Offline JVM regression: archive resources, cache isolation and JNI owner. */
public final class DynamicDexJniSmoke {
    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }
    private static void verifyResource(ClassLoader loader, String expected) throws Exception {
        try (InputStream in = loader.getResourceAsStream("assets/probe.txt")) {
            check(in != null, "DEX archive resource is missing");
            check(expected.equals(new String(in.readAllBytes(), StandardCharsets.UTF_8)),
                "DEX archive resource does not match its source archive");
        }
    }
    public static void main(String[] args) throws Exception {
        VMRuntime.setProcessDataDirectory(Path.of(args[0]).toAbsolutePath().toString());
        GuestRepoint.Target t = GuestRepoint.lookup(true, false, "java/lang/System", "load", "(Ljava/lang/String;)V");
        check(t != null && t.owner.equals("com/macapk/loader/MacApkNativeLoad") && t.name.equals("load"), "System.load not redirected");
        t = GuestRepoint.lookup(false, true, "java/lang/Runtime", "load", "(Ljava/lang/String;)V");
        check(t != null && t.name.equals("runtimeLoad") && t.desc.equals("(Ljava/lang/Runtime;Ljava/lang/String;)V"), "Runtime.load not redirected");
        t = GuestRepoint.lookup(true, false, "java/lang/System", "mapLibraryName", "(Ljava/lang/String;)Ljava/lang/String;");
        check(t != null && t.name.equals("mapLibraryName"), "mapLibraryName not redirected");
        ClassLoader parent = DynamicDexJniSmoke.class.getClassLoader();
        try (DexClassLoader a = new DexClassLoader(args[1], null, null, parent);
             DexClassLoader b = new DexClassLoader(args[2], null, null, parent)) {
            Class<?> plugin = a.loadClass("probe.Plugin");
            Class<?> other = b.loadClass("probe.Plugin");
            check(plugin.getClassLoader() == a && other.getClassLoader() == b && plugin != other,
                  "plugin class identity/loader mismatch");
            check(((Integer) plugin.getMethod("value").invoke(null)) == 7, "DEX conversion failed");
            verifyResource(a, "first");
            verifyResource(b, "second");
            // The host JNI fixture's JNI_OnLoad uses FindClass and registers a
            // native method on probe.Plugin, which is visible only to loader a.
            MacApkNativeLoad.loadForCaller(plugin, Path.of(args[3]).toAbsolutePath().toString());
            check(((Integer) plugin.getMethod("ping").invoke(null)) == 42,
                "JNI_OnLoad/native-method binding did not use the plugin loader");
            System.out.println("PASS: resource preservation, cache isolation, redirect targets, child-loader JNI binding");
        }
    }
}
