package com.truno.copyid.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream

object ImageUtils {
    const val MAX_DIM = 2048

    /** Loads, downscales (max [maxDim] on the long side) and applies the EXIF orientation. */
    fun loadBitmap(context: Context, uri: Uri, maxDim: Int = MAX_DIM): Bitmap? {
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sample = 1
            while (maxOf(srcW, srcH) / (sample * 2) >= maxDim) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

            val orientation = try {
                resolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }
            bmp = applyOrientation(bmp, orientation)

            val longSide = maxOf(bmp.width, bmp.height)
            if (longSide > maxDim) {
                val scale = maxDim.toFloat() / longSide
                val nw = (bmp.width * scale).toInt().coerceAtLeast(1)
                val nh = (bmp.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true)
                if (scaled !== bmp) bmp.recycle()
                bmp = scaled
            }
            bmp
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun applyOrientation(bmp: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return bmp
        }
        return try {
            val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            if (out !== bmp) bmp.recycle()
            out
        } catch (_: OutOfMemoryError) {
            bmp
        }
    }

    fun rotate90(bitmap: Bitmap): Bitmap {
        val matrix = Matrix().apply { postRotate(90f) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    // ------------------------------------------------------------------ camera / files

    fun createCameraFile(context: Context): File {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        return File.createTempFile("foto_", ".jpg", dir)
    }

    fun cameraUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)

    /** Deletes temporary camera photos and exported share files. */
    fun cleanupCache(context: Context) {
        listOf("camera", "exports").forEach { name ->
            File(context.cacheDir, name).listFiles()?.forEach { if (it.isFile) it.delete() }
        }
    }

    /** Writes a temporary JPEG for sharing and returns its content URI. */
    fun exportToCache(context: Context, bitmap: Bitmap, namePrefix: String = "kopie"): Uri? {
        return try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "${namePrefix}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out) }
            FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        } catch (_: Exception) {
            null
        }
    }

    fun buildShareIntent(uri: Uri, subject: String): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("copy", uri)
        }
        return Intent.createChooser(send, null)
    }

    fun share(context: Context, uri: Uri, subject: String): Boolean {
        return try {
            context.startActivity(buildShareIntent(uri, subject))
            true
        } catch (_: Exception) {
            false
        }
    }

    // ------------------------------------------------------------------ printing

    fun printBitmap(context: Context, bitmap: Bitmap, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = BitmapPrintAdapter(bitmap, jobName)
        printManager.print(jobName, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }

    private class BitmapPrintAdapter(
        private val bitmap: Bitmap,
        private val jobName: String,
    ) : PrintDocumentAdapter() {
        private var pageWidthPts: Int = 595
        private var pageHeightPts: Int = 842

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            val media = newAttributes?.mediaSize ?: PrintAttributes.MediaSize.ISO_A4
            pageWidthPts = (media.widthMils / 1000f * 72f).toInt().coerceAtLeast(72)
            pageHeightPts = (media.heightMils / 1000f * 72f).toInt().coerceAtLeast(72)
            val info = PrintDocumentInfo.Builder(jobName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_PHOTO)
                .setPageCount(1)
                .build()
            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?,
        ) {
            if (destination == null) {
                callback?.onWriteFailed(null)
                return
            }
            val pdf = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPts, pageHeightPts, 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas: Canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                val margin = 24f
                val availW = pageWidthPts - 2 * margin
                val availH = pageHeightPts - 2 * margin
                val scale = minOf(availW / bitmap.width, availH / bitmap.height)
                val dw = bitmap.width * scale
                val dh = bitmap.height * scale
                val left = (pageWidthPts - dw) / 2f
                val top = (pageHeightPts - dh) / 2f
                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(bitmap, null, RectF(left, top, left + dw, top + dh), paint)
                pdf.finishPage(page)
                FileOutputStream(destination.fileDescriptor).use { out -> pdf.writeTo(out) }
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (_: Exception) {
                callback?.onWriteFailed(null)
            } finally {
                pdf.close()
                try {
                    destination.close()
                } catch (_: Exception) {
                }
            }
        }
    }
}
