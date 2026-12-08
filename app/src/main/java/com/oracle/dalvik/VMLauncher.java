package com.oracle.dalvik;

/** Puente hacia libpojavexec.so (PojavLauncher, LGPL-3.0). El nombre debe ser exacto. */
public final class VMLauncher {
    public static native int launchJVM(String[] args);
}
