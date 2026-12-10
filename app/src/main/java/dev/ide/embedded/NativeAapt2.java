package dev.ide.embedded;

import android.content.Context;
import java.io.File;
import java.io.IOException;

/** Launches the bundled Android AAPT2 executable as a child process. */
public final class NativeAapt2 {
    private NativeAapt2() {}

    public static int run(Context context, String[] args, String outputPath) throws IOException, InterruptedException {
        File executable = new File(context.getApplicationInfo().nativeLibraryDir, "libaapt2.so");
        if (!executable.isFile()) throw new IOException("AAPT2 executable is missing: " + executable.getAbsolutePath());
        if (!executable.canExecute() && !executable.setExecutable(true, true))
            throw new IOException("AAPT2 is not executable: " + executable.getAbsolutePath());

        java.util.List<String> command = new java.util.ArrayList<>();
        command.add(executable.getAbsolutePath());
        java.util.Collections.addAll(command, args);
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        builder.redirectOutput(new File(outputPath));
        return builder.start().waitFor();
    }
}
