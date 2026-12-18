package com.inbakumar.finance.app.data

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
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
        assumeTrue("schema $version.json not committed yet", file.exists())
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
}
