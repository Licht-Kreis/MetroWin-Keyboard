package com.metrowin.keyboard

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class EmojiAssetsTest {
    private val rows = File("src/main/assets/emoji/groups.tsv").readLines().map { it.split('\t') }

    @Test fun everyGroupIsThereWithoutDuplicates() {
        assertEquals(setOf("0", "1", "3", "4", "5", "6", "7", "8", "9"), rows.map { it[0] }.toSet())
        assertEquals(rows.size, rows.map { it[1] }.toSet().size)
    }

    @Test fun recentEmojiArePresent() {
        val all = rows.map { it[1] }.toSet()
        for (e in listOf("🫈", "🪦")) assertTrue(e in all) // face with bags under eyes, orca? see assets
    }
}
