package com.kashif.jarvis

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Takes one photo with no preview screen (front or back camera). Returns JPEG bytes or null. */
object Cam {
    @Suppress("MissingPermission")
    fun snap(ctx: Context, front: Boolean): ByteArray? {
        if (ctx.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) { Logx.add("Camera fail: permission not granted"); return null }
        val mgr = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val want = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        val id = mgr.cameraIdList.firstOrNull { mgr.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == want }
        if (id == null) { Logx.add("Camera fail: camera not found"); return null }
        val ht = HandlerThread("jarvis-cam"); ht.start()
        val h = Handler(ht.looper)
        val reader = ImageReader.newInstance(1280, 960, ImageFormat.JPEG, 3)
        var best: ByteArray? = null
        var count = 0
        reader.setOnImageAvailableListener({ r ->
            val im = r.acquireLatestImage()
            if (im != null) {
                try {
                    val b = im.planes[0].buffer
                    val a = ByteArray(b.remaining()); b.get(a)
                    best = a; count++
                } finally { im.close() }
            }
        }, h)
        var cam: CameraDevice? = null
        var session: CameraCaptureSession? = null
        try {
            val opened = CountDownLatch(1)
            mgr.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(c: CameraDevice) { cam = c; opened.countDown() }
                override fun onDisconnected(c: CameraDevice) { c.close(); opened.countDown() }
                override fun onError(c: CameraDevice, e: Int) { c.close(); opened.countDown() }
            }, h)
            if (!opened.await(6, TimeUnit.SECONDS) || cam == null) { Logx.add("Camera fail: could not open"); return null }
            val c = cam!!
            val ready = CountDownLatch(1)
            c.createCaptureSession(listOf(reader.surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) { session = s; ready.countDown() }
                override fun onConfigureFailed(s: CameraCaptureSession) { ready.countDown() }
            }, h)
            if (!ready.await(6, TimeUnit.SECONDS) || session == null) { Logx.add("Camera fail: session"); return null }
            val rb = c.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            rb.addTarget(reader.surface)
            rb.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            rb.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            session!!.setRepeatingRequest(rb.build(), null, h)
            val t0 = System.currentTimeMillis()
            while (System.currentTimeMillis() - t0 < 4500 && count < 6) Thread.sleep(100)
            return best
        } catch (e: Exception) {
            Logx.add("Camera fail: ${e.javaClass.simpleName}")
            return null
        } finally {
            try { session?.close() } catch (e: Exception) {}
            try { cam?.close() } catch (e: Exception) {}
            try { reader.close() } catch (e: Exception) {}
            ht.quitSafely()
        }
    }
}
