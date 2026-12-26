package br.com.investlog.server.auth

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.auth.scheduler.ExpiredAuthDataScheduler
import br.com.investlog.server.jooq.system.tables.references.PASSWORD_RECOVERY_ATTEMPTS
import br.com.investlog.server.jooq.system.tables.references.TRUSTED_DEVICES
import br.com.investlog.server.jooq.system.tables.references.USERS
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Autowired
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class ExpiredAuthDataCleanupTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var expiredAuthDataScheduler: ExpiredAuthDataScheduler

    @Test
    fun `the daily job removes expired trusted devices and recovery attempts and keeps the live ones`() {
        val userId = dsl.select(USERS.ID).from(USERS).where(USERS.EMAIL.eq("admin@admin.com")).fetchSingle(USERS.ID)!!
        val expired = OffsetDateTime.now().minusMinutes(1)
        val live = OffsetDateTime.now().plusHours(1)
        trustDevice(userId, "expired-device", expired)
        trustDevice(userId, "live-device", live)
        requestRecovery(userId, "expired-attempt", expired)
        requestRecovery(userId, "live-attempt", live)

        expiredAuthDataScheduler.deleteExpired()

        assertEquals(
            listOf("live-device"),
            dsl.select(TRUSTED_DEVICES.TOKEN_HASH).from(TRUSTED_DEVICES).fetch { record -> record.value1() },
        )
        assertEquals(
            listOf("live-attempt"),
            dsl.select(PASSWORD_RECOVERY_ATTEMPTS.TOKEN_HASH).from(PASSWORD_RECOVERY_ATTEMPTS).fetch { record -> record.value1() },
        )
    }

    private fun trustDevice(userId: Long, tokenHash: String, expiresAt: OffsetDateTime) {
        dsl.insertInto(TRUSTED_DEVICES)
            .set(TRUSTED_DEVICES.USER_ID, userId)
            .set(TRUSTED_DEVICES.TOKEN_HASH, tokenHash)
            .set(TRUSTED_DEVICES.LABEL, "Test browser")
            .set(TRUSTED_DEVICES.EXPIRES_AT, expiresAt)
            .execute()
    }

    private fun requestRecovery(userId: Long, tokenHash: String, expiresAt: OffsetDateTime) {
        dsl.insertInto(PASSWORD_RECOVERY_ATTEMPTS)
            .set(PASSWORD_RECOVERY_ATTEMPTS.USER_ID, userId)
            .set(PASSWORD_RECOVERY_ATTEMPTS.TOKEN_HASH, tokenHash)
            .set(PASSWORD_RECOVERY_ATTEMPTS.CREATED_AT, expiresAt.minusHours(3))
            .set(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT, expiresAt)
            .execute()
    }
}
