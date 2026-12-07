@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.bukuhutang

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

class Pal(
    val bg: Color, val card: Color, val ink: Color, val mute: Color, val line: Color,
    val owe: Color, val owed: Color, val hero: Color, val ho: Color, val hw: Color, val dark: Boolean
)
val Terang = Pal(Color(0xFFF2F5F4), Color.White, Color(0xFF10231F), Color(0xFF66787A), Color(0xFFE2E9E7),
    Color(0xFFC0392B), Color(0xFF0B7A6E), Color(0xFF0E2A2B), Color(0xFFFFA395), Color(0xFF6EE7D3), false)
val Gelap = Pal(Color(0xFF0C1617), Color(0xFF15262A), Color(0xFFE8F0EE), Color(0xFF8FA5AA), Color(0xFF233438),
    Color(0xFFF08A7E), Color(0xFF4FD1C1), Color(0xFF1B3B3C), Color(0xFFFFA395), Color(0xFF6EE7D3), true)
val LocalPal = staticCompositionLocalOf { Terang }

fun rp(n: Long) = "Rp" + NumberFormat.getNumberInstance(Locale("id", "ID")).format(n)
fun today() = LocalDate.now().toString()
fun hue(s: String) = s.fold(0) { h, c -> (h * 31 + c.code) % 360 }
fun inisial(s: String): String {
    val p = s.trim().split(Regex("\\s+"))
    return ((p.firstOrNull()?.take(1) ?: "?") + (p.getOrNull(1)?.take(1) ?: "")).uppercase()
}
fun jenisLabel(j: String) = if (j == "OWE") "Saya berhutang" else "Berhutang ke saya"

// Mengembalikan teks label tempo dan tingkatnya: 0 biasa, 1 mendekati, 2 lewat
fun labelTempo(h: Ringkas): Pair<String, Int>? {
    if (h.jatuhTempo == null || h.sisa <= 0) return null
    val n = runCatching { ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(h.jatuhTempo)) }.getOrNull() ?: return null
    return when {
        n < 0 -> "Lewat ${-n} hari" to 2
        n == 0L -> "Tempo hari ini" to 1
        n <= 3 -> "Tempo $n hari lagi" to 1
        else -> "Tempo ${h.jatuhTempo}" to 0
    }
}

class VM(app: Application) : AndroidViewModel(app) {
    private val dao = AppDb.get(app).dao()
    val daftar = dao.semua().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun riwayat(id: Long) = dao.riwayat(id)

    fun cariAktif(nama: String, jenis: String) =
        daftar.value.firstOrNull { it.jenis == jenis && it.nama.equals(nama.trim(), true) && it.sisa > 0 }

    // Jika nama + jenis sudah punya catatan aktif, hutang ditambahkan ke catatan itu.
    fun catat(nama: String, jenis: String, jumlah: Long, tempo: String?, cat: String) = viewModelScope.launch {
        val id = cariAktif(nama, jenis)?.id
            ?: dao.tambahHutang(Hutang(nama = nama.trim(), jenis = jenis, jatuhTempo = tempo, catatan = cat, dibuat = today()))
        dao.tambahTransaksi(Transaksi(hutangId = id, tipe = "TAMBAH", jumlah = jumlah, tanggal = today(), catatan = cat))
    }
    fun transaksi(id: Long, tipe: String, jumlah: Long) = viewModelScope.launch {
        dao.tambahTransaksi(Transaksi(hutangId = id, tipe = tipe, jumlah = jumlah, tanggal = today()))
    }
    fun hapus(id: Long) = viewModelScope.launch { dao.hapus(id) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val gelap = isSystemInDarkTheme()
            val p = if (gelap) Gelap else Terang
            CompositionLocalProvider(LocalPal provides p) {
                MaterialTheme(colorScheme = if (gelap)
                    darkColorScheme(primary = p.ink, onPrimary = p.bg, surface = p.card, background = p.bg)
                else lightColorScheme(primary = p.hero, onPrimary = Color.White, surface = p.card, background = p.bg)) {
                    Surface(Modifier.fillMaxSize(), color = p.bg) { App(viewModel()) }
                }
            }
        }
    }
}

@Composable
fun App(vm: VM) {
    val p = LocalPal.current
    val list by vm.daftar.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("Semua") }
    var tambah by remember { mutableStateOf(false) }
    var terpilih by remember { mutableStateOf<Long?>(null) }
    val aktif = list.filter { it.sisa > 0 }
    val hutangSaya = aktif.filter { it.jenis == "OWE" }.sumOf { it.sisa }
    val piutang = aktif.filter { it.jenis == "OWED" }.sumOf { it.sisa }
    val net = piutang - hutangSaya
    val hitung = mapOf("Semua" to aktif.size, "Hutang saya" to aktif.count { it.jenis == "OWE" },
        "Piutang" to aktif.count { it.jenis == "OWED" }, "Lunas" to list.count { it.sisa <= 0 })
    val rows = when (filter) {
        "Lunas" -> list.filter { it.sisa <= 0 }
        "Hutang saya" -> aktif.filter { it.jenis == "OWE" }
        "Piutang" -> aktif.filter { it.jenis == "OWED" }
        else -> aktif
    }.sortedBy { it.jatuhTempo ?: "9999" }

    Scaffold(containerColor = p.bg, floatingActionButton = {
        ExtendedFloatingActionButton(onClick = { tambah = true }, containerColor = p.hero, contentColor = Color.White) {
            Text("+  Catat hutang", fontWeight = FontWeight.ExtraBold)
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).statusBarsPadding(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("Buku Hutang", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = p.ink) }
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.hero).padding(18.dp, 20.dp, 18.dp, 16.dp)) {
                    Text("Selisih bersih", fontSize = 13.sp, color = Color.White.copy(alpha = .7f))
                    Text((if (net > 0) "+" else if (net < 0) "−" else "") + rp(kotlin.math.abs(net)),
                        fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text(if (hutangSaya + piutang == 0L) "Belum ada hutang aktif"
                        else if (net >= 0) "Piutang Anda lebih besar dari hutang" else "Hutang Anda lebih besar dari piutang",
                        fontSize = 12.5.sp, color = Color.White.copy(alpha = .7f))
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Kotak("Saya berhutang", hutangSaya, p.ho, Modifier.weight(1f))
                        Kotak("Berhutang ke saya", piutang, p.hw, Modifier.weight(1f))
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.line).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    hitung.forEach { (nama, n) ->
                        val on = filter == nama
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (on) p.card else Color.Transparent)
                            .clickable { filter = nama }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text("$nama $n", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                color = if (on) p.ink else p.mute)
                        }
                    }
                }
            }
            if (rows.isEmpty()) item {
                Text(if (filter == "Lunas") "Belum ada catatan yang lunas." else "Belum ada catatan.\nKetuk Catat hutang untuk memulai.",
                    color = p.mute, modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            items(rows, key = { it.id }) { Baris(it) { terpilih = it.id } }
        }
    }
    if (tambah) FormTambah(vm) { tambah = false }
    terpilih?.let { id -> list.firstOrNull { it.id == id }?.let { Rincian(vm, it) { terpilih = null } } }
}

@Composable
fun Kotak(judul: String, nilai: Long, warna: Color, m: Modifier) =
    Column(m.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .09f)).padding(12.dp, 10.dp)) {
        Text(judul, fontSize = 12.sp, color = Color.White.copy(alpha = .75f))
        Text(rp(nilai), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = warna)
    }

@Composable
fun Avatar(nama: String) {
    val p = LocalPal.current
    val h = hue(nama).toFloat()
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
        .background(Color.hsl(h, .42f, if (p.dark) .24f else .90f)), contentAlignment = Alignment.Center) {
        Text(inisial(nama), fontWeight = FontWeight.ExtraBold, color = Color.hsl(h, .55f, if (p.dark) .82f else .26f))
    }
}

@Composable
fun ChipTempo(h: Ringkas) {
    val p = LocalPal.current
    val (teks, level) = labelTempo(h) ?: return
    val warna = when (level) { 2 -> p.owe; 1 -> Color(0xFFB45309); else -> p.mute }
    Text(teks, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = warna,
        modifier = Modifier.clip(RoundedCornerShape(99.dp))
            .background(if (level == 0) p.line else warna.copy(alpha = .16f)).padding(8.dp, 1.dp))
}

@Composable
fun Progres(h: Ringkas, warna: Color, tinggi: Int) {
    val p = LocalPal.current
    Box(Modifier.fillMaxWidth().height(tinggi.dp).clip(RoundedCornerShape(9.dp)).background(p.line)) {
        Box(Modifier.fillMaxWidth(if (h.total == 0L) 0f else (h.dibayar.toFloat() / h.total).coerceIn(0f, 1f))
            .fillMaxHeight().background(warna))
    }
}

@Composable
fun Baris(h: Ringkas, klik: () -> Unit) {
    val p = LocalPal.current
    val warna = if (h.jenis == "OWE") p.owe else p.owed
    Column(Modifier.fillMaxWidth().alpha(if (h.sisa <= 0) .6f else 1f).clip(RoundedCornerShape(18.dp))
        .background(p.card).border(1.dp, p.line, RoundedCornerShape(18.dp)).clickable(onClick = klik).padding(14.dp, 13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(h.nama)
            Column(Modifier.weight(1f)) {
                Text(h.nama, fontWeight = FontWeight.Bold, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(jenisLabel(h.jenis), fontSize = 12.5.sp, color = p.mute)
                    ChipTempo(h)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(rp(maxOf(0L, h.sisa)), fontWeight = FontWeight.ExtraBold, color = warna)
                Text("dari ${rp(h.total)}", fontSize = 12.sp, color = p.mute)
            }
        }
        Progres(h, warna, 5)
    }
}

@Composable
fun Uang(nilai: String, label: String, m: Modifier = Modifier.fillMaxWidth(), ubah: (String) -> Unit) = OutlinedTextField(
    value = nilai, onValueChange = { ubah(it.filter(Char::isDigit)) }, label = { Text(label) }, prefix = { Text("Rp") },
    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = m)

@Composable
fun FormTambah(vm: VM, tutup: () -> Unit) {
    val p = LocalPal.current
    var nama by remember { mutableStateOf("") }
    var jenis by remember { mutableStateOf("OWE") }
    var jumlah by remember { mutableStateOf("") }
    var tempo by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("") }
    val ada = if (nama.isBlank()) null else vm.cariAktif(nama, jenis)
    ModalBottomSheet(onDismissRequest = tutup, sheetState = rememberModalBottomSheetState(true), containerColor = p.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Catat hutang", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = p.ink)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(p.line).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("OWE", "OWED").forEach {
                    val on = jenis == it
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) p.card else Color.Transparent)
                        .clickable { jenis = it }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(jenisLabel(it), fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = if (on) p.ink else p.mute)
                    }
                }
            }
            OutlinedTextField(nama, { nama = it }, label = { Text("Nama orang") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (ada != null) Text("Sudah ada catatan dengan sisa ${rp(ada.sisa)}. Hutang baru akan ditambahkan ke catatan itu.",
                fontSize = 12.5.sp, color = p.mute)
            Uang(jumlah, "Jumlah") { jumlah = it }
            OutlinedTextField(tempo, { tempo = it }, label = { Text("Jatuh tempo (YYYY-MM-DD, opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(cat, { cat = it }, label = { Text("Catatan (opsional)") }, modifier = Modifier.fillMaxWidth())
            Button(enabled = nama.isNotBlank() && (jumlah.toLongOrNull() ?: 0) > 0, modifier = Modifier.fillMaxWidth(),
                onClick = { vm.catat(nama, jenis, jumlah.toLong(), tempo.ifBlank { null }, cat); tutup() }) { Text("Simpan") }
        }
    }
}

@Composable
fun Rincian(vm: VM, h: Ringkas, tutup: () -> Unit) {
    val p = LocalPal.current
    val warna = if (h.jenis == "OWE") p.owe else p.owed
    val riwayat by remember(h.id) { vm.riwayat(h.id) }.collectAsStateWithLifecycle(emptyList())
    var tambah by remember { mutableStateOf("") }
    var bayar by remember { mutableStateOf("") }
    var hapus by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = tutup, sheetState = rememberModalBottomSheetState(true), containerColor = p.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp, 0.dp, 18.dp, 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(h.nama)
                Column {
                    Text(h.nama, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = p.ink)
                    Text("${jenisLabel(h.jenis)} · dicatat ${riwayat.firstOrNull()?.tanggal ?: ""}", fontSize = 12.5.sp, color = p.mute)
                }
            }
            if (h.catatan.isNotBlank()) Text(h.catatan, fontSize = 13.sp, color = p.mute)
            Text(if (h.sisa <= 0) "Lunas" else "Sisa", fontSize = 13.sp, color = p.mute)
            Text(rp(maxOf(0L, h.sisa)), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = warna)
            Progres(h, warna, 8)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Terbayar ${rp(h.dibayar)} dari ${rp(h.total)}", fontSize = 12.5.sp, color = p.mute)
                ChipTempo(h)
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Uang(tambah, "Tambah hutang baru", Modifier.weight(1f)) { tambah = it }
                Button(enabled = (tambah.toLongOrNull() ?: 0) > 0,
                    onClick = { vm.transaksi(h.id, "TAMBAH", tambah.toLong()); tambah = "" }) { Text("Tambah") }
            }
            if (h.sisa > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Uang(bayar, "Catat pembayaran", Modifier.weight(1f)) { bayar = it }
                    Button(enabled = (bayar.toLongOrNull() ?: 0) > 0,
                        onClick = { vm.transaksi(h.id, "BAYAR", minOf(bayar.toLong(), h.sisa)); bayar = "" }) { Text("Bayar") }
                }
                OutlinedButton(onClick = { vm.transaksi(h.id, "BAYAR", h.sisa) }, modifier = Modifier.fillMaxWidth()) { Text("Tandai lunas") }
            }
            Text("Riwayat", fontWeight = FontWeight.Bold, color = p.mute, fontSize = 13.sp)
            var awal = true
            riwayat.forEach {
                val tambahan = it.tipe == "TAMBAH"
                val label = if (!tambahan) "Pembayaran" else if (awal) "Hutang awal" else "Tambah hutang"
                if (tambahan) awal = false
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(label, fontSize = 13.5.sp, color = p.ink)
                        Text(it.tanggal, fontSize = 12.sp, color = p.mute)
                    }
                    Text((if (tambahan) "+" else "−") + rp(it.jumlah), fontWeight = FontWeight.Bold,
                        color = if (tambahan) p.ink else p.owed)
                }
                HorizontalDivider(color = p.line)
            }
            if (hapus) Button(onClick = { vm.hapus(h.id); tutup() }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = p.owe, contentColor = Color.White)) { Text("Ya, hapus catatan ini") }
            else TextButton(onClick = { hapus = true }) { Text("Hapus", color = p.owe) }
        }
    }
}
