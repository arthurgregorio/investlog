package br.com.investlog.server

import liquibase.Liquibase
import liquibase.database.DatabaseFactory
import liquibase.database.jvm.JdbcConnection
import liquibase.resource.ClassLoaderResourceAccessor
import javax.sql.DataSource

fun DataSource.rollbackFrom(changelogFile: String) = withLiquibase { liquibase ->
    val changeSets = liquibase.databaseChangeLog.changeSets
    val firstChangeSet = changeSets.indexOfFirst { changeSet -> changeSet.filePath.endsWith(changelogFile) }
    check(firstChangeSet >= 0) { "No changeset found in $changelogFile" }
    liquibase.rollback(changeSets.size - firstChangeSet, "")
}

fun DataSource.migrate() = withLiquibase { liquibase -> liquibase.update("") }

private fun DataSource.withLiquibase(action: (Liquibase) -> Unit) {
    connection.use { connection ->
        val database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(JdbcConnection(connection))
        database.databaseChangeLogTableName = "database_changelog"
        database.databaseChangeLogLockTableName = "database_changelog_lock"
        action(Liquibase("db/changelog/db.changelog-master.xml", ClassLoaderResourceAccessor(), database))
    }
}
