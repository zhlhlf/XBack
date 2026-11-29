package r2ixzp.toolkit.ui

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import r2ixzp.toolkit.R

class TutorialActivity : AppCompatActivity() {

    private val steps = listOf(
        "授权 Root" to "首次打开软件会弹出 Root(超级用户)授权请求，请选择「允许」。\n如果没弹出或误点了拒绝，请到 KernelSU / Magisk 的超级用户列表里，给「小莫备份工具」开启授权，然后重新打开本软件。",
        "设置备份目录" to "主页最上方「备份目录」一行显示备份保存位置，长按它可以修改（支持内置存储、SD卡、U盘）。\n所有备份文件都保存在该目录的 AppBackup 文件夹里。\n注意：选择目录时要选「AppBackup 所在的那一层」，不要点进 AppBackup 文件夹里面再确定，否则会识别不到备份。",
        "备份应用" to "右上角「⋮」菜单 → 新建应用备份：\n1. 用顶部搜索快速找到要备份的应用\n2. 勾选应用，右侧四个框是分区（默认全选）：\napk＝程序本体（含 Split）\nuser＝/data/user 应用数据（存档、账号、登录状态、设置）\ndata＝Android/data 外部数据（模型/图片/音效）\nmedia＝Android/media 媒体文件（卸载后通常保留）\n3. 有 SSAID 记录的应用名称旁会显示 SSAID 标签，备份时自动带上，恢复时自动还原\n4. 点底部「备份」按钮，等待进度完成即可",
        "查看备份" to "主页每个应用名称下方显示「N个备份」和最后一次备份时间。\n点应用进入详情页，可以看到每一次备份的时间和编号；长按某条备份还能给它设置自定义名称，方便区分不同备份。",
        "管理备份" to "右上角菜单 → 管理应用备份：\n勾选应用后可以批量「删除 / 覆盖备份 / 恢复」。\n点某条备份的「管理」会弹出四张分区卡片（apk / user / data / media），显示各自大小，点卡片即可勾选；这次备份里没有的分区显示「无」且不可选。\n恢复时卡片下方可勾选「强制恢复（测试版）」：拿不到应用 UID 或解压出错时也继续恢复、不回滚。\n删除时只删除勾选的分区，不会误删其他分区。",
        "恢复应用" to "两种方式：\n1. 管理应用备份里勾选后点「恢复」\n2. 点应用进详情页，在某条备份上点「管理」→「恢复」\n已卸载的应用也会显示在主页（名字带删除线），点进去可以直接恢复。",
        "换机迁移" to "把整个备份目录拷贝到新手机（数据线、网盘均可），在新手机上打开本软件，长按主页「备份目录」选择拷贝过来的文件夹，即可直接恢复所有备份。\n注意：不要重命名 AppBackup 文件夹和里面的包名文件夹、备份文件，改了名字就无法识别。",
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        fun pad(v: Int) = (v * dp).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad(20), pad(16), pad(20), pad(24))
        }
        container.addView(TextView(this).apply {
            text = "新手教程"
            textSize = 22f
            setTextColor(0xFF0061A3.toInt())
            setTypeface(typeface, Typeface.BOLD)
        })
        container.addView(TextView(this).apply {
            text = "按照下面的步骤，轻松完成应用备份与恢复"
            textSize = 13f
            setPadding(0, pad(4), 0, pad(6))
        })

        steps.forEachIndexed { i, (title, body) ->
            container.addView(TextView(this).apply {
                text = "${i + 1}. $title"
                textSize = 16f
                setTextColor(0xFF0061A3.toInt())
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, pad(16), 0, pad(4))
            })
            container.addView(TextView(this).apply {
                text = body
                textSize = 14f
                setTextColor(0xFF333333.toInt())
                setLineSpacing(dp * 3, 1f)
            })
        }

        // 间隔
        container.addView(View(this), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, pad(20)
        ))
        // 常见错误（重点）
        container.addView(TextView(this).apply {
            text = "常见错误（会导致识别不到备份、无法恢复）：\n1. 备份目录选到了 AppBackup 文件夹里面 —— 正确做法是选 AppBackup 的上一层目录\n2. 修改了 AppBackup、包名文件夹或备份文件的名称\n如果已经改错：把名称改回原样即可恢复识别。"
            textSize = 13f
            setTextColor(0xFFB71C1C.toInt())
            background = GradientDrawable().apply {
                cornerRadius = pad(14).toFloat()
                setColor(0xFFFFEBEE.toInt())
            }
            setPadding(pad(12), pad(10), pad(12), pad(10))
        })
        container.addView(View(this), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, pad(10)
        ))
        // 小提示
        container.addView(TextView(this).apply {
            text = "小提示：四个分区不确定就全勾，备份最全；只想要账号和进度至少勾 user。恢复时勾哪部分就恢复哪部分，恢复会覆盖应用现有数据，重要数据请先备份。"
            textSize = 13f
            setTextColor(0xFF8A5A00.toInt())
            background = GradientDrawable().apply {
                cornerRadius = pad(14).toFloat()
                setColor(0xFFFFF6E0.toInt())
            }
            setPadding(pad(12), pad(10), pad(12), pad(10))
        })

        val btn = Button(this).apply {
            text = "我已了解，开始使用"
            background = getDrawable(R.drawable.btn_lightblue)
            setTextColor(0xFF0061A3.toInt())
            setAllCaps(false)
            setOnClickListener { finish() }
        }
        container.addView(btn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, pad(48)
        ).apply { topMargin = pad(20) })

        setContentView(ScrollView(this).apply { addView(container) })
    }
}
