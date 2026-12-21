package com.inbakumar.finance.app.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The hand-written migration SQL must match what Room exported for the new version, or an
 * upgraded phone would end up with a different table layout from a fresh install.
 */
class MigrationSqlTest {
    private val schemaDir = File("schemas/com.inbakumar.finance.app.data.FinanceDatabase")

    private fun exportedCreateSql(version: Int): Set<String> {
        val file = File(schemaDir, "$version.json")
        assertTrue("schema $version.json missing at ${file.absolutePath}", file.exists())
        val json = file.readText()
        val createSql = Regex("\"createSql\": \"((?:[^\"\\\\]|\\\\.)*)\"")
        // Each entity block starts at its tableName; its createSql lines use ${TABLE_NAME}.
        return json.split("\"tableName\": \"").drop(1).flatMap { block ->
            val table = block.substringBefore('"')
            createSql.findAll(block).map { m ->
                m.groupValues[1].replace("\\\"", "\"").replace("\${TABLE_NAME}", table)
            }.toList()
        }.toSet()
    }

    @Test
    fun migration3to4MatchesRoomSchema4() {
        val exported = exportedCreateSql(4)
        MIGRATION_3_4_SQL.forEach { sql ->
            assertTrue("Room schema 4 has no statement:\n$sql\nExported:\n${exported.joinToString("\n")}", sql in exported)
        }
    }

    @Test
    fun migration4to5MatchesRoomSchema5() {
        val exported = exportedCreateSql(5)
        val newTable = MIGRATION_4_5_SQL[1]
        assertTrue("Room schema 5 has no statement:\n$newTable\nExported:\n${exported.joinToString("\n")}", newTable in exported)
        // ALTER TABLE adds the column at the end with default 1; the exported table must say the same.
        assertTrue(
            "categories in schema 5 should end with `counted` INTEGER NOT NULL DEFAULT 1",
            exported.any { it.startsWith("CREATE TABLE IF NOT EXISTS `categories`") && it.contains("`counted` INTEGER NOT NULL DEFAULT 1") },
        )
    }

    @Test
    fun migration5to6MatchesRoomSchema6() {
        val exported = exportedCreateSql(6)
        MIGRATION_5_6_SQL.forEach { sql ->
            assertTrue("Room schema 6 has no statement:\n$sql\nExported:\n${exported.joinToString("\n")}", sql in exported)
        }
    }

    @Test
    fun migration6to7MatchesRoomSchema7() {
        val exported = exportedCreateSql(7)
        MIGRATION_6_7_SQL.forEach { sql ->
            assertTrue("Room schema 7 has no statement:\n$sql\nExported:\n${exported.joinToString("\n")}", sql in exported)
        }
    }

    @Test
    fun migration7to8MatchesRoomSchema8() {
        val exported = exportedCreateSql(8)
        val newTable = MIGRATION_7_8_SQL[0]
        assertTrue("Room schema 8 has no statement:\n$newTable\nExported:\n${exported.joinToString("\n")}", newTable in exported)
        // The added edit columns are nullable with no default, as ALTER TABLE adds them.
        val edits = exported.first { it.startsWith("CREATE TABLE IF NOT EXISTS `transaction_edits`") }
        listOf("`amountPaise` INTEGER,", "`merchant` TEXT,", "`timeMillis` INTEGER,", "`kind` TEXT,", "`editedKey` TEXT,", "`original` TEXT")
            .forEach { assertTrue("transaction_edits in schema 8 lacks $it: $edits", edits.contains(it)) }
    }

    @Test
    fun migration8to9MatchesRoomSchema9() {
        val exported = exportedCreateSql(9)
        MIGRATION_8_9_SQL.filter { it.startsWith("CREATE") }.forEach { sql ->
            assertTrue("Room schema 9 has no statement:\n$sql\nExported:\n${exported.joinToString("\n")}", sql in exported)
        }
        // The added columns are nullable with no default, as ALTER TABLE adds them, at the end of each table.
        fun table(name: String) = exported.first { it.startsWith("CREATE TABLE IF NOT EXISTS `$name`") }
        assertTrue(table("transactions"), table("transactions").contains("`regularityOwn` TEXT)"))
        assertTrue(table("categories"), table("categories").contains("`regularity` TEXT,"))
        assertTrue(table("transaction_edits"), table("transaction_edits").contains("`regularity` TEXT,"))
    }

    @Test
    fun migration9to10MatchesRoomSchema10() {
        val exported = exportedCreateSql(10)
        MIGRATION_9_10_SQL.filter { it.startsWith("CREATE") }.forEach { sql ->
            assertTrue("Room schema 10 has no statement:\n$sql\nExported:\n${exported.joinToString("\n")}", sql in exported)
        }
        val categories = exported.first { it.startsWith("CREATE TABLE IF NOT EXISTS `categories`") }
        assertTrue(categories, categories.contains("`colorIndex` INTEGER"))
    }
}
