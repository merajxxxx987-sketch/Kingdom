package com.kingdom.browser

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class FilterCacheTransactionTest {
    @Test fun installsEveryStagedListAndRemovesBackups() {
        val directory = Files.createTempDirectory("kingdom-filter-success").toFile()
        try {
            val first = File(directory, "easylist.txt").apply { writeText("old-a") }
            val second = File(directory, "easyprivacy.txt").apply { writeText("old-b") }
            val staged = linkedMapOf(
                first to File(directory, "easylist.stage").apply { writeText("new-a") },
                second to File(directory, "easyprivacy.stage").apply { writeText("new-b") }
            )

            FilterCacheTransaction.install(staged)

            assertEquals("new-a", first.readText())
            assertEquals("new-b", second.readText())
            assertTrue(directory.listFiles().orEmpty().none { it.extension == "backup" })
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun restoresEarlierTargetsWhenLaterInstallFails() {
        val directory = Files.createTempDirectory("kingdom-filter-rollback").toFile()
        try {
            val first = File(directory, "easylist.txt").apply { writeText("old-a") }
            val second = File(directory, "easyprivacy.txt").apply { writeText("old-b") }
            val staged = linkedMapOf(
                first to File(directory, "easylist.stage").apply { writeText("new-a") },
                second to File(directory, "easyprivacy.stage").apply { writeText("new-b") }
            )

            val failure = runCatching {
                FilterCacheTransaction.install(staged, move = { source, target ->
                    if (source.name == "easyprivacy.stage" && target == second) false
                    else source.renameTo(target)
                })
            }.exceptionOrNull()

            assertNotNull(failure)
            assertEquals("old-a", first.readText())
            assertEquals("old-b", second.readText())
            assertTrue(directory.listFiles().orEmpty().none { it.extension == "backup" })
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun preservesBackupWhenBothRollbackMoveAndCopyFail() {
        val directory = Files.createTempDirectory("kingdom-filter-preserve").toFile()
        try {
            val first = File(directory, "easylist.txt").apply { writeText("old-a") }
            val second = File(directory, "easyprivacy.txt").apply { writeText("old-b") }
            val staged = linkedMapOf(
                first to File(directory, "easylist.stage").apply { writeText("new-a") },
                second to File(directory, "easyprivacy.stage").apply { writeText("new-b") }
            )

            val failure = runCatching {
                FilterCacheTransaction.install(
                    staged,
                    move = { source, target ->
                        if ((source.name == "easyprivacy.stage" && target == second) ||
                            (source.extension == "backup" && target == first)) false
                        else source.renameTo(target)
                    },
                    copy = { _, _ -> false }
                )
            }.exceptionOrNull()

            assertTrue(failure is IllegalStateException)
            assertTrue(failure?.message.orEmpty().contains("rollback failed"))
            assertTrue(directory.listFiles().orEmpty().any {
                it.extension == "backup" && it.readText() == "old-a"
            })
            assertEquals("old-b", second.readText())
        } finally {
            directory.deleteRecursively()
        }
    }
    @Test fun rejectsEmptyHtmlAndBinarySubscriptionPayloads() {
        assertFalse(runCatching { validateFilterPayload(byteArrayOf()) }.isSuccess)
        assertFalse(runCatching {
            validateFilterPayload("<!doctype html><html>rate limited</html>".toByteArray())
        }.isSuccess)
        assertFalse(runCatching { validateFilterPayload(byteArrayOf(0, 1, 2)) }.isSuccess)
    }

    @Test fun acceptsRecognizableNetworkFilterRules() {
        validateFilterPayload(
            "[Adblock Plus 2.0]\\n||ads.example.test^\\n@@||trusted.example.test^".toByteArray()
        )
    }

}
