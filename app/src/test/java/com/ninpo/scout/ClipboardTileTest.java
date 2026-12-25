package com.ninpo.scout;

import static org.junit.Assert.assertEquals;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
public class ClipboardTileTest {

    @Test
    @Config(sdk = 33)
    public void tapOpensTheClipboardCheck() {
        ClipboardTile tile = Robolectric.setupService(ClipboardTile.class);
        tile.onClick();
        Intent next = shadowOf((Application) ApplicationProvider.getApplicationContext()).getNextStartedActivity();
        assertEquals(MainActivity.ACTION_CHECK_CLIPBOARD, next.getAction());
    }
}
