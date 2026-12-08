package net.kdt.pojavlaunch.utils;

/** Puente hacia libpojavexec.so (PojavLauncher, LGPL-3.0). El nombre debe ser exacto. */
public class JREUtils {
    private JREUtils() {}

    public static native int chdir(String path);
    public static native boolean dlopen(String libPath);
    public static native void setLdLibraryPath(String ldLibraryPath);

    static {
        System.loadLibrary("exithook");
        System.loadLibrary("pojavexec");
    }
}
