package com.alpha10.probhatferi.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

data class CustomThemeConfig(
    val id: String,
    val name: String,
    val isPreset: Boolean = false,
    val is3dKeys: Boolean = false,
    val imagePath: String? = null,
    val kbBgHex: String = "#1E293B",
    val keyBgHex: String = "#334155",
    val keyTextHex: String = "#FFFFFF",
    val specialKeyHex: String = "#263349",
    val borderHex: String = "#475569",
    val enterBgHex: String = "#1A73E8",
    val mutedHex: String = "#94A3B8",
    val accentHex: String = "#38BDF8",
    val imageBrightness: Int = 80,
    val bgBlur: Int = 0,
    val bgOverlay: Int = 25,
    val kbTransparency: Int = 95
) {
    fun isDarkTone(): Boolean {
        val color = runCatching { Color.parseColor(kbBgHex) }.getOrDefault(Color.DKGRAY)
        val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
        return lum < 0.5
    }
}

object ThemePresetCatalog {
    const val DEFAULT_PRESET_ID = "preset_probhat_default"
    const val LEGACY_3D_THEME_ID = "custom_default_3d_keys"
    const val DEFAULT_3D_THEME_ID = "preset_3d_keys"

    val THREE_D_KEYS_THEME = CustomThemeConfig(
        id = DEFAULT_3D_THEME_ID,
        name = "3D Keys",
        isPreset = true,
        is3dKeys = true,
        kbBgHex = "#1A202C",
        keyBgHex = "#374151",
        keyTextHex = "#F8FAFC",
        specialKeyHex = "#252F3F",
        borderHex = "#64748B",
        enterBgHex = "#1A73E8",
        mutedHex = "#94A3B8",
        accentHex = "#38BDF8"
    )

    val FEATURED_PRESETS: List<CustomThemeConfig> = listOf(
        CustomThemeConfig(
            id = "preset_dark_blue",
            name = "Dark Blue",
            isPreset = true,
            kbBgHex = "#1E293B",
            keyBgHex = "#334155",
            keyTextHex = "#FFFFFF",
            specialKeyHex = "#253247",
            borderHex = "#475569",
            enterBgHex = "#1A73E8",
            mutedHex = "#94A3B8",
            accentHex = "#38BDF8"
        ),
        CustomThemeConfig(
            id = "preset_clean_light",
            name = "Clean Light",
            isPreset = true,
            kbBgHex = "#E2E8F0",
            keyBgHex = "#FFFFFF",
            keyTextHex = "#0F172A",
            specialKeyHex = "#CBD5E1",
            borderHex = "#CBD5E1",
            enterBgHex = "#1A73E8",
            mutedHex = "#475569",
            accentHex = "#1A73E8"
        ),
        THREE_D_KEYS_THEME,
        CustomThemeConfig(
            id = "preset_forest",
            name = "Forest",
            isPreset = true,
            kbBgHex = "#132E23",
            keyBgHex = "#1F4938",
            keyTextHex = "#ECFDF5",
            specialKeyHex = "#183A2C",
            borderHex = "#2D6A4F",
            enterBgHex = "#10B981",
            mutedHex = "#A7F3D0",
            accentHex = "#34D399"
        )
    )

    val ALL_PRESETS: List<CustomThemeConfig> = listOf(
        CustomThemeConfig(
            id = DEFAULT_PRESET_ID,
            name = "PROBHAT Default",
            isPreset = true,
            kbBgHex = "#1E2125",
            keyBgHex = "#3E434B",
            keyTextHex = "#FFFFFF",
            specialKeyHex = "#262B33",
            borderHex = "#4B5563",
            enterBgHex = "#1A73E8",
            mutedHex = "#9AA3AD",
            accentHex = "#22C3E6"
        )
    ) + FEATURED_PRESETS + listOf(
        CustomThemeConfig(
            id = "preset_lavender",
            name = "Lavender",
            isPreset = true,
            kbBgHex = "#F3E8FF",
            keyBgHex = "#FFFFFF",
            keyTextHex = "#3B0764",
            specialKeyHex = "#E9D5FF",
            borderHex = "#D8B4FE",
            enterBgHex = "#7E22CE",
            mutedHex = "#6B21A8",
            accentHex = "#9333EA"
        ),
        CustomThemeConfig(
            id = "preset_midnight_amoled",
            name = "Midnight AMOLED",
            isPreset = true,
            kbBgHex = "#05070A",
            keyBgHex = "#161B22",
            keyTextHex = "#F8FAFC",
            specialKeyHex = "#0D1117",
            borderHex = "#30363D",
            enterBgHex = "#1A73E8",
            mutedHex = "#8B949E",
            accentHex = "#58A6FF"
        ),
        CustomThemeConfig(
            id = "preset_sunset_amber",
            name = "Sunset Amber",
            isPreset = true,
            kbBgHex = "#2A1815",
            keyBgHex = "#432823",
            keyTextHex = "#FFF7ED",
            specialKeyHex = "#351E1A",
            borderHex = "#7C2D12",
            enterBgHex = "#EA580C",
            mutedHex = "#FDBA74",
            accentHex = "#FB923C"
        ),
        CustomThemeConfig(
            id = "preset_ocean_slate",
            name = "Ocean Slate",
            isPreset = true,
            kbBgHex = "#0F172A",
            keyBgHex = "#1E293B",
            keyTextHex = "#E0F2FE",
            specialKeyHex = "#162032",
            borderHex = "#0284C7",
            enterBgHex = "#0284C7",
            mutedHex = "#7DD3FC",
            accentHex = "#38BDF8"
        )
    )

    fun resolveActiveTheme(
        activeThemeId: String,
        savedCustomThemes: List<CustomThemeConfig>
    ): CustomThemeConfig? {
        if (activeThemeId == DEFAULT_PRESET_ID) return null
        if (activeThemeId == LEGACY_3D_THEME_ID || activeThemeId == DEFAULT_3D_THEME_ID) {
            return THREE_D_KEYS_THEME
        }
        return savedCustomThemes.firstOrNull { it.id == activeThemeId }
            ?: ALL_PRESETS.firstOrNull { it.id == activeThemeId && it.id != DEFAULT_PRESET_ID }
    }

    fun resolveDisplayName(
        activeThemeId: String,
        savedCustomThemes: List<CustomThemeConfig>
    ): String {
        if (activeThemeId == DEFAULT_PRESET_ID) return "Default"
        if (activeThemeId == LEGACY_3D_THEME_ID || activeThemeId == DEFAULT_3D_THEME_ID) {
            return THREE_D_KEYS_THEME.name
        }
        return savedCustomThemes.firstOrNull { it.id == activeThemeId }?.name
            ?: ALL_PRESETS.firstOrNull { it.id == activeThemeId }?.name
            ?: "Default"
    }

    fun isDuplicateCustomName(
        candidate: String,
        existingThemes: List<CustomThemeConfig>,
        excludeThemeId: String? = null
    ): Boolean {
        val normalized = candidate.trim()
        if (normalized.isEmpty()) return false
        return existingThemes.any {
            it.id != excludeThemeId && it.name.trim().equals(normalized, ignoreCase = true)
        }
    }

    fun generateDefaultUniqueName(
        existingThemes: List<CustomThemeConfig>,
        base: String = "Custom Theme"
    ): String {
        var idx = 1
        while (true) {
            val candidate = "$base $idx"
            if (!isDuplicateCustomName(candidate, existingThemes)) return candidate
            idx++
        }
    }

    fun generateUniqueCopyName(
        sourceName: String,
        existingThemes: List<CustomThemeConfig>
    ): String {
        val cleanBase = sourceName.trim().ifEmpty { "Custom Theme" }
        val firstTry = "$cleanBase Copy"
        if (!isDuplicateCustomName(firstTry, existingThemes)) return firstTry
        var idx = 2
        while (true) {
            val candidate = "$cleanBase Copy $idx"
            if (!isDuplicateCustomName(candidate, existingThemes)) return candidate
            idx++
        }
    }
}

object ThemeCodec {
    fun encodeTheme(theme: CustomThemeConfig): String {
        return toJson(theme).toString()
    }

    fun decodeTheme(raw: String?): CustomThemeConfig? {
        if (raw.isNullOrBlank()) return null
        return runCatching { fromJson(JSONObject(raw)) }.getOrNull()
    }

    fun encodeThemeList(list: List<CustomThemeConfig>): String {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        return arr.toString()
    }

    fun decodeThemeList(raw: String?): List<CustomThemeConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(fromJson(obj))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun toJson(t: CustomThemeConfig): JSONObject {
        return JSONObject().apply {
            put("id", t.id)
            put("name", t.name)
            put("isPreset", t.isPreset)
            put("is3dKeys", t.is3dKeys)
            if (t.imagePath != null) put("imagePath", t.imagePath)
            put("kbBgHex", t.kbBgHex)
            put("keyBgHex", t.keyBgHex)
            put("keyTextHex", t.keyTextHex)
            put("specialKeyHex", t.specialKeyHex)
            put("borderHex", t.borderHex)
            put("enterBgHex", t.enterBgHex)
            put("mutedHex", t.mutedHex)
            put("accentHex", t.accentHex)
            put("imageBrightness", t.imageBrightness)
            put("bgBlur", t.bgBlur)
            put("bgOverlay", t.bgOverlay)
            put("kbTransparency", t.kbTransparency)
        }
    }

    private fun fromJson(obj: JSONObject): CustomThemeConfig {
        val path = obj.optString("imagePath", "").takeIf { it.isNotBlank() }
        return CustomThemeConfig(
            id = obj.optString("id", "custom_${System.currentTimeMillis()}"),
            name = obj.optString("name", "My Custom Theme"),
            isPreset = obj.optBoolean("isPreset", false),
            is3dKeys = obj.optBoolean("is3dKeys", false),
            imagePath = path,
            kbBgHex = obj.optString("kbBgHex", "#1E293B"),
            keyBgHex = obj.optString("keyBgHex", "#334155"),
            keyTextHex = obj.optString("keyTextHex", "#FFFFFF"),
            specialKeyHex = obj.optString("specialKeyHex", "#263349"),
            borderHex = obj.optString("borderHex", "#475569"),
            enterBgHex = obj.optString("enterBgHex", "#1A73E8"),
            mutedHex = obj.optString("mutedHex", "#94A3B8"),
            accentHex = obj.optString("accentHex", "#38BDF8"),
            imageBrightness = obj.optInt("imageBrightness", 80).coerceIn(10, 150),
            bgBlur = obj.optInt("bgBlur", 0).coerceIn(0, 100),
            bgOverlay = obj.optInt("bgOverlay", 25).coerceIn(0, 90),
            kbTransparency = obj.optInt("kbTransparency", 95).coerceIn(20, 100)
        )
    }
}

/**
 * Draws a background Bitmap using Center-Crop (cover) scaling inside the host View bounds.
 * Crucially reports intrinsicWidth/Height as -1 so View backgrounds NEVER expand the
 * measured keyboard height or width regardless of uploaded image dimensions.
 */
class CenterCropImageDrawable(
    private val bitmap: Bitmap,
    private val cornerRadiusPx: Float = 0f
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val clipPath = Path()
    private val boundsRectF = RectF()

    override fun getIntrinsicWidth(): Int = -1

    override fun getIntrinsicHeight(): Int = -1

    override fun draw(canvas: Canvas) {
        if (bitmap.isRecycled) return
        val b = bounds
        val vw = b.width().toFloat()
        val vh = b.height().toFloat()
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (vw <= 0f || vh <= 0f || bw <= 0f || bh <= 0f) return

        val scale = max(vw / bw, vh / bh)
        val dx = b.left + (vw - bw * scale) / 2f
        val dy = b.top + (vh - bh * scale) / 2f

        matrix.reset()
        matrix.setScale(scale, scale)
        matrix.postTranslate(dx, dy)

        val saveCount = canvas.save()
        if (cornerRadiusPx > 0f) {
            clipPath.reset()
            boundsRectF.set(b)
            clipPath.addRoundRect(boundsRectF, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
            canvas.clipPath(clipPath)
        } else {
            canvas.clipRect(b)
        }
        canvas.drawBitmap(bitmap, matrix, paint)
        canvas.restoreToCount(saveCount)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

object ThemeImageStorage {
    private const val DIR_NAME = "themes"
    private const val MAX_DIM_PX = 1080

    fun themesDir(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Copies and downscales a picked gallery image into app-private storage so
     * it remains persistently readable by the IME process without URI permission expiry.
     */
    fun importImageFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sample = 1
            while (srcW / sample > MAX_DIM_PX || srcH / sample > MAX_DIM_PX) {
                sample *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val outFile = File(themesDir(context), "theme_bg_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            decoded.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    fun copyImageForDuplicate(context: Context, sourcePath: String?): String? {
        if (sourcePath.isNullOrBlank()) return null
        val src = File(sourcePath)
        if (!src.exists()) return null
        return runCatching {
            val dst = File(themesDir(context), "theme_bg_${System.currentTimeMillis()}.jpg")
            src.copyTo(dst, overwrite = true)
            dst.absolutePath
        }.getOrNull()
    }

    fun deleteImageIfUnreferenced(
        imagePath: String?,
        referencedPaths: Set<String>
    ) {
        if (imagePath.isNullOrBlank() || imagePath in referencedPaths) return
        runCatching {
            val f = File(imagePath)
            if (f.exists()) f.delete()
        }
    }

    fun renderStyledBitmap(
        imagePath: String,
        brightnessPercent: Int,
        blurPercent: Int,
        overlayPercent: Int
    ): Bitmap? {
        val file = File(imagePath)
        if (!file.exists()) return null
        val raw = runCatching { BitmapFactory.decodeFile(imagePath) }.getOrNull() ?: return null

        val working = if (blurPercent > 0) {
            val scale = (1f - (blurPercent / 140f)).coerceIn(0.15f, 1f)
            val downW = max(16, (raw.width * scale).toInt())
            val downH = max(16, (raw.height * scale).toInt())
            val small = Bitmap.createScaledBitmap(raw, downW, downH, true)
            val radius = (blurPercent / 12).coerceIn(1, 8)
            val blurredSmall = fastStackBlur(small, radius)
            if (blurredSmall !== small) small.recycle()
            val upscaled = Bitmap.createScaledBitmap(blurredSmall, raw.width, raw.height, true)
            blurredSmall.recycle()
            raw.recycle()
            upscaled
        } else {
            val copy = raw.copy(Bitmap.Config.ARGB_8888, true)
            raw.recycle()
            copy
        }

        val canvas = Canvas(working)
        val factor = (brightnessPercent / 100f).coerceIn(0.1f, 1.5f)
        if (factor != 1f) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                val cm = ColorMatrix().apply { setScale(factor, factor, factor, 1f) }
                colorFilter = ColorMatrixColorFilter(cm)
            }
            val temp = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
            val tempCanvas = Canvas(temp)
            tempCanvas.drawBitmap(working, 0f, 0f, paint)
            canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
            canvas.drawBitmap(temp, 0f, 0f, null)
            temp.recycle()
        }

        val overlayAlpha = ((overlayPercent.coerceIn(0, 90) / 100f) * 255).toInt()
        if (overlayAlpha > 0) {
            canvas.drawColor(Color.argb(overlayAlpha, 0, 0, 0))
        }
        return working
    }

    private fun fastStackBlur(sentBitmap: Bitmap, radius: Int): Bitmap {
        if (radius < 1) return sentBitmap
        val bitmap = sentBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)

        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(max(w, h))

        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        for (i in dv.indices) {
            dv[i] = i / divsum
        }

        var yi = 0
        var yw = 0
        val stack = Array(div) { IntArray(3) }
        val r1 = radius + 1

        for (y in 0 until h) {
            var rinsum = 0
            var ginsum = 0
            var binsum = 0
            var routsum = 0
            var goutsum = 0
            var boutsum = 0
            var rsum = 0
            var gsum = 0
            var bsum = 0

            for (i in -radius..radius) {
                val p = pix[yi + min(wm, max(i, 0))]
                val sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                val rbs = r1 - kotlin.math.abs(i)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
            }
            var stackpointer = radius
            for (x in 0 until w) {
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                val stackstart = stackpointer - radius + div
                val sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (y == 0) {
                    vmin[x] = min(x + radius + 1, wm)
                }
                val p = pix[yw + vmin[x]]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer % div]
                routsum += sirNext[0]
                goutsum += sirNext[1]
                boutsum += sirNext[2]
                rinsum -= sirNext[0]
                ginsum -= sirNext[1]
                binsum -= sirNext[2]
                yi++
            }
            yw += w
        }

        for (x in 0 until w) {
            var rinsum = 0
            var ginsum = 0
            var binsum = 0
            var routsum = 0
            var goutsum = 0
            var boutsum = 0
            var rsum = 0
            var gsum = 0
            var bsum = 0
            var yp = -radius * w
            for (i in -radius..radius) {
                val yiLocal = max(0, yp) + x
                val sir = stack[i + radius]
                sir[0] = r[yiLocal]
                sir[1] = g[yiLocal]
                sir[2] = b[yiLocal]
                val rbs = r1 - kotlin.math.abs(i)
                rsum += r[yiLocal] * rbs
                gsum += g[yiLocal] * rbs
                bsum += b[yiLocal] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                if (i < hm) yp += w
            }
            var yiLocal = x
            var stackpointer = radius
            for (y in 0 until h) {
                pix[yiLocal] = (0xff000000.toInt() and pix[yiLocal]) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum
                val stackstart = stackpointer - radius + div
                val sir = stack[stackstart % div]
                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]
                if (x == 0) {
                    vmin[y] = min(y + r1, hm) * w
                }
                val p = x + vmin[y]
                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
                rsum += rinsum
                gsum += ginsum
                bsum += binsum
                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer]
                routsum += sirNext[0]
                goutsum += sirNext[1]
                boutsum += sirNext[2]
                rinsum -= sirNext[0]
                ginsum -= sirNext[1]
                binsum -= sirNext[2]
                yiLocal += w
            }
        }
        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
        return bitmap
    }
}
