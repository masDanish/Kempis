package com.kempis.app.pdf

import java.awt.geom.Point2D

// Tipe yang berbeda antara PDFBox versi Android dan versi desktop.
typealias Titik = Point2D
typealias AturanIsi = Int

fun titik(x: Float, y: Float): Titik = Point2D.Float(x, y)
