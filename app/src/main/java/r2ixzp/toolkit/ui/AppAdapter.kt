package r2ixzp.toolkit.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import r2ixzp.toolkit.AppEntry
import r2ixzp.toolkit.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppAdapter(
    private val onClick: (AppEntry) -> Unit,
    private val onLongClick: (AppEntry) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {

    private val all = ArrayList<AppEntry>()
    private val shown = ArrayList<AppEntry>()
    var selectionMode = false
        set(v) {
            field = v
            notifyDataSetChanged()
        }
    var query = ""
        private set
    private var showTime = true
    private val timeFmt = SimpleDateFormat("yy-MM-dd HH:mm:ss", Locale.US)

    fun setData(list: List<AppEntry>, showTime: Boolean) {
        all.clear()
        all.addAll(list)
        this.showTime = showTime
        applyFilter("")
    }

    fun applyFilter(q: String) {
        query = q
        shown.clear()
        val needle = q.trim().lowercase()
        if (needle.isEmpty()) {
            shown.addAll(all)
        } else {
            shown.addAll(all.filter {
                it.pkg.lowercase().contains(needle) || it.displayLabel.lowercase().contains(needle)
            })
        }
        notifyDataSetChanged()
    }

    fun checkedItems(): List<AppEntry> = all.filter { it.checked }

    fun clearChecks() {
        all.forEach { it.checked = false }
        selectionMode = false
    }

    /** 后台补齐图标后按包名刷新对应行，避免整表重绑 */
    fun notifyIconChanged(pkg: String) {
        val pos = shown.indexOfFirst { it.pkg == pkg }
        if (pos >= 0) notifyItemChanged(pos)
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.icon)
        val name: TextView = v.findViewById(R.id.name)
        val tagSsaid: TextView = v.findViewById(R.id.tagSsaid)
        val pkg: TextView = v.findViewById(R.id.pkg)
        val info: TextView = v.findViewById(R.id.info)
        val box: CheckBox = v.findViewById(R.id.box)
        val rootRow: LinearLayout = v.findViewById(R.id.row)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = shown.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val e = shown[position]
        // 第一行：名称 版本名(版本号)，与原版一致
        h.name.text = if (e.versionName.isNotEmpty())
            "${e.displayLabel} ${e.versionName}(${e.versionCode})" else e.displayLabel
        // 已卸载但有备份：名称加删除线（与原版一致）
        h.name.paintFlags = if (e.installed) {
            h.name.paintFlags and android.graphics.Paint.STRIKE_THRU_TEXT_FLAG.inv()
        } else {
            h.name.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
        }
        // 第二行：始终显示备份数（与原版一致），附加冻结/更新时间
        val sb = StringBuilder("${e.backupCount}个备份")
        if (e.isFrozen) sb.append(" · ❄已冻结")
        if (showTime && e.lastUpdate > 0) {
            sb.append(" · ").append(timeFmt.format(Date(e.lastUpdate)))
        }
        h.info.text = sb.toString()
        h.info.visibility = View.VISIBLE
        // 第三行：包名
        h.pkg.text = e.pkg
        h.icon.setImageDrawable(e.icon)
        h.tagSsaid.visibility = if (e.hasSsaid) View.VISIBLE else View.GONE
        h.box.visibility = if (selectionMode) View.VISIBLE else View.GONE
        h.box.setOnCheckedChangeListener(null)
        h.box.isChecked = e.checked
        h.box.setOnCheckedChangeListener { _, isChecked -> e.checked = isChecked }
        h.rootRow.setOnClickListener {
            if (selectionMode) {
                e.checked = !e.checked
                h.box.isChecked = e.checked
            } else onClick(e)
        }
        h.rootRow.setOnLongClickListener {
            onLongClick(e)
            true
        }
    }
}
