package com.desmond.gptwake;

import static org.junit.Assert.*;

import android.app.Service;
import android.content.Intent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class AndroidCompatibilityTest {
    @Test
    public void notificationStopWorksOnMinimumAndroidVersion() {
        var lifecycle = Robolectric.buildService(WakeService.class).create();
        try {
            WakeService service = lifecycle.get();
            assertEquals(Service.START_NOT_STICKY, service.onStartCommand(
                    new Intent(service, WakeService.class).setAction(WakeService.ACTION_STOP), 0, 1));
        } finally {
            lifecycle.destroy();
        }
    }

    @Test
    public void rootRouteRequiresChatGptAsSystemAssistant() {
        assertTrue(GptLauncher.isChatGptAssistant(
                "com.openai.chatgpt/com.openai.feature.assistant.impl.AssistantVoiceInteractionService"));
        assertFalse(GptLauncher.isChatGptAssistant("com.example/.Assistant"));
        assertFalse(GptLauncher.isChatGptAssistant(null));
        assertFalse(GptLauncher.isChatGptAssistant("com.openai.chatgpt.evil/.Assistant"));
    }
}
