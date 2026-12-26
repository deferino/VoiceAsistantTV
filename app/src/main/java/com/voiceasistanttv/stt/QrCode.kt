package com.voiceasistanttv.stt

/**
 * A QR code for the address of the phone page ([PhoneSetup]). One fixed size is enough for that: version 3 with error
 * correction M, 29 x 29 modules, up to [MAX_BYTES] characters (the longest possible address has 41).
 */
object QrCode {
    const val SIZE = 29
    const val MAX_BYTES = 42
    private const val DATA = 44 // codewords
    private const val CORRECTION = 26

    /** The modules as [row][column]; true = dark. The white margin around them is up to the caller. */
    fun encode(text: String): Array<BooleanArray> {
        val words = codewords(text.toByteArray())
        return (0..7).map { mask -> draw(words, mask) }.minByOrNull { penalty(it) }!!
    }

    private fun codewords(text: ByteArray): IntArray {
        require(text.size <= MAX_BYTES)
        val bits = ArrayList<Int>()
        fun put(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add(value shr i and 1)
        }
        put(4, 4) // "bytes follow"
        put(text.size, 8)
        for (b in text) put(b.toInt() and 0xff, 8)
        put(0, 4) // the end; with it the bits fill whole bytes again
        val data = IntArray(DATA) { i ->
            val at = i * 8
            if (at < bits.size) bits.subList(at, at + 8).fold(0) { a, b -> a * 2 + b } else if ((i - bits.size / 8) % 2 == 0) 0xec else 0x11
        }
        return data + correction(data)
    }

    // ------------------------------------------------------------------ Reed-Solomon correction in GF(256)

    private fun times(a: Int, b: Int): Int {
        var r = 0
        for (i in 7 downTo 0) {
            r = (r shl 1) xor ((r shr 7) * 0x11d)
            if (b shr i and 1 == 1) r = r xor a
        }
        return r
    }

    private fun correction(data: IntArray): IntArray {
        // The divisor (x - 1)(x - 2)(x - 4)... without its leading 1.
        val divisor = IntArray(CORRECTION)
        divisor[CORRECTION - 1] = 1
        var root = 1
        repeat(CORRECTION) {
            for (i in divisor.indices) divisor[i] = times(divisor[i], root) xor (if (i + 1 < CORRECTION) divisor[i + 1] else 0)
            root = times(root, 2)
        }
        val rest = IntArray(CORRECTION)
        for (d in data) {
            val factor = d xor rest[0]
            for (i in rest.indices) rest[i] = (if (i + 1 < CORRECTION) rest[i + 1] else 0) xor times(divisor[i], factor)
        }
        return rest
    }

    // ------------------------------------------------------------------ the picture

    private fun draw(words: IntArray, mask: Int): Array<BooleanArray> {
        val dark = Array(SIZE) { BooleanArray(SIZE) }
        val fixed = Array(SIZE) { BooleanArray(SIZE) }
        fun set(row: Int, col: Int, on: Boolean) {
            if (row !in 0 until SIZE || col !in 0 until SIZE) return
            dark[row][col] = on
            fixed[row][col] = true
        }
        for (i in 0 until SIZE) { // timing lines
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        for ((row, col) in listOf(3 to 3, 3 to SIZE - 4, SIZE - 4 to 3)) { // the three corners with their white border
            for (r in -4..4) for (c in -4..4) set(row + r, col + c, maxOf(Math.abs(r), Math.abs(c)).let { it != 2 && it != 4 })
        }
        for (r in -2..2) for (c in -2..2) set(SIZE - 7 + r, SIZE - 7 + c, maxOf(Math.abs(r), Math.abs(c)) != 1)

        // Which correction (M = 0) and mask were used, twice, with its own check bits.
        var check = mask
        repeat(10) { check = (check shl 1) xor ((check shr 9) * 0x537) }
        val format = (mask shl 10 or check) xor 0x5412
        fun bit(i: Int) = format shr i and 1 == 1
        for (i in 0..5) set(i, 8, bit(i))
        set(7, 8, bit(6))
        set(8, 8, bit(7))
        set(8, 7, bit(8))
        for (i in 9..14) set(8, 14 - i, bit(i))
        for (i in 0..7) set(8, SIZE - 1 - i, bit(i))
        for (i in 8..14) set(SIZE - 15 + i, 8, bit(i))
        set(SIZE - 8, 8, true)

        // The data runs up and down in columns two modules wide, from the right; column 6 is a timing line.
        var n = 0
        var right = SIZE - 1
        var up = true
        while (right > 0) {
            if (right == 6) right--
            for (step in 0 until SIZE) for (col in right downTo right - 1) {
                val row = if (up) SIZE - 1 - step else step
                if (fixed[row][col]) continue
                val on = n < words.size * 8 && words[n / 8] shr (7 - n % 8) and 1 == 1
                n++
                dark[row][col] = on != masked(mask, row, col)
            }
            up = !up
            right -= 2
        }
        return dark
    }

    private fun masked(mask: Int, r: Int, c: Int): Boolean = when (mask) {
        0 -> (r + c) % 2
        1 -> r % 2
        2 -> c % 3
        3 -> (r + c) % 3
        4 -> (r / 2 + c / 3) % 2
        5 -> r * c % 2 + r * c % 3
        6 -> (r * c % 2 + r * c % 3) % 2
        else -> ((r + c) % 2 + r * c % 3) % 2
    } == 0

    /** How hard the picture is to read (long lines, blocks, lookalikes of the corners, uneven brightness); the best mask is used. */
    private fun penalty(m: Array<BooleanArray>): Int {
        var sum = 0
        val lines = m.map { row -> row.joinToString("") { if (it) "1" else "0" } } +
                (0 until SIZE).map { c -> m.joinToString("") { if (it[c]) "1" else "0" } }
        for (line in lines) {
            for (run in Regex("0{5,}|1{5,}").findAll(line)) sum += run.value.length - 2
            for (i in 0..SIZE - 11) if (line.startsWith("10111010000", i) || line.startsWith("00001011101", i)) sum += 40
        }
        for (r in 1 until SIZE) for (c in 1 until SIZE) {
            if (m[r][c] == m[r - 1][c] && m[r][c] == m[r][c - 1] && m[r][c] == m[r - 1][c - 1]) sum += 3
        }
        val percent = m.sumOf { row -> row.count { it } } * 100 / (SIZE * SIZE)
        return sum + Math.abs(percent - 50) / 5 * 10
    }
}
