package com.gincz.ginlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.util.AtomicFile
import android.util.Log
import android.widget.ImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Random
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class WallpaperManager(
    private val wallpaperBack: ImageView,
    private val wallpaperFront: ImageView
) {
    private var cycleJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)
    private val prefs = wallpaperFront.context.getSharedPreferences("gin_launcher_prefs", Context.MODE_PRIVATE)
    private val cacheDir = wallpaperFront.context.cacheDir
    private var displayedCategory: String? = null

    private data class Candidate(val id: String, val url: String, val width: Int)
    private data class Photo(val bitmap: Bitmap, val bytes: ByteArray, val id: String, val hash: String)

    companion object {
        private const val ROTATION_DELAY = 5 * 60 * 60 * 1000L
        private const val RETRY_DELAY = 2 * 60 * 1000L
        private const val MAX_IMAGE_BYTES = 24L * 1024 * 1024
        private const val HISTORY_KEY = "wp_seen_photos"
        private const val TAG = "LauncherWallpaper"
        private val cacheLock = Any()
        private val client = OkHttpClient.Builder()
            .callTimeout(12, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()

        val CATEGORIES = listOf(
            "nature" to "Природа",
            "flowers" to "Цветы",
            "space" to "Космос",
            "earth" to "Земля",
            "abstract" to "Абстракция",
            "naruto" to "Наруто",
            "cities" to "Города",
            "ocean" to "Океан",
            "cars" to "Автомобили",
            "animals" to "Животные",
            "random" to "Случайно из всех",
            "procedural" to "Градиенты (Генеративные)"
        )

        private val categoryTags = mapOf(
            "nature" to "landscape",
            "flowers" to "flowers",
            "space" to "space",
            "earth" to "Earth",
            "abstract" to "abstract",
            "naruto" to "Naruto",
            "cities" to "cityscape",
            "ocean" to "ocean",
            "cars" to "cars",
            "animals" to "animals"
        )
    }

    fun getCurrentCategory(): String {
        val saved = prefs.getString("wallpaper_category", "space")
        return CATEGORIES.firstOrNull { it.first == saved }?.first ?: "space"
    }

    fun getCategoryLabel(catKey: String): String {
        return CATEGORIES.firstOrNull { it.first == catKey }?.second ?: "Космос"
    }

    fun setCategory(newCategory: String) {
        require(CATEGORIES.any { it.first == newCategory })
        prefs.edit().putString("wallpaper_category", newCategory).apply()
        startCycling()
    }

    fun startCycling() {
        stopCycling()
        val category = getCurrentCategory()
        if (displayedCategory != category) clearWallpaper()
        cycleJob = scope.launch {
            while (isActive) {
                delay(refreshWallpaper(category))
            }
        }
    }

    fun stopCycling() {
        cycleJob?.cancel()
        wallpaperFront.animate().cancel()
        wallpaperFront.alpha = 1f
        wallpaperBack.setImageDrawable(null)
    }

    private suspend fun refreshWallpaper(category: String): Long {
        val width = wallpaperFront.width.takeIf { it > 0 } ?: 1920
        val height = wallpaperFront.height.takeIf { it > 0 } ?: 1080
        if (category == "procedural") {
            val bitmap = withContext(Dispatchers.Default) {
                generateInfiniteProceduralWallpaper(Random().nextLong(), width, height)
            }
            showWallpaper(category, bitmap)
            return ROTATION_DELAY
        }

        val history = prefs.getStringSet(HISTORY_KEY, emptySet()).orEmpty()
        val photo = withContext(Dispatchers.IO) { fetchPhoto(category, history, width, height) }
        if (photo != null) {
            val latestHistory = prefs.getStringSet(HISTORY_KEY, emptySet()).orEmpty()
            if (photo.id in latestHistory || photo.hash in latestHistory) return RETRY_DELAY
            prefs.edit().putStringSet(HISTORY_KEY, latestHistory + photo.id + photo.hash).apply()
            showWallpaper(category, photo.bitmap)
            withContext(Dispatchers.IO) { cachePhoto(category, photo.bytes) }
            return ROTATION_DELAY
        }

        if (displayedCategory != category) {
            val cached = withContext(Dispatchers.IO) {
                try {
                    val bytes = synchronized(cacheLock) { cacheFile(category).readFully() }
                    decodePhoto(bytes, width, height)
                } catch (_: IOException) {
                    null
                }
            }
            cached?.let { showWallpaper(category, it) }
        }
        return RETRY_DELAY
    }

    private fun clearWallpaper() {
        wallpaperFront.setImageDrawable(null)
        displayedCategory = null
    }

    private fun showWallpaper(category: String, bitmap: Bitmap) {
        wallpaperFront.animate().cancel()
        val previous = wallpaperFront.drawable
        wallpaperBack.setImageDrawable(previous)
        wallpaperFront.setImageDrawable(BitmapDrawable(wallpaperFront.resources, bitmap))
        wallpaperFront.alpha = if (previous == null) 1f else 0f
        if (previous != null) {
            wallpaperFront.animate().alpha(1f).setDuration(2200L)
                .withEndAction { wallpaperBack.setImageDrawable(null) }.start()
        }
        displayedCategory = category
    }

    private suspend fun fetchPhoto(category: String, history: Set<String>, width: Int, height: Int): Photo? {
        val tags = if (category == "random") categoryTags.values.shuffled() else listOf(categoryTags.getValue(category))
        var attempts = 0
        for (tag in tags) {
            val candidates = search(tag) ?: return null
            for (candidate in candidates.sortedByDescending { it.width >= 3840 }) {
                currentCoroutineContext().ensureActive()
                if (candidate.id in history) continue
                val url = candidate.url.toHttpUrlOrNull() ?: continue
                if (!url.isHttps || url.host != "w.wallhaven.cc") continue
                if (attempts++ >= 5) return null
                val bytes = readResponse(Request.Builder().url(url).build(), MAX_IMAGE_BYTES) ?: continue
                val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                if (hash in history) continue
                val bitmap = decodePhoto(bytes, width, height) ?: continue
                return Photo(bitmap, bytes, candidate.id, hash)
            }
        }
        return null
    }

    private suspend fun search(tag: String): List<Candidate>? {
        currentCoroutineContext().ensureActive()
        val url = "https://wallhaven.cc/api/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "+$tag")
            .addQueryParameter("sorting", "random")
            .addQueryParameter("atleast", "2560x1440")
            .addQueryParameter("ratios", "16x9")
            .addQueryParameter("purity", "100")
            .addQueryParameter("categories", "111")
            .build()
        val bytes = readResponse(Request.Builder().url(url).build(), 256 * 1024L) ?: return null
        return try {
            val data = JSONObject(bytes.toString(Charsets.UTF_8)).getJSONArray("data")
            (0 until data.length()).mapNotNull { index ->
                val item = data.getJSONObject(index)
                val id = item.optString("id")
                val path = item.optString("path")
                if (id.isBlank() || path.isBlank() || item.optString("purity") != "sfw") null
                else Candidate(id, path, item.optInt("dimension_x"))
            }
        } catch (error: JSONException) {
            Log.w(TAG, "Invalid wallpaper search response", error)
            null
        }
    }

    private suspend fun readResponse(request: Request, limit: Long): ByteArray? =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!call.isCanceled()) Log.w(TAG, "Wallpaper request failed for ${request.url.host}", e)
                    continuation.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val bytes = try {
                        response.use {
                            val body = it.body
                            if (!it.isSuccessful || body == null || body.contentLength() > limit) {
                                null
                            } else {
                                val source = body.source()
                                if (source.request(limit + 1)) null else source.readByteArray()
                            }
                        }
                    } catch (error: IOException) {
                        if (!call.isCanceled()) Log.w(TAG, "Wallpaper download interrupted", error)
                        null
                    }
                    continuation.resume(bytes)
                }
            })
        }

    private fun cacheFile(category: String) = AtomicFile(File(cacheDir, "wp_verified_$category"))

    private suspend fun cachePhoto(category: String, bytes: ByteArray) {
        val context = currentCoroutineContext()
        synchronized(cacheLock) {
            context.ensureActive()
            val file = cacheFile(category)
            try {
                val output = file.startWrite()
                try {
                    output.write(bytes)
                    file.finishWrite(output)
                } catch (error: IOException) {
                    file.failWrite(output)
                    throw error
                }
            } catch (error: IOException) {
                Log.w(TAG, "Could not cache wallpaper for $category", error)
            }
        }
    }

    private fun decodePhoto(bytes: ByteArray, width: Int, height: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth < 2560 || options.outHeight < 1440 ||
            options.outWidth.toLong() * 9 != options.outHeight.toLong() * 16
        ) return null
        options.inSampleSize = calculateInSampleSize(options, width.coerceAtMost(3840), height.coerceAtMost(2160))
        options.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    // =========================================================================
    // Infinite Mathematical Generative Wallpaper Algorithm
    // =========================================================================
    private fun generateInfiniteProceduralWallpaper(seed: Long, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rng = Random(seed)

        val w = width.toFloat()
        val h = height.toFloat()

        // 1. Mathematical Harmonic Color Palette Synthesis (HSV Color Theory)
        val baseHue = rng.nextFloat() * 360f
        val harmonyType = rng.nextInt(5)

        // Generate secondary and accent hues based on mathematical harmony angles
        val secondHue = when (harmonyType) {
            0 -> (baseHue + 30f + rng.nextFloat() * 15f) % 360f // Analogous
            1 -> (baseHue + 120f) % 360f                       // Triadic
            2 -> (baseHue + 150f) % 360f                       // Split-Complementary
            3 -> (baseHue + 180f) % 360f                       // Complementary
            else -> baseHue                                    // Monochromatic depth
        }
        val thirdHue = (secondHue + 40f + rng.nextFloat() * 30f) % 360f

        // 2. Base Deep Atmospheric Gradient
        val bgCenterColor = Color.HSVToColor(floatArrayOf(baseHue, 0.65f, 0.10f))
        val bgEdgeColor = Color.HSVToColor(floatArrayOf(baseHue, 0.70f, 0.02f))

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * (0.35f + rng.nextFloat() * 0.30f),
                h * (0.25f + rng.nextFloat() * 0.30f),
                Math.max(w, h) * (0.80f + rng.nextFloat() * 0.30f),
                bgCenterColor,
                bgEdgeColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // 3. Subtle Ambient Aura Glow
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            val auraColor = Color.HSVToColor(28, floatArrayOf(secondHue, 0.85f, 0.70f))
            shader = RadialGradient(
                w * (0.4f + rng.nextFloat() * 0.4f),
                h * (0.2f + rng.nextFloat() * 0.3f),
                w * 0.55f,
                auraColor,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(w * 0.5f, h * 0.35f, w * 0.55f, auraPaint)

        // 4. Multi-Layer Generative Bezier Aurora Waves (2 to 4 layers)
        val layerCount = 2 + rng.nextInt(3)
        for (i in 0 until layerCount) {
            val hue = if (i % 2 == 0) secondHue else thirdHue
            val ribbonWidth = h * (0.16f + rng.nextFloat() * 0.22f)

            val startY = h * (0.60f + rng.nextFloat() * 0.28f)
            val cp1X = w * (0.25f + rng.nextFloat() * 0.18f)
            val cp1Y = h * (0.12f + rng.nextFloat() * 0.24f)
            val cp2X = w * (0.62f + rng.nextFloat() * 0.18f)
            val cp2Y = h * (0.70f + rng.nextFloat() * 0.25f)
            val endY = h * (0.26f + rng.nextFloat() * 0.22f)

            val c1 = Color.HSVToColor(floatArrayOf(hue, 0.80f, 0.20f))
            val c2 = Color.HSVToColor(floatArrayOf(hue, 0.75f, 0.50f))
            val c3 = Color.HSVToColor(floatArrayOf(hue, 0.65f, 0.75f))
            val c4 = Color.HSVToColor(floatArrayOf((hue + 20f) % 360f, 0.40f, 0.90f))

            val ribbonColors = intArrayOf(c1, c2, c3, c4)
            val alpha = 85 + rng.nextInt(40)

            drawGenerativeRibbon(
                canvas, w, h,
                Pair(-w * 0.1f, startY),
                Pair(cp1X, cp1Y),
                Pair(cp2X, cp2Y),
                Pair(w * 1.15f, endY),
                ribbonWidth,
                ribbonColors,
                alpha
            )

            // Luminous glowing crest stroke along ribbon ridge
            val crestColor = Color.HSVToColor(140, floatArrayOf((hue + 10f) % 360f, 0.35f, 0.95f))
            drawLuminousCrest(
                canvas,
                Pair(-w * 0.1f, startY),
                Pair(cp1X, cp1Y),
                Pair(cp2X, cp2Y),
                Pair(w * 1.15f, endY),
                crestColor
            )
        }

        // 5. Scrim darkening for crystal-clear TV app icon and text legibility
        applyIconContrastScrim(canvas, w, h)

        return bitmap
    }

    private fun drawGenerativeRibbon(
        canvas: Canvas,
        w: Float,
        h: Float,
        startPoint: Pair<Float, Float>,
        cp1: Pair<Float, Float>,
        cp2: Pair<Float, Float>,
        endPoint: Pair<Float, Float>,
        ribbonWidth: Float,
        colors: IntArray,
        alpha: Int
    ) {
        val path = Path().apply {
            moveTo(startPoint.first, startPoint.second)
            cubicTo(cp1.first, cp1.second, cp2.first, cp2.second, endPoint.first, endPoint.second)
            lineTo(endPoint.first, endPoint.second + ribbonWidth)
            cubicTo(
                cp2.first, cp2.second + ribbonWidth * 0.85f,
                cp1.first, cp1.second + ribbonWidth * 1.05f,
                startPoint.first, startPoint.second + ribbonWidth * 0.95f
            )
            close()
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.alpha = alpha
            shader = LinearGradient(
                startPoint.first, startPoint.second,
                endPoint.first, endPoint.second,
                colors,
                null,
                Shader.TileMode.CLAMP
            )
        }

        canvas.drawPath(path, paint)
    }

    private fun drawLuminousCrest(
        canvas: Canvas,
        startPoint: Pair<Float, Float>,
        cp1: Pair<Float, Float>,
        cp2: Pair<Float, Float>,
        endPoint: Pair<Float, Float>,
        crestColor: Int
    ) {
        val crestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            shader = LinearGradient(
                startPoint.first, startPoint.second,
                endPoint.first, endPoint.second,
                intArrayOf(Color.TRANSPARENT, crestColor, Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val crestPath = Path().apply {
            moveTo(startPoint.first, startPoint.second)
            cubicTo(cp1.first, cp1.second, cp2.first, cp2.second, endPoint.first, endPoint.second)
        }

        canvas.drawPath(crestPath, crestPaint)
    }

    private fun applyIconContrastScrim(canvas: Canvas, w: Float, h: Float) {
        val verticalScrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, h * 0.20f,
                0f, h,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(90, 4, 6, 9),
                    Color.argb(210, 4, 6, 9),
                    Color.argb(240, 3, 4, 6)
                ),
                floatArrayOf(0f, 0.40f, 0.75f, 1.0f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, verticalScrimPaint)

        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f, h * 0.45f,
                w * 0.75f,
                Color.TRANSPARENT,
                Color.argb(160, 2, 3, 5),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, vignettePaint)
    }
}
