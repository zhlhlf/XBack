package r2ixzp.toolkit.ui

import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import r2ixzp.toolkit.*

class SettingsActivity : AppCompatActivity() {

    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 20, 28, 20)
        }
        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)
        try {
            build()
        } catch (t: Throwable) {
            Logger.log("settings", t)
            Toast.makeText(this, "设置页出错：" + (t.message ?: t.javaClass.simpleName), Toast.LENGTH_LONG).show()
        }
    }

    private fun row(label: String, value: () -> String, onClick: () -> Unit) {
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 20, 0, 20)
        }
        val t = TextView(this).apply {
            text = label
            textSize = 16f
        }
        val v = TextView(this).apply {
            text = value()
            textSize = 14f
            setTextColor(0xFF0E9F8A.toInt())
            gravity = android.view.Gravity.END
        }
        l.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        l.addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        l.setOnClickListener {
            onClick()
            v.text = value()
        }
        root.addView(l)
        root.addView(View(this).apply {
            setBackgroundColor(0xFFDDDDDD.toInt())
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
    }

    private fun toggle(label: String, get: () -> Boolean, set: (Boolean) -> Unit) {
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 12, 0, 12)
        }
        val t = TextView(this).apply {
            text = label
            textSize = 16f
        }
        val s = Switch(this).apply { isChecked = get() }
        s.setOnCheckedChangeListener { _, c -> set(c) }
        l.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        l.addView(s)
        root.addView(l)
        root.addView(View(this).apply {
            setBackgroundColor(0xFFDDDDDD.toInt())
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
    }

    private fun build() {
        row("备份目录", { Prefs.backupHome }) {
            val input = EditText(this).apply { setText(Prefs.backupHome) }
            AlertDialog.Builder(this)
                .setTitle("备份目录")
                .setView(input)
                .setPositiveButton(R.string.ok) { _, _ ->
                    val v = input.text.toString().trim()
                    if (v.startsWith("/")) Prefs.backupHome = v.trimEnd('/')
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        row("备份格式", { Prefs.backupExt }) {
            val exts = arrayOf(".tar.zst", ".tar.gz", ".tar.xz", ".tar.lz4", ".tar")
            AlertDialog.Builder(this)
                .setTitle("备份格式")
                .setSingleChoiceItems(exts, exts.indexOf(Prefs.backupExt)) { d, which ->
                    Prefs.backupExt = exts[which]
                    d.dismiss()
                }.show()
        }
        row("压缩等级 (1-19)", { Prefs.compressLevel.toString() }) {
            val input = EditText(this).apply {
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                setText(Prefs.compressLevel.toString())
            }
            AlertDialog.Builder(this)
                .setTitle("压缩等级")
                .setView(input)
                .setPositiveButton(R.string.ok) { _, _ ->
                    Prefs.compressLevel = input.text.toString().toIntOrNull() ?: 3
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        toggle("显示系统应用", { Prefs.displaySystemApp }) { Prefs.displaySystemApp = it }
        toggle("显示时间", { Prefs.displayTime }) { Prefs.displayTime = it }
        toggle("备份自身", { Prefs.backupSelf }) { Prefs.backupSelf = it }
        toggle("兼容模式（恢复apk异常时开启）", { Prefs.compatibilityMode }) { Prefs.compatibilityMode = it }
        row("重置环境", { "重新部署 busybox/zstd" }) {
            Thread {
                val ok = Env.install(this)
                runOnUiThread {
                    Toast.makeText(this, if (ok) "完成" else "失败，请查看日志", Toast.LENGTH_SHORT).show()
                }
            }.start()
        }
        row("清理日志", { "" }) {
            Logger.clear()
            Toast.makeText(this, "完成", Toast.LENGTH_SHORT).show()
        }
    }
}
