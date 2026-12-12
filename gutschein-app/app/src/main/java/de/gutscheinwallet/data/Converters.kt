package de.gutscheinwallet.data

import androidx.room.TypeConverter
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun dateToEpochDay(date: LocalDate?): Long? = date?.toEpochDay()

    @TypeConverter
    fun epochDayToDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun directionToString(value: VoucherDirection): String = value.name

    @TypeConverter
    fun stringToDirection(value: String): VoucherDirection = VoucherDirection.valueOf(value)

    @TypeConverter
    fun typeToString(value: VoucherType): String = value.name

    @TypeConverter
    fun stringToType(value: String): VoucherType = VoucherType.valueOf(value)

    @TypeConverter
    fun statusToString(value: VoucherStatus): String = value.name

    @TypeConverter
    fun stringToStatus(value: String): VoucherStatus = VoucherStatus.valueOf(value)

    @TypeConverter
    fun formatToString(value: CodeFormat?): String? = value?.name

    @TypeConverter
    fun stringToFormat(value: String?): CodeFormat? =
        value?.let { name -> CodeFormat.entries.firstOrNull { it.name == name } }
}
