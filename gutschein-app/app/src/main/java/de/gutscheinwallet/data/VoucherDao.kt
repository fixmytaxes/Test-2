package de.gutscheinwallet.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VoucherDao {
    @Query("SELECT * FROM vouchers ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Voucher>>

    @Query("SELECT * FROM vouchers WHERE id = :id")
    fun observe(id: Long): Flow<Voucher?>

    @Query("SELECT * FROM vouchers WHERE id = :id")
    suspend fun get(id: Long): Voucher?

    @Query("SELECT * FROM vouchers")
    suspend fun getAll(): List<Voucher>

    @Query("SELECT * FROM vouchers WHERE status = 'ACTIVE'")
    suspend fun getActive(): List<Voucher>

    @Query("SELECT DISTINCT category FROM vouchers WHERE category != '' ORDER BY category")
    fun observeCategories(): Flow<List<String>>

    @Query("SELECT DISTINCT person FROM vouchers WHERE person != '' ORDER BY person")
    fun observePersons(): Flow<List<String>>

    @Insert
    suspend fun insert(voucher: Voucher): Long

    @Insert
    suspend fun insertAll(vouchers: List<Voucher>)

    @Update
    suspend fun update(voucher: Voucher)

    @Query("UPDATE vouchers SET notifiedDeadline = :deadline, notifiedLevel = :level WHERE id = :id")
    suspend fun markNotified(id: Long, deadline: Long, level: Int)

    @Delete
    suspend fun delete(voucher: Voucher)

    @Query("DELETE FROM vouchers")
    suspend fun deleteAll()
}
