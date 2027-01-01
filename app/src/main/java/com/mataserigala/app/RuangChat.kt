package com.mataserigala.app

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class RuangChat : Activity() {
    private class Lilin(val waktu: String, val h: Float, val l: Float, val c: Float, val buka: Boolean)

    private val merah = Color.rgb(200, 22, 45)
    private val kaca = Color.argb(28, 255, 255, 255)
    private val garis = Color.argb(45, 255, 255, 255)
    private var simbol = "BTCUSD"
    private var tf = "5m"
    private lateinit var sambutan: LinearLayout
    private lateinit var daftar: LinearLayout
    private lateinit var gulir: ScrollView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun kotak(warna: Int, sudut: Int = 20) = GradientDrawable().apply {
        setColor(warna)
        cornerRadius = dp(sudut).toFloat()
        setStroke(dp(1), garis)
    }

    private fun teks(isi: String, ukuran: Float = 15f) = TextView(this).apply {
        text = isi
        textSize = ukuran
        setTextColor(Color.WHITE)
        setPadding(dp(14), dp(11), dp(14), dp(11))
    }

    private fun jarak(w: Int, h: Int, atas: Int = 0) =
        LinearLayout.LayoutParams(w, h).apply { topMargin = dp(atas) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = (intent.getStringExtra("simbol") ?: simbol).uppercase(Locale.US)
        simbol = if (s == "BTC") "BTCUSD" else s
        val t = (intent.getStringExtra("tf") ?: tf).lowercase(Locale.US)
        tf = if (t.startsWith("m") || t.startsWith("h")) t.drop(1) + t.take(1) else t
        window.statusBarColor = Color.BLACK

        val akar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.BLACK, Color.rgb(18, 8, 11), Color.rgb(70, 5, 16))
            )
            fitsSystemWindows = true
            setPadding(dp(14), dp(8), dp(14), dp(10))
        }

        val atas = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        atas.addView(teks("‹", 24f).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(4))
            background = kotak(kaca)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        atas.addView(teks("Asisten $simbol $tf", 17f).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(40) })
        akar.addView(atas)

        sambutan = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val bola = teks("🐺", 54f).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = dp(90).toFloat()
                colors = intArrayOf(Color.rgb(255, 45, 70), Color.rgb(120, 6, 24), Color.TRANSPARENT)
            }
        }
        sambutan.addView(bola, jarak(dp(180), dp(180)))
        sambutan.addView(teks("Mau cek apa hari ini?", 22f), jarak(-2, -2, 8))
        akar.addView(sambutan, LinearLayout.LayoutParams(-1, 0, 1f))

        daftar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        gulir = ScrollView(this).apply {
            addView(daftar)
            visibility = View.GONE
        }
        akar.addView(gulir, LinearLayout.LayoutParams(-1, 0, 1f))

        val cepat = LinearLayout(this)
        for ((label, perintah) in listOf(
            "📊\nAnalisa lengkap" to "Analisa",
            "🧱\nSupport & resistance" to "Support",
            "📈\nTren & RSI" to "Tren"
        )) {
            cepat.addView(teks(label, 13f).apply {
                background = kotak(kaca)
                setOnClickListener { kirim(perintah) }
            }, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        akar.addView(cepat, jarak(-1, -2, 8))

        val bawah = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val kolom = EditText(this).apply {
            hint = "Ketik analisa, support, atau tren"
            textSize = 14f
            setSingleLine()
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            background = kotak(kaca, 26)
            setPadding(dp(18), dp(13), dp(18), dp(13))
        }
        bawah.addView(kolom, LinearLayout.LayoutParams(0, -2, 1f))
        bawah.addView(teks("➤", 18f).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)
            background = kotak(merah, 26)
            setOnClickListener {
                val isi = kolom.text.toString().trim()
                if (isi.isNotEmpty()) {
                    kolom.setText("")
                    kirim(isi)
                }
            }
        }, LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginStart = dp(8) })
        akar.addView(bawah, jarak(-1, -2, 10))
        setContentView(akar)
    }

    private fun balon(isi: String, saya: Boolean) {
        sambutan.visibility = View.GONE
        gulir.visibility = View.VISIBLE
        val b = teks(isi).apply {
            background = kotak(if (saya) merah else kaca)
            maxWidth = (resources.displayMetrics.widthPixels * 0.8f).toInt()
        }
        daftar.addView(b, jarak(-2, -2, 10).apply {
            gravity = if (saya) Gravity.END else Gravity.START
        })
        gulir.post { gulir.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun kirim(pesan: String) {
        balon(pesan, true)
        val p = pesan.lowercase()
        val semua = "analisa" in p || "analisis" in p
        val sr = semua || "support" in p || "resist" in p
        val tren = semua || "tren" in p || "rsi" in p
        if (!sr && !tren) {
            balon("Gua belum bisa jawab pertanyaan bebas. Coba: analisa, support, atau tren.", false)
            return
        }
        thread {
            val jawab = runCatching { hitung(sr, tren) }
                .getOrDefault("Gagal ambil data, coba lagi ya.")
            runOnUiThread { balon(jawab, false) }
        }
    }

    private fun ambil(): List<Lilin> {
        val c = URL("https://biquote.io/api/$simbol/ohlc?interval=$tf&limit=100")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        val bars = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("bars")
        return (0 until bars.length()).map {
            val b = bars.getJSONObject(it)
            Lilin(b.getString("openTime"), b.getDouble("high").toFloat(), b.getDouble("low").toFloat(),
                b.getDouble("close").toFloat(), b.optBoolean("isOpen"))
        }.sortedBy { it.waktu }
    }

    private fun rata(v: List<Float>, n: Int): Float {
        var e = v.first()
        for (x in v) e += (x - e) * 2f / (n + 1)
        return e
    }

    private fun angkaRapi(v: Float) = String.format(Locale.US, "%,.2f", v)

    private fun hitung(sr: Boolean, tren: Boolean): String {
        val d = ambil().filter { !it.buka }
        if (d.size < 22) return "Datanya belum cukup."
        val tutup = d.map { it.c }
        val hasil = StringBuilder("Harga tutup terakhir: ${angkaRapi(tutup.last())}")
        if (tren) {
            val cepat = rata(tutup, 9)
            val lambat = rata(tutup, 21)
            val arah = when {
                tutup.last() > cepat && cepat > lambat -> "NAIK"
                tutup.last() < cepat && cepat < lambat -> "TURUN"
                else -> "BELUM JELAS"
            }
            val selisih = tutup.takeLast(15).zipWithNext { a, b -> b - a }
            val total = selisih.map { Math.abs(it) }.sum()
            val rsi = if (total == 0f) 50f else 100f * selisih.filter { it > 0 }.sum() / total
            hasil.append("\nTren: $arah\nRSI: ${rsi.toInt()}")
        }
        if (sr) {
            val akhir = d.takeLast(40)
            hasil.append("\nResistance: ${angkaRapi(akhir.maxOf { it.h })}")
            hasil.append("\nSupport: ${angkaRapi(akhir.minOf { it.l })}")
        }
        hasil.append("\n\nHitungan otomatis, bisa salah. Selalu pakai SL.")
        return hasil.toString()
    }
}
