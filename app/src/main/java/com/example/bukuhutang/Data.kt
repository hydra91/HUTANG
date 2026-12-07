package com.example.bukuhutang

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "hutang")
data class Hutang(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nama: String, val jenis: String, // "OWE" = saya berhutang, "OWED" = berhutang ke saya
    val jatuhTempo: String?, val catatan: String, val dibuat: String
)

@Entity(tableName = "transaksi", indices = [Index("hutangId")])
data class Transaksi(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hutangId: Long, val tipe: String, // "TAMBAH" atau "BAYAR"
    val jumlah: Long, val tanggal: String, val catatan: String = ""
)

data class Ringkas(
    val id: Long, val nama: String, val jenis: String, val jatuhTempo: String?,
    val catatan: String, val total: Long, val dibayar: Long
) { val sisa: Long get() = total - dibayar }

@Dao
abstract class HutangDao {
    @Insert abstract suspend fun tambahHutang(h: Hutang): Long
    @Insert abstract suspend fun tambahTransaksi(t: Transaksi)

    @Query("""SELECT h.id, h.nama, h.jenis, h.jatuhTempo, h.catatan,
        COALESCE(SUM(CASE WHEN t.tipe='TAMBAH' THEN t.jumlah END),0) AS total,
        COALESCE(SUM(CASE WHEN t.tipe='BAYAR' THEN t.jumlah END),0) AS dibayar
        FROM hutang h LEFT JOIN transaksi t ON t.hutangId = h.id GROUP BY h.id""")
    abstract fun semua(): Flow<List<Ringkas>>

    @Query("SELECT * FROM transaksi WHERE hutangId = :id ORDER BY id")
    abstract fun riwayat(id: Long): Flow<List<Transaksi>>

    @Query("DELETE FROM transaksi WHERE hutangId = :id") abstract suspend fun hapusTransaksi(id: Long)
    @Query("DELETE FROM hutang WHERE id = :id") abstract suspend fun hapusHutang(id: Long)

    @Transaction
    open suspend fun hapus(id: Long) { hapusTransaksi(id); hapusHutang(id) }
}

@Database(entities = [Hutang::class, Transaksi::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): HutangDao
    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "buku-hutang.db")
                .build().also { inst = it }
        }
    }
}
