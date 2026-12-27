package br.com.investlog.server

import java.sql.Connection
import java.sql.ResultSet
import javax.sql.DataSource

object DatabaseBaseline {

    private var snapshot: Snapshot? = null

    fun restore(dataSource: DataSource) {
        inTransaction(dataSource) { connection ->
            connection.execute("SET LOCAL lock_timeout = '30s'")
            val captured = snapshot
            if (captured == null) {
                snapshot = connection.capture()
            } else {
                connection.execute("SET LOCAL session_replication_role = replica")
                connection.restore(captured)
            }
        }
    }

    private fun Connection.capture(): Snapshot = Snapshot(
        rowsByTable = applicationTables().associateWith { table ->
            query("SELECT COALESCE(json_agg(captured), '[]')::text FROM $table captured") { it.getString(1) }.single()
        },
        sequences = applicationSequences().map { name ->
            query("SELECT last_value, is_called FROM $name") {
                SequencePosition(name, it.getLong(1), it.getBoolean(2))
            }.single()
        },
    )

    private fun Connection.restore(captured: Snapshot) {
        val tables = applicationTables()
        execute("TRUNCATE ${tables.joinToString()} RESTART IDENTITY CASCADE")
        tables.forEach { table -> captured.rowsByTable[table]?.let { rows -> insert(table, rows) } }
        captured.sequences.forEach { reposition(it) }
    }

    private fun Connection.insert(table: String, rows: String) {
        val columns = insertableColumnsOf(table)
        prepareStatement(
            "INSERT INTO $table ($columns) OVERRIDING SYSTEM VALUE " +
                "SELECT $columns FROM json_populate_recordset(NULL::$table, ?::json)"
        ).use { statement ->
            statement.setString(1, rows)
            statement.executeUpdate()
        }
    }

    private fun Connection.reposition(position: SequencePosition) {
        prepareStatement("SELECT setval(?::regclass, ?, ?)").use { statement ->
            statement.setString(1, position.name)
            statement.setLong(2, position.lastValue)
            statement.setBoolean(3, position.isCalled)
            statement.execute()
        }
    }

    private fun Connection.applicationTables(): List<String> = query(
        """
        SELECT format('%I.%I', namespace.nspname, relation.relname)
        FROM pg_class relation
        JOIN pg_namespace namespace ON namespace.oid = relation.relnamespace
        WHERE relation.relkind IN ('r', 'p')
          AND NOT relation.relispartition
          AND namespace.nspname NOT LIKE 'pg\_%'
          AND namespace.nspname <> 'information_schema'
          AND relation.relname NOT IN ('database_changelog', 'database_changelog_lock')
        ORDER BY 1
        """
    ) { it.getString(1) }

    private fun Connection.applicationSequences(): List<String> = query(
        "SELECT format('%I.%I', schemaname, sequencename) FROM pg_sequences ORDER BY 1"
    ) { it.getString(1) }

    private fun Connection.insertableColumnsOf(table: String): String = query(
        """
        SELECT quote_ident(attname)
        FROM pg_attribute
        WHERE attrelid = '$table'::regclass
          AND attnum > 0
          AND NOT attisdropped
          AND attgenerated = ''
        ORDER BY attnum
        """
    ) { it.getString(1) }.joinToString()

    private fun Connection.execute(sql: String) {
        createStatement().use { statement -> statement.execute(sql) }
    }

    private fun <T> Connection.query(sql: String, row: (ResultSet) -> T): List<T> =
        createStatement().use { statement ->
            statement.executeQuery(sql).use { resultSet ->
                buildList { while (resultSet.next()) add(row(resultSet)) }
            }
        }

    private fun inTransaction(dataSource: DataSource, block: (Connection) -> Unit) {
        dataSource.connection.use { connection ->
            connection.autoCommit = false
            try {
                block(connection)
                connection.commit()
            } catch (exception: Exception) {
                connection.rollback()
                throw exception
            } finally {
                connection.autoCommit = true
            }
        }
    }

    private data class Snapshot(val rowsByTable: Map<String, String>, val sequences: List<SequencePosition>)

    private data class SequencePosition(val name: String, val lastValue: Long, val isCalled: Boolean)
}
