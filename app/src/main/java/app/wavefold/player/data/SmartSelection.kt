package app.wavefold.player.data

import java.util.BitSet
import java.util.RandomAccess

/**
 * A playlist holds one bit per indexed track, not another full array of Song
 * references for every overlapping rule. Selection order is the library order.
 * Small rank checkpoints bound random access used by the lazy playback list.
 */
internal class SmartSelection<T>(
    private val source: List<T>,
    private val selected: BitSet,
) : AbstractList<T>(), RandomAccess {
    private companion object {
        const val BLOCK = 256
        const val WORDS = BLOCK / 64
    }
    override val size: Int = selected.cardinality()
    private val prefix = IntArray((selected.length() + BLOCK - 1) / BLOCK + 1).also { counts ->
        val words = selected.toLongArray()
        for (block in 1 until counts.size) {
            val start = (block - 1) * WORDS
            var count = 0
            for (i in start until minOf(start + WORDS, words.size)) count += java.lang.Long.bitCount(words[i])
            counts[block] = counts[block - 1] + count
        }
    }

    override fun get(index: Int): T {
        if (index !in 0 until size) throw IndexOutOfBoundsException("Index $index, size $size")
        var low = 0
        var high = prefix.size - 1
        while (low + 1 < high) {
            val mid = (low + high) ushr 1
            if (prefix[mid] <= index) low = mid else high = mid
        }
        var bit = selected.nextSetBit(low * BLOCK)
        repeat(index - prefix[low]) { bit = selected.nextSetBit(bit + 1) }
        return source[bit]
    }

    override fun iterator(): Iterator<T> = object : Iterator<T> {
        private var next = selected.nextSetBit(0)
        override fun hasNext(): Boolean = next >= 0
        override fun next(): T {
            if (!hasNext()) throw NoSuchElementException()
            val value = source[next]
            next = selected.nextSetBit(next + 1)
            return value
        }
    }

    override fun equals(other: Any?): Boolean =
        if (other is SmartSelection<*> && source === other.source) selected == other.selected
        else super.equals(other)
}
