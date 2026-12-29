package com.kempis.app.pdf

import android.graphics.Path
import android.graphics.PointF

// Tipe yang berbeda antara PDFBox versi Android dan versi desktop.
typealias Titik = PointF
typealias AturanIsi = Path.FillType

fun titik(x: Float, y: Float): Titik = PointF(x, y)
