package app.wavefold.player

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wavefold.player.compat.WavefoldPreferences
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WavefoldPreferencesMigrationTest {
    @Test fun typedValuesMigrateOnceWithoutOverwritingOrRestoringRemovedKeys() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val suffix = UUID.randomUUID().toString()
        val oldName = "migration-old-$suffix"
        val newName = "migration-new-$suffix"
        try {
            val old = context.getSharedPreferences(oldName, Context.MODE_PRIVATE)
            assertTrue(old.edit().putString("title", "old").putBoolean("flag", true)
                .putInt("count", 7).putLong("date", 42L).putFloat("gain", 0.5f)
                .putStringSet("folders", setOf("a", "b")).commit())
            assertTrue(context.getSharedPreferences(newName, Context.MODE_PRIVATE).edit()
                .putString("title", "new").commit())
            val new = WavefoldPreferences.migrate(context, oldName, newName)
            assertEquals("new", new.getString("title", null))
            assertTrue(new.getBoolean("flag", false))
            assertEquals(7, new.getInt("count", 0))
            assertEquals(42L, new.getLong("date", 0L))
            assertEquals(0.5f, new.getFloat("gain", 0f), 0f)
            assertEquals(setOf("a", "b"), new.getStringSet("folders", null))
            assertTrue(new.edit().remove("count").commit())
            assertFalse(WavefoldPreferences.migrate(context, oldName, newName).contains("count"))
            assertEquals(7, old.getInt("count", 0))
        } finally {
            context.deleteSharedPreferences(oldName)
            context.deleteSharedPreferences(newName)
        }
    }
}
