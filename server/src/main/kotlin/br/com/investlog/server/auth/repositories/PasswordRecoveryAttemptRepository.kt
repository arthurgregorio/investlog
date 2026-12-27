package br.com.investlog.server.auth.repositories

import br.com.investlog.server.jooq.system.tables.references.PASSWORD_RECOVERY_ATTEMPTS
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import java.time.OffsetDateTime

@Repository
class PasswordRecoveryAttemptRepository(private val dsl: DSLContext) {

    fun existsUsableCreatedAfter(userId: Long, createdAfter: OffsetDateTime, now: OffsetDateTime): Boolean =
        dsl.fetchExists(
            dsl.selectFrom(PASSWORD_RECOVERY_ATTEMPTS)
                .where(PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(userId))
                .and(PASSWORD_RECOVERY_ATTEMPTS.USED.isFalse)
                .and(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT.gt(now))
                .and(PASSWORD_RECOVERY_ATTEMPTS.CREATED_AT.gt(createdAfter))
        )

    fun create(userId: Long, tokenHash: String, createdAt: OffsetDateTime, expiresAt: OffsetDateTime) {
        dsl.insertInto(PASSWORD_RECOVERY_ATTEMPTS)
            .set(PASSWORD_RECOVERY_ATTEMPTS.USER_ID, userId)
            .set(PASSWORD_RECOVERY_ATTEMPTS.TOKEN_HASH, tokenHash)
            .set(PASSWORD_RECOVERY_ATTEMPTS.CREATED_AT, createdAt)
            .set(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT, expiresAt)
            .execute()
    }

    fun markAsUsed(userId: Long, tokenHash: String, now: OffsetDateTime): Boolean =
        dsl.update(PASSWORD_RECOVERY_ATTEMPTS)
            .set(PASSWORD_RECOVERY_ATTEMPTS.USED, true)
            .where(PASSWORD_RECOVERY_ATTEMPTS.TOKEN_HASH.eq(tokenHash))
            .and(PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(userId))
            .and(PASSWORD_RECOVERY_ATTEMPTS.USED.isFalse)
            .and(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT.gt(now))
            .execute() == 1

    fun cancelUnusedOf(userId: Long) {
        dsl.update(PASSWORD_RECOVERY_ATTEMPTS)
            .set(PASSWORD_RECOVERY_ATTEMPTS.USED, true)
            .where(PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(userId))
            .and(PASSWORD_RECOVERY_ATTEMPTS.USED.isFalse)
            .execute()
    }

    fun deleteExpiredBy(moment: OffsetDateTime): Int =
        dsl.deleteFrom(PASSWORD_RECOVERY_ATTEMPTS)
            .where(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT.le(moment))
            .execute()
}
