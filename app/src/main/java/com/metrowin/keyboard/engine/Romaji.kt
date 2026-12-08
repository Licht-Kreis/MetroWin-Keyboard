package com.metrowin.keyboard.engine

/**
 * Rōmaji to kana, the way a Japanese keyboard on a phone does it: each key is a roman letter, and the letters become hiragana as soon as
 * they make a syllable ("ka" is か, "kya" is きゃ, a doubled consonant is a small っ, "nn" is ん). A letter that is only the start of a
 * syllable stays as typed ("k") until the next one comes. Nothing here knows about Android, so it is tested on the JVM.
 */
object Romaji {
    // One line per row of the kana chart; "key=kana" pairs separated by spaces.
    private const val TABLE = """
        a=あ i=い u=う e=え o=お
        ka=か ki=き ku=く ke=け ko=こ ga=が gi=ぎ gu=ぐ ge=げ go=ご
        sa=さ si=し su=す se=せ so=そ za=ざ zi=じ zu=ず ze=ぜ zo=ぞ
        ta=た ti=ち tu=つ te=て to=と da=だ di=ぢ du=づ de=で do=ど
        na=な ni=に nu=ぬ ne=ね no=の
        ha=は hi=ひ hu=ふ he=へ ho=ほ ba=ば bi=び bu=ぶ be=べ bo=ぼ pa=ぱ pi=ぴ pu=ぷ pe=ぺ po=ぽ
        ma=ま mi=み mu=む me=め mo=も ya=や yu=ゆ yo=よ ra=ら ri=り ru=る re=れ ro=ろ
        wa=わ wo=を wu=う
        shi=し chi=ち tsu=つ fu=ふ ji=じ
        sha=しゃ shu=しゅ she=しぇ sho=しょ cha=ちゃ chu=ちゅ che=ちぇ cho=ちょ
        ja=じゃ ju=じゅ je=じぇ jo=じょ
        tsa=つぁ tsi=つぃ tse=つぇ tso=つぉ fa=ふぁ fi=ふぃ fe=ふぇ fo=ふぉ
        kya=きゃ kyu=きゅ kyo=きょ gya=ぎゃ gyu=ぎゅ gyo=ぎょ
        sya=しゃ syu=しゅ syo=しょ zya=じゃ zyu=じゅ zyo=じょ jya=じゃ jyu=じゅ jyo=じょ
        tya=ちゃ tyu=ちゅ tyo=ちょ cya=ちゃ cyu=ちゅ cyo=ちょ dya=ぢゃ dyu=ぢゅ dyo=ぢょ
        nya=にゃ nyu=にゅ nyo=にょ hya=ひゃ hyu=ひゅ hyo=ひょ bya=びゃ byu=びゅ byo=びょ
        pya=ぴゃ pyu=ぴゅ pyo=ぴょ mya=みゃ myu=みゅ myo=みょ rya=りゃ ryu=りゅ ryo=りょ
        thi=てぃ thu=てゅ dhi=でぃ dhu=でゅ twu=とぅ dwu=どぅ wi=うぃ we=うぇ ye=いぇ yi=い
        va=ゔぁ vi=ゔぃ vu=ゔ ve=ゔぇ vo=ゔぉ
        xa=ぁ xi=ぃ xu=ぅ xe=ぇ xo=ぉ la=ぁ li=ぃ lu=ぅ le=ぇ lo=ぉ
        xya=ゃ xyu=ゅ xyo=ょ lya=ゃ lyu=ゅ lyo=ょ xwa=ゎ lwa=ゎ
        xtu=っ xtsu=っ ltu=っ ltsu=っ xn=ん
        -=ー
    """

    private val table: Map<String, String> = TABLE.trimIndent().split(' ', '\n').filter { it.contains('=') }.associate {
        val i = it.indexOf('=', startIndex = 1)   // the key "-" itself is "-=ー"
        it.substring(0, i) to it.substring(i + 1)
    }

    /** Every start of a key that is not a whole key: a letter that may still become a syllable. */
    private val prefixes: Set<String> = buildSet { for (k in table.keys) for (i in 1 until k.length) add(k.substring(0, i)) }

    private val longest = table.keys.maxOf { it.length }

    /** A consonant typed twice is a small っ ("kk", "tt"). Not n (that is ん), and not x or l (small-kana prefixes). */
    private const val DOUBLING = "bcdfghjkmpqrstvwyz"

    /** Hiragana as katakana: the two blocks run in parallel, 0x60 apart. The long-vowel mark and anything else stay as they are. */
    fun katakana(hiragana: String): String =
        hiragana.map { if (it in '\u3041'..'\u3096') (it.code + 0x60).toChar() else it }.joinToString("")

    internal fun lookup(key: String): String? = table[key]
    internal fun couldGrow(s: String) = s in prefixes
    internal fun longestKey(s: String): String? {
        for (len in minOf(longest, s.length) downTo 1) { val k = s.substring(0, len); if (table.containsKey(k)) return k }
        return null
    }
    internal fun doubles(c: Char) = c in DOUBLING
}

/**
 * What is being typed in rōmaji: the syllables already written in kana, and the letters waiting for the rest of theirs. [display] is what
 * the field shows as the word being composed; the other views of it are what the bar offers.
 */
class RomajiBuffer {
    private class Seg(val kana: String, val raw: String)

    private val done = ArrayList<Seg>()
    private var pending = ""

    val isEmpty get() = done.isEmpty() && pending.isEmpty()

    /** The kana written so far, then the letters still waiting ("こんk"). */
    fun display(): String = done.joinToString("") { it.kana } + pending

    /** Exactly the letters typed. */
    fun raw(): String = done.joinToString("") { it.raw } + pending

    /** As hiragana, with a lone n at the end taken as ん (what committing the word writes). */
    fun hiragana(): String = done.joinToString("") { it.kana } + if (pending == "n" || pending == "nn") "ん" else pending

    fun katakana(): String = Romaji.katakana(hiragana())

    /** The kana that are final (what is waiting for its syllable, "k", is not in it): the reading that is converted. */
    fun settled(): String = done.joinToString("") { it.kana }

    /** Letters are waiting for the rest of their syllable. */
    fun hasPending() = pending.isNotEmpty()

    /** A lone n at the end is ん now (it was waiting to see if a vowel followed): the word is being ended. */
    fun settleN() {
        if (pending == "n" || pending == "nn") { done += Seg("ん", pending); pending = "" }
    }

    /** Takes the first [count] kana off the front: they have been written. A syllable is never cut, so a count that ends inside one takes all of it. */
    fun consume(count: Int) {
        var left = count
        while (left > 0 && done.isNotEmpty()) { left -= done.removeAt(0).kana.length }
    }

    fun clear() { done.clear(); pending = "" }

    /** [ch] is a lower case letter, or "-" for the long vowel mark. */
    fun type(ch: Char) { pending += ch; drain() }

    /** Takes back the last thing on screen: a waiting letter, or else the last syllable. */
    fun backspace() {
        if (pending.isNotEmpty()) pending = pending.dropLast(1)
        else if (done.isNotEmpty()) done.removeAt(done.size - 1)
    }

    private fun emit(kana: String, consumed: Int) {
        done += Seg(kana, pending.substring(0, consumed))
        pending = pending.substring(consumed)
    }

    private fun drain() {
        while (pending.isNotEmpty()) {
            val c0 = pending[0]
            // A doubled consonant is a small っ before the second one ("kitte", "matcha").
            if (pending.length >= 2 && ((pending[1] == c0 && Romaji.doubles(c0)) || (c0 == 't' && pending[1] == 'c'))) { emit("っ", 1); continue }
            if (c0 == 'n') {
                if (pending.length == 1) return                       // na, ni, nn, n and a consonant: the next letter decides
                when (pending[1]) {
                    '\'' -> { emit("ん", 2); continue }
                    'n' -> {
                        if (pending.length == 2) return
                        // "nna" is ん and な ("konnichiha"); "nnk" is one ん and then k.
                        emit("ん", if (pending[2] in "aiueoy") 1 else 2)
                        continue
                    }
                    'a', 'i', 'u', 'e', 'o' -> {}
                    'y' -> if (pending.length == 2) return
                    else -> { emit("ん", 1); continue }
                }
            }
            val key = Romaji.longestKey(pending)
            if (key != null) { emit(Romaji.lookup(key)!!, key.length); continue }
            if (Romaji.couldGrow(pending)) return
            // Not the start of anything: the letter stays as it was typed.
            emit(c0.toString(), 1)
        }
    }
}
