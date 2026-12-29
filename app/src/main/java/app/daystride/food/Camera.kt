package app.daystride.food

import android.os.SystemClock
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun ScannerPreview(
    modifier: Modifier,
    torch: Boolean,
    onFlash: (Boolean) -> Unit,
    onError: () -> Unit,
    onBarcode: (String) -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val callback by rememberUpdatedState(onBarcode)
    val error by rememberUpdatedState(onError)
    val flash by rememberUpdatedState(onFlash)
    AndroidView(
        factory = { view },
        modifier = modifier.pointerInput(view) {
            detectTapGestures { pos ->
                val point = view.meteringPointFactory.createPoint(pos.x, pos.y)
                camera?.cameraControl?.startFocusAndMetering(
                    FocusMeteringAction.Builder(point).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                )
            }
        },
    )
    LaunchedEffect(camera, torch) {
        if (camera?.cameraInfo?.hasFlashUnit() == true) camera?.cameraControl?.enableTorch(torch)
    }
    DisposableEffect(view, owner) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val active = AtomicBoolean(true)
        val task = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        task.addListener({
            if (!active.get()) return@addListener
            runCatching {
                val source = task.get()
                provider = source
                val decoder = FrameAnalyzer { code ->
                    main.execute { if (active.compareAndSet(true, false)) callback(code) }
                }
                analysis.setAnalyzer(worker, decoder)
                val selector = if (source.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA))
                    CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                camera = source.bindToLifecycle(owner, selector, preview, analysis)
                flash(camera?.cameraInfo?.hasFlashUnit() == true)
            }.onFailure { error() }
        }, main)
        onDispose {
            active.set(false)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            worker.shutdown()
        }
    }
}

private class FrameAnalyzer(private val onBarcode: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val decoder = BarcodeDecoder()
    private var packed = ByteArray(0)
    private var last = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = SystemClock.elapsedRealtime()
            if (now - last < 130) return
            last = now
            val plane = image.planes[0]
            val input = plane.buffer
            val w = image.width
            val h = image.height
            if (packed.size != w * h) packed = ByteArray(w * h)
            val start = input.position()
            for (row in 0 until h) {
                val offset = start + row * plane.rowStride
                if (offset + (w - 1) * plane.pixelStride >= input.limit()) return
                if (plane.pixelStride == 1) {
                    input.position(offset)
                    input.get(packed, row * w, w)
                } else {
                    for (x in 0 until w) packed[row * w + x] = input[offset + x * plane.pixelStride]
                }
            }
            decoder.decode(packed, w, h)?.let(onBarcode)
        } finally {
            image.close()
        }
    }
}
