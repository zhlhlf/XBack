package r2ixzp.toolkit.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import r2ixzp.toolkit.*

class SplashActivity : AppCompatActivity() {

    private lateinit var tv: TextView
    private lateinit var bar: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (40 * resources.displayMetrics.density).toInt()
        tv = TextView(this).apply {
            text = getString(R.string.loading)
            textSize = 16f
            setPadding(pad, pad, pad, pad / 2)
        }
        bar = ProgressBar(this).apply { isIndeterminate = true }
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            addView(bar)
            addView(tv)
        }
        setContentView(layout)

        if (!Prefs.introShown) {
            AlertDialog.Builder(this)
                .setTitle(R.string.AppName)
                .setMessage(getString(R.string.app_description))
                .setCancelable(false)
                .setPositiveButton(R.string.ok) { _, _ ->
                    Prefs.introShown = true
                    startInit()
                }
                .setNegativeButton(R.string.cancel) { _, _ -> finish() }
                .show()
        } else {
            startInit()
        }
    }

    private fun startInit() {
        Thread {
            val rootOk = Root.ensure()
            if (!rootOk) {
                runOnUiThread { fail(getString(R.string.no_root_permission)) }
                return@Thread
            }
            var envOk = Env.isReady(this)
            if (!envOk) {
                runOnUiThread { tv.text = "初始化环境…" }
                envOk = Env.install(this)
            }
            if (!envOk) {
                runOnUiThread { fail("环境错误：二进制部署失败，请查看日志") }
                return@Thread
            }
            runOnUiThread {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }.start()
    }

    private fun fail(msg: String) {
        bar.visibility = View.GONE
        tv.text = msg
        AlertDialog.Builder(this)
            .setTitle(R.string.AppName)
            .setMessage(msg)
            .setCancelable(false)
            .setPositiveButton(R.string.ok) { _, _ -> finish() }
            .show()
    }
}
