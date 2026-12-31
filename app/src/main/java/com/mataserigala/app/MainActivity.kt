package com.mataserigala.app

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.Locale
import kotlin.concurrent.thread

data class Candle(val time: Long, val o: Float, val h: Float, val l: Float, val c: Float)

val EMAS = Color.rgb(212, 175, 55)
val HIJAU = Color.rgb(38, 194, 129)
val MERAH = Color.rgb(234, 67, 83)
val KARTU = Color.rgb(20, 20, 24)
val ABU = Color.rgb(140, 140, 150)

class Grafik(context: Context) : View(context) {
    var data: List<Candle> = emptyList()
        set(value) { field = value; invalidate() }
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        if (data.isEmpty()) return
        val atas = data.maxOf { it.h }
        val bawah = data.minOf { it.l }
        val rentang = (atas - bawah).coerceAtLeast(0.01f)
        val pad = 24f
        fun y(v: Float) = pad + (atas - v) / rentang * (height - 2 * pad)
        val lebar = width.toFloat() / data.size

        cat.color = Color.rgb(40, 40, 46)
        cat.strokeWidth = 1f
        for (i in 1..3) canvas.drawLine(0f, height * i / 4f, width.toFloat(), height * i / 4f, cat)

        data.forEachIndexed { i, k ->
            val x = lebar * i + lebar / 2
            cat.color = if (k.c >= k.o) HIJAU else MERAH
            cat.strokeWidth = 3f
            canvas.drawLine(x, y(k.h), x, y(k.l), cat)
            val a = y(maxOf(k.o, k.c))
            val b = y(minOf(k.o, k.c))
            canvas.drawRect(x - lebar * 0.35f, a, x + lebar * 0.35f, maxOf(b, a + 2f), cat)
        }
    }
}

class MainActivity : Activity() {
    private var simbol = "BTCUSD"
    private var tf = "1m"
    private var generasi = 0
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var harga: TextView
    private lateinit var ubah: TextView
    private lateinit var status: TextView
    private lateinit var grafik: Grafik
    private val tombol = mutableMapOf<String, TextView>()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun kotak(warna: Int) = GradientDrawable().apply {
        setColor(warna)
        cornerRadius = dp(14).toFloat()
    }

    private fun teks(isi: String, ukuran: Float, warna: Int) = TextView(this).apply {
        text = isi
        textSize = ukuran
        setTextColor(warna)
        gravity = Gravity.CENTER
    }

    private fun baris(vararg pilihan: Pair<String, String>) = LinearLayout(this).apply {
        for ((kode, label) in pilihan) {
            val t = teks(label, 15f, ABU)
            t.setPadding(0, dp(12), 0, dp(12))
            t.setOnClickListener {
                if (kode.endsWith("m")) tf = kode else simbol = kode
                harga.text = "..."
                ubah.text = ""
                grafik.data = emptyList()
                warnaiTombol()
                mulai()
            }
            tombol[kode] = t
            val p = LinearLayout.LayoutParams(0, -2, 1f)
            p.setMargins(dp(4), dp(4), dp(4), dp(4))
            addView(t, p)
        }
    }

    private fun warnaiTombol() {
        for ((kode, t) in tombol) {
            val aktif = kode == simbol || kode == tf
            t.background = kotak(if (aktif) EMAS else KARTU)
            t.setTextColor(if (aktif) Color.BLACK else ABU)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val isi = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        isi.addView(teks("🐺 MATA SERIGALA", 22f, EMAS).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(10))
        })
        isi.addView(baris("BTCUSD" to "BTC", "XAUUSD" to "XAUUSD"))
        isi.addView(baris("1m" to "M1", "5m" to "M5"))

        harga = teks("...", 38f, Color.WHITE)
        harga.typeface = Typeface.DEFAULT_BOLD
        ubah = teks("", 14f, ABU)
        isi.addView(harga)
        isi.addView(ubah)

        grafik = Grafik(this)
        grafik.background = kotak(KARTU)
        val pg = LinearLayout.LayoutParams(-1, 0, 1f)
        pg.setMargins(dp(4), dp(10), dp(4), dp(10))
        isi.addView(grafik, pg)

        isi.addView(teks("SINYAL: BELUM DIPASANG", 16f, Color.rgb(240, 200, 60)).apply {
            background = kotak(KARTU)
            setPadding(0, dp(16), 0, dp(16))
        })
        status = teks("Menghubungkan...", 12f, ABU)
        status.setPadding(0, dp(8), 0, 0)
        isi.addView(status)

        val akar = FrameLayout(this)
        akar.setBackgroundColor(Color.BLACK)
        akar.fitsSystemWindows = true
        akar.addView(isi)
        setContentView(akar)
        warnaiTombol()
    }

    override fun onResume() {
        super.onResume()
        mulai()
    }

    override fun onPause() {
        super.onPause()
        generasi++
        handler.removeCallbacksAndMessages(null)
    }

    private fun mulai() {
        generasi++
        handler.removeCallbacksAndMessages(null)
        muat(generasi)
    }

    private fun muat(g: Int) {
        val s = simbol
        val t = tf
        thread {
            val hasil = runCatching { ambil(s, t) }
            handler.post {
                if (g != generasi) return@post
                hasil.onSuccess { tampil(it) }
                    .onFailure { status.text = "Gagal ambil data, mencoba lagi..." }
                handler.postDelayed({ muat(g) }, 3000)
            }
        }
    }

    private fun ambil(s: String, t: String): List<Candle> {
        val url = URL("https://biquote.io/api/$s/ohlc?interval=$t&limit=40")
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        val json = c.inputStream.bufferedReader().use { it.readText() }
        val bars = JSONObject(json).getJSONArray("bars")
        return (0 until bars.length()).map {
            val b = bars.getJSONObject(it)
            Candle(
                Instant.parse(b.getString("openTime")).epochSecond,
                b.getDouble("open").toFloat(),
                b.getDouble("high").toFloat(),
                b.getDouble("low").toFloat(),
                b.getDouble("close").toFloat()
            )
        }.sortedBy { it.time }.takeLast(40)
    }

    private fun tampil(data: List<Candle>) {
        if (data.isEmpty()) {
            status.text = "Data kosong"
            return
        }
        val akhir = data.last()
        val selisih = akhir.c - akhir.o
        harga.text = String.format(Locale.US, "%,.2f", akhir.c)
        ubah.text = String.format(Locale.US, "%+.2f pada candle ini", selisih)
        ubah.setTextColor(if (selisih >= 0) HIJAU else MERAH)
        grafik.data = data
        val lama = Instant.now().epochSecond - akhir.time > 900
        status.text = if (lama) "⚠ Data lama / pasar sedang tutup" else "● Data berjalan"
    }
}
