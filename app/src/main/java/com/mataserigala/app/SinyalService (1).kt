package com.mataserigala.app

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlin.concurrent.thread

// 1 = BUY, -1 = SELL, 0 = tunggu. Hanya candle yang sudah tutup.
fun mentah(d: List<Candle>, i: Int): Int {
    val bbP = Atur.n("bbP")
    val rsiP = Atur.n("rsiP")
    if (i < maxOf(59, bbP, rsiP + 1) || d[i].buka) return 0
    fun pita(j: Int): Pair<Double, Double> {
        val x = (j - bbP + 1..j).map { d[it].c.toDouble() }
        val rata = x.average()
        val sd = Math.sqrt(x.sumOf { (it - rata) * (it - rata) } / x.size) * Atur.a("bbD")
        return Pair(rata - sd, rata + sd)
    }
    fun rsi(j: Int): Double {
        var naik = 0.0
        var turun = 0.0
        for (k in j - rsiP + 1..j) {
            val s = (d[k].c - d[k - 1].c).toDouble()
            if (s > 0) naik += s else turun -= s
        }
        return if (naik + turun == 0.0) 50.0 else 100 * naik / (naik + turun)
    }
    fun rata50(j: Int) = (j - 49..j).map { d[it].c.toDouble() }.average()
    val k = d[i]
    val s = d[i - 1]
    val gerak = (i - 13..i).map { (d[it].h - d[it].l).toDouble() }.average()
    val miring = rata50(i) - rata50(i - 10)
    val trenNaikKuat = Atur.on("tren") && miring > gerak
    val trenTurunKuat = Atur.on("tren") && miring < -gerak
    val ketat = Atur.on("ketat")
    val bawah = s.l <= pita(i - 1).first || k.l <= pita(i).first
    val atas = s.h >= pita(i - 1).second || k.h >= pita(i).second
    return when {
        bawah && !trenTurunKuat && rsi(i - 1) <= Atur.a("rsiB") && k.c > k.o && k.c > (if (ketat) s.h else s.c) -> 1
        atas && !trenNaikKuat && rsi(i - 1) >= Atur.a("rsiA") && k.c < k.o && k.c < (if (ketat) s.l else s.c) -> -1
        else -> 0
    }
}

fun arah(d: List<Candle>, i: Int): Int {
    val a = mentah(d, i)
    if (a == 0) return 0
    return if ((maxOf(0, i - 4) until i).any { mentah(d, it) == a }) 0 else a
}

class SinyalService : Service() {
    @Volatile private var jalan = false
    private var kunci: PowerManager.WakeLock? = null
    private val sudah = mutableMapOf<String, Long>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        Atur.siap(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("pantau", "Pemantauan", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("sinyal", "Sinyal BUY/SELL", NotificationManager.IMPORTANCE_HIGH))
        val stop = PendingIntent.getService(this, 1,
            Intent(this, SinyalService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        val tetap = Notification.Builder(this, "pantau")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("MATA SERIGALA sedang memantau")
            .setContentText("BTC dan XAUUSD, M1, M5, dan H1")
            .addAction(Notification.Action.Builder(null, "BERHENTI", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, tetap, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, tetap)

        if (!jalan) {
            jalan = true
            kunci = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mataserigala:pantau")
            kunci?.acquire()
            kirim(2, "Notifikasi aktif 🐺", "Sinyal baru akan muncul di sini")
            thread {
                while (jalan) {
                    for (s in listOf("BTCUSD", "XAUUSD")) for (t in listOf("1m", "5m", "1h")) {
                        runCatching { cek(s, t) }
                    }
                    Thread.sleep(10000)
                }
            }
        }
        return START_STICKY
    }

    private fun cek(s: String, t: String) {
        val c = URL("https://biquote.io/api/$s/ohlc?interval=$t&limit=100").openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        val bars = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("bars")
        val d = (0 until bars.length()).map {
            val b = bars.getJSONObject(it)
            Candle(Instant.parse(b.getString("openTime")).epochSecond,
                b.getDouble("open").toFloat(), b.getDouble("high").toFloat(),
                b.getDouble("low").toFloat(), b.getDouble("close").toFloat(),
                b.optBoolean("isOpen"))
        }.sortedBy { it.time }
        val i = d.indexOfLast { !it.buka }
        if (i < 0) return
        val a = arah(d, i)
        val durasi = if (t == "1m") 60 else if (t == "5m") 300 else 3600
        val umur = Instant.now().epochSecond - (d[i].time + durasi)
        if (a == 0 || umur > 90 || sudah["$s$t"] == d[i].time) return
        sudah["$s$t"] = d[i].time
        val nama = if (a == 1) "🟢 BUY" else "🔴 SELL"
        val tf = if (t == "1m") "M1" else if (t == "5m") "M5" else "H1"
        kirim("$s$t".hashCode(), "$nama  $s $tf", "Harga ${angka(d[i].c)} (candle sudah tutup)")
    }

    private fun kirim(id: Int, judul: String, isi: String) {
        val buka = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        getSystemService(NotificationManager::class.java).notify(id,
            Notification.Builder(this, "sinyal")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(judul)
                .setContentText(isi)
                .setContentIntent(buka)
                .setAutoCancel(true)
                .build())
    }

    override fun onDestroy() {
        jalan = false
        kunci?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }
}
