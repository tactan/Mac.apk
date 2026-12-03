package com.macapk.loader;

/**
 * System.mapLibraryName / System.load / Runtime.load as GUEST code experiences
 * them. The converter re-points an app's calls to these three here (see
 * com.macapk.dex.GuestRepoint, family 3).
 *
 * THE BUG THIS REMOVES. This JVM answers mapLibraryName("x") with "libx.dylib";
 * Android answers "libx.so". A loader that builds the file name itself, looks for
 * it in directories it fills at run time and System.load()s the path (Facebook's
 * SoLoader) therefore looked for a .dylib that did not exist until one of our
 * exposure passes had translated the freshly unpacked .so. A thread that asked
 * for a library between the unpack and the pass lost the race (Instagram's
 * Lacrima_startup on the first launch after an install: SoLoaderDSONotFoundError
 * libearlystartup.dylib, then the app's own kill handler exits 10).
 *
 * THE FIX IS THE DEVICE'S CONTRACT. mapLibraryName answers Bionic's name, so the
 * loader finds the .so it just unpacked, and load() of a .so translates it on
 * the spot (AppClassLoader.macapkLoadNative) and loads the result against the
 * app's loader. Nothing here knows an app or a library name.
 */
public final class MacApkNativeLoad {
    private MacApkNativeLoad() {}

    /** Android's name for a library: "lib" + name + ".so" (Bionic; the JDK
     *  would say .dylib). */
    public static String mapLibraryName(String libname) {
        if (libname == null) throw new NullPointerException("libname");
        return "lib" + libname + ".so";
    }

    public static void load(String path) { loadFrom(callerClass(), path); }

    public static void runtimeLoad(Runtime r, String path) {
        if (r == null) throw new NullPointerException("runtime");
        loadFrom(callerClass(), path);
    }

    /**
     * The ClassLoader of the guest class whose {@code System.load} is running on
     * THIS thread, or null outside a load. Set by {@link #loadFrom} around the
     * real load and read by the native FindClass guard.
     *
     * WHY. A guest class may be defined by a CHILD ClassLoader (an app-embedded
     * dex loaded by a custom loader), not by ActivityHost's main app loader.
     * AppClassLoader loads the native against an AppClassLoader, so HotSpot's
     * NativeLibraries.getFromClass() names that loader, not the one the guest's
     * class came from -- and a JNI_OnLoad FindClass for the guest's own class
     * then misses. Android resolves it through the loader that loaded the
     * library, which is this one.
     */
    public static ClassLoader currentJniOnLoadContext() {
        return JNI_ONLOAD_CONTEXT.get();
    }

    private static final ThreadLocal<ClassLoader> JNI_ONLOAD_CONTEXT =
        new ThreadLocal<>();

    private static Class<?> callerClass() {
        // The converter re-points the call site, so the frame above this one is
        // the guest's own.
        Class<?> c = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
            .walk(s -> s.map(StackWalker.StackFrame::getDeclaringClass)
                        .filter(k -> k != MacApkNativeLoad.class)
                        .findFirst().orElse(null));
        return c;
    }

    private static void loadFrom(Class<?> caller, String path) {
        ClassLoader cl = caller == null ? null : caller.getClassLoader();
        ClassLoader prev = JNI_ONLOAD_CONTEXT.get();
        JNI_ONLOAD_CONTEXT.set(cl);
        try {
            if (cl instanceof AppClassLoader) {
                ((AppClassLoader) cl).macapkLoadNative(path, caller);
                return;
            }
            ClassLoader app = ActivityHost.macapkAppClassLoader();
            if (app instanceof AppClassLoader) {
                ((AppClassLoader) app).macapkLoadNative(path, caller);
                return;
            }
            if (caller != null) loadForCaller(caller, path);
            else System.load(path);
        } finally {
            JNI_ONLOAD_CONTEXT.set(prev);
        }
    }

    /** Call the JDK's caller-explicit load entry point. The Mac.apk runtime
     * already opens java.base/java.lang. This preserves both JNI_OnLoad's
     * defining-loader context and name-based JNI binding for child loaders.
     * A failed native initialization must propagate, never retry in another
     * loader (the failed Mach-O wrapper may already have run constructors).
     */
    static void loadForCaller(Class<?> caller, String path) {
        try {
            java.lang.reflect.Method method = Runtime.class.getDeclaredMethod(
                "load0", Class.class, String.class);
            method.setAccessible(true);
            method.invoke(Runtime.getRuntime(), caller, path);
        } catch (java.lang.reflect.InvocationTargetException e) {
            rethrowLoadFailure(e.getCause());
        } catch (ReflectiveOperationException | RuntimeException e) {
            UnsatisfiedLinkError failure = new UnsatisfiedLinkError(
                "Mac.apk could not load a library for its defining class loader: " + path);
            failure.initCause(e);
            throw failure;
        }
    }

    static void rethrowLoadFailure(Throwable cause) {
        if (cause instanceof Error) throw (Error) cause;
        if (cause instanceof RuntimeException) throw (RuntimeException) cause;
        UnsatisfiedLinkError failure = new UnsatisfiedLinkError("Native library initialization failed");
        failure.initCause(cause);
        throw failure;
    }
}
