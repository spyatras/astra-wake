package com.desmond.gptwake;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import java.io.File;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

public final class GptLauncher {

    private static final String GPT_PACKAGE = "com.openai.chatgpt";

    // Root is used only for the fixed, system-assistant invocation after a wake hit.
    // Never launch the private ChatGPT Activity or change the device's assistant setting.
    private static final String SYSTEM_ASSISTANT_COMMAND =
            "unset LD_PRELOAD LD_LIBRARY_PATH; export PATH=/system/bin:/system/xbin; "
            + "a=$(/system/bin/settings get secure assistant </dev/null 2>/dev/null); "
            + "case \"$a\" in com.openai.chatgpt/*) ;; *) exit 3;; esac; "
            + "/system/bin/cmd voiceinteraction show </dev/null 2>&1";

    static boolean isChatGptAssistant(String assistant) {
        ComponentName component = assistant == null ? null : ComponentName.unflattenFromString(assistant);
        return component != null && GPT_PACKAGE.equals(component.getPackageName());
    }

    public static void launchSystemAssistant(Context context, BooleanSupplier stillActive) {
        String assistant = Settings.Secure.getString(context.getContentResolver(), "assistant");
        if (!isChatGptAssistant(assistant)) {
            L.i("SYSTEM_ASSISTANT_NOT_CHATGPT");
            return;
        }

        new Thread(() -> {
            Process process = null;
            try {
                if (!stillActive.getAsBoolean()) return;
                File devNull = new File("/dev/null");
                process = new ProcessBuilder("su", "-c", SYSTEM_ASSISTANT_COMMAND)
                        .redirectInput(devNull)
                        .redirectErrorStream(true)
                        .redirectOutput(devNull)
                        .start();
                if (!process.waitFor(10, TimeUnit.SECONDS)) {
                    L.i("SYSTEM_ASSISTANT_ROOT_TIMEOUT");
                } else {
                    L.i("SYSTEM_ASSISTANT_EXIT=" + process.exitValue());
                }
            } catch (Exception e) {
                L.e("SYSTEM_ASSISTANT_ROOT_FAIL", e);
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            } finally {
                if (process != null && process.isAlive()) process.destroyForcibly();
            }
        }, "astra-system-assistant").start();
    }

}
