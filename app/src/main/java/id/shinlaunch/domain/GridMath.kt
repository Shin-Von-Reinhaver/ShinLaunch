package id.shinlaunch.domain

object GridMath {
    /**
     * Mengubah koordinat sentuh (x, y) di area berukuran [width] x [height] menjadi (row, col).
     * Mengembalikan null bila di luar area.
     */
    fun cellAt(x: Float, y: Float, width: Float, height: Float, rows: Int, cols: Int): Pair<Int, Int>? {
        if (width <= 0f || height <= 0f || rows <= 0 || cols <= 0) return null
        if (x < 0f || y < 0f || x >= width || y >= height) return null
        val col = (x / (width / cols)).toInt().coerceIn(0, cols - 1)
        val row = (y / (height / rows)).toInt().coerceIn(0, rows - 1)
        return row to col
    }

    /** Ukuran sel; semua sama besar. */
    fun cellSize(width: Float, height: Float, rows: Int, cols: Int): Pair<Float, Float> =
        if (rows <= 0 || cols <= 0) 0f to 0f else (width / cols) to (height / rows)

    /** Jumlah sel yang dibutuhkan agar ukuran minimum widget ([minDp]) muat; minimal 1. */
    fun spanFor(minDp: Float, cellDp: Float): Int {
        if (cellDp <= 0f || minDp <= 0f) return 1
        return kotlin.math.ceil(minDp / cellDp).toInt().coerceAtLeast(1)
    }
}
