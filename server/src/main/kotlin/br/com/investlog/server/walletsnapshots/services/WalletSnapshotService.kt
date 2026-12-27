package br.com.investlog.server.walletsnapshots.services

import br.com.investlog.server.walletsnapshots.repositories.WalletSnapshotRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDate

private val logger = KotlinLogging.logger {}

@Service
@Transactional(readOnly = true)
class WalletSnapshotService(private val walletSnapshotRepository: WalletSnapshotRepository) {

    @Transactional
    fun captureSnapshots(snapshotDate: LocalDate) {
        val walletCount = walletSnapshotRepository.upsertWalletSnapshots(snapshotDate)
        val holdingCount = walletSnapshotRepository.upsertHoldingSnapshots(snapshotDate)

        logger.info { "Wallet snapshot capture completed: date=$snapshotDate wallets=$walletCount holdings=$holdingCount" }
    }

    @Transactional
    fun deleteSnapshotsBefore(cutoff: LocalDate) {
        val holdingSnapshotCount = walletSnapshotRepository.deleteHoldingSnapshotsBefore(cutoff)
        val walletSnapshotCount = walletSnapshotRepository.deleteWalletSnapshotsBeforeExceptMonthLatest(cutoff)

        logger.info {
            "Snapshot retention completed: cutoff=$cutoff walletSnapshots=$walletSnapshotCount holdingSnapshots=$holdingSnapshotCount"
        }
    }
}
