package com.gincz.ginlauncher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.content.SharedPreferences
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
import android.widget.ImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Random

class WallpaperManager(
    private val wallpaperBack: ImageView,
    private val wallpaperFront: ImageView
) {
    private var cycleJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)
    private var isApplying = false

    companion object {
        const val FIVE_HOURS_MILLIS = 5 * 3600 * 1000L // 5 hours wallpaper rotation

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

        val CATEGORY_KEYWORDS = mapOf(
            "nature" to "nature landscape mountains",
            "flowers" to "flowers macro botanical",
            "space" to "space cosmos nebula galaxy",
            "earth" to "earth aerial satellite planet",
            "abstract" to "abstract dark 4k minimal",
            "naruto" to "naruto anime art",
            "cities" to "city night architecture skyline",
            "ocean" to "ocean sea underwater marine",
            "cars" to "supercar automotive racing",
            "animals" to "wildlife animals majestic",
            "random" to "wallpaper 4k landscape"
        )

        // Fallback curated 4K Unsplash direct URLs (?w=3840&q=85)
        val FALLBACK_4K_URLS = mapOf(
            "nature" to listOf(
                "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=3840&q=85",
                "https://images.unsplash.com/photo-1469474968028-56623f02e42e?w=3840&q=85",
                "https://images.unsplash.com/photo-1426604966848-d7adac402bff?w=3840&q=85",
                "https://images.unsplash.com/photo-1470071459604-3b5ec3a7fe05?w=3840&q=85"
            ),
            "space" to listOf(
                "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=3840&q=85",
                "https://images.unsplash.com/photo-1506703719100-a0f3a48c0f86?w=3840&q=85",
                "https://images.unsplash.com/photo-1446776811953-b23d57bd21aa?w=3840&q=85"
            ),
            "flowers" to listOf(
                "https://images.unsplash.com/photo-1490750967868-88aa4486c946?w=3840&q=85",
                "https://images.unsplash.com/photo-1508610048659-a06b669e3321?w=3840&q=85"
            ),
            "earth" to listOf(
                "https://images.unsplash.com/photo-1614728894747-a83421e2b9c9?w=3840&q=85",
                "https://images.unsplash.com/photo-1529963183134-61a90db47eaf?w=3840&q=85"
            ),
            "abstract" to listOf(
                "https://images.unsplash.com/photo-1550684848-fac1c5b4e853?w=3840&q=85",
                "https://images.unsplash.com/photo-1579783900882-c0d3dad7b119?w=3840&q=85"
            ),
            "naruto" to (1..10).map { i ->
                String.format(java.util.Locale.US, "https://gincz.com/wallpapers/naruto/naruto_%02d.jpg", i)
            },
            "cities" to listOf(
                "https://images.unsplash.com/photo-1514565131-fce0801e5785?w=3840&q=85",
                "https://images.unsplash.com/photo-1477959858617-67f30bc75b82?w=3840&q=85"
            ),
            "ocean" to listOf(
                "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=3840&q=85",
                "https://images.unsplash.com/photo-1518837695005-2083093ee35b?w=3840&q=85"
            ),
            "cars" to listOf(
                "https://images.unsplash.com/photo-1617814076367-b759c7d7e738?w=3840&q=85",
                "https://images.unsplash.com/photo-1503376780353-7e6692767b70?w=3840&q=85"
            ),
            "animals" to listOf(
                "https://images.unsplash.com/photo-1564349683136-77e08dba1ef7?w=3840&q=85",
                "https://images.unsplash.com/photo-1534188753412-3e26d0d618d6?w=3840&q=85"
            )
        )
    }

    private fun getPrefs(): SharedPreferences {
        return wallpaperFront.context.getSharedPreferences("gin_launcher_prefs", Context.MODE_PRIVATE)
    }

    fun getCurrentCategory(): String {
        return getPrefs().getString("wallpaper_category", "space") ?: "space"
    }

    fun getCategoryLabel(catKey: String): String {
        return CATEGORIES.firstOrNull { it.first == catKey }?.second ?: "Космос"
    }

    fun setCategory(newCategory: String) {
        val prefs = getPrefs()
        prefs.edit()
            .putString("wallpaper_category", newCategory)
            .putLong("wp_last_change_time", System.currentTimeMillis())
            .apply()
        applyCurrentWallpaper(animate = true)
    }

    fun startCycling() {
        cycleJob?.cancel()
        checkAndRotateIfNeeded(animate = false)

        cycleJob = scope.launch {
            while (isActive) {
                delay(30 * 1000L) // check every 30 seconds
                val prefs = getPrefs()
                val lastTime = prefs.getLong("wp_last_change_time", 0L)
                val now = System.currentTimeMillis()
                if (now < lastTime || now - lastTime >= FIVE_HOURS_MILLIS) {
                    advanceToNextWallpaper(animate = true)
                }
            }
        }
    }

    fun stopCycling() {
        cycleJob?.cancel()
    }

    private fun checkAndRotateIfNeeded(animate: Boolean) {
        val prefs = getPrefs()
        val lastTime = prefs.getLong("wp_last_change_time", 0L)
        val now = System.currentTimeMillis()
        if (lastTime == 0L || now < lastTime || now - lastTime >= FIVE_HOURS_MILLIS) {
            advanceToNextWallpaper(animate = animate)
        } else {
            applyCurrentWallpaper(animate = animate)
        }
    }

    private fun advanceToNextWallpaper(animate: Boolean) {
        val prefs = getPrefs()
        prefs.edit()
            .putLong("wp_last_change_time", System.currentTimeMillis())
            .apply()
        applyCurrentWallpaper(animate = animate)
    }

    private fun applyCurrentWallpaper(animate: Boolean) {
        if (isApplying) return
        isApplying = true

        val category = getCurrentCategory()

        scope.launch {
            try {
                val width = if (wallpaperFront.width > 0) wallpaperFront.width else 1920
                val height = if (wallpaperFront.height > 0) wallpaperFront.height else 1080

                val bitmap = if (category == "procedural") {
                    withContext(Dispatchers.Default) {
                        val seed = System.currentTimeMillis() xor 0x5DEECE66DL
                        generateInfiniteProceduralWallpaper(seed, width, height)
                    }
                } else {
                    // Fetch dynamic fresh 4K wallpaper by keyword from Wallhaven API
                    fetchDynamic4KWallpaper(category, width, height) ?: withContext(Dispatchers.Default) {
                        val seed = System.currentTimeMillis()
                        generateInfiniteProceduralWallpaper(seed, width, height)
                    }
                }

                val drawable = BitmapDrawable(wallpaperFront.resources, bitmap)

                if (!animate || wallpaperFront.drawable == null) {
                    wallpaperFront.setImageDrawable(drawable)
                    wallpaperFront.alpha = 1.0f
                    wallpaperBack.setImageDrawable(null)
                    return@launch
                }

                // Smooth 2.2-second cinematic crossfade
                wallpaperBack.setImageDrawable(wallpaperFront.drawable)
                wallpaperBack.alpha = 1.0f

                wallpaperFront.setImageDrawable(drawable)
                wallpaperFront.alpha = 0.0f
                wallpaperFront.animate()
                    .alpha(1.0f)
                    .setDuration(2200L)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            wallpaperBack.setImageDrawable(null)
                        }
                    })
                    .start()
            } finally {
                isApplying = false
            }
        }
    }

    /**
     * Dynamically queries the free Wallhaven API for random 4K Ultra HD (3840x2160) wallpapers
     * by category keyword without repeating.
     */
    private suspend fun fetchDynamic4KWallpaper(category: String, reqW: Int, reqH: Int): Bitmap? {
        return withContext(Dispatchers.IO) {
            val keyword = CATEGORY_KEYWORDS[category] ?: "wallpaper 4k"
            val queryUrl = try {
                "https://wallhaven.cc/api/v1/search?q=" +
                        URLEncoder.encode(keyword, "UTF-8") +
                        "&sorting=random&resolutions=3840x2160,2560x1440&ratios=16x9&purity=100"
            } catch (_: Exception) {
                ""
            }

            var chosenImageUrl: String? = null

            // 1. Query Wallhaven API for a fresh random list of 4K wallpapers
            if (queryUrl.isNotEmpty()) {
                try {
                    val conn = URL(queryUrl).openConnection() as HttpURLConnection
                    conn.connectTimeout = 7000
                    conn.readTimeout = 9000
                    conn.setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 11; GIN-Launcher) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 TV Safari/537.36"
                    )

                    if (conn.responseCode in 200..299) {
                        val jsonStr = conn.inputStream.use { it.bufferedReader().readText() }
                        val root = JSONObject(jsonStr)
                        val dataArr = root.optJSONArray("data")
                        if (dataArr != null && dataArr.length() > 0) {
                            val randIdx = (Math.random() * dataArr.length()).toInt()
                            val item = dataArr.optJSONObject(randIdx)
                            chosenImageUrl = item?.optString("path")
                        }
                    }
                } catch (_: Exception) {}
            }

            // 2. If Wallhaven API failed, pick from curated high-res 4K fallbacks
            if (chosenImageUrl.isNullOrEmpty()) {
                val pool = FALLBACK_4K_URLS[category] ?: FALLBACK_4K_URLS["nature"]!!
                val randIdx = (Math.random() * pool.size).toInt()
                chosenImageUrl = pool[randIdx]
            }

            // 3. Download the 4K image and decode with memory-safe inSampleSize
            val downloadedBitmap = downloadAndDecodeBitmap(chosenImageUrl, category, reqW, reqH)
            downloadedBitmap ?: loadFromCache(category)
        }
    }

    private fun downloadAndDecodeBitmap(imageUrl: String, category: String, reqW: Int, reqH: Int): Bitmap? {
        return try {
            val conn = URL(imageUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 14000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 11; GIN-Launcher) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 TV Safari/537.36"
            )

            if (conn.responseCode in 200..299) {
                val bytes = conn.inputStream.use { it.readBytes() }
                try {
                    val cacheFile = File(wallpaperFront.context.cacheDir, "wp_live_${category}.jpg")
                    cacheFile.writeBytes(bytes)
                } catch (_: Exception) {}

                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                options.inSampleSize = calculateInSampleSize(options, reqW, reqH)
                options.inJustDecodeBounds = false
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun loadFromCache(category: String): Bitmap? {
        return try {
            val specific = File(wallpaperFront.context.cacheDir, "wp_live_${category}.jpg")
            if (specific.exists()) {
                BitmapFactory.decodeFile(specific.absolutePath)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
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
