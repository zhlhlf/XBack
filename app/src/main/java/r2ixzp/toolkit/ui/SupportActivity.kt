package r2ixzp.toolkit.ui

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import r2ixzp.toolkit.R

/** 作者信息页：项目、主页、反馈入口 */
class SupportActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        fun pad(v: Int) = (v * dp).toInt()
        fun lp(w: Int, h: Int, top: Int = 0) = LinearLayout.LayoutParams(w, h).apply { topMargin = pad(top) }

        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad(14), pad(10), pad(14), pad(24))
        }
        scroll.addView(root)
        setContentView(scroll)

        // 顶部横幅
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@SupportActivity, R.drawable.bg_support_banner)
            setPadding(pad(22), pad(26), pad(22), pad(26))
        }
        banner.addView(TextView(this).apply {
            text = "XBack"
            textSize = 26f
            setTextColor(0xFFFFFFFF.toInt())
            setTypeface(typeface, Typeface.BOLD)
        })
        banner.addView(TextView(this).apply {
            text = "作者 zhlhlf"
            textSize = 15f
            setTextColor(0xFFF3E3DA.toInt())
        }, lp(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 6))
        root.addView(banner, lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // 信息卡片
        val info = card(lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 16), dp)
        info.addView(TextView(this).apply {
            text = "关于作者"
            textSize = 20f
            setTextColor(0xFF8A2F2F.toInt())
            setTypeface(typeface, Typeface.BOLD)
        })
        info.addView(row("GitHub", "github.com/zhlhlf", "https://github.com/zhlhlf", dp, pad(10)))
        info.addView(row("项目仓库", "github.com/zhlhlf/XBack", "https://github.com/zhlhlf/XBack", dp, pad(10)))
        info.addView(row("问题反馈", "Issues / Discussions", "https://github.com/zhlhlf/XBack/issues", dp, pad(10)))
        root.addView(info)

        // 打赏：二维码取自 zhlhlf/text 的 zwzz.jpg（左微信 / 右支付宝）
        root.addView(donateCard("微信", R.drawable.donate_wechat, "长按保存后微信「扫一扫」", lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 16), dp))
        root.addView(donateCard("支付宝", R.drawable.donate_alipay, "支付宝「扫一扫」即可", lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 16), dp))

        // 说明
        val note = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@SupportActivity, R.drawable.bg_support_note)
            setPadding(pad(18), pad(16), pad(18), pad(16))
        }
        note.addView(TextView(this).apply {
            text = "XBack 永久免费、无广告。\n如果它帮你救回过数据，去仓库点个 Star 就是最好的支持。"
            textSize = 15f
            setTextColor(0xFF7A3B3B.toInt())
            setLineSpacing(pad(4).toFloat(), 1f)
        })
        root.addView(note, lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 16))
    }

    private fun donateCard(title: String, imgRes: Int, tip: String, params: LinearLayout.LayoutParams, dp: Float): LinearLayout {
        fun pad(v: Int) = (v * dp).toInt()
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = ContextCompat.getDrawable(this@SupportActivity, R.drawable.bg_support_card)
            setPadding(pad(16), pad(16), pad(16), pad(16))
            layoutParams = params
        }
        c.addView(TextView(this).apply {
            text = title
            textSize = 18f
            setTextColor(0xFF8A2F2F.toInt())
            setTypeface(typeface, Typeface.BOLD)
        })
        c.addView(ImageView(this).apply {
            setImageResource(imgRes)
            adjustViewBounds = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                pad(220)
            ).apply { topMargin = pad(12) }
        })
        c.addView(TextView(this).apply {
            text = tip
            textSize = 13f
            setTextColor(0xFF777777.toInt())
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = pad(10) })
        return c
    }

    private fun card(params: LinearLayout.LayoutParams, dp: Float): LinearLayout {
        fun pad(v: Int) = (v * dp).toInt()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = ContextCompat.getDrawable(this@SupportActivity, R.drawable.bg_support_card)
            setPadding(pad(16), pad(16), pad(16), pad(16))
            layoutParams = params
        }
    }

    /** 一行：左侧标题，右侧可点击的值 */
    private fun row(title: String, value: String, url: String, dp: Float, top: Int): LinearLayout {
        fun pad(v: Int) = (v * dp).toInt()
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, top, 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        line.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTextColor(0xFF555555.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f)
        })
        line.addView(TextView(this).apply {
            text = value
            textSize = 15f
            setTextColor(0xFF1A73E8.toInt())
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.6f)
            setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: Throwable) {
                }
            }
        })
        return line
    }
}
