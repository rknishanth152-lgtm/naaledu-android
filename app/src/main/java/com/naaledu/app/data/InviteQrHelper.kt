package com.naaledu.app.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.naaledu.app.R

/**
 * Generates QR payloads/bitmaps (ZXing Core) and WhatsApp share intents for 24h 6-digit family invites.
 */
object InviteQrHelper {
    private const val QR_SCHEME_PREFIX = "naaledu://join?code="
    private const val INK_ARGB = 0xFF181715.toInt()
    private const val WHITE_ARGB = 0xFFFFFFFF.toInt()

    fun buildQrPayload(code: String): String = "$QR_SCHEME_PREFIX$code"

    /** Extracts a 6-digit numeric invite code from either a QR URI or plain typed digits. */
    fun parseInviteCode(raw: String): String? {
        val trimmed = raw.trim()
        val candidate = if (trimmed.startsWith(QR_SCHEME_PREFIX, ignoreCase = true)) {
            trimmed.substring(QR_SCHEME_PREFIX.length).substringBefore('&')
        } else {
            trimmed.filter { it.isDigit() }
        }
        return candidate.takeIf { it.length == 6 && it.all(Char::isDigit) }
    }

    fun generateQrBitmap(payload: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) INK_ARGB else WHITE_ARGB
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }

    fun buildWhatsAppShareIntent(context: Context, farmName: String, code: String): Intent {
        val message = context.getString(R.string.family_invite_message, farmName, code)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val whatsappIntent = Intent(sendIntent).setPackage("com.whatsapp")
        return if (whatsappIntent.resolveActivity(context.packageManager) != null) {
            whatsappIntent
        } else {
            Intent.createChooser(sendIntent, context.getString(R.string.family_share_whatsapp))
        }
    }
}
