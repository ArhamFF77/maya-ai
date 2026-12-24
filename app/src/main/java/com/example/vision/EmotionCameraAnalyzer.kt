package com.example.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * Privacy-first optional facial emotion frame holder.
 * Strictly disabled by default; only binds when the user toggles Camera Emotion Sensing ON
 * and grants CAMERA permission. Keeps at most one tiny in-memory Bitmap (never written to disk).
 */
class EmotionCameraAnalyzer(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val latestFrame = AtomicReference<Bitmap?>(null)
    private var cameraProvider: ProcessCameraProvider? = null
    private var isBound = false

    fun bind(lifecycleOwner: LifecycleOwner) {
        if (isBound) return
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { useCase ->
                        useCase.setAnalyzer(executor) { image ->
                            try {
                                val bmp = image.toSmallBitmap()
                                if (bmp != null) {
                                    latestFrame.getAndSet(bmp)?.recycle()
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Frame conversion skipped", e)
                            } finally {
                                image.close()
                            }
                        }
                    }

                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    analysis
                )
                isBound = true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to bind optional emotion camera", e)
                isBound = false
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun consumeLatestSnapshot(): Bitmap? = latestFrame.getAndSet(null)

    fun unbind() {
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
        latestFrame.getAndSet(null)?.recycle()
        isBound = false
    }

    fun release() {
        unbind()
        executor.shutdown()
    }

    private fun ImageProxy.toSmallBitmap(): Bitmap? {
        if (format != ImageFormat.YUV_420_888) return null
        val yBuffer = planes[0].buffer
        val uBuffer = planes[1].buffer
        val vBuffer = planes[2].buffer
        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()
        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuv = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        val out = ByteArrayOutputStream()
        yuv.compressToJpeg(Rect(0, 0, width, height), 60, out)
        val jpegBytes = out.toByteArray()
        val decoded = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return null

        val maxDim = 288f
        val scale = (maxDim / maxOf(decoded.width, decoded.height)).coerceAtMost(1f)
        val matrix = Matrix().apply {
            postRotate(imageInfo.rotationDegrees.toFloat())
            postScale(scale, scale)
        }
        val transformed = Bitmap.createBitmap(
            decoded, 0, 0, decoded.width, decoded.height, matrix, true
        )
        if (transformed !== decoded) decoded.recycle()
        return transformed
    }

    companion object {
        private const val TAG = "EmotionCameraAnalyzer"
    }
}
