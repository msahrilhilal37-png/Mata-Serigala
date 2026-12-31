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

data class Candle(val time: Long, val o: Float, val h: Float, val l: Float, val c: Float, val buka: Boolean = false)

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
    private var jumlah = 40f
    private var geser = 0f
    private var xAwal = 0f
    private val cubit = android.view.ScaleGestureDetector(context,
        object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: android.view.ScaleGestureDetector): Boolean {
                jumlah = (jumlah / d.scaleFactor).coerceIn(15f, 100f)
                invalidate()
                return true
            }
        })

    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        cubit.onTouchEvent(e)
        if (e.actionMasked == android.view.MotionEvent.ACTION_MOVE && e.pointerCount == 1 && !cubit.isInProgress) {
            val maks = maxOf(0f, data.size - jumlah)
            geser = (geser + (e.x - xAwal) / width * jumlah).coerceIn(0f, maks)
            invalidate()
        }
        xAwal = if (e.actionMasked == android.view.MotionEvent.ACTION_POINTER_UP)
            e.getX(if (e.actionIndex == 0) 1 else 0) else e.x
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (data.isEmpty()) return
        val n = jumlah.toInt().coerceAtMost(data.size)
        val mulai = data.size - n - geser.toInt().coerceIn(0, data.size - n)
        val lihat = data.subList(mulai, mulai + n)
        val atas = lihat.maxOf { it.h }
        val bawah = lihat.minOf { it.l }
        val rentang = (atas - bawah).coerceAtLeast(0.01f)
        val pad = 55f
        val panel = listOf("rsi", "macd").filter { Atur.on(it) }
        val tinggi = height * (1f - 0.22f * panel.size)
        fun y(v: Float) = pad + (atas - v) / rentang * (tinggi - 2 * pad)
        val lebar = (width - 16f) / lihat.size

        cat.color = Color.rgb(48, 22, 26)
        cat.strokeWidth = 1f
        for (i in 1..4) canvas.drawLine(0f, height * i / 5f, width.toFloat(), height * i / 5f, cat)

        lihat.forEachIndexed { i, k ->
            val x = 8f + lebar * i + lebar / 2
            cat.color = if (k.c >= k.o) NAIK else TURUN
            cat.strokeWidth = 3f
            canvas.drawLine(x, y(k.h), x, y(k.l), cat)
            val a = y(maxOf(k.o, k.c))
            val b = y(minOf(k.o, k.c))
            canvas.drawRect(x - lebar * 0.34f, a, x + lebar * 0.34f, maxOf(b, a + 2f), cat)
            val tanda = arah(data, mulai + i)
            if (tanda != 0) {
                cat.color = if (tanda == 1) NAIK else TURUN
                val ujung = if (tanda == 1) y(k.l) + 8f else y(k.h) - 8f
                val dasar = ujung + tanda * 26f
                canvas.drawPath(Path().apply {
                    moveTo(x, ujung); lineTo(x - 14f, dasar); lineTo(x + 14f, dasar); close()
                }, cat)
            }
        }

        val akhir = y(data.last().c)
        cat.color = Color.WHITE
        cat.strokeWidth = 2f
        var x = 0f
        while (x < width) {
            canvas.drawLine(x, akhir, x + 10f, akhir, cat)
            x += 20f
        }

        val tutup = data.map { it.c }
        fun garis(v: List<Float>, warna: Int, ke: (Float) -> Float) {
            cat.color = warna
            cat.strokeWidth = 3f
            for (i in 1 until n) {
                val a = v[mulai + i - 1]
                val b = v[mulai + i]
                if (!a.isNaN() && !b.isNaN())
                    canvas.drawLine(8f + lebar * (i - 0.5f), ke(a), 8f + lebar * (i + 0.5f), ke(b), cat)
            }
        }
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), tinggi)
        if (Atur.on("ema")) {
            garis(ema(tutup, Atur.n("ema1")), Color.YELLOW, ::y)
            garis(ema(tutup, Atur.n("ema2")), Color.CYAN, ::y)
        }
        if (Atur.on("sma")) garis(sma(tutup, Atur.n("smaP")), Color.WHITE, ::y)
        if (Atur.on("bb")) {
            val p = Atur.n("bbP")
            val tengah = sma(tutup, p)
            val sd = tutup.indices.map { i ->
                if (i < p - 1) Float.NaN else Math.sqrt((i - p + 1..i).sumOf {
                    val s = (tutup[it] - tengah[i]).toDouble(); s * s } / p).toFloat() * Atur.a("bbD")
            }
            garis(tutup.indices.map { tengah[it] + sd[it] }, Color.rgb(170, 100, 255), ::y)
            garis(tutup.indices.map { tengah[it] - sd[it] }, Color.rgb(170, 100, 255), ::y)
        }
        canvas.restore()

        panel.forEachIndexed { no, nama ->
            val atasP = tinggi + height * 0.22f * no
            val t = height * 0.22f - 8f
            cat.color = AKSEN_GELAP
            canvas.drawRect(0f, atasP, width.toFloat(), atasP + 2f, cat)
            if (nama == "rsi") {
                val p = Atur.n("rsiP")
                val rsi = tutup.indices.map { i ->
                    if (i < p) Float.NaN else {
                        var naik = 0f
                        var semua = 0f
                        for (k in i - p + 1..i) {
                            val s = tutup[k] - tutup[k - 1]
                            if (s > 0) naik += s
                            semua += Math.abs(s)
                        }
                        if (semua == 0f) 50f else 100 * naik / semua
                    }
                }
                fun ke(v: Float) = atasP + 4f + (100 - v) / 100 * t
                cat.color = REDUP
                for (b in listOf(Atur.a("rsiB"), Atur.a("rsiA")))
                    canvas.drawRect(0f, ke(b), width.toFloat(), ke(b) + 1f, cat)
                garis(rsi, Color.MAGENTA, ::ke)
            } else {
                val cepat = ema(tutup, Atur.n("m1"))
                val lambat = ema(tutup, Atur.n("m2"))
                val macd = tutup.indices.map { cepat[it] - lambat[it] }
                val sig = ema(macd, Atur.n("m3"))
                val maks = (mulai until mulai + n).maxOf {
                    maxOf(Math.abs(macd[it]), Math.abs(sig[it])) }.coerceAtLeast(0.001f)
                fun ke(v: Float) = atasP + 4f + t / 2 - v / maks * t / 2
                garis(macd, Color.CYAN, ::ke)
                garis(sig, Color.rgb(255, 150, 0), ::ke)
            }
            cat.color = Color.WHITE
            cat.textSize = 26f
            canvas.drawText(nama.uppercase(), 12f, atasP + 30f, cat)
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
    private lateinit var sinyal: TextView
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
                if (kode.endsWith("m") || kode.endsWith("h")) tf = kode else simbol = kode
                harga.text = "..."
                ubah.text = ""
                info.text = ""
                grafik.data = emptyList()
                sinyal.text = "SINYAL: menganalisis..."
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
        Atur.siap(this)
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
        isi.addView(baris("1m" to "M1", "5m" to "M5", "1h" to "H1"))
        isi.addView(teks("⚙  INDIKATOR", 14f, Color.WHITE, true).apply {
            background = kotak(PANEL, PANEL, AKSEN)
            setPadding(0, dp(9), 0, dp(9))
            setOnClickListener { Atur.dialog(this@MainActivity) { grafik.invalidate() } }
        }, jarak())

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

        sinyal = teks("SINYAL: menganalisis...", 15f, Color.WHITE, true).apply {
            background = kotak(AKSEN_GELAP, PANEL, AKSEN)
            setPadding(0, dp(15), 0, dp(15))
        }
        isi.addView(sinyal, jarak())
        status = teks("Menghubungkan...", 12f, REDUP)
        isi.addView(status)

        val akar = FrameLayout(this)
        akar.setBackgroundColor(Color.BLACK)
        akar.fitsSystemWindows = true
        akar.addView(isi)
        setContentView(akar)
        warnaiTombol()
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        } else pantau()
    }

    private fun pantau() {
        runCatching { startForegroundService(android.content.Intent(this, SinyalService::class.java)) }
    }

    override fun onRequestPermissionsResult(kode: Int, izin: Array<out String>, hasil: IntArray) {
        pantau()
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
        val url = URL("https://biquote.io/api/$s/ohlc?interval=$t&limit=100")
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
                b.getDouble("close").toFloat(),
                b.optBoolean("isOpen")
            )
        }.sortedBy { it.time }.takeLast(100)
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
        info.text = "Tertinggi ${angka(data.takeLast(40).maxOf { it.h })}   •   Terendah ${angka(data.takeLast(40).minOf { it.l })}"
        grafik.data = data
        val tutup = data.indexOfLast { !it.buka }
        val i = (tutup downTo maxOf(0, tutup - 39)).firstOrNull { arah(data, it) != 0 }
        sinyal.text = if (i == null) "🟡 TUNGGU" else {
            val nama = if (arah(data, i) == 1) "BUY" else "SELL"
            if (i == tutup) "SINYAL $nama (baru terkonfirmasi)"
            else "🟡 TUNGGU  •  terakhir $nama, ${tutup - i} candle lalu"
        }
        val lama = Instant.now().epochSecond - akhir.time > (if (tf == "1h") 4500 else 900)
        status.text = if (lama) "⚠ Data lama / pasar sedang tutup" else "● Data berjalan"
    }
}
