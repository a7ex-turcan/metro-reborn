package io.github.a7exturcan.metroreborn.demoplayer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** One screen: what the pretend player is "playing", and three buttons. */
class PlayerActivity : Activity() {
    private lateinit var title: TextView
    private lateinit var toggle: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        startForegroundService(Intent(this, PlayerService::class.java))

        title = TextView(this).apply {
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val note = TextView(this).apply {
            text = "A pretend player for trying metro reborn. It makes no sound."
            textSize = 14f
            setTextColor(0xFFB5B5BA.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 48)
        }
        val previous = Button(this).apply { text = "previous"; setOnClickListener { send("previous") } }
        toggle = Button(this).apply { setOnClickListener { send("toggle") } }
        val next = Button(this).apply { text = "next"; setOnClickListener { send("next") } }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(previous)
            addView(toggle)
            addView(next)
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(0xFF0B0B0C.toInt())
                setPadding(48, 48, 48, 48)
                addView(title)
                addView(note)
                addView(buttons)
            },
        )
    }

    override fun onStart() {
        super.onStart()
        PlayerService.onChange = { runOnUiThread { show() } }
        show()
    }

    override fun onStop() {
        PlayerService.onChange = null
        super.onStop()
    }

    private fun send(action: String) {
        startForegroundService(Intent(this, PlayerService::class.java).setAction(action))
    }

    private fun show() {
        val s = PlayerService.current
        title.text = s?.let { "${it.track.title}\n${it.track.artist}" } ?: "starting"
        toggle.text = if (s?.isPlaying != false) "pause" else "play"
    }
}
