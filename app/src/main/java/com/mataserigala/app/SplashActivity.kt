package com.mataserigala.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView

class SplashActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var sudah = false
    private val lanjut = Runnable { pindah() }

    private fun pindah() {
        if (sudah) return
        sudah = true
        handler.removeCallbacks(lanjut)
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val video = VideoView(this)
        val akar = FrameLayout(this)
        akar.setBackgroundColor(Color.BLACK)
        akar.addView(video, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        akar.setOnClickListener { pindah() }
        setContentView(akar)

        video.setVideoURI(Uri.parse("android.resource://$packageName/${R.raw.pembuka}"))
        video.setOnCompletionListener { pindah() }
        video.setOnErrorListener { _, _, _ -> pindah(); true }
        video.start()
        handler.postDelayed(lanjut, 10000)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(lanjut)
    }
}
