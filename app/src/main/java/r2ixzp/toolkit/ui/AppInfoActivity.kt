package r2ixzp.toolkit.ui

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import r2ixzp.toolkit.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 应用信息页：头部 + 每次备份单独一行（管理按钮），应用操作在右上角菜单 */
class AppInfoActivity : AppCompatActivity() {

    private lateinit var pkg: String
    private var userId = 0
    private var frozen = false
    private lateinit var infoView: TextView
    private var backupEntry: BackupEntry? = null
    /** 本应用在系统 SSAID 表里有记录：界面和备份弹窗里显示标签，备份时自动带上 */
    private var hasSsaid = false
    private val outFmt = SimpleDateFormat("yy-MM-dd HH:mm:ss", Locale.US)
    private val cpIdFmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_info)
        title = getString(R.string.app_info)

        pkg = intent.getStringExtra("pkg") ?: run { finish(); return }
        userId = intent.getIntExtra("userId", 0)
        infoView = findViewById(R.id.info)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val nameView = findViewById<TextView>(R.id.name)
        try {
            val pi = packageManager.getPackageInfo(pkg, 0)
            nameView.text =
                "${packageManager.getApplicationLabel(pi.applicationInfo)} ${pi.versionName}(${pi.longVersionCode})"
            findViewById<ImageView>(R.id.icon).setImageDrawable(packageManager.getApplicationIcon(pkg))
        } catch (t: Throwable) {
            // 已卸载但有备份：名称加删除线，图标用缓存/备份提取保持原样
            nameView.text = pkg
            nameView.paintFlags = nameView.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
            Thread {
                val d = BackupManager.loadIconCache(this, pkg)
                    ?: BackupManager.listBackups().firstOrNull { it.pkg == pkg }?.let { b ->
                        b.cpIds.maxOrNull()?.let { cp ->
                            BackupManager.iconFromBackup(this, pkg, cp)?.also {
                                BackupManager.saveIconCache(this, pkg, it)
                            }
                        }
                    }
                if (d != null) {
                    runOnUiThread { findViewById<ImageView>(R.id.icon).setImageDrawable(d) }
                }
            }.start()
        }
        refreshInfo()
        findViewById<Button>(R.id.btnBackup).setOnClickListener { showBackupDialog() }
        loadBackups()
    }

    override fun onResume() {
        super.onResume()
        loadBackups()
    }

    private fun refreshInfo() {
        val n = backupEntry?.cpIds?.size ?: 0
        infoView.text = "$n 个备份 $pkg"
    }

    private fun loadBackups() {
        Thread {
            frozen = try {
                BackupManager.listPackages(userId, true).third.contains(pkg)
            } catch (t: Throwable) {
                Logger.log("frozen?", t); frozen
            }
            hasSsaid = try {
                BackupManager.ssaidPackages(userId).contains(pkg)
            } catch (t: Throwable) {
                Logger.log("ssaidPackages", t); hasSsaid
            }
            val entry = try {
                BackupManager.listBackups().firstOrNull { it.pkg == pkg }
            } catch (t: Throwable) {
                Logger.log("loadBackups", t); backupEntry
            }
            runOnUiThread {
                backupEntry = entry
                refreshInfo()
                showRows()
                invalidateOptionsMenu()
            }
        }.start()
    }

    /** cpId → 显示时间（14位20开头按 yyyyMMddHHmmss，否则按毫秒时间戳） */
    private fun cpTime(cpId: String): String {
        val ms = if (cpId.length == 14 && cpId.startsWith("20")) {
            try { cpIdFmt.parse(cpId)?.time } catch (t: Throwable) { null }
        } else cpId.toLongOrNull()
        return if (ms != null) outFmt.format(Date(ms)) else cpId
    }

    private fun showRows() {
        val e = backupEntry
        val lv = findViewById<ListView>(R.id.list)
        if (e == null || e.cpIds.isEmpty()) {
            lv.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, emptyList<String>())
            return
        }
        val title = if (e.versionName.isNotEmpty())
            "${e.name.ifEmpty { pkg }} ${e.versionName}(${e.versionCode})" else e.name.ifEmpty { pkg }
        val rows = e.cpIds.map { cpId ->
            Triple(cpId, "${cpTime(cpId)} | $cpId", e.cpNote(cpId).ifEmpty { "(无备注)" })
        }
        lv.adapter = object : ArrayAdapter<Triple<String, String, String>>(
            this, R.layout.item_backup_entry, rows
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = convertView ?: layoutInflater.inflate(R.layout.item_backup_entry, parent, false)
                val (cpId, sub, note) = getItem(position)!!
                v.findViewById<TextView>(R.id.tagSsaid).visibility =
                    if (e.cpSsaid[cpId] == true) View.VISIBLE else View.GONE
                v.findViewById<TextView>(R.id.name).text = title
                v.findViewById<TextView>(R.id.sub).text = sub
                v.findViewById<TextView>(R.id.note).text = note
                v.findViewById<Button>(R.id.btnManage).setOnClickListener { manage(cpId, title) }
                v.setOnLongClickListener { editCpNote(cpId); true }
                return v
            }
        }
    }

    private fun editCpNote(cpId: String) {
        val cur = backupEntry?.cpNote(cpId).orEmpty()
        val et = android.widget.EditText(this).apply {
            hint = "自定义名称（可选）"
            setSingleLine()
            setText(cur)
            setSelection(text.length)
        }
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
            addView(et)
        }
        AlertDialog.Builder(this)
            .setTitle("自定义名称")
            .setView(container)
            .setPositiveButton(R.string.ok) { _, _ ->
                val input = et.text?.toString()?.trim().orEmpty()
                Thread {
                    BackupManager.setBackupCpNote(pkg, cpId, input)
                    runOnUiThread { loadBackups() }
                }.start()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---------------- 备份管理弹窗（覆盖备份/删除/恢复） ----------------

    private fun fmtSize(b: Long): String = when {
        b >= 1L shl 30 -> "%.2fG".format(b / 1073741824.0)
        b >= 1L shl 20 -> "%.2fM".format(b / 1048576.0)
        b >= 1L shl 10 -> "%.2fK".format(b / 1024.0)
        else -> "${b}B"
    }

    private fun manage(cpId: String, title: String) {
        Thread {
            val sizes = try { BackupManager.backupPartSizes(pkg, cpId) } catch (t: Throwable) {
                Logger.log("partSizes", t); emptyMap()
            }
            runOnUiThread { showManageDialog(cpId, title, sizes) }
        }.start()
    }

    private fun showManageDialog(cpId: String, title: String, sizes: Map<String, Long>) {
        val v = layoutInflater.inflate(R.layout.dialog_backup_manage, null)
        val cApk = v.findViewById<CheckBox>(R.id.mApk)
        val cUser = v.findViewById<CheckBox>(R.id.mUser)
        val cData = v.findViewById<CheckBox>(R.id.mData)
        val cMedia = v.findViewById<CheckBox>(R.id.mMedia)
        val cForce = v.findViewById<CheckBox>(R.id.mForce)
        v.findViewById<View>(R.id.tagSsaid).visibility =
            if (hasSsaid || backupEntry?.cpSsaid?.get(cpId) == true) View.VISIBLE else View.GONE
        val boxes = mapOf("apk" to cApk, "user" to cUser, "data" to cData, "media" to cMedia)
        val cards = mapOf(
            "apk" to v.findViewById<View>(R.id.cardApk),
            "user" to v.findViewById<View>(R.id.cardUser),
            "data" to v.findViewById<View>(R.id.cardData),
            "media" to v.findViewById<View>(R.id.cardMedia)
        )
        val sizeViews = mapOf(
            "apk" to v.findViewById<TextView>(R.id.sizeApk),
            "user" to v.findViewById<TextView>(R.id.sizeUser),
            "data" to v.findViewById<TextView>(R.id.sizeData),
            "media" to v.findViewById<TextView>(R.id.sizeMedia)
        )
        for ((k, box) in boxes) {
            val size = sizes[k] ?: 0L
            sizeViews[k]?.text = if (size > 0L) fmtSize(size) else "无"
            if (size <= 0L) {
                box.isChecked = false
                box.isEnabled = false
                cards[k]?.alpha = 0.45f
            }
            // 点整张卡片也能切换勾选
            cards[k]?.setOnClickListener {
                if (box.isEnabled) box.isChecked = !box.isChecked
            }
        }
        fun selectedMode(): String {
            val ops = ArrayList<String>()
            if (cApk.isChecked) ops.add("apk")
            if (cUser.isChecked) ops.add("user")
            if (cData.isChecked) ops.add("data")
            if (cMedia.isChecked) ops.add("media")
            return ops.joinToString("; ")
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(v)
            .setPositiveButton(R.string.restore, null)
            .setNegativeButton(R.string.delete, null)
            .setNeutralButton("覆盖备份", null)
            .show()
        // 恢复
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val m = selectedMode()
            if (m.isEmpty()) return@setOnClickListener
            dlg.dismiss()
            startActivity(
                Intent(this, AppBackupRestoreActivity::class.java)
                    .putExtra("isBackup", false)
                    .putExtra("userId", userId)
                    .putExtra("pkgs", arrayOf(pkg))
                    .putExtra("mode", m)
                    .putExtra("cpId", cpId)
                    .putExtra("force", cForce.isChecked)
                    .putExtra("autoRun", true)
            )
        }
        // 删除
        dlg.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
            dlg.dismiss()
            confirm("是否删除这次备份？") {
                Thread {
                    BackupManager.deleteBackup(pkg, cpId)
                    loadBackups()
                }.start()
            }
        }
        // 覆盖备份
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            val m = selectedMode()
            if (m.isEmpty()) return@setOnClickListener
            dlg.dismiss()
            startActivity(
                Intent(this, AppBackupRestoreActivity::class.java)
                    .putExtra("isBackup", true)
                    .putExtra("userId", userId)
                    .putExtra("pkgs", arrayOf(pkg))
                    .putExtra("mode", m)
                    .putExtra("cpId", cpId)
                    .putExtra("autoRun", true)
            )
        }
    }

    // ---------------- 新备份弹窗 ----------------

    private fun showBackupDialog() {
        // 与恢复弹窗共用四卡片布局，备份时不显示“强制恢复”，大小显示当前占用
        val v = layoutInflater.inflate(R.layout.dialog_backup_manage, null)
        v.findViewById<CheckBox>(R.id.mForce).visibility = View.GONE
        v.findViewById<View>(R.id.tagSsaid).visibility = if (hasSsaid) View.VISIBLE else View.GONE
        val cApk = v.findViewById<CheckBox>(R.id.mApk)
        val cUser = v.findViewById<CheckBox>(R.id.mUser)
        val cData = v.findViewById<CheckBox>(R.id.mData)
        val cMedia = v.findViewById<CheckBox>(R.id.mMedia)
        val boxes = mapOf("apk" to cApk, "user" to cUser, "data" to cData, "media" to cMedia)
        val cards = mapOf(
            "apk" to v.findViewById<View>(R.id.cardApk),
            "user" to v.findViewById<View>(R.id.cardUser),
            "data" to v.findViewById<View>(R.id.cardData),
            "media" to v.findViewById<View>(R.id.cardMedia)
        )
        val sizeViews = mapOf(
            "apk" to v.findViewById<TextView>(R.id.sizeApk),
            "user" to v.findViewById<TextView>(R.id.sizeUser),
            "data" to v.findViewById<TextView>(R.id.sizeData),
            "media" to v.findViewById<TextView>(R.id.sizeMedia)
        )
        for (tv in sizeViews.values) tv.text = "统计中…"
        for ((k, box) in boxes) {
            cards[k]?.setOnClickListener { if (box.isEnabled) box.isChecked = !box.isChecked }
        }
        // 大目录（微信等）统计耗时长，10 秒还没出结果就先把“统计中…”降级成“—”，
        // 不让界面一直转；真实大小稍后返回时再覆盖
        val statsDone = java.util.concurrent.atomic.AtomicBoolean(false)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!statsDone.get()) {
                for (tv in sizeViews.values) if (tv.text == "统计中…") tv.text = "—"
            }
        }, 10_000)
        Thread {
            val sizes = try {
                BackupManager.appPartSizes(userId, pkg)
            } catch (e: Exception) {
                emptyMap<String, Long>()
            }
            statsDone.set(true)
            if (isFinishing || isDestroyed) return@Thread
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                for ((k, box) in boxes) {
                    val size = sizes[k] ?: 0L
                    sizeViews[k]?.text = if (size > 0L) fmtSize(size) else "无"
                    if (size <= 0L) {
                        box.isChecked = false
                        box.isEnabled = false
                        cards[k]?.alpha = 0.45f
                    }
                }
            }
        }.start()
        AlertDialog.Builder(this)
            .setTitle(R.string.backup)
            .setView(v)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.backup) { _, _ ->
                val ops = ArrayList<String>()
                if (cApk.isChecked) ops.add("apk")
                if (cUser.isChecked) ops.add("user")
                if (cData.isChecked) ops.add("data")
                if (cMedia.isChecked) ops.add("media")
                if (ops.isEmpty()) return@setPositiveButton
                startActivity(
                    Intent(this, AppBackupRestoreActivity::class.java)
                        .putExtra("isBackup", true)
                        .putExtra("userId", userId)
                        .putExtra("pkgs", arrayOf(pkg))
                        .putExtra("mode", ops.joinToString("; "))
                        .putExtra("autoRun", true)
                )
            }
            .show()
    }

    // ---------------- 应用操作（溢出菜单） ----------------

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "启动应用")
        menu.add(0, 2, 0, "强行停止")
        menu.add(0, 3, 0, if (frozen) "解冻应用" else "冻结应用")
        menu.add(0, 4, 0, "清空数据")
        menu.add(0, 5, 0, "卸载应用")
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(3)?.title = if (frozen) "解冻应用" else "冻结应用"
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            1 -> op { BackupManager.launch(pkg) }
            2 -> op { BackupManager.appOp("stop", userId, pkg) }
            3 -> {
                val freeze = !frozen
                op {
                    val r = BackupManager.appOp(if (freeze) "freeze" else "thaw", userId, pkg)
                    if (r.contains("new state", true) || r.contains("Success", true)) {
                        frozen = freeze
                        runOnUiThread { invalidateOptionsMenu() }
                    }
                    r
                }
            }
            4 -> confirm("是否清空 $pkg 的数据？") { op { BackupManager.appOp("clear", userId, pkg) } }
            5 -> confirm("是否卸载 $pkg ？") {
                op {
                    val r = BackupManager.appOp("uninstall", userId, pkg)
                    if (r.contains("Success")) runOnUiThread { finish() }
                    r
                }
            }
            android.R.id.home -> { finish(); return true }
        }
        return super.onOptionsItemSelected(item)
    }

    private fun confirm(msg: String, run: () -> Unit) {
        AlertDialog.Builder(this)
            .setMessage(msg)
            .setPositiveButton(R.string.ok) { _, _ -> run() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun op(block: () -> String) {
        Thread {
            val r = try { block() } catch (t: Throwable) {
                Logger.log("appOp", t); "错误: ${t.message}"
            }
            runOnUiThread {
                AlertDialog.Builder(this)
                    .setMessage(r.trim().ifEmpty { "完成" })
                    .setPositiveButton(R.string.ok, null)
                    .show()
            }
        }.start()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
