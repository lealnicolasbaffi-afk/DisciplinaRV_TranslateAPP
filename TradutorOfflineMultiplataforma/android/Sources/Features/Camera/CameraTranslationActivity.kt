package br.edu.tradutoroffline.features.camera

import br.edu.tradutoroffline.ui.IconButton
import br.edu.tradutoroffline.ui.AppUi
import android.graphics.Color
import android.view.Gravity
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import br.edu.tradutoroffline.domain.Direction
import br.edu.tradutoroffline.services.translation.LocalTranslation
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Camera frames and OCR stay on-device. Only explicit preparation can download a model. */
class CameraTranslationActivity : ComponentActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val translator = LocalTranslation()
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private lateinit var camera: LifecycleCameraController
    private lateinit var preview: PreviewView
    private lateinit var overlay: TranslationOverlay
    private lateinit var status: TextView
    private lateinit var prepare: Button
    private lateinit var directionButton: Button
    private var direction = Direction.EN_PT
    private var active = false
    private var ready = false
    private var generation = 0
    private var translationJob: Job? = null
    private var preparationJob: Job? = null
    private val surfaceTracker = SurfaceMotionTracker()
    private val captureCycle = LiveTranslationCycle()
    private var rows = emptyList<OverlayText>()
    private var motionHistory = mutableListOf<SurfaceMotionTracker.Motion>()
    private var surfaceEpoch = 0
    private var lastTrackedAt = 0L
    private var snapshotNumber = 0
    private var captureMessage = "Aponte para um texto."
    private lateinit var frozenImage: ImageView
    private lateinit var freezeButton: Button
    private var frozen = false
    private var frozenBitmap: Bitmap? = null
    private var expiryJob: Job? = null
    private var readinessJob: Job? = null
    private val cache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 128
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && active) startCamera()
        else status.text = "Permita a câmera em Configurações → Aplicativos → Tradutor Offline → Permissões."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        direction = Direction.entries.getOrElse(savedInstanceState?.getInt("direction") ?: Direction.EN_PT.ordinal) { Direction.EN_PT }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AppUi.night)
        }
        fun dp(value: Int) = AppUi.dp(body, value)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        body.addView(header)
        var section = header
        body.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        fun button(label: String, action: () -> Unit) = IconButton(this).apply {
            text = label; AppUi.button(this, dark = true)
            setOnClickListener { action() }
            section.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        }
        val back = button("‹  Conversa") { finish() }
        header.removeView(back)
        val toolbar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        AppUi.icon(back, "back", "Voltar para conversa", dark = true)
        toolbar.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)))
        toolbar.addView(TextView(this).apply {
            text = "Traduzir"; textSize = 20f; setTextColor(Color.WHITE)
            setPadding(dp(16), 0, 0, 0)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(toolbar)
        directionButton = button(cameraDirectionLabel()) {
            generation++
            translationJob?.cancel(); translationJob = null
            direction = if (direction == Direction.EN_PT) Direction.PT_EN else Direction.EN_PT
            directionButton.text = cameraDirectionLabel()
            directionButton.contentDescription = "${direction.label}. Toque para inverter os idiomas."
            cache.clear(); resetLiveCapture()
            if (frozen) recognizeFrozen()
            status.text = if (ready) "Aponte para um texto e mantenha a câmera estável." else "Prepare a tradução com Wi-Fi."
        }
        directionButton.contentDescription = "${direction.label}. Toque para inverter os idiomas."
        section = controls
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        prepare = button("Baixar idioma · Wi-Fi") { prepareTranslation() }
        controls.removeView(prepare)
        AppUi.icon(prepare, "download", "Baixar idioma com Wi-Fi", dark = true)
        actionRow.addView(prepare, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(16) })
        freezeButton = button("Congelar para ler") { toggleFreeze() }
        AppUi.icon(freezeButton, "pause", "Congelar imagem para ler", primary = true)
        controls.removeView(freezeButton)
        actionRow.gravity = Gravity.CENTER
        actionRow.addView(freezeButton, LinearLayout.LayoutParams(dp(64), dp(64)))
        actionRow.addView(View(this), LinearLayout.LayoutParams(dp(68), 1))
        controls.addView(actionRow)
        status = TextView(this).apply {
            setPadding(0, dp(8), 0, dp(4))
            textSize = 14f; setTextColor(Color.rgb(208, 225, 219))
            gravity = Gravity.CENTER_VERTICAL
            minLines = 2; maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE
            text = "OCR local • aponte para texto em português ou inglês."
            controls.addView(this, 0)
        }
        preview = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP && !frozen) status.text = "Ajustando foco… mantenha o texto estável."
                false // Let PreviewView/CameraController handle tap-to-focus and pinch-to-zoom.
            }
        }
        overlay = TranslationOverlay(this)
        frozenImage = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY; visibility = View.GONE }
        val viewport = FrameLayout(this).apply {
            addView(preview, FrameLayout.LayoutParams(-1, -1))
            addView(frozenImage, FrameLayout.LayoutParams(-1, -1))
            addView(this@CameraTranslationActivity.overlay, FrameLayout.LayoutParams(-1, -1))
        }
        body.addView(viewport, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        body.addView(controls)
        setContentView(body)
        camera = LifecycleCameraController(this).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            // Only preview: OCR reads actual preview bitmaps, exactly like manual pause.
            setEnabledUseCases(0)
            isTapToFocusEnabled = true
            isPinchToZoomEnabled = true
        }
        preview.controller = camera
    }

    override fun onStart() {
        super.onStart()
        active = true
        preview.keepScreenOn = true
        expiryJob = scope.launch {
            while (isActive) {
                if (!frozen) updateLivePreview()
                delay(180)
            }
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else permission.launch(Manifest.permission.CAMERA)
        readinessJob = scope.launch {
            try {
                ready = translator.isReady()
                if (active) { drawLatest() }
                if (active) status.text = if (ready) "Aponte para um texto e mantenha a câmera estável."
                    else "OCR disponível. Toque em Baixar idioma para baixar o idioma."
            } catch (error: Exception) { if (active) status.text = error.message }
        }
    }

    private fun startCamera() {
        try {
            camera.bindToLifecycle(this)
        } catch (error: Exception) {
            status.text = "Câmera indisponível. Feche outros apps de câmera e reabra esta tela. ${error.message.orEmpty()}"
        }
    }

    private fun cameraDirectionLabel() = if (direction == Direction.EN_PT) "Inglês   ⇄   Português" else "Português   ⇄   Inglês"

    private fun now() = SystemClock.elapsedRealtime()

    private fun observations(text: Text): List<TextObservation> = text.textBlocks.mapNotNull { block ->
        val points = block.cornerPoints ?: return@mapNotNull null
        if (points.size != 4) return@mapNotNull null
        val confidence = block.lines.map { it.confidence }.filter { it > 0f }.average()
            .takeIf { !it.isNaN() }?.toFloat() ?: 1f
        val coordinates = points.flatMap { listOf(it.x.toFloat(), it.y.toFloat()) }.toFloatArray()
        TextObservation(block.text, TextQuad(coordinates.toList().chunked(2).map { Vertex(it[0], it[1]) }), confidence)
    }.take(12)

    private fun resetLiveCapture() {
        captureCycle.reset(); surfaceTracker.reset(); surfaceEpoch++
        motionHistory.clear(); rows = emptyList(); lastTrackedAt = 0
        snapshotNumber = 0; captureMessage = "Aponte para um texto."
        drawLatest()
    }

    private suspend fun updateLivePreview() {
        if (preview.previewStreamState.value != PreviewView.StreamState.STREAMING) return
        val bitmap = preview.bitmap ?: return
        val token = generation
        val width = 240
        val height = (bitmap.height.toFloat() / bitmap.width * width).toInt().coerceAtLeast(32)
        val small = Bitmap.createScaledBitmap(bitmap, width, height, true)
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        if (small !== bitmap) small.recycle()
        val gray = IntArray(pixels.size) { i ->
            val color = pixels[i]
            ((color shr 16 and 255) * 77 + (color shr 8 and 255) * 150 + (color and 255) * 29) shr 8
        }
        val motion = withContext(Dispatchers.Default) {
            surfaceTracker.update(SurfaceMotionTracker.Frame(width, height, gray))
        }
        if (!active || frozen || generation != token) { bitmap.recycle(); return }
        val instant = now()
        if (motion != null) {
            motionHistory += motion
            rows = rows.map { it.copy(quad = motion.map(it.quad)) }.filter { it.quad.valid() }
            lastTrackedAt = instant
        } else {
            // Do not attach a translation to an unrelated image after tracking is lost.
            surfaceEpoch++; motionHistory.clear()
            if (instant - lastTrackedAt > 800) rows = emptyList()
        }
        drawLatest()
        if (ready && translationJob?.isActive != true && captureCycle.claim(instant)) {
            motionHistory.clear()
            processSnapshot(bitmap, false, width.toFloat() / bitmap.width,
                surfaceEpoch, 0)
        } else if (translationJob?.isActive != true) {
            motionHistory.clear()
            bitmap.recycle()
        } else bitmap.recycle()
        if (ready && translationJob?.isActive != true) {
            val seconds = ((captureCycle.remaining(instant) + 999) / 1000)
            status.text = "$captureMessage • nova captura em ${seconds}s"
        }
    }

    private fun toggleFreeze() {
        if (frozen) {
            frozen = false; generation++
            translationJob?.cancel(); translationJob = null
            frozenImage.setImageDrawable(null); frozenImage.visibility = View.GONE
            frozenBitmap = null
            resetLiveCapture()
            AppUi.icon(freezeButton, "pause", "Congelar imagem para ler", primary = true)
            status.text = "Ao vivo • toque para focar; use dois dedos para ampliar."
        } else {
            val bitmap = preview.bitmap
            if (bitmap == null) { status.text = "Aguarde a câmera iniciar antes de congelar."; return }
            frozen = true; generation++
            resetLiveCapture()
            translationJob?.cancel(); translationJob = null
            frozenBitmap = bitmap
            frozenImage.setImageBitmap(bitmap); frozenImage.visibility = View.VISIBLE
            AppUi.icon(freezeButton, "play", "Retomar câmera ao vivo", primary = true)
            // Recognize the exact displayed bitmap, so the frozen overlay and image agree.
            recognizeFrozen()
        }
    }

    private fun recognizeFrozen() {
        val bitmap = frozenBitmap ?: return
        rows = emptyList(); drawLatest()
        processSnapshot(bitmap, true, 1f, surfaceEpoch, 0)
    }

    /** Both automatic capture and manual pause use this exact bitmap/OCR/translation path. */
    private fun processSnapshot(bitmap: Bitmap, paused: Boolean, scale: Float, epoch: Int, historyStart: Int) {
        val token = generation
        val selectedDirection = direction
        translationJob = scope.launch {
            try {
                status.text = if (paused) "Lendo imagem congelada…" else "Capturando e traduzindo imagem…"
                val text = withTimeout(20_000) {
                    suspendCancellableCoroutine<Text> { continuation ->
                        recognizer.process(InputImage.fromBitmap(bitmap, 0))
                            .addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
                            .addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
                    }
                }
                val detected = observations(text).filter { it.quad.valid() }
                val translated = mutableListOf<OverlayText>()
                for ((index, region) in detected.withIndex()) {
                    val key = TextRegionTracker.key(region.text)
                    val value = if (ready) cache[key] ?: withTimeout(15_000) {
                        translator.translate(region.text, selectedDirection)
                    }.also { cache[key] = it } else null
                    val quad = TextQuad(region.quad.corners.map { Vertex(it.x * scale, it.y * scale) })
                    translated += OverlayText(index.toLong(), quad, value, 1f)
                }
                if (!active || generation != token || frozen != paused) return@launch
                if (!paused && epoch != surfaceEpoch) {
                    captureMessage = "Movimento forte; mantenha a câmera estável"
                    return@launch
                }
                // Bring snapshot coordinates forward through motion observed during OCR/translation.
                var projected: List<OverlayText> = translated
                if (!paused) for (motion in motionHistory.drop(historyStart))
                    projected = projected.map { it.copy(quad = motion.map(it.quad)) }
                rows = projected
                snapshotNumber++
                lastTrackedAt = now()
                captureMessage = if (rows.isEmpty()) "Captura $snapshotNumber: nenhum texto legível"
                    else "Captura $snapshotNumber traduzida"
                drawLatest()
                status.text = if (paused) "Imagem congelada • tradução alinhada à captura." else captureMessage
            } catch (cancelled: CancellationException) {
                if (cancelled is TimeoutCancellationException && token == generation)
                    status.text = "Leitura excedeu o tempo. A próxima captura tentará novamente."
                else throw cancelled
            } catch (error: Exception) {
                if (active && token == generation) status.text = "Falha na captura: ${error.message}"
            }
        }
    }

    private fun prepareTranslation() {
        if (preparationJob?.isActive == true) return
        ready = false
        prepare.isEnabled = false
        status.text = "Preparando tradução pelo Wi-Fi…"
        preparationJob = scope.launch {
            try {
                withTimeout(120_000) { translator.prepare() }
                ready = true
                drawLatest()
                if (frozen) recognizeFrozen()
                status.text = "Tradução preparada. Você já pode testar em modo avião."
            } catch (cancelled: CancellationException) {
                if (cancelled is TimeoutCancellationException) status.text = "Download excedeu o tempo. Confira o Wi-Fi e tente novamente."
                else throw cancelled
            } catch (error: Exception) { status.text = error.message }
            finally { prepare.isEnabled = !ready }
        }
    }

    private fun drawLatest() {
        // Reserve the same control space so readiness never resizes the camera viewport.
        val label = if (ready) "Idioma disponível offline" else "Baixar idioma com Wi-Fi"
        val kind = if (ready) "check" else "download"
        if (prepare.contentDescription != label) AppUi.icon(prepare, kind, label, dark = true)
        prepare.isEnabled = !ready && preparationJob?.isActive != true
        val scale = if (frozen) 1f else preview.width / 240f
        overlay.show(rows.map { row -> row.copy(quad = TextQuad(row.quad.corners.map {
            Vertex(it.x * scale, it.y * scale)
        })) })
    }

    override fun onStop() {
        active = false; generation++
        expiryJob?.cancel(); readinessJob?.cancel()
        preview.keepScreenOn = false
        frozen = false
        frozenImage.setImageDrawable(null); frozenImage.visibility = View.GONE
        // A pending ML Kit task may still read the bitmap; let GC reclaim it safely.
        frozenBitmap = null
        AppUi.icon(freezeButton, "pause", "Congelar imagem para ler", primary = true)
        resetLiveCapture()
        translationJob?.cancel(); preparationJob?.cancel()
        camera.unbind()
        rows = emptyList(); overlay.show(emptyList())
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("direction", direction.ordinal)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        scope.cancel(); recognizer.close(); translator.close()
        super.onDestroy()
    }

}
