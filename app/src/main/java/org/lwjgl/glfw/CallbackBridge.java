package org.lwjgl.glfw;

import androidx.annotation.Keep;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Versión reducida de CallbackBridge de PojavLauncher (LGPL-3.0).
 * libpojavexec.so exige esta clase con estos nombres exactos al cargarse.
 */
public class CallbackBridge {
    public static final int CLIPBOARD_COPY = 2000;
    public static final int CLIPBOARD_PASTE = 2001;
    public static final int CLIPBOARD_OPEN = 2002;

    public static volatile int windowWidth, windowHeight;
    public static volatile int physicalWidth, physicalHeight;
    public static float mouseX, mouseY;
    public static ByteBuffer sGamepadButtonBuffer;
    public static FloatBuffer sGamepadAxisBuffer;

    private static boolean isGrabbing = false;

    public static boolean isGrabbing() { return isGrabbing; }

    public static void sendCursorPos(float x, float y) {
        mouseX = x;
        mouseY = y;
        nativeSendCursorPos(x, y);
    }

    public static void sendUpdateWindowSize(int w, int h) { nativeSendScreenSize(w, h); }

    // Llamados desde el lado de Java (JRE)
    @Keep
    public static String accessAndroidClipboard(int type, String copy) { return null; }

    @Keep
    private static void onDirectInputEnable() { }

    @Keep
    private static void onGrabStateChanged(final boolean grabbing) { isGrabbing = grabbing; }

    @Keep public static native void nativeSetUseInputStackQueue(boolean useInputStackQueue);
    @Keep private static native boolean nativeSendChar(char codepoint);
    @Keep private static native boolean nativeSendCharMods(char codepoint, int mods);
    @Keep private static native void nativeSendKey(int key, int scancode, int action, int mods);
    @Keep private static native void nativeSendCursorPos(float x, float y);
    @Keep private static native void nativeSendMouseButton(int button, int action, int mods);
    @Keep private static native void nativeSendScroll(double xoffset, double yoffset);
    @Keep private static native void nativeSendScreenSize(int width, int height);
    public static native void nativeSetWindowAttrib(int attrib, int value);
    private static native ByteBuffer nativeCreateGamepadButtonBuffer();
    private static native ByteBuffer nativeCreateGamepadAxisBuffer();

    /** Se llama más adelante, cuando se necesite el mando; no en el arranque. */
    public static void initGamepadBuffers() {
        sGamepadButtonBuffer = nativeCreateGamepadButtonBuffer();
        sGamepadAxisBuffer = nativeCreateGamepadAxisBuffer().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
    }

    static {
        System.loadLibrary("pojavexec");
    }
}
