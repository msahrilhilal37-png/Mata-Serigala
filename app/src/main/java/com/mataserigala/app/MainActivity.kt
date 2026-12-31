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

val AKSEN = Color.rgb(225, 29, 46)
val AKSEN_GELAP = Color.rgb(100, 8, 20)
val NAIK = Color.rgb(38, 194, 129)
val TURUN = Color.rgb(255, 70, 85)
val PANEL = Color.rgb(18, 10, 12)
val REDUP = Color.rgb(155, 135, 138)

fun angka(v: Float): String = String.format(Locale.US, "%,.2f", v)

class Grafik(context: Context) : View(context) {
    var data: List<Candle> = emptyList()
        set(value) { field = value; invalidate() }
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        if (data.isEmpty()) return
        val atas = data.maxOf { it.h }
        val bawah = data.minOf { it.l }
        val rentang = (atas - bawah).coerceAtLeast(0.01f)
        val pad = 30f
        fun y(v: Float) = pad + (atas - v) / rentang * (height - 2 * pad)
        val lebar = (width - 16f) / data.size

        cat.color = Color.rgb(48, 22, 26)
        cat.strokeWidth = 1f
        for (i in 1..4) canvas.drawLine(0f, height * i / 5f, width.toFloat(), height * i / 5f, cat)

        data.forEachIndexed { i, k ->
            val x = 8f + lebar * i + lebar / 2
            cat.color = if (k.c >= k.o) NAIK else TURUN
            cat.strokeWidth = 3f
            canvas.drawLine(x, y(k.h), x, y(k.l), cat)
            val a = y(maxOf(k.o, k.c))
            val b = y(minOf(k.o, k.c))
            canvas.drawRect(x - lebar * 0.34f, a, x + lebar * 0.34f, maxOf(b, a + 2f), cat)
        }

        val akhir = y(data.last().c)
        cat.color = Color.WHITE
        cat.strokeWidth = 2f
        var x = 0f
        while (x < width) {
            canvas.drawLine(x, akhir, x + 10f, akhir, cat)
            x += 20f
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
    private lateinit var info: TextView
    private lateinit var status: TextView
    private lateinit var grafik: Grafik
    private val tombol = mutableMapOf<String, TextView>()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun kotak(atas: Int, bawah: Int, garis: Int = AKSEN_GELAP) =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(atas, bawah)).apply {
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), garis)
        }

    private fun teks(isi: String, ukuran: Float, warna: Int, tebal: Boolean = false) =
        TextView(this).apply {
            text = isi
            textSize = ukuran
            setTextColor(warna)
            gravity = Gravity.CENTER
            if (tebal) typeface = Typeface.DEFAULT_BOLD
        }

    private fun jarak() = LinearLayout.LayoutParams(-1, -2).apply {
        setMargins(dp(4), dp(5), dp(4), dp(5))
    }

    private fun baris(vararg pilihan: Pair<String, String>) = LinearLayout(this).apply {
        for ((kode, label) in pilihan) {
            val t = teks(label, 15f, REDUP, true)
            t.setPadding(0, dp(12), 0, dp(12))
            t.setOnClickListener {
                if (kode.endsWith("m")) tf = kode else simbol = kode
                harga.text = "..."
                ubah.text = ""
                info.text = ""
                grafik.data = emptyList()
                warnaiTombol()
                mulai()
            }
            tombol[kode] = t
            addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply {
                setMargins(dp(4), dp(4), dp(4), dp(4))
            })
        }
    }

    private fun warnaiTombol() {
        for ((kode, t) in tombol) {
            val aktif = kode == simbol || kode == tf
            t.background = if (aktif) kotak(AKSEN, AKSEN_GELAP, AKSEN) else kotak(PANEL, PANEL)
            t.setTextColor(if (aktif) Color.WHITE else REDUP)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val isi = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        val kepala = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(6))
        }
        val idLogo = resources.getIdentifier("logo", "drawable", packageName)
        if (idLogo != 0) {
            kepala.addView(ImageView(this).apply { setImageResource(idLogo) },
                LinearLayout.LayoutParams(dp(52), dp(52)))
        }
        kepala.addView(teks("MATA SERIGALA", 21f, AKSEN, true).apply {
            letterSpacing = 0.15f
            setPadding(dp(10), 0, 0, 0)
        })
        isi.addView(kepala)
        isi.addView(baris("BTCUSD" to "BTC", "XAUUSD" to "XAUUSD"))
        isi.addView(baris("1m" to "M1", "5m" to "M5"))

        val kartu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = kotak(Color.rgb(55, 6, 14), PANEL, AKSEN)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        harga = teks("...", 38f, Color.WHITE, true)
        ubah = teks("", 14f, REDUP)
        info = teks("", 12f, REDUP)
        kartu.addView(harga)
        kartu.addView(ubah)
        kartu.addView(info)
        isi.addView(kartu, jarak())

        grafik = Grafik(this)
        grafik.background = kotak(PANEL, Color.BLACK)
        isi.addView(grafik, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            setMargins(dp(4), dp(5), dp(4), dp(5))
        })

        isi.addView(teks("SINYAL: BELUM DIPASANG", 15f, Color.WHITE, true).apply {
            background = kotak(AKSEN_GELAP, PANEL, AKSEN)
            setPadding(0, dp(15), 0, dp(15))
        }, jarak())
        status = teks("Menghubungkan...", 12f, REDUP)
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
        harga.text = angka(akhir.c)
        ubah.text = String.format(Locale.US, "%+.2f pada candle ini", selisih)
        ubah.setTextColor(if (selisih >= 0) NAIK else TURUN)
        info.text = "Tertinggi ${angka(data.maxOf { it.h })}   •   Terendah ${angka(data.minOf { it.l })}"
        grafik.data = data
        val lama = Instant.now().epochSecond - akhir.time > 900
        status.text = if (lama) "⚠ Data lama / pasar sedang tutup" else "● Data berjalan"
    }
}
