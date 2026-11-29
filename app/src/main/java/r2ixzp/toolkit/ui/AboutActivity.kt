package r2ixzp.toolkit.ui

import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import r2ixzp.toolkit.Env
import r2ixzp.toolkit.R
import r2ixzp.toolkit.Root

class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(40, 60, 40, 40)
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
        }
        val name = TextView(this).apply {
            text = getString(R.string.AppName)
            textSize = 22f
            setPadding(0, 16, 0, 4)
        }
        val ver = TextView(this).apply {
            text = "v${packageManager.getPackageInfo(packageName, 0).versionName}（重写版）"
            setTextColor(0xFF666666.toInt())
        }
        // ENV_VERSION 行：从设备读取真实值，方便开发时确认脚本是否部署到最新版本
        val envVer = TextView(this).apply {
            text = "ENV_VERSION = 读取中…"
            textSize = 12f
            setTextColor(0xFF999999.toInt())
            setPadding(0, 2, 0, 2)
        }
        val desc = TextView(this).apply {
            text = getString(R.string.about_app)
            setPadding(0, 40, 0, 20)
            textSize = 15f
        }
        val log = TextView(this).apply {
            text = try {
                assets.open("change_log.txt").bufferedReader().readText()
            } catch (t: Throwable) {
                ""
            }
            textSize = 13f
            setTextColor(0xFF666666.toInt())
        }
        root.addView(icon, LinearLayout.LayoutParams(220, 220))
        root.addView(name)
        root.addView(ver)
        root.addView(envVer)
        root.addView(desc)
        root.addView(log)
        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)

        // 读取 ENV_VERSION 需要执行 root shell，放到后台线程执行；
        // libsu 的 shell 操作是阻塞的，在主线程同步执行会卡顿甚至无响应
        Thread {
            val onDevice = try {
                if (Root.isRoot) Root.suString("cat ${Env.binDir}/.ver 2>/dev/null").trim() else ""
            } catch (_: Throwable) { "" }
            runOnUiThread {
                envVer.text =
                    if (onDevice.isEmpty()) "ENV_VERSION = 未授权" else "ENV_VERSION = $onDevice"
            }
        }.start()
    }
}
