package br.edu.tradutoroffline.features.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Matrix
import android.graphics.Rect
import android.util.Size
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.camera.view.transform.CoordinateTransform
import androidx.camera.view.transform.ImageProxyTransformFactory
import androidx.camera.view.transform.OutputTransform
import java.lang.reflect.Proxy
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Synthetic images only: no camera permission, user photos, models or saved measurements. */
@RunWith(AndroidJUnit4::class)
class CameraSurfaceTest {
    @androidx.annotation.OptIn(androidx.camera.view.TransformExperimental::class)
    @Test fun portraitOcrCornersMapToPreviewWithoutTurningVertical() {
        // Landscape sensor, portrait display. Include a crop to exercise FILL_CENTER.
        for (rotation in listOf(90, 270)) {
            val info = Proxy.newProxyInstance(ImageInfo::class.java.classLoader,
                arrayOf(ImageInfo::class.java)) { _, method, _ ->
                when (method.name) {
                    "getRotationDegrees" -> rotation
                    else -> error("Unexpected ImageInfo call: ${method.name}")
                }
            } as ImageInfo
            val frame = Proxy.newProxyInstance(ImageProxy::class.java.classLoader,
                arrayOf(ImageProxy::class.java)) { _, method, _ ->
                when (method.name) {
                    "getWidth" -> 1280
                    "getHeight" -> 960
                    "getCropRect" -> Rect(160, 0, 1120, 960)
                    "getImageInfo" -> info
                    else -> error("Unexpected ImageProxy call: ${method.name}")
                }
            } as ImageProxy
            val factory = ImageProxyTransformFactory().apply {
                isUsingRotationDegrees = true
                isUsingCropRect = false
            }
            // Independent expected sensor-to-display mapping for the cropped viewport.
            val targetMatrix = Matrix().apply {
                setValues(if (rotation == 90) floatArrayOf(0f, -240f, 240f,
                    240f, 0f, 240f, 0f, 0f, 1f)
                else floatArrayOf(0f, 240f, 240f,
                    -240f, 0f, 240f, 0f, 0f, 1f))
            }
            val transform = CoordinateTransform(factory.getOutputTransform(frame),
                OutputTransform(targetMatrix, Size(960, 960)))
            // A horizontal text line in the upright OCR image must remain horizontal.
            val corners = floatArrayOf(100f, 260f, 700f, 260f, 700f, 360f, 100f, 360f)
            transform.mapPoints(corners)
            assertArrayEquals(floatArrayOf(50f, 50f, 350f, 50f, 350f, 100f, 50f, 100f), corners, 0.01f)
        }
    }

    @Test fun translatedPanelStaysInsidePerspectiveSurface() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val image = Bitmap.createBitmap(500, 300, Bitmap.Config.ARGB_8888)
            val overlay = TranslationOverlay(instrumentation.targetContext)
            overlay.layout(0, 0, 500, 300)
            val quad = TextQuad(listOf(Vertex(80f, 60f), Vertex(420f, 95f),
                Vertex(380f, 230f), Vertex(110f, 200f)))
            overlay.show(listOf(OverlayText(1, quad, "A estação fica a dois quarteirões de distância.", 1f)))
            overlay.draw(Canvas(image))
            assertTrue(Color.alpha(image.getPixel(250, 140)) > 0)
            assertEquals(0, Color.alpha(image.getPixel(82, 210)))
            assertEquals(0, Color.alpha(image.getPixel(400, 65)))
            assertEquals(0, Color.alpha(image.getPixel(20, 20)))
            image.recycle()
        }
    }

    @Test fun bundledOcrReadsSyntheticImageAndReturnsValidSurfaceCorners() {
        val image = Bitmap.createBitmap(1200, 400, Bitmap.Config.ARGB_8888)
        Canvas(image).apply {
            drawColor(Color.WHITE)
            drawText("The station is two blocks away.", 40f, 190f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 62f })
        }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val result = Tasks.await(recognizer.process(InputImage.fromBitmap(image, 0)), 30, TimeUnit.SECONDS)
            assertTrue(result.text.contains("station", ignoreCase = true))
            val block = result.textBlocks.first { it.text.contains("station", ignoreCase = true) }
            val corners = requireNotNull(block.cornerPoints)
            assertEquals(4, corners.size)
            assertTrue(TextQuad(corners.map { Vertex(it.x.toFloat(), it.y.toFloat()) }).valid())
        } finally { recognizer.close(); image.recycle() }
    }
}
