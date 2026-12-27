package br.com.investlog.server

import liquibase.Liquibase
import liquibase.database.DatabaseFactory
import liquibase.database.jvm.JdbcConnection
import liquibase.resource.ClassLoaderResourceAccessor
import javax.sql.DataSource

private const val MASTER_CHANGELOG = "db/changelog/db.changelog-master.xml"

fun DataSource.rollbackFrom(changelogFile: String) = withLiquibase { liquibase ->
    val changeSets = liquibase.databaseChangeLog.changeSets
    val first = changeSets.indexOfFirst { changeSet -> changeSet.filePath.endsWith(changelogFile) }
    check(first >= 0) { "No change set found in $changelogFile" }

    liquibase.rollback(changeSets.size - first, "")
}

fun DataSource.migrateChangelog() = withLiquibase { liquibase -> liquibase.update("") }

private fun DataSource.withLiquibase(action: (Liquibase) -> Unit) {
    connection.use { connection ->
        val database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(JdbcConnection(connection))
        database.databaseChangeLogTableName = "database_changelog"
        database.databaseChangeLogLockTableName = "database_changelog_lock"
        action(Liquibase(MASTER_CHANGELOG, ClassLoaderResourceAccessor(), database))
    }
}
