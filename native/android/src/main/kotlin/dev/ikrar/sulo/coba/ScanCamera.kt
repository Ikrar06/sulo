package dev.ikrar.sulo.coba

import android.util.Size
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import dev.ikrar.sulo.shared.ScanZoom
import java.util.concurrent.Executors

/** Codes are read from a seat, off the screen at the front of a hall: as sharp as a phone can still read many times a second. One that cannot gives its largest below this. */
private val READ_SIZE = Size(2560, 1920)

/** The light and the zoom, for a code far away at the front of a lecture hall. [plays]: the trial shows the zoom where no camera has one. */
class Lens(private val plays: Boolean = false) {
    private var camera: Camera? = null
    var torch by mutableStateOf(false)
        private set
    var hasTorch by mutableStateOf(false)
        private set
    var zoom by mutableFloatStateOf(1f)
        private set

    /** How far this phone's own camera reaches. */
    var most by mutableFloatStateOf(if (plays) ScanZoom.MOST else 1f)
        private set

    fun opened(next: Camera) {
        camera = next
        hasTorch = next.cameraInfo.hasFlashUnit()
        val reach = next.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
        if (!plays || reach >= 2f) most = minOf(reach, ScanZoom.MOST)
    }

    fun closed() {
        camera?.cameraControl?.enableTorch(false)
        camera = null
        torch = false
        hasTorch = false
        most = 1f
        zoom = 1f
    }

    fun toggleTorch() {
        torch = !torch
        camera?.cameraControl?.enableTorch(torch)
    }

    fun pinch(by: Float) = zoomTo(zoom * by)

    fun zoomTo(ratio: Float) {
        zoom = ratio.coerceIn(1f, most)
        camera?.cameraControl?.setZoomRatio(zoom)
    }
}

/** The live picture of the back camera. [onRead] is called on the main thread with whatever a QR code in it holds; no picture is ever kept. */
@Composable
fun LivePicture(lens: Lens, modifier: Modifier, onRead: (String) -> Unit, onNone: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val read by rememberUpdatedState(onRead)
    val none by rememberUpdatedState(onNone)
    val view = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // Drawn with the page, so the dimmed edge and the frame always lie over it.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner) {
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val codes = CodeReader()
        var over = false
        var provider: ProcessCameraProvider? = null
        val shown = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
        val sharp = ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(READ_SIZE, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()
        val frames = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setResolutionSelector(sharp).build()
        frames.setAnalyzer(worker) { image ->
            val text = image.use(codes::read)
            if (text != null) main.execute { if (!over) read(text) }
        }
        val coming = ProcessCameraProvider.getInstance(context)
        coming.addListener({
            if (!over) {
                runCatching {
                    provider = coming.get()
                    lens.opened(coming.get().bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, shown, frames))
                }.onFailure { none() }
            }
        }, main)
        onDispose {
            over = true
            lens.closed()
            provider?.unbind(shown, frames)
            worker.shutdown()
        }
    }
    AndroidView({
        val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                lens.pinch(detector.scaleFactor)
                return true
            }
        })
        view.apply {
            setOnTouchListener { touched, event ->
                pinch.onTouchEvent(event)
                if (event.actionMasked == MotionEvent.ACTION_UP) touched.performClick()
                true
            }
        }
    }, modifier)
}

/** Reads a QR code from the brightness of one frame, on the phone itself. */
private class CodeReader {
    private val reader = QRCodeReader()
    private val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)
    private var light = ByteArray(0)
    private var inverted = false

    /** Only the square in the middle, which holds the frame on the screen: the sharper the picture, the more there is to leave out. */
    fun read(image: ImageProxy): String? {
        val side = minOf(image.width, image.height)
        val (left, top) = (image.width - side) / 2 to (image.height - side) / 2
        if (light.size != side * side) light = ByteArray(side * side)
        val plane = image.planes[0]
        for (row in 0 until side) {
            plane.buffer.position((top + row) * plane.rowStride + left)
            plane.buffer.get(light, row * side, side)
        }
        val source = PlanarYUVLuminanceSource(light, side, side, 0, 0, side, side, false)
        // A projector may show it light on dark: every other frame is looked at that way round.
        inverted = !inverted
        return look(if (inverted) source.invert() else source)
    }

    /** Most frames hold no code at all, which the library tells by throwing. */
    private fun look(source: LuminanceSource): String? =
        runCatching { reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text }.getOrNull().also { reader.reset() }
}
