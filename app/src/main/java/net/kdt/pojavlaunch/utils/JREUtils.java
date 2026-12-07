package net.kdt.pojavlaunch.utils;

/** Nombre y paquete exactos que espera libpojavexec.so (no cambiar). */
public class JREUtils {
    private JREUtils() {}
    public static native int chdir(String path);
    public static native boolean dlopen(String libPath);
    public static native void setLdLibraryPath(String ldLibraryPath);
}
