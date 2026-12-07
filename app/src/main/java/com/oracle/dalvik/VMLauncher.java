package com.oracle.dalvik;

/** Nombre y paquete exactos que espera libpojavexec.so (no cambiar). */
public final class VMLauncher {
    private VMLauncher() {}
    public static native int launchJVM(String[] args);
}
