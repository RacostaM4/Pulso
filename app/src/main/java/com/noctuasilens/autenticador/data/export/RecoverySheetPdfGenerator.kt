package com.noctuasilens.autenticador.data.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.noctuasilens.autenticador.domain.OtpAuthUriCodec
import com.noctuasilens.autenticador.domain.OtpGenerator
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.OtpType
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Generates a printable offline recovery sheet PDF using Android's native [PdfDocument]
 * and ZXing [QRCodeWriter]. Zero network calls, zero temporary files written to disk.
 */
object RecoverySheetPdfGenerator {

    private const val PAGE_WIDTH = 595 // A4 width in pt (72 dpi)
    private const val PAGE_HEIGHT = 842 // A4 height in pt
    private const val MARGIN = 36f
    private const val CARD_HEIGHT = 112f
    private const val CARD_GAP = 14f
    private const val QR_SIZE_PX = 180
    private const val CARDS_PER_PAGE = 5

    fun writeRecoveryPdf(
        entries: List<OtpEntry>,
        outputStream: OutputStream,
        isEnglish: Boolean,
    ) {
        val document = PdfDocument()
        try {
            val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val totalPages = if (entries.isEmpty()) 1 else ((entries.size + CARDS_PER_PAGE - 1) / CARDS_PER_PAGE)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val warningPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#B91C1C")
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 9.5f
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val secretPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 9.5f
                typeface = Typeface.MONOSPACE
            }
            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F8FAFC")
                style = Paint.Style.FILL
            }
            val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }

            for (pageIdx in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create()
                val page = document.startPage(pageInfo)
                val canvas: Canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val title = if (isEnglish) {
                    "Pulso 2FA · Printable Recovery Sheet"
                } else {
                    "Pulso 2FA · Hoja de Recuperación Imprimible"
                }
                val subtitle = if (isEnglish) {
                    "Generated: $today · Accounts: ${entries.size} · Page ${pageIdx + 1}/$totalPages"
                } else {
                    "Generada: $today · Cuentas: ${entries.size} · Página ${pageIdx + 1}/$totalPages"
                }
                val warning = if (isEnglish) {
                    "⚠ 100% OFFLINE SECRET MATERIAL — Print and store in a physical safe. Do not upload or email."
                } else {
                    "⚠ MATERIAL SECRETO 100% OFFLINE — Imprime y guarda en caja fuerte física. No subas ni envíes por correo."
                }

                canvas.drawText(title, MARGIN, MARGIN + 18f, titlePaint)
                canvas.drawText(subtitle, MARGIN, MARGIN + 34f, metaPaint)
                canvas.drawText(warning, MARGIN, MARGIN + 50f, warningPaint)

                val startY = MARGIN + 72f
                val sliceStart = pageIdx * CARDS_PER_PAGE
                val sliceEnd = (sliceStart + CARDS_PER_PAGE).coerceAtMost(entries.size)

                for (i in sliceStart until sliceEnd) {
                    val entry = entries[i]
                    val localIdx = i - sliceStart
                    val top = startY + localIdx * (CARD_HEIGHT + CARD_GAP)
                    val rect = RectF(MARGIN, top, PAGE_WIDTH - MARGIN, top + CARD_HEIGHT)
                    canvas.drawRoundRect(rect, 8f, 8f, cardBgPaint)
                    canvas.drawRoundRect(rect, 8f, 8f, cardBorderPaint)

                    val qrSizePt = 86f
                    val qrLeft = rect.right - qrSizePt - 12f
                    val qrTop = rect.top + (CARD_HEIGHT - qrSizePt) / 2f

                    val uri = OtpAuthUriCodec.toUri(entry)
                    val qrBitmap = renderQrBitmap(uri, QR_SIZE_PX)
                    if (qrBitmap != null) {
                        try {
                            val dst = RectF(qrLeft, qrTop, qrLeft + qrSizePt, qrTop + qrSizePt)
                            canvas.drawBitmap(qrBitmap, null, dst, null)
                        } finally {
                            qrBitmap.recycle()
                        }
                    }

                    val textX = rect.left + 14f
                    val displayTitle = entry.issuer.ifBlank { entry.accountName }.ifBlank { "2FA" }
                    canvas.drawText(truncate(displayTitle, 38), textX, rect.top + 26f, labelPaint)

                    if (entry.issuer.isNotBlank() && entry.accountName.isNotBlank()) {
                        canvas.drawText(truncate(entry.accountName, 48), textX, rect.top + 44f, metaPaint)
                    }

                    val typeInfo = when (entry.type) {
                        OtpType.TOTP -> "TOTP · ${entry.algorithm.uriLabel} · ${entry.digits} digits · ${entry.periodSeconds}s"
                        OtpType.HOTP -> "HOTP · ${entry.algorithm.uriLabel} · ${entry.digits} digits · counter #${entry.counter}"
                    }
                    canvas.drawText(typeInfo, textX, rect.top + 62f, metaPaint)

                    val formattedSecret = OtpGenerator.normalizeBase32(entry.secretBase32)
                        .chunked(4)
                        .joinToString(" ")
                    val secretLines = formattedSecret.chunked(39)
                    secretLines.take(2).forEachIndexed { lineIdx, line ->
                        canvas.drawText(line, textX, rect.top + 82f + lineIdx * 13f, secretPaint)
                    }
                }

                // Footer
                val footer = if (isEnglish) {
                    "Noctua Security · Pulso Authenticator · Zero Network Architecture"
                } else {
                    "Noctua Security · Pulso Autenticador · Arquitectura Cero Red"
                }
                canvas.drawText(footer, MARGIN, PAGE_HEIGHT - 22f, metaPaint)

                document.finishPage(page)
            }

            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    private fun renderQrBitmap(content: String, sizePx: Int): Bitmap? {
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        }.getOrNull()
    }

    private fun truncate(text: String, maxLen: Int): String =
        if (text.length <= maxLen) text else text.take(maxLen - 1) + "…"
}
