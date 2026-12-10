package dev.ide.embedded;

/** JNI bridge to the Android ARM64 AAPT2 build shipped in libaapt2.so. */
public final class NativeAapt2 {
    static {
        System.loadLibrary("aapt2");
    }
    private NativeAapt2() {}
    /** Runs AAPT2 with arguments excluding the executable name; stdout/stderr are written to outputPath. */
    public static native int run(String[] args, String outputPath);
}
