package com.electrovault.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File

/** Copies a picked photo into app storage, shrunk to at most ~1400px and rotated upright (keeps memory and lists light). */
fun savePhoto(ctx: Context, u: Uri): String? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, opts) }
    var s = 1
    while (opts.outWidth / s > 1400 || opts.outHeight / s > 1400) s *= 2
    val o2 = BitmapFactory.Options().apply { inSampleSize = s }
    var bmp = ctx.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o2) }!!
    val deg = runCatching {
        ctx.contentResolver.openInputStream(u)!!.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                6 -> 90f
                3 -> 180f
                8 -> 270f
                else -> 0f
            }
        }
    }.getOrDefault(0f)
    if (deg != 0f) {
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
        bmp.recycle()
        bmp = rotated
    }
    val f = File(ctx.filesDir, "img_${System.currentTimeMillis()}.jpg")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    bmp.recycle()
    Uri.fromFile(f).toString()
}.getOrNull()
