package com.metrowin.keyboard.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One way to write a reading: the surface, the part-of-speech ids on its left and right (Mozc's), and how unlikely it is (lower is likelier). */
class JaWord(val surface: String, val lid: Int, val rid: Int, val cost: Int)

/** Receives the words a [JaSource] finds. */
interface JaSink {
    fun add(surface: String, lid: Int, rid: Int, cost: Int)
}

/** Somewhere words come from: the bundled dictionary, a pack, a dictionary of the user's, what the user chose before. */
interface JaSource {
    /** The longest reading it has, in kana: longer spans are not asked for. */
    val maxLength: Int

    /**
     * Gives [out] up to [limit] of the likeliest words that read exactly `reading[from, to)` (`codes` is the same span as [JaDictionary.encode] writes it).
     * Returns false when no reading that begins with this span can be longer than it, so that the caller need not ask for longer ones.
     */
    fun find(reading: String, codes: ByteArray, from: Int, to: Int, limit: Int, out: JaSink): Boolean
}

/**
 * A dictionary file made by tools/ja/build_dictionary.py ("MWJ1"), read in place (memory mapped): nothing of it is loaded into the heap.
 * Readings are sorted and kept in blocks, so a reading is found by a binary search over the blocks and a short scan inside one. The
 * dictionary that is bundled also holds the connection costs between the parts of speech and a class for each; a pack made with `--pack`
 * holds only words, and uses those of the main dictionary.
 */
class JaDictionary(private val b: ByteBuffer) : JaSource {
    private val nKeys: Int
    private val nEntries: Int
    private val nSurfaces: Int
    val ids: Int
    private val keyBlock: Int
    private val nBlocks: Int
    private val surfBlock: Int
    private val offKeyLen: Int; private val offCount: Int; private val offBlockKey: Int; private val offBlockEntry: Int; private val offKeys: Int
    private val offSurfIds: Int; private val offLids: Int; private val offRidDelta: Int; private val offCosts: Int
    private val offSurfLen: Int; private val offSurfBlock: Int; private val offSurf: Int; private val offClasses: Int; private val offMatrix: Int

    override val maxLength: Int

    init {
        b.order(ByteOrder.LITTLE_ENDIAN)
        require(b.limit() >= 256 && b.get(0) == 'M'.code.toByte() && b.get(1) == 'W'.code.toByte() && b.get(2) == 'J'.code.toByte() && b.get(3) == '1'.code.toByte()) { "not a dictionary" }
        nKeys = b.getInt(8); nEntries = b.getInt(12); nSurfaces = b.getInt(16); ids = b.getInt(20)
        keyBlock = b.getInt(24); nBlocks = b.getInt(28); surfBlock = b.getInt(32)
        fun off(i: Int) = b.getInt(64 + 8 * i)
        offKeyLen = off(0); offCount = off(1); offBlockKey = off(2); offBlockEntry = off(3); offKeys = off(4)
        offSurfIds = off(5); offLids = off(6); offRidDelta = off(7); offCosts = off(8)
        offSurfLen = off(9); offSurfBlock = off(10); offSurf = off(11); offClasses = off(12); offMatrix = off(13)
        var longest = 0
        for (k in 0 until nKeys) longest = maxOf(longest, b.get(offKeyLen + k).toInt() and 0xFF)
        maxLength = longest
    }

    /** The id that stands for a general noun in this dictionary: Mozc's 1851, or the first noun of a small one (a test dictionary). */
    val genericId: Int get() = if (ids > GENERIC) GENERIC else minOf(1, maxOf(ids - 1, 0))

    /** Whether this file has the connection costs (the bundled one does, a pack does not). */
    val hasMatrix get() = ids > 0
    val wordCount get() = nEntries

    /** 0 an independent word, 1 one that belongs to the word before (particle, auxiliary, suffix), 2 a prefix, 3 a noun that joins the noun before it. */
    fun idClass(id: Int): Int = if (ids == 0 || id !in 0 until ids) 0 else b.get(offClasses + id).toInt()

    /** The cost of the word with part of speech [lid] following one that ends with [rid]. Id 0 is the start and the end of the sentence. */
    fun connection(rid: Int, lid: Int): Int {
        if (ids == 0) return 0
        val r = if (rid in 0 until ids) rid else genericId     // an id that this matrix does not have stands for a general noun
        val l = if (lid in 0 until ids) lid else genericId
        return b.getShort(offMatrix + 2 * (r * ids + l)).toInt() and 0xFFFF
    }

    private fun u16(off: Int, i: Int) = b.getShort(off + 2 * i).toInt() and 0xFFFF

    private fun surface(sid: Int): String {
        val block = sid / surfBlock
        var pos = b.getInt(offSurfBlock + 4 * block)
        for (i in block * surfBlock until sid) pos += 2 * (b.get(offSurfLen + i).toInt() and 0xFF)
        val len = b.get(offSurfLen + sid).toInt() and 0xFF
        val chars = CharArray(len)
        for (k in 0 until len) chars[k] = b.getShort(offSurf + pos + 2 * k).toInt().toChar()
        return String(chars)
    }

    /** Compares the span of the query with the key stored at [pos] (a byte offset into the keys) of [len] bytes: <0 the query is before the key. */
    private fun compare(q: ByteArray, from: Int, to: Int, pos: Int, len: Int): Int {
        val qlen = to - from
        val m = if (qlen < len) qlen else len
        for (i in 0 until m) {
            val d = (q[from + i].toInt() and 0xFF) - (b.get(offKeys + pos + i).toInt() and 0xFF)
            if (d != 0) return d
        }
        return qlen - len
    }

    private fun startsWith(q: ByteArray, from: Int, to: Int, pos: Int, len: Int): Boolean {
        val qlen = to - from
        if (len < qlen) return false
        for (i in 0 until qlen) if (q[from + i] != b.get(offKeys + pos + i)) return false
        return true
    }

    override fun find(reading: String, codes: ByteArray, from: Int, to: Int, limit: Int, out: JaSink): Boolean {
        if (nKeys == 0) return false
        // The last block whose first key is not after the query.
        var lo = 0; var hi = nBlocks - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            val first = mid * keyBlock
            val c = compare(codes, from, to, b.getInt(offBlockKey + 4 * mid), b.get(offKeyLen + first).toInt() and 0xFF)
            if (c >= 0) lo = mid else hi = mid - 1
        }
        var pos = b.getInt(offBlockKey + 4 * lo)
        var entry = b.getInt(offBlockEntry + 4 * lo)
        val firstKey = lo * keyBlock
        val last = minOf(nKeys, firstKey + keyBlock)
        var k = firstKey
        while (k < last) {
            val len = b.get(offKeyLen + k).toInt() and 0xFF
            val c = compare(codes, from, to, pos, len)
            if (c == 0) {
                emit(reading, from, to, entry, b.get(offCount + k).toInt() and 0xFF, limit, out)
                return true            // a longer reading may begin with this one: the caller asks on
            }
            if (c < 0) return startsWith(codes, from, to, pos, len)    // the next key is the first after the query: does it begin with it?
            pos += len; entry += b.get(offCount + k).toInt() and 0xFF
            k++
        }
        // Every key of the block is before the query: the first key of the next block may begin with it.
        if (lo + 1 < nBlocks) {
            val nextFirst = (lo + 1) * keyBlock
            return startsWith(codes, from, to, b.getInt(offBlockKey + 4 * (lo + 1)), b.get(offKeyLen + nextFirst).toInt() and 0xFF)
        }
        return false
    }

    private fun emit(reading: String, from: Int, to: Int, entry: Int, count: Int, limit: Int, out: JaSink) {
        val n = if (count < limit) count else limit
        for (j in 0 until n) {
            val e = entry + j
            val sp = offSurfIds + 3 * e
            val sid = (b.get(sp).toInt() and 0xFF) or ((b.get(sp + 1).toInt() and 0xFF) shl 8) or ((b.get(sp + 2).toInt() and 0xFF) shl 16)
            val lid = u16(offLids, e)
            val rid = (lid + u16(offRidDelta, e)) and 0xFFFF
            val text = when (sid) {
                SAME_KATAKANA -> Romaji.katakana(reading.substring(from, to))
                SAME_READING -> reading.substring(from, to)
                else -> surface(sid)
            }
            out.add(text, lid, rid, u16(offCosts, e))
        }
    }

    companion object {
        private const val SAME_KATAKANA = 0xFFFFFF
        private const val SAME_READING = 0xFFFFFE
        /** Mozc's id for a general noun: what an id that is not known stands for. */
        const val GENERIC = 1851

        /** One byte per kana (hiragana 1..86, the long vowel mark 87), as the builder writes the readings; null if [reading] has anything else. */
        fun encode(reading: String): ByteArray? {
            val out = ByteArray(reading.length)
            for (i in reading.indices) {
                val c = reading[i]
                out[i] = when {
                    c in '\u3041'..'\u3096' -> (c.code - 0x3041 + 1).toByte()
                    c == 'ー' -> 87
                    else -> return null
                }
            }
            return out
        }
    }
}
