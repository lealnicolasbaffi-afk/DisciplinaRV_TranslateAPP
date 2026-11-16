package br.edu.tradutoroffline.features.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.edu.tradutoroffline.services.translation.LocalTranslation
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the actual Activity snapshot path; no conversation measurements are written. */
@RunWith(AndroidJUnit4::class)
class SnapshotPipelineTest {
    @Test fun automaticAndPausedSnapshotsProduceSameTranslatedSurfaces() {
        val service = LocalTranslation()
        try { assumeTrue("Requires already installed translation model", runBlocking { service.isReady() }) }
        finally { service.close() }
        val bitmap=Bitmap.createBitmap(1000,400,Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawText("The station is two blocks away.",30f,190f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.BLACK; textSize=52f })
        }
        ActivityScenario.launch(CameraTranslationActivity::class.java).use { scenario ->
            val cls=CameraTranslationActivity::class.java
            fun field(name: String)=cls.getDeclaredField(name).apply { isAccessible=true }
            scenario.onActivity { activity ->
                (field("expiryJob").get(activity) as? Job)?.cancel()
                (field("readinessJob").get(activity) as? Job)?.cancel()
                field("ready").setBoolean(activity,true)
            }
            fun capture(paused: Boolean): List<OverlayText> {
                scenario.onActivity { activity ->
                    field("rows").set(activity,emptyList<OverlayText>())
                    field("frozen").setBoolean(activity,paused)
                    val epoch=field("surfaceEpoch").getInt(activity)
                    cls.getDeclaredMethod("processSnapshot",Bitmap::class.java,Boolean::class.javaPrimitiveType,
                        Float::class.javaPrimitiveType,Int::class.javaPrimitiveType,Int::class.javaPrimitiveType)
                        .apply { isAccessible=true }.invoke(activity,bitmap,paused,1f,epoch,0)
                }
                var rows=emptyList<OverlayText>()
                val deadline=android.os.SystemClock.uptimeMillis()+30_000
                while(rows.isEmpty() && android.os.SystemClock.uptimeMillis()<deadline) {
                    android.os.SystemClock.sleep(100)
                    scenario.onActivity { activity ->
                        @Suppress("UNCHECKED_CAST")
                        rows=field("rows").get(activity) as List<OverlayText>
                    }
                }
                assertTrue("Snapshot must publish a translated surface",rows.isNotEmpty())
                assertTrue(rows.all { !it.translation.isNullOrBlank() && it.quad.valid() })
                return rows
            }
            val automatic=capture(false)
            val paused=capture(true)
            assertEquals(automatic.map { it.translation },paused.map { it.translation })
            assertEquals(automatic.map { it.quad },paused.map { it.quad })
        }
        bitmap.recycle()
    }
}
