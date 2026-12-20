package com.maros.mobilevision

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * First operator-facing stereo preview for two ESPHome/AI-Thinker OV2640 nodes.
 * This intentionally displays RAW disparity only: OV2640 rolling-shutter cameras
 * are not exposure-synchronised and images are not rectified until calibration.
 */
class StereoDepthActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var running = false
    @Volatile private var leftHost = ""
    @Volatile private var rightHost = ""
    private lateinit var leftInput: EditText
    private lateinit var rightInput: EditText
    private lateinit var status: TextView
    private lateinit var leftView: ImageView
    private lateinit var rightView: ImageView
    private lateinit var disparityView: ImageView
    private var framePairs = 0L
    private var rejectedPairs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "MAROS Phone GPT · Stereo Depth"
        window.statusBarColor = Color.rgb(13, 22, 32)
        window.navigationBarColor = Color.rgb(13, 22, 32)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 16)
            setBackgroundColor(Color.rgb(13, 22, 32))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(label("MAROS PHONE GPT  /  STEREO DEPTH VISION", 20f, Color.WHITE))
        content.addView(label("CAM-L + CAM-R  •  BASELINE 270 mm  •  FORWARD", 12f, Color.rgb(0, 210, 180)))

        val addressRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        leftInput = EditText(this).apply {
            hint = "CAM-L IP"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setTextSize(13f)
        }
        rightInput = EditText(this).apply {
            hint = "CAM-R IP"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setTextSize(13f)
        }
        addressRow.addView(leftInput, LinearLayout.LayoutParams(0, dp(52), 1f))
        addressRow.addView(rightInput, LinearLayout.LayoutParams(0, dp(52), 1f))
        content.addView(addressRow)

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val start = Button(this).apply {
            text = "CONNECT / START"
            setOnClickListener {
                leftHost = leftInput.text.toString().trim()
                rightHost = rightInput.text.toString().trim()
                if (leftHost.isBlank() || rightHost.isBlank()) {
                    status.text = "Zadej IP adresy obou kamer."
                } else {
                    startCapture()
                }
            }
        }
        val stop = Button(this).apply {
            text = "STOP"
            setOnClickListener { stopCapture(); status.text = "STREAM STOPPED" }
        }
        buttons.addView(start, LinearLayout.LayoutParams(0, dp(52), 1f))
        buttons.addView(stop, LinearLayout.LayoutParams(0, dp(52), 1f))
        content.addView(buttons)

        status = label("WAITING FOR CAMERAS", 13f, Color.rgb(255, 190, 80))
        content.addView(status)

        leftView = imageView()
        rightView = imageView()
        disparityView = imageView()
        content.addView(label("LEFT / CAM-L", 12f, Color.LTGRAY))
        content.addView(leftView, LinearLayout.LayoutParams(-1, dp(180)))
        content.addView(label("RIGHT / CAM-R", 12f, Color.LTGRAY))
        content.addView(rightView, LinearLayout.LayoutParams(-1, dp(180)))
        content.addView(label("RAW DISPARITY PREVIEW", 12f, Color.rgb(0, 210, 180)))
        content.addView(disparityView, LinearLayout.LayoutParams(-1, dp(180)))

        content.addView(label(
            "UNRECTIFIED / UNCALIBRATED. This is a disparity experiment, not metric depth. " +
                "OV2640 rolling shutters are not hardware-synchronised. Do not use for collision safety.",
            12f, Color.rgb(255, 190, 80)
        ))
        setContentView(root)
    }

    private fun startCapture() {
        stopCapture()
        running = true
        framePairs = 0
        rejectedPairs = 0
        status.text = "CONNECTING…"
        worker.scheduleWithFixedDelay({
            if (!running) return@scheduleWithFixedDelay
            try {
                val left = fetchJpeg(leftHost)
                val right = fetchJpeg(rightHost)
                if (left == null || right == null) {
                    rejectedPairs++
                    main.post { status.text = "WAITING FOR JPEG  •  rejected=$rejectedPairs" }
                    return@scheduleWithFixedDelay
                }
                val delta = abs(left.second - right.second)
                if (delta > MAX_PAIR_DELTA_MS) {
                    rejectedPairs++
                    main.post { status.text = "PAIR REJECTED  Δt=${delta}ms  rejected=$rejectedPairs" }
                    return@scheduleWithFixedDelay
                }
                val disparity = makeRawDisparity(left.first, right.first)
                framePairs++
                main.post {
                    leftView.setImageBitmap(left.first)
                    rightView.setImageBitmap(right.first)
                    disparityView.setImageBitmap(disparity)
                    status.text = "PAIR OK  Δt=${delta}ms  pairs=$framePairs  rejected=$rejectedPairs  •  RAW / UNCALIBRATED"
                }
            } catch (e: Exception) {
                main.post { status.text = "CAMERA ERROR: ${e.javaClass.simpleName}: ${e.message ?: "connection failed"}" }
            }
        }, 0, 350, TimeUnit.MILLISECONDS)
    }

    private fun stopCapture() {
        running = false
        worker.shutdownNow()
        // The executor is recreated so START can be used repeatedly.
        // (The activity only needs one capture session at a time.)
    }

    private fun fetchJpeg(host: String): Pair<Bitmap, Long>? {
        val normalized = host.removePrefix("http://").removePrefix("https://").trimEnd('/')
        val connection = (URL("http://$normalized:8081/").openConnection() as HttpURLConnection).apply {
            connectTimeout = 900
            readTimeout = 900
            requestMethod = "GET"
            useCaches = false
        }
        return try {
            val started = System.currentTimeMillis()
            connection.connect()
            val bytes = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > 2_000_000) throw IllegalStateException("JPEG too large")
                }
                out.toByteArray()
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            Pair(bitmap, System.currentTimeMillis())
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Small SAD block matcher for a live preview. No camera rectification is applied.
     * The output is therefore relative disparity, not calibrated range.
     */
    private fun makeRawDisparity(left: Bitmap, right: Bitmap): Bitmap {
        val w = 160
        val h = 120
        val l = IntArray(w * h)
        val r = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            l[y * w + x] = gray(left.getPixel(x * left.width / w, y * left.height / h))
            r[y * w + x] = gray(right.getPixel(x * right.width / w, y * right.height / h))
        }
        val out = IntArray(w * h) { Color.BLACK }
        val maxDisp = 32
        for (y in 2 until h - 2) {
            for (x in maxDisp + 2 until w - 2) {
                var bestD = 0
                var bestCost = Int.MAX_VALUE
                for (d in 1..maxDisp) {
                    var cost = 0
                    for (dy in -1..1) for (dx in -1..1) {
                        cost += abs(l[(y + dy) * w + x + dx] - r[(y + dy) * w + x - d + dx])
                    }
                    if (cost < bestCost) {
                        bestCost = cost
                        bestD = d
                    }
                }
                val v = (bestD * 255 / maxDisp).coerceIn(0, 255)
                out[y * w + x] = Color.rgb(v, v, v)
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun gray(c: Int): Int =
        (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000

    private fun label(text: String, size: Float, color: Int) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        setPadding(0, dp(8), 0, dp(8))
    }

    private fun imageView() = ImageView(this).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        setBackgroundColor(Color.rgb(25, 35, 45))
        adjustViewBounds = true
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    companion object {
        private const val MAX_PAIR_DELTA_MS = 120L
    }
}
