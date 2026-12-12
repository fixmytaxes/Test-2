package de.gutscheinwallet.info

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import de.gutscheinwallet.GutscheinApp
import java.util.concurrent.TimeUnit

/**
 * Ergänzt Website und Unternehmensinfos im Hintergrund, sobald Internet verfügbar ist –
 * z. B. wenn der Händler ohne Vorschlag eingetippt oder offline erfasst wurde.
 */
class CompanyInfoWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_ID, 0L)
        val repository = (applicationContext as GutscheinApp).container.repository
        val voucher = repository.get(id) ?: return Result.success()
        if (voucher.infoLookedUp || voucher.issuer.isBlank()) return Result.success()
        val info = CompanyInfoLookup().lookup(
            name = voucher.issuer,
            city = CompanyInfoLookup.cityFromAddress(voucher.address),
            osmRef = voucher.osmRef,
        ) ?: return if (runAttemptCount < 5) Result.retry() else Result.success()
        repository.applyCompanyInfo(id, info)
        return Result.success()
    }

    companion object {
        private const val KEY_ID = "voucher_id"

        fun enqueue(context: Context, voucherId: Long) {
            val request = OneTimeWorkRequestBuilder<CompanyInfoWorker>()
                .setInputData(workDataOf(KEY_ID to voucherId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("company-info-$voucherId", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
