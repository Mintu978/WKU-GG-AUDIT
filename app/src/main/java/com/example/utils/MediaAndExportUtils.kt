package com.example.utils

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.NumberFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportAttachment(
    val label: String,
    val fileName: String = "",
    val mimeType: String = "",
    val base64Image: String = "",
    val notes: String = "",
    val category: String = "",
    val dateLabel: String = ""
)

object MediaAndExportUtils {

    private const val DOCX_MIME =
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    private const val OFFICIAL_INVOCATION = "በስመአብ ወወልድ ወመንፈስ ቅዱስ አሐዱ አምላክ አሜን"
    private const val OFFICIAL_INSTITUTION =
        "በኢ/ኦ/ተ/ቤ/ክ በሰ/ት/ቤቶች ማ/መምሪያ ወልቂጤ ማዕከል የወልቂጤ ዩኒቨርሲቲ ግቢ ጉባኤ"
    private const val OFFICIAL_DEPT = "ኦዲትና ኢንስፔክሽን ክፍል"

    private const val DISK_CACHE_DIR_NAME = "wku_decoded_img_cache"
    private const val MAX_DISK_CACHE_BYTES = 64L * 1024L * 1024L // 64 MB local storage image cache

    private val diskCacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var diskCacheDir: File? = null

    private val birrFormatter = object : ThreadLocal<NumberFormat>() {
        override fun initialValue(): NumberFormat =
            NumberFormat.getNumberInstance(Locale.US).apply {
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }
    }

    // Dynamic phone-RAM-aware LRU cache (uses ~20% of available app heap, 16 MB – 96 MB).
    // Decoded bitmaps use RGB_565 (2 bytes/px), doubling capacity and halving GPU upload bandwidth.
    private val imageCacheMaxKb: Int = run {
        val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxMemKb / 5).coerceIn(16 * 1024, 96 * 1024)
    }

    private val decodedImageCache = object : LruCache<String, ImageBitmap>(imageCacheMaxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            val bytes = value.width.toLong() * value.height.toLong() * 2L
            return (bytes / 1024L).toInt().coerceAtLeast(1)
        }
    }

    // Small O(1) cache for splitBase64Images so scrolling cards never re-split 100 KB+ strings.
    private val splitImagesCache = LruCache<String, List<String>>(200)

    fun initDiskCache(context: Context) {
        val dir = File(context.applicationContext.cacheDir, DISK_CACHE_DIR_NAME)
        diskCacheDir = dir
        diskCacheScope.launch {
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                pruneDiskCacheIfNeeded(dir)
            }
        }
    }

    fun trimMemoryCache(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                decodedImageCache.evictAll()
                splitImagesCache.evictAll()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                decodedImageCache.trimToSize(imageCacheMaxKb / 2)
            }
        }
    }

    /**
     * O(1) deterministic cache key for potentially huge Base64 strings.
     * Avoids scanning 100 KB–560 KB strings with `String.hashCode()` on the UI thread during scroll.
     */
    fun fastImageCacheKey(base64: String): String {
        val len = base64.length
        if (len == 0) return ""
        if (len <= 96) return "$len:$base64"
        val midStart = (len / 2) - 12
        val prefix = base64.substring(0, 24)
        val middle = base64.substring(midStart, midStart + 24)
        val suffix = base64.substring(len - 24, len)
        return "$len:$prefix:$middle:$suffix"
    }

    private fun diskCacheFileForKey(fastKey: String): File? {
        val dir = diskCacheDir ?: return null
        val digest = runCatching {
            MessageDigest.getInstance("SHA-1")
                .digest(fastKey.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }.getOrNull() ?: return null
        return File(dir, "$digest.jpg")
    }

    private fun saveBytesToDiskCacheAsync(fastKey: String, jpegBytes: ByteArray) {
        val dir = diskCacheDir ?: return
        diskCacheScope.launch {
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                val file = diskCacheFileForKey(fastKey) ?: return@runCatching
                if (!file.exists()) {
                    val tmp = File(dir, "${file.name}.tmp")
                    tmp.writeBytes(jpegBytes)
                    tmp.renameTo(file)
                }
            }
        }
    }

    private fun pruneDiskCacheIfNeeded(dir: File) {
        val files = dir.listFiles() ?: return
        var totalBytes = files.sumOf { it.length() }
        if (totalBytes <= MAX_DISK_CACHE_BYTES) return
        val sortedOldest = files.sortedBy { it.lastModified() }
        val targetBytes = (MAX_DISK_CACHE_BYTES * 3L) / 4L
        for (f in sortedOldest) {
            if (totalBytes <= targetBytes) break
            val size = f.length()
            if (f.delete()) totalBytes -= size
        }
    }

    fun getCachedDecodedBitmap(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        return decodedImageCache.get(fastImageCacheKey(base64))
    }

    fun getCachedDecodedBitmapByKey(fastKey: String): ImageBitmap? {
        if (fastKey.isEmpty()) return null
        return decodedImageCache.get(fastKey)
    }

    fun formatBirr(amount: Double): String {
        val nf = birrFormatter.get() ?: NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return "${nf.format(amount)} ብር"
    }

    const val MULTI_IMAGE_DELIMITER = "||WKU_IMG||"
    const val MAX_MULTI_PHOTOS = 5
    const val MAX_COMBINED_PHOTO_BASE64_CHARS = 560_000
    const val FAST_MULTI_PHOTO_BUDGET_CHARS = 260_000

    fun splitBase64Images(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        if (!raw.contains(MULTI_IMAGE_DELIMITER)) {
            val trimmed = raw.trim()
            return if (trimmed.isEmpty()) emptyList() else listOf(trimmed)
        }
        val key = fastImageCacheKey(raw)
        splitImagesCache.get(key)?.let { return it }
        val parsed = raw.split(MULTI_IMAGE_DELIMITER)
            .map { it.trim() }
            .filter { it.isNotBlank() }
        splitImagesCache.put(key, parsed)
        return parsed
    }

    fun joinBase64Images(images: List<String>, maxPhotos: Int = MAX_MULTI_PHOTOS): String {
        return images.map { it.trim() }
            .filter { it.isNotBlank() }
            .take(maxPhotos.coerceAtLeast(1))
            .joinToString(MULTI_IMAGE_DELIMITER)
    }

    /**
     * Safely enforces a Firestore character budget on single or multi-photo Base64 strings
     * by keeping only complete images that fit within [maxChars], never truncating mid-JPEG.
     */
    fun capJoinedBase64Images(raw: String, maxChars: Int = MAX_COMBINED_PHOTO_BASE64_CHARS): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length <= maxChars) return trimmed
        val parts = splitBase64Images(trimmed)
        if (parts.isEmpty()) return ""
        val kept = mutableListOf<String>()
        var currentLen = 0
        for (part in parts) {
            val sepLen = if (kept.isEmpty()) 0 else MULTI_IMAGE_DELIMITER.length
            if (currentLen + sepLen + part.length <= maxChars) {
                kept.add(part)
                currentLen += sepLen + part.length
            }
        }
        return kept.joinToString(MULTI_IMAGE_DELIMITER)
    }

    /**
     * Multi-core parallel photo compressor. Compresses all selected URIs concurrently on
     * [Dispatchers.Default], targeting crisp receipt-readable JPEGs that upload 3x–5x faster.
     */
    suspend fun compressUrisToBase64ListParallel(
        context: Context,
        uris: List<Uri>,
        existingImages: List<String> = emptyList(),
        maxPhotos: Int = MAX_MULTI_PHOTOS,
        totalBudgetChars: Int = FAST_MULTI_PHOTO_BUDGET_CHARS
    ): List<String> = coroutineScope {
        val result = existingImages.filter { it.isNotBlank() }.take(maxPhotos).toMutableList()
        val remainingSlots = (maxPhotos - result.size).coerceAtLeast(0)
        if (remainingSlots <= 0 || uris.isEmpty()) return@coroutineScope result

        val toProcess = uris.take(remainingSlots)
        val usedChars = result.sumOf { it.length } + (result.size * MULTI_IMAGE_DELIMITER.length)
        val remainingBudget = (totalBudgetChars - usedChars).coerceAtLeast(36_000)
        val perPhotoBudget = (remainingBudget / toProcess.size).coerceIn(36_000, 72_000)
        val targetDim = if (toProcess.size == 1 && result.isEmpty()) 640 else 540
        val targetQuality = if (perPhotoBudget < 55_000) 50 else 58

        val appCtx = context.applicationContext
        val compressed = toProcess.map { uri ->
            async(Dispatchers.Default) {
                compressUriToBase64(
                    context = appCtx,
                    uri = uri,
                    maxDim = targetDim,
                    quality = targetQuality,
                    maxCharsBudget = perPhotoBudget
                )
            }
        }.awaitAll()

        compressed.forEach { encoded ->
            if (!encoded.isNullOrBlank()) {
                result.add(encoded)
            }
        }
        result
    }

    fun compressUrisToBase64List(
        context: Context,
        uris: List<Uri>,
        existingImages: List<String> = emptyList(),
        maxPhotos: Int = MAX_MULTI_PHOTOS,
        totalBudgetChars: Int = FAST_MULTI_PHOTO_BUDGET_CHARS
    ): List<String> {
        val result = existingImages.filter { it.isNotBlank() }.take(maxPhotos).toMutableList()
        val remainingSlots = (maxPhotos - result.size).coerceAtLeast(0)
        if (remainingSlots <= 0 || uris.isEmpty()) return result

        val toProcess = uris.take(remainingSlots)
        val usedChars = result.sumOf { it.length } + (result.size * MULTI_IMAGE_DELIMITER.length)
        val remainingBudget = (totalBudgetChars - usedChars).coerceAtLeast(36_000)
        val perPhotoBudget = (remainingBudget / toProcess.size).coerceIn(36_000, 72_000)
        val targetDim = if (toProcess.size == 1 && result.isEmpty()) 640 else 540
        val targetQuality = if (perPhotoBudget < 55_000) 50 else 58

        for (uri in toProcess) {
            val encoded = compressUriToBase64(
                context = context,
                uri = uri,
                maxDim = targetDim,
                quality = targetQuality,
                maxCharsBudget = perPhotoBudget
            )
            if (!encoded.isNullOrBlank()) {
                result.add(encoded)
            }
        }
        return result
    }

    /**
     * Fast single/two-pass JPEG compressor with aggressive native `inSampleSize` pre-downsampling
     * and immediate RAM + disk cache pre-warming so thumbnails display in 0ms without re-decoding.
     */
    fun compressUriToBase64(
        context: Context,
        uri: Uri,
        maxDim: Int = 640,
        quality: Int = 58,
        maxCharsBudget: Int = 72_000
    ): String? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
            }
            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            var sampleSize = 1
            if (origW > 0 && origH > 0) {
                val longest = maxOf(origW, origH)
                while (longest / (sampleSize * 2) >= maxDim) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val original = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            var currentDim = maxDim
            var currentQuality = quality.coerceIn(32, 80)
            var encoded: String? = null
            var finalBytes: ByteArray? = null
            var previewBitmap: Bitmap? = null

            for (attempt in 0 until 2) {
                val ratio = minOf(
                    currentDim.toFloat() / original.width.coerceAtLeast(1),
                    currentDim.toFloat() / original.height.coerceAtLeast(1),
                    1f
                )
                val targetW = (original.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (original.height * ratio).toInt().coerceAtLeast(1)
                val scaled = if (ratio < 1f) {
                    original.scale(targetW, targetH)
                } else {
                    original
                }

                val baos = ByteArrayOutputStream(32 * 1024)
                scaled.compress(Bitmap.CompressFormat.JPEG, currentQuality, baos)
                val bytes = baos.toByteArray()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

                encoded = b64
                finalBytes = bytes

                if (b64.length <= maxCharsBudget || attempt == 1) {
                    // Keep this scaled bitmap alive to pre-warm RAM ImageBitmap cache (0ms preview!)
                    previewBitmap = scaled
                    break
                } else {
                    if (scaled !== original) scaled.recycle()
                    // Estimate exact needed downscale factor for pass 2 so we always fit in 2 passes max
                    val overRatio = maxCharsBudget.toFloat() / b64.length.coerceAtLeast(1)
                    val dimFactor = kotlin.math.sqrt(overRatio.toDouble()).toFloat().coerceIn(0.55f, 0.85f)
                    currentDim = (currentDim * dimFactor).toInt().coerceAtLeast(320)
                    currentQuality = (currentQuality - 16).coerceAtLeast(30)
                }
            }

            if (previewBitmap != null && !encoded.isNullOrBlank()) {
                val key = fastImageCacheKey(encoded)
                decodedImageCache.put(key, previewBitmap.asImageBitmap())
                finalBytes?.let { saveBytesToDiskCacheAsync(key, it) }
                if (previewBitmap !== original) {
                    original.recycle()
                }
            } else {
                original.recycle()
            }
            encoded
        } catch (_: Throwable) {
            null
        }
    }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
        val single = splitBase64Images(base64).firstOrNull() ?: return null
        val key = fastImageCacheKey(single)
        decodedImageCache.get(key)?.let { return it }

        // 2nd tier: persistent local disk JPEG cache (skips Base64 decode completely across cold starts!)
        val diskFile = diskCacheFileForKey(key)
        if (diskFile != null && diskFile.exists()) {
            val fromDisk = runCatching {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                BitmapFactory.decodeFile(diskFile.absolutePath, opts)?.asImageBitmap()
            }.getOrNull()
            if (fromDisk != null) {
                decodedImageCache.put(key, fromDisk)
                return fromDisk
            }
        }

        // 3rd tier: Base64 decode into memory-light RGB_565 bitmap + warm RAM & disk caches
        return try {
            val bytes = Base64.decode(single, Base64.DEFAULT)
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            val imageBitmap = bmp.asImageBitmap()
            decodedImageCache.put(key, imageBitmap)
            saveBytesToDiskCacheAsync(key, bytes)
            imageBitmap
        } catch (_: Throwable) {
            null
        }
    }

    data class ReadFileResult(
        val displayName: String,
        val mimeType: String,
        val bytes: ByteArray,
        val sizeBytes: Long
    )

    fun decodeScaledBitmapForAi(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val origW = boundsOpts.outWidth.coerceAtLeast(1)
            val origH = boundsOpts.outHeight.coerceAtLeast(1)
            val longest = maxOf(origW, origH)
            var sampleSize = 1
            while (longest / (sampleSize * 2) >= maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val ratio = minOf(
                maxDim.toFloat() / decoded.width.coerceAtLeast(1),
                maxDim.toFloat() / decoded.height.coerceAtLeast(1),
                1f
            )
            if (ratio < 1f) {
                val scaled = decoded.scale(
                    (decoded.width * ratio).toInt().coerceAtLeast(1),
                    (decoded.height * ratio).toInt().coerceAtLeast(1)
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        } catch (_: Exception) {
            null
        }
    }

    fun readDocumentForAi(
        context: Context,
        uri: Uri,
        maxBytes: Long = 12L * 1024L * 1024L
    ): Result<ReadFileResult> {
        return try {
            val resolver = context.contentResolver
            var displayName = "ሰነድ"
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = cursor.getString(idx)?.takeIf { it.isNotBlank() } ?: displayName
                    }
                }
            }
            val mimeType = resolver.getType(uri)?.takeIf { it.isNotBlank() }
                ?: guessMimeTypeFromName(displayName)

            val output = ByteArrayOutputStream()
            resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        return Result.failure(
                            IllegalArgumentException("ፋይሉ ከ12 ሜ.ባ በላይ ነው። እባክዎ አነስ ያለ ፋይል ይምረጡ።")
                        )
                    }
                    output.write(buffer, 0, read)
                }
            } ?: return Result.failure(IllegalStateException("የተመረጠውን ፋይል መክፈት አልተቻለም።"))

            val bytes = output.toByteArray()
            if (bytes.isEmpty()) {
                return Result.failure(IllegalArgumentException("የተመረጠው ፋይል ባዶ ነው።"))
            }
            Result.success(
                ReadFileResult(
                    displayName = displayName,
                    mimeType = mimeType,
                    bytes = bytes,
                    sizeBytes = bytes.size.toLong()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun guessMimeTypeFromName(name: String): String {
        val lower = name.lowercase(Locale.US)
        return when {
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".txt") -> "text/plain"
            lower.endsWith(".csv") -> "text/csv"
            lower.endsWith(".json") -> "application/json"
            lower.endsWith(".md") -> "text/markdown"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            else -> "application/octet-stream"
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 1. UPGRADED HIGH-READABILITY MULTI-PAGE PDF GENERATOR
    // ---------------------------------------------------------------------------------------------

    /**
     * Generates a clean, executive-grade multi-page A4 PDF with:
     * - Official EOTC institutional header banner
     * - Shaded section header bars with emerald accent stripe
     * - Automatic structured table layout for pipe-delimited (`|`) rows
     * - Bold key-value formatting for `label: value` / `label፡ value` entries
     * - Safe Ethiopic word-wrapping, page numbers, and official signature block
     */
    fun exportTextSectionsAsPdf(
        context: Context,
        fileName: String,
        reportTitle: String,
        fiscalYear: String,
        leaderTitle: String,
        leaderName: String,
        sections: List<Pair<String, List<String>>>,
        attachments: List<ExportAttachment> = emptyList(),
        includeExportDateInHeader: Boolean = true
    ): Result<Uri> {
        return try {
            val pdf = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val margin = 38f
            val contentWidth = pageWidth - margin * 2
            val bottomLimit = pageHeight - 54f

            val emeraldDark = Color.rgb(18, 92, 52)
            val emeraldTint = Color.rgb(235, 247, 239)
            val goldAccent = Color.rgb(196, 134, 15)
            val rowAltBg = Color.rgb(248, 250, 249)
            val borderGray = Color.rgb(214, 222, 217)
            val inkDark = Color.rgb(22, 30, 38)
            val inkMuted = Color.rgb(82, 96, 109)

            val invocationPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = emeraldDark
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkDark
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = emeraldDark
                textSize = 14f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = emeraldDark
                textSize = 11.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkDark
                textSize = 9.8f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkDark
                textSize = 9.8f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val tablePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkDark
                textSize = 8.8f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkMuted
                textSize = 8.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                color = borderGray
            }
            val accentLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = goldAccent
                strokeWidth = 1.8f
            }

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdf.startPage(pageInfo)
            var canvas = page.canvas
            var y = 36f

            fun drawFooter(currentPageNum: Int) {
                val fy = pageHeight - 30f
                strokePaint.color = borderGray
                canvas.drawLine(margin, fy - 12f, pageWidth - margin, fy - 12f, strokePaint)
                footerPaint.textAlign = Paint.Align.LEFT
                canvas.drawText("$OFFICIAL_DEPT • $fiscalYear", margin, fy, footerPaint)
                footerPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("ገጽ $currentPageNum", pageWidth - margin, fy, footerPaint)
                footerPaint.textAlign = Paint.Align.LEFT
            }

            fun startNewPage() {
                drawFooter(pageNumber)
                pdf.finishPage(page)
                pageNumber += 1
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                page = pdf.startPage(pageInfo)
                canvas = page.canvas
                y = 42f
                // Subtle running header on subsequent pages
                footerPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(reportTitle, margin, y - 10f, footerPaint)
                strokePaint.color = borderGray
                canvas.drawLine(margin, y - 4f, pageWidth - margin, y - 4f, strokePaint)
                y += 10f
            }

            fun newPageIfNeeded(requiredHeight: Float) {
                if (y + requiredHeight > bottomLimit) {
                    startNewPage()
                }
            }

            // Official Institutional Header Banner
            val bannerTop = y
            val bannerHeight = 68f
            fillPaint.color = emeraldTint
            canvas.drawRoundRect(
                RectF(margin, bannerTop, pageWidth - margin, bannerTop + bannerHeight),
                8f, 8f, fillPaint
            )
            strokePaint.color = emeraldDark
            canvas.drawRoundRect(
                RectF(margin, bannerTop, pageWidth - margin, bannerTop + bannerHeight),
                8f, 8f, strokePaint
            )
            val todayEth = EthiopianCalendarUtils.todayFormatted()
            val deptHeaderText = if (includeExportDateInHeader) {
                "$OFFICIAL_DEPT  •  $fiscalYear  •  ቀን፡ $todayEth"
            } else {
                "$OFFICIAL_DEPT  •  $fiscalYear"
            }
            canvas.drawText(OFFICIAL_INVOCATION, pageWidth / 2f, bannerTop + 19f, invocationPaint)
            canvas.drawText(OFFICIAL_INSTITUTION, pageWidth / 2f, bannerTop + 37f, headerPaint)
            canvas.drawText(deptHeaderText, pageWidth / 2f, bannerTop + 55f, invocationPaint)
            y = bannerTop + bannerHeight + 16f

            // Report Title Block
            val titleLines = wrapText(reportTitle, titlePaint, contentWidth)
            for (tl in titleLines) {
                canvas.drawText(tl, margin, y, titlePaint)
                y += 18f
            }
            canvas.drawLine(margin, y - 4f, pageWidth - margin, y - 4f, accentLinePaint)
            y += 14f

            val allSections = if (attachments.isNotEmpty()) {
                sections + listOf(buildAttachmentRowSection(attachments))
            } else {
                sections
            }

            // Render Sections
            for ((sectionHeader, lines) in allSections) {
                newPageIfNeeded(44f)
                // Shaded section header bar
                val barTop = y - 13f
                val barBottom = y + 8f
                fillPaint.color = emeraldTint
                canvas.drawRoundRect(
                    RectF(margin, barTop, pageWidth - margin, barBottom),
                    5f, 5f, fillPaint
                )
                fillPaint.color = emeraldDark
                canvas.drawRoundRect(
                    RectF(margin, barTop, margin + 4f, barBottom),
                    2f, 2f, fillPaint
                )
                canvas.drawText(sectionHeader, margin + 10f, y + 1f, sectionPaint)
                y += 22f

                var rowShadeIndex = 0
                for (rawLine in lines) {
                    val trimmed = rawLine.trim()
                    if (trimmed.isEmpty()) {
                        y += 6f
                        continue
                    }

                    // Structured pipe-delimited row -> clean multi-column bordered table row
                    val pipeParts = if (trimmed.contains(" | ")) trimmed.split(" | ") else emptyList()
                    if (pipeParts.size >= 2) {
                        val cols = pipeParts.map { it.trim() }
                        val colWidth = contentWidth / cols.size
                        val wrappedCols = cols.map { cell ->
                            wrapText(cell, tablePaint, (colWidth - 10f).coerceAtLeast(36f))
                        }
                        val maxLinesInRow = wrappedCols.maxOf { it.size }.coerceAtLeast(1)
                        val rowH = maxLinesInRow * 13f + 10f
                        newPageIfNeeded(rowH + 4f)

                        val rowTop = y - 11f
                        if (rowShadeIndex % 2 == 1) {
                            fillPaint.color = rowAltBg
                            canvas.drawRect(margin, rowTop, pageWidth - margin, rowTop + rowH, fillPaint)
                        }
                        strokePaint.color = borderGray
                        canvas.drawRect(margin, rowTop, pageWidth - margin, rowTop + rowH, strokePaint)

                        cols.forEachIndexed { idx, _ ->
                            val cellX = margin + idx * colWidth
                            if (idx > 0) {
                                canvas.drawLine(cellX, rowTop, cellX, rowTop + rowH, strokePaint)
                            }
                            var cellY = rowTop + 14f
                            wrappedCols[idx].forEach { cellLine ->
                                canvas.drawText(cellLine, cellX + 5f, cellY, tablePaint)
                                cellY += 13f
                            }
                        }
                        y = rowTop + rowH + 11f
                        rowShadeIndex += 1
                        continue
                    }

                    // Key-value pair formatting (`key: value` or `key፡ value`)
                    val kvPair = splitKeyValue(trimmed)
                    if (kvPair != null) {
                        val (label, value) = kvPair
                        val fullLines = wrapText("$label $value", bodyPaint, contentWidth - 14f)
                        val blockHeight = fullLines.size * 15f + 6f
                        newPageIfNeeded(blockHeight)

                        if (rowShadeIndex % 2 == 1) {
                            fillPaint.color = rowAltBg
                            canvas.drawRect(margin, y - 11f, pageWidth - margin, y - 11f + blockHeight, fillPaint)
                        }
                        val labelWidth = bodyBoldPaint.measureText("$label ")
                        if (labelWidth < contentWidth * 0.55f && fullLines.size == 1) {
                            canvas.drawText(label, margin + 8f, y, bodyBoldPaint)
                            canvas.drawText(value, margin + 8f + labelWidth, y, bodyPaint)
                            y += 17f
                        } else {
                            canvas.drawText(label, margin + 8f, y, bodyBoldPaint)
                            y += 14.5f
                            val valWrapped = wrapText(value, bodyPaint, contentWidth - 20f)
                            for (vl in valWrapped) {
                                newPageIfNeeded(16f)
                                canvas.drawText(vl, margin + 14f, y, bodyPaint)
                                y += 14.5f
                            }
                            y += 3f
                        }
                        rowShadeIndex += 1
                    } else {
                        val wrapped = wrapText(trimmed, bodyPaint, contentWidth - 12f)
                        for (line in wrapped) {
                            newPageIfNeeded(16f)
                            canvas.drawText(line, margin + 8f, y, bodyPaint)
                            y += 15f
                        }
                        y += 2f
                    }
                }
                y += 10f
            }

            // Render Scanned Photo Attachments (expanding multi-photo fields cleanly)
            val scannedPhotoAttachments = expandMultiPhotoAttachments(attachments)
            if (scannedPhotoAttachments.isNotEmpty()) {
                newPageIfNeeded(60f)
                val barTop = y - 13f
                val barBottom = y + 8f
                fillPaint.color = emeraldTint
                canvas.drawRoundRect(RectF(margin, barTop, pageWidth - margin, barBottom), 5f, 5f, fillPaint)
                fillPaint.color = emeraldDark
                canvas.drawRoundRect(RectF(margin, barTop, margin + 4f, barBottom), 2f, 2f, fillPaint)
                canvas.drawText(
                    "የተስካን ፎቶና ሰነድ ማስረጃዎች (${scannedPhotoAttachments.size})",
                    margin + 10f,
                    y + 1f,
                    sectionPaint
                )
                y += 22f

                scannedPhotoAttachments.forEachIndexed { idx, att ->
                    val rawBmp = decodeBase64ToAndroidBitmap(att.base64Image)
                    if (rawBmp != null) {
                        val scannedBmp = enhanceAsScannedDocumentBitmap(rawBmp)
                        if (scannedBmp !== rawBmp) rawBmp.recycle()
                        val maxImgW = contentWidth - 20f
                        val maxImgH = 320f
                        val scale = minOf(
                            maxImgW / scannedBmp.width.coerceAtLeast(1),
                            maxImgH / scannedBmp.height.coerceAtLeast(1),
                            1f
                        )
                        val drawW = (scannedBmp.width * scale).coerceAtLeast(80f)
                        val drawH = (scannedBmp.height * scale).coerceAtLeast(60f)
                        val frameH = drawH + 46f
                        newPageIfNeeded(frameH + 12f)

                        val frameTop = y
                        fillPaint.color = Color.WHITE
                        canvas.drawRoundRect(RectF(margin, frameTop, pageWidth - margin, frameTop + frameH), 6f, 6f, fillPaint)
                        strokePaint.color = emeraldDark
                        canvas.drawRoundRect(RectF(margin, frameTop, pageWidth - margin, frameTop + frameH), 6f, 6f, strokePaint)

                        fillPaint.color = emeraldTint
                        canvas.drawRect(margin + 1f, frameTop + 1f, pageWidth - margin - 1f, frameTop + 24f, fillPaint)
                        val caption = "የተስካን ማስረጃ #${idx + 1}፡ ${att.label.ifBlank { att.fileName.ifBlank { "ፎቶ ማስረጃ" } }}"
                        canvas.drawText(caption.take(72), margin + 10f, frameTop + 16f, bodyBoldPaint)

                        val imgLeft = margin + (contentWidth - drawW) / 2f
                        val imgTop = frameTop + 30f
                        val dstRect = RectF(imgLeft, imgTop, imgLeft + drawW, imgTop + drawH)
                        canvas.drawBitmap(scannedBmp, null, dstRect, null)
                        strokePaint.color = borderGray
                        canvas.drawRect(dstRect, strokePaint)

                        val footerNote = buildList {
                            if (att.fileName.isNotBlank()) add("ፋይል፡ ${att.fileName}")
                            if (att.notes.isNotBlank()) add(att.notes.take(45))
                            add("ቀን፡ $todayEth")
                        }.joinToString(" • ")
                        canvas.drawText(footerNote.take(86), margin + 10f, frameTop + frameH - 5f, footerPaint)

                        scannedBmp.recycle()
                        y = frameTop + frameH + 12f
                    }
                }
            }

            // Formal Signature Box
            newPageIfNeeded(78f)
            y += 6f
            val sigTop = y
            val sigHeight = 62f
            fillPaint.color = rowAltBg
            canvas.drawRoundRect(
                RectF(margin, sigTop, pageWidth - margin, sigTop + sigHeight),
                6f, 6f, fillPaint
            )
            strokePaint.color = borderGray
            canvas.drawRoundRect(
                RectF(margin, sigTop, pageWidth - margin, sigTop + sigHeight),
                6f, 6f, strokePaint
            )
            canvas.drawText(
                "ያረጋገጠው፡ $leaderTitle — ${leaderName.ifBlank { "___________________" }}",
                margin + 12f,
                sigTop + 22f,
                bodyBoldPaint
            )
            canvas.drawText(
                "ቀን፡ $todayEth    ማኅተም",
                margin + 12f,
                sigTop + 44f,
                bodyPaint
            )

            drawFooter(pageNumber)
            pdf.finishPage(page)

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")
            val file = File(exportDir, if (safeName.endsWith(".pdf")) safeName else "$safeName.pdf")
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
            pdf.close()

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            shareFile(context, uri, "application/pdf", reportTitle)
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 2. NEW WORD / GOOGLE DOCS (.docx) GENERATOR FOR ALL EXPORTS
    // ---------------------------------------------------------------------------------------------

    /**
     * Generates a standards-compliant Microsoft Word / Google Docs (.docx) document
     * with official EOTC header, shaded section headings, structured tables for pipe-delimited rows,
     * bold key-value formatting, and formal signature block.
     */
    fun exportTextSectionsAsDocx(
        context: Context,
        fileName: String,
        reportTitle: String,
        fiscalYear: String,
        leaderTitle: String,
        leaderName: String,
        sections: List<Pair<String, List<String>>>,
        attachments: List<ExportAttachment> = emptyList(),
        includeExportDateInHeader: Boolean = true
    ): Result<Uri> {
        return try {
            val todayEth = EthiopianCalendarUtils.todayFormatted()
            val bodyXml = StringBuilder()

            // Official Header Banner
            val deptHeaderLine = if (includeExportDateInHeader) {
                "$OFFICIAL_DEPT • $fiscalYear • ቀን፡ $todayEth"
            } else {
                "$OFFICIAL_DEPT • $fiscalYear"
            }
            bodyXml.append(docxCenteredParagraph(OFFICIAL_INVOCATION, bold = true, sizeHalfPts = 22, colorHex = "125C34", spaceAfter = 60))
            bodyXml.append(docxCenteredParagraph(OFFICIAL_INSTITUTION, bold = true, sizeHalfPts = 22, colorHex = "161E26", spaceAfter = 60))
            bodyXml.append(docxCenteredParagraph(deptHeaderLine, bold = true, sizeHalfPts = 20, colorHex = "B45309", spaceAfter = 180))

            // Report Title
            bodyXml.append(docxShadedTitleParagraph(reportTitle))

            val allSections = if (attachments.isNotEmpty()) {
                sections + listOf(buildAttachmentRowSection(attachments))
            } else {
                sections
            }

            // Sections
            for ((sectionHeader, lines) in allSections) {
                bodyXml.append(docxSectionHeading(sectionHeader))

                // Group consecutive pipe-delimited lines into a clean Word table
                val pendingTableRows = mutableListOf<List<String>>()
                fun flushTable() {
                    if (pendingTableRows.isNotEmpty()) {
                        bodyXml.append(docxBuildTable(pendingTableRows, firstRowIsHeader = false))
                        pendingTableRows.clear()
                    }
                }

                for (rawLine in lines) {
                    val trimmed = rawLine.trim()
                    if (trimmed.isEmpty()) {
                        flushTable()
                        continue
                    }
                    if (trimmed.contains(" | ")) {
                        pendingTableRows.add(trimmed.split(" | ").map { it.trim() })
                    } else {
                        flushTable()
                        val kv = splitKeyValue(trimmed)
                        if (kv != null) {
                            bodyXml.append(docxKeyValueParagraph(kv.first, kv.second))
                        } else {
                            bodyXml.append(docxBodyParagraph(trimmed))
                        }
                    }
                }
                flushTable()
            }

            // Embed Scanned Photo Attachments inline inside Word document
            val embeddedImages = appendScannedAttachmentsToDocx(bodyXml, attachments, todayEth)

            // Signature Footer Block
            bodyXml.append(docxSpacerParagraph())
            bodyXml.append(
                docxBuildTable(
                    rows = listOf(
                        listOf("ያረጋገጠው", "$leaderTitle — ${leaderName.ifBlank { "____________________" }}"),
                        listOf("ቀን", todayEth)
                    ),
                    firstRowIsHeader = false
                )
            )

            writeDocxAndShare(context, fileName, reportTitle, bodyXml.toString(), embeddedImages)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Generates a clean tabular Microsoft Word / Google Docs (.docx) document directly
     * from column headers and rows (paired with Excel/CSV table exports), with optional
     * attachment rows and embedded scanned document photos.
     */
    fun exportTableAsDocx(
        context: Context,
        fileName: String,
        reportTitle: String,
        fiscalYear: String,
        headers: List<String>,
        rows: List<List<String>>,
        summaryLines: List<String> = emptyList(),
        leaderTitle: String = OFFICIAL_DEPT,
        leaderName: String = "",
        attachments: List<ExportAttachment> = emptyList()
    ): Result<Uri> {
        return try {
            val todayEth = EthiopianCalendarUtils.todayFormatted()
            val bodyXml = StringBuilder()

            bodyXml.append(docxCenteredParagraph(OFFICIAL_INVOCATION, bold = true, sizeHalfPts = 22, colorHex = "125C34", spaceAfter = 60))
            bodyXml.append(docxCenteredParagraph(OFFICIAL_INSTITUTION, bold = true, sizeHalfPts = 22, colorHex = "161E26", spaceAfter = 60))
            bodyXml.append(docxCenteredParagraph("$OFFICIAL_DEPT • $fiscalYear • ቀን፡ $todayEth", bold = true, sizeHalfPts = 20, colorHex = "B45309", spaceAfter = 180))
            bodyXml.append(docxShadedTitleParagraph(reportTitle))

            if (summaryLines.isNotEmpty()) {
                bodyXml.append(docxSectionHeading("ጠቅላላ ማጠቃለያ"))
                summaryLines.forEach { line ->
                    val kv = splitKeyValue(line.trim())
                    if (kv != null) {
                        bodyXml.append(docxKeyValueParagraph(kv.first, kv.second))
                    } else {
                        bodyXml.append(docxBodyParagraph(line))
                    }
                }
            }

            bodyXml.append(docxSectionHeading("ዝርዝር ሰንጠረዥ"))
            val allRows = buildList {
                add(headers)
                if (rows.isEmpty()) {
                    add(List(headers.size) { "—" })
                } else {
                    addAll(rows)
                }
            }
            bodyXml.append(docxBuildTable(allRows, firstRowIsHeader = true))

            if (attachments.isNotEmpty()) {
                val (attTitle, attLines) = buildAttachmentRowSection(attachments)
                bodyXml.append(docxSectionHeading(attTitle))
                val attRows = attLines.map { it.split(" | ").map(String::trim) }
                bodyXml.append(docxBuildTable(attRows, firstRowIsHeader = true))
            }
            val embeddedImages = appendScannedAttachmentsToDocx(bodyXml, attachments, todayEth)

            bodyXml.append(docxSpacerParagraph())
            bodyXml.append(
                docxBuildTable(
                    rows = listOf(
                        listOf("ያረጋገጠው", "$leaderTitle — ${leaderName.ifBlank { "____________________" }}"),
                        listOf("ቀን", todayEth)
                    ),
                    firstRowIsHeader = false
                )
            )

            writeDocxAndShare(context, fileName, reportTitle, bodyXml.toString(), embeddedImages)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private data class DocxEmbeddedImage(
        val relId: String,
        val mediaFileName: String,
        val jpegBytes: ByteArray
    )

    private fun buildAttachmentRowSection(attachments: List<ExportAttachment>): Pair<String, List<String>> {
        val rows = mutableListOf("ተ.ቁ | የማስረጃ ርዕስ | የፋይል ስም | ዓይነት | ማብራሪያ")
        attachments.forEachIndexed { idx, att ->
            val typeLabel = when {
                att.base64Image.isNotBlank() -> "ፎቶ (የተስካን)"
                att.mimeType.isNotBlank() -> att.mimeType
                else -> "የተያያዘ ፋይል"
            }
            val richNotes = listOfNotNull(
                att.category.takeIf { it.isNotBlank() },
                att.dateLabel.takeIf { it.isNotBlank() },
                att.notes.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { "አብሮ ተያይዟል" }
            rows.add(
                "${idx + 1} | ${att.label.ifBlank { "ማስረጃ ${idx + 1}" }} | ${att.fileName.ifBlank { "scanned_${idx + 1}.jpg" }} | $typeLabel | $richNotes"
            )
        }
        return "የተያያዙ ፎቶዎችና ፋይሎች ሰንጠረዥ (${attachments.size})" to rows
    }

    private fun expandMultiPhotoAttachments(attachments: List<ExportAttachment>): List<ExportAttachment> {
        val expanded = mutableListOf<ExportAttachment>()
        attachments.forEach { att ->
            val imgs = splitBase64Images(att.base64Image)
            if (imgs.size == 1) {
                expanded.add(att.copy(base64Image = imgs.first()))
            } else if (imgs.size > 1) {
                imgs.forEachIndexed { idx, img ->
                    expanded.add(
                        att.copy(
                            label = "${att.label} (${idx + 1}/${imgs.size})",
                            fileName = att.fileName.ifBlank { "photo_${idx + 1}.jpg" },
                            base64Image = img
                        )
                    )
                }
            }
        }
        return expanded
    }

    private fun decodeBase64ToAndroidBitmap(base64: String): Bitmap? {
        val single = splitBase64Images(base64).firstOrNull() ?: return null
        return try {
            val bytes = Base64.decode(single, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Enhances an attached photo with subtle contrast & brightness sharpening so it prints
     * cleanly like a scanned document inside exported PDF and Word files.
     */
    private fun enhanceAsScannedDocumentBitmap(source: Bitmap): Bitmap {
        return runCatching {
            val out = createBitmap(source.width, source.height)
            val c = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val contrast = 1.15f
            val brightness = -8f
            val cm = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, brightness,
                    0f, contrast, 0f, 0f, brightness,
                    0f, 0f, contrast, 0f, brightness,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            paint.colorFilter = ColorMatrixColorFilter(cm)
            c.drawBitmap(source, 0f, 0f, paint)
            out
        }.getOrDefault(source)
    }

    private fun appendScannedAttachmentsToDocx(
        bodyXml: StringBuilder,
        attachments: List<ExportAttachment>,
        todayEth: String
    ): List<DocxEmbeddedImage> {
        val photoAttachments = expandMultiPhotoAttachments(attachments)
        if (photoAttachments.isEmpty()) return emptyList()

        val embedded = mutableListOf<DocxEmbeddedImage>()
        bodyXml.append(docxSectionHeading("የተስካን ፎቶና ሰነድ ማስረጃዎች (${photoAttachments.size})"))

        photoAttachments.forEachIndexed { idx, att ->
            val rawBmp = decodeBase64ToAndroidBitmap(att.base64Image) ?: return@forEachIndexed
            val scannedBmp = enhanceAsScannedDocumentBitmap(rawBmp)
            if (scannedBmp !== rawBmp) rawBmp.recycle()

            val baos = ByteArrayOutputStream()
            scannedBmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val jpegBytes = baos.toByteArray()
            val wPx = scannedBmp.width.coerceAtLeast(1)
            val hPx = scannedBmp.height.coerceAtLeast(1)
            scannedBmp.recycle()

            // Fit nicely inside A4 printable width (~5.6 inches = 5,120,000 EMU)
            val maxWidthEmu = 5_120_000L
            val maxHeightEmu = 4_200_000L
            val widthPerPx = maxWidthEmu.toDouble() / wPx.toDouble()
            val heightPerPx = maxHeightEmu.toDouble() / hPx.toDouble()
            val emuScale = minOf(widthPerPx, heightPerPx)
            val cx = (wPx * emuScale).toLong().coerceAtLeast(914_400L)
            val cy = (hPx * emuScale).toLong().coerceAtLeast(914_400L)

            val docPrId = 100 + idx
            val relId = "rIdImg${idx + 1}"
            val mediaName = "scanned_${idx + 1}.jpg"
            embedded.add(DocxEmbeddedImage(relId = relId, mediaFileName = mediaName, jpegBytes = jpegBytes))

            val caption = "የተስካን ማስረጃ #${idx + 1}፡ ${att.label.ifBlank { att.fileName.ifBlank { "ፎቶ ማስረጃ" } }} • ቀን፡ $todayEth"
            bodyXml.append(docxKeyValueParagraph("ማስረጃ #${idx + 1}፡", caption))
            bodyXml.append(docxInlineImageParagraph(relId = relId, docPrId = docPrId, name = mediaName, cx = cx, cy = cy))
            if (att.notes.isNotBlank()) {
                bodyXml.append(docxBodyParagraph("ማብራሪያ፡ ${att.notes}"))
            }
        }
        return embedded
    }

    private fun docxInlineImageParagraph(
        relId: String,
        docPrId: Int,
        name: String,
        cx: Long,
        cy: Long
    ): String = """<w:p>
      <w:pPr><w:jc w:val="center"/><w:spacing w:before="80" w:after="160"/></w:pPr>
      <w:r>
        <w:drawing>
          <wp:inline distT="0" distB="0" distL="0" distR="0">
            <wp:extent cx="$cx" cy="$cy"/>
            <wp:docPr id="$docPrId" name="${xmlEscape(name)}"/>
            <wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect="1"/></wp:cNvGraphicFramePr>
            <a:graphic>
              <a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                <pic:pic>
                  <pic:nvPicPr>
                    <pic:cNvPr id="$docPrId" name="${xmlEscape(name)}"/>
                    <pic:cNvPicPr/>
                  </pic:nvPicPr>
                  <pic:blipFill>
                    <a:blip r:embed="$relId"/>
                    <a:stretch><a:fillRect/></a:stretch>
                  </pic:blipFill>
                  <pic:spPr>
                    <a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm>
                    <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                    <a:ln w="12700"><a:solidFill><a:srgbClr val="125C34"/></a:solidFill></a:ln>
                  </pic:spPr>
                </pic:pic>
              </a:graphicData>
            </a:graphic>
          </wp:inline>
        </w:drawing>
      </w:r>
    </w:p>"""

    private fun writeDocxAndShare(
        context: Context,
        fileName: String,
        shareTitle: String,
        bodyInnerXml: String,
        embeddedImages: List<DocxEmbeddedImage> = emptyList()
    ): Result<Uri> {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")
        val file = File(exportDir, if (safeName.endsWith(".docx")) safeName else "$safeName.docx")

        val jpegDefaultTag = if (embeddedImages.isNotEmpty()) {
            """  <Default Extension="jpg" ContentType="image/jpeg"/>"""
        } else {
            ""
        }

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
$jpegDefaultTag
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

        val rootRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val extraImgRels = embeddedImages.joinToString("\n") { img ->
            """  <Relationship Id="${img.relId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/${img.mediaFileName}"/>"""
        }

        val docRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
$extraImgRels
</Relationships>"""

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Noto Sans Ethiopic" w:hAnsi="Noto Sans Ethiopic" w:cs="Nyala"/>
        <w:sz w:val="21"/>
        <w:color w:val="161E26"/>
      </w:rPr>
    </w:rPrDefault>
  </w:docDefaults>
</w:styles>"""

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
            xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
            xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
            xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
  <w:body>
    $bodyInnerXml
    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1000" w:right="900" w:bottom="1000" w:left="900"/>
    </w:sectPr>
  </w:body>
</w:document>"""

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun addEntry(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypesXml)
            addEntry("_rels/.rels", rootRelsXml)
            addEntry("word/_rels/document.xml.rels", docRelsXml)
            addEntry("word/styles.xml", stylesXml)
            addEntry("word/document.xml", documentXml)
            embeddedImages.forEach { img ->
                zip.putNextEntry(ZipEntry("word/media/${img.mediaFileName}"))
                zip.write(img.jpegBytes)
                zip.closeEntry()
            }
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        shareFile(context, uri, DOCX_MIME, shareTitle)
        return Result.success(uri)
    }

    private fun xmlEscape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun docxCenteredParagraph(
        text: String,
        bold: Boolean,
        sizeHalfPts: Int,
        colorHex: String,
        spaceAfter: Int
    ): String {
        val bTag = if (bold) "<w:b/>" else ""
        return """<w:p>
          <w:pPr><w:jc w:val="center"/><w:spacing w:after="$spaceAfter"/></w:pPr>
          <w:r><w:rPr>$bTag<w:sz w:val="$sizeHalfPts"/><w:color w:val="$colorHex"/></w:rPr><w:t xml:space="preserve">${xmlEscape(text)}</w:t></w:r>
        </w:p>"""
    }

    private fun docxShadedTitleParagraph(title: String): String =
        """<w:p>
          <w:pPr>
            <w:shd w:val="clear" w:color="auto" w:fill="EBF7EF"/>
            <w:pBdr><w:bottom w:val="single" w:sz="12" w:space="4" w:color="C4860F"/></w:pBdr>
            <w:spacing w:before="100" w:after="180"/>
          </w:pPr>
          <w:r><w:rPr><w:b/><w:sz w:val="28"/><w:color w:val="125C34"/></w:rPr><w:t xml:space="preserve">${xmlEscape(title)}</w:t></w:r>
        </w:p>"""

    private fun docxSectionHeading(heading: String): String =
        """<w:p>
          <w:pPr>
            <w:shd w:val="clear" w:color="auto" w:fill="F1F5F2"/>
            <w:pBdr><w:left w:val="single" w:sz="18" w:space="6" w:color="125C34"/></w:pBdr>
            <w:spacing w:before="200" w:after="100"/>
          </w:pPr>
          <w:r><w:rPr><w:b/><w:sz w:val="24"/><w:color w:val="125C34"/></w:rPr><w:t xml:space="preserve">${xmlEscape(heading)}</w:t></w:r>
        </w:p>"""

    private fun docxKeyValueParagraph(label: String, value: String): String =
        """<w:p>
          <w:pPr><w:spacing w:after="80"/></w:pPr>
          <w:r><w:rPr><w:b/><w:sz w:val="20"/><w:color w:val="161E26"/></w:rPr><w:t xml:space="preserve">${xmlEscape(label)} </w:t></w:r>
          <w:r><w:rPr><w:sz w:val="20"/><w:color w:val="2D3748"/></w:rPr><w:t xml:space="preserve">${xmlEscape(value)}</w:t></w:r>
        </w:p>"""

    private fun docxBodyParagraph(text: String): String =
        """<w:p>
          <w:pPr><w:spacing w:after="80"/></w:pPr>
          <w:r><w:rPr><w:sz w:val="20"/><w:color w:val="161E26"/></w:rPr><w:t xml:space="preserve">${xmlEscape(text)}</w:t></w:r>
        </w:p>"""

    private fun docxSpacerParagraph(): String =
        """<w:p><w:pPr><w:spacing w:after="140"/></w:pPr></w:p>"""

    private fun docxBuildTable(rows: List<List<String>>, firstRowIsHeader: Boolean): String {
        val maxCols = rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
        val colWidthDxa = (10100 / maxCols).coerceAtLeast(800)
        val sb = StringBuilder()
        sb.append(
            """<w:tbl>
              <w:tblPr>
                <w:tblW w:w="10100" w:type="dxa"/>
                <w:tblBorders>
                  <w:top w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>
                  <w:left w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>
                  <w:bottom w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>
                  <w:right w:val="single" w:sz="6" w:space="0" w:color="CBD5E1"/>
                  <w:insideH w:val="single" w:sz="4" w:space="0" w:color="DCE4DF"/>
                  <w:insideV w:val="single" w:sz="4" w:space="0" w:color="DCE4DF"/>
                </w:tblBorders>
                <w:tblCellMar>
                  <w:top w:w="90" w:type="dxa"/>
                  <w:left w:w="120" w:type="dxa"/>
                  <w:bottom w:w="90" w:type="dxa"/>
                  <w:right w:w="120" w:type="dxa"/>
                </w:tblCellMar>
              </w:tblPr>"""
        )
        rows.forEachIndexed { rowIdx, row ->
            val isHeader = firstRowIsHeader && rowIdx == 0
            val bgHex = when {
                isHeader -> "125C34"
                rowIdx % 2 == 1 -> "F8FAF9"
                else -> "FFFFFF"
            }
            val textColor = if (isHeader) "FFFFFF" else "161E26"
            val boldTag = if (isHeader) "<w:b/>" else ""
            sb.append("<w:tr>")
            for (c in 0 until maxCols) {
                val cellText = row.getOrNull(c).orEmpty().ifBlank { "—" }
                sb.append(
                    """<w:tc>
                      <w:tcPr>
                        <w:tcW w:w="$colWidthDxa" w:type="dxa"/>
                        <w:shd w:val="clear" w:color="auto" w:fill="$bgHex"/>
                      </w:tcPr>
                      <w:p>
                        <w:pPr><w:spacing w:after="20"/></w:pPr>
                        <w:r><w:rPr>$boldTag<w:sz w:val="19"/><w:color w:val="$textColor"/></w:rPr><w:t xml:space="preserve">${xmlEscape(cellText)}</w:t></w:r>
                      </w:p>
                    </w:tc>"""
                )
            }
            sb.append("</w:tr>")
        }
        sb.append("</w:tbl>")
        return sb.toString()
    }

    // ---------------------------------------------------------------------------------------------
    // 3. UPGRADED EXCEL / CSV & BACKUP EXPORTS
    // ---------------------------------------------------------------------------------------------

    /**
     * Exports tabular data as UTF-8 BOM CSV (Excel-compatible with Amharic Ethiopic script)
     * with clean institutional title header rows and launches Android Share sheet via FileProvider.
     */
    fun exportCsvAndShare(
        context: Context,
        fileName: String,
        headers: List<String>,
        rows: List<List<String>>,
        shareTitle: String,
        reportTitle: String = "",
        fiscalYear: String = ""
    ): Result<Uri> {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")
            val file = File(exportDir, if (safeName.endsWith(".csv")) safeName else "$safeName.csv")
            val sb = StringBuilder()
            sb.append('\uFEFF') // UTF-8 BOM so Excel renders Amharic Ethiopic cleanly
            if (reportTitle.isNotBlank() || shareTitle.isNotBlank()) {
                val title = reportTitle.ifBlank { shareTitle }
                sb.appendLine(escapeCsv(OFFICIAL_INSTITUTION))
                sb.appendLine(escapeCsv(if (fiscalYear.isNotBlank()) "$title ($fiscalYear)" else title))
                sb.appendLine()
            }
            sb.appendLine(headers.joinToString(",") { escapeCsv(it) })
            rows.forEach { row ->
                sb.appendLine(row.joinToString(",") { escapeCsv(it) })
            }
            file.writeText(sb.toString(), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            shareFile(context, uri, "text/csv", shareTitle)
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportJsonBackupAndShare(
        context: Context,
        fileName: String,
        jsonPayload: String
    ): Result<Uri> {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, fileName)
            file.writeText(jsonPayload, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            shareFile(context, uri, "application/json", "የኦዲት ዳታቤዝ መጠባበቂያ")
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun shareFile(context: Context, uri: Uri, mimeType: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    private fun escapeCsv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun splitKeyValue(line: String): Pair<String, String>? {
        val ethIdx = line.indexOf('፡')
        val ascIdx = line.indexOf(':')
        val splitIdx = when {
            ethIdx in 1..42 && (ascIdx < 0 || ethIdx < ascIdx) -> ethIdx
            ascIdx in 1..42 -> ascIdx
            else -> -1
        }
        if (splitIdx <= 0 || splitIdx >= line.lastIndex) return null
        val key = line.substring(0, splitIdx + 1).trim()
        val value = line.substring(splitIdx + 1).trim()
        if (value.isBlank() || key.startsWith("http")) return null
        return key to value
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return listOf("")
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                // Break overly long unbroken tokens safely so text never overflows page margin
                if (paint.measureText(word) > maxWidth) {
                    var chunk = ""
                    for (ch in word) {
                        if (paint.measureText(chunk + ch) <= maxWidth) {
                            chunk += ch
                        } else {
                            if (chunk.isNotEmpty()) lines.add(chunk)
                            chunk = ch.toString()
                        }
                    }
                    current = chunk
                } else {
                    current = word
                }
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }
}
