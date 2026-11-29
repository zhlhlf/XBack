package r2ixzp.toolkit.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import r2ixzp.toolkit.*

class RunCmdActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
        }
        val input = EditText(this).apply {
            hint = "输入 shell 命令（root 执行）"
            setSingleLine(false)
        }
        val btn = Button(this).apply { text = getString(R.string.run) }
        val scroll = ScrollView(this)
        val out = TextView(this).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = 12f
            setTextIsSelectable(true)
        }
        scroll.addView(out)
        root.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(btn)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        btn.setOnClickListener {
            val cmd = input.text.toString().trim()
            if (cmd.isEmpty()) return@setOnClickListener
            // 调试入口：输入 open://包名 直接打开应用信息页
            if (cmd.startsWith("open://")) {
                val pkg = cmd.removePrefix("open://").trim()
                startActivity(
                    Intent(this, AppInfoActivity::class.java)
                        .putExtra("pkg", pkg)
                        .putExtra("userId", 0)
                )
                return@setOnClickListener
            }
            // 调试入口：输入 shell://命令 经 adb 可用的 shell 执行（无 root），输出回显
            if (cmd.startsWith("shell://")) {
                val c = cmd.removePrefix("shell://")
                out.append("# shell: $c\n")
                btn.isEnabled = false
                Thread {
                    try {
                        val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", c))
                        val o = p.inputStream.bufferedReader().readText()
                        val e = p.errorStream.bufferedReader().readText()
                        p.waitFor()
                        runOnUiThread {
                            if (o.isNotEmpty()) out.append(o)
                            if (e.isNotEmpty()) out.append("ERR: $e")
                            out.append("exit=${p.exitValue()}\n")
                            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                        }
                    } catch (t: Throwable) {
                        runOnUiThread { out.append("!!${t.message}\n") }
                    }
                    runOnUiThread { btn.isEnabled = true }
                }.start()
                return@setOnClickListener
            }
            out.append("# $cmd\n")
            btn.isEnabled = false
            Thread {
                val env = Env.envPrefix()
                Root.suLines(listOf(env, cmd)) { line ->
                    runOnUiThread {
                        out.append(line + "\n")
                        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                    }
                }
                runOnUiThread { btn.isEnabled = true }
            }.start()
        }
    }
}
