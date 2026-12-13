package de.gutscheinwallet.data

import de.gutscheinwallet.domain.statutoryLimitation
import de.gutscheinwallet.info.CompanyInfo
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class VoucherRepository(
    private val dao: VoucherDao,
    private val photos: PhotoStorage,
) {
    val vouchers: Flow<List<Voucher>> = dao.observeAll()
    val categories: Flow<List<String>> = dao.observeCategories()
    val persons: Flow<List<String>> = dao.observePersons()

    fun observe(id: Long): Flow<Voucher?> = dao.observe(id)

    suspend fun get(id: Long): Voucher? = dao.get(id)

    suspend fun getActive(): List<Voucher> = dao.getActive()

    suspend fun getAll(): List<Voucher> = dao.getAll()

    /** Speichert neu oder aktualisiert; berechnet die automatische Verjährung und räumt alte Fotos auf. */
    suspend fun save(voucher: Voucher): Long {
        val prepared = voucher.withComputedLimitation().copy(updatedAt = System.currentTimeMillis())
        return if (prepared.id == 0L) {
            dao.insert(prepared)
        } else {
            val old = dao.get(prepared.id)
            // Fristen geändert -> Erinnerungsstand zurücksetzen
            val reset = if (old != null && (old.expiryDate != prepared.expiryDate || old.limitationDate != prepared.limitationDate)) {
                prepared.copy(notifiedDeadline = null, notifiedLevel = null)
            } else prepared
            dao.update(reset)
            if (old != null) {
                listOf(old.photoFront, old.photoBack)
                    .filter { it != null && it != reset.photoFront && it != reset.photoBack }
                    .forEach { photos.delete(it) }
            }
            reset.id
        }
    }

    suspend fun markRedeemed(voucher: Voucher, date: LocalDate = LocalDate.now()) {
        dao.update(
            voucher.copy(
                status = VoucherStatus.REDEEMED,
                redeemedDate = date,
                remainingCents = if (voucher.valueCents != null) 0 else voucher.remainingCents,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun reactivate(voucher: Voucher) {
        dao.update(voucher.copy(status = VoucherStatus.ACTIVE, redeemedDate = null, updatedAt = System.currentTimeMillis()))
    }

    /** Teileinlösung: neuer Restwert; bei 0 gilt der Gutschein als eingelöst. */
    suspend fun updateRemaining(voucher: Voucher, remainingCents: Long) {
        if (remainingCents <= 0L) {
            markRedeemed(voucher.copy(remainingCents = 0))
        } else {
            dao.update(voucher.copy(remainingCents = remainingCents, updatedAt = System.currentTimeMillis()))
        }
    }

    /** Übernimmt recherchierte Infos – nur in Felder, die noch leer sind (Eingaben haben Vorrang). */
    suspend fun applyCompanyInfo(id: Long, info: CompanyInfo) {
        val v = dao.get(id) ?: return
        dao.update(v.withCompanyInfo(info))
    }

    suspend fun markNotified(id: Long, deadline: LocalDate, level: Int) =
        dao.markNotified(id, deadline.toEpochDay(), level)

    suspend fun delete(voucher: Voucher) {
        dao.delete(voucher)
        photos.delete(voucher.photoFront)
        photos.delete(voucher.photoBack)
    }

    suspend fun replaceAll(vouchers: List<Voucher>) {
        dao.deleteAll()
        dao.insertAll(vouchers)
    }
}

fun Voucher.withComputedLimitation(): Voucher {
    if (!limitationAuto) return this
    val base = issueDate ?: return copy(limitationDate = null)
    return copy(limitationDate = statutoryLimitation(base))
}

fun Voucher.withCompanyInfo(info: CompanyInfo): Voucher {
    val takesDescription = companyInfo.isBlank() && info.description.isNotBlank()
    val takesSource = takesDescription || infoSource.isBlank()
    return copy(
        category = category.ifBlank { info.category },
        website = website.ifBlank { info.website },
        phone = phone.ifBlank { info.phone },
        openingHours = openingHours.ifBlank { info.openingHours },
        companyInfo = companyInfo.ifBlank { info.description },
        infoSource = if (takesSource) info.source.ifBlank { infoSource } else infoSource,
        infoSourceUrl = if (takesSource) info.sourceUrl.ifBlank { infoSourceUrl } else infoSourceUrl,
        infoLookedUp = true,
    )
}

/** Braucht dieser Gutschein noch eine Online-Recherche? */
val Voucher.needsInfoLookup: Boolean
    get() = !infoLookedUp && issuer.isNotBlank() && type != VoucherType.PERSONAL &&
        (website.isBlank() || companyInfo.isBlank() || category.isBlank())
