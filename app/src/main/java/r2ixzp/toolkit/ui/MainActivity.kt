package r2ixzp.toolkit.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import r2ixzp.toolkit.*

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: AppAdapter
    private lateinit var userText: TextView
    private lateinit var backupDirPath: TextView
    private var users: List<Pair<Int, String>> = listOf(0 to "机主")
    private var userId = 0
    @Volatile private var allApps: List<AppEntry> = emptyList()
    // 单飞 + 短缓存：部分 ROM 批量接口只返回极少数包，需逐个补查近千次，
    // 避免 onResume、菜单操作重复触发全量扫描
    private val loading = java.util.concurrent.atomic.AtomicBoolean(false)
    private var lastLoadAt = 0L
    private val loadCacheMs = 30_000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        userText = findViewById(R.id.userText)
        backupDirPath = findViewById(R.id.backupDirPath)
        backupDirPath.text = Prefs.backupHome
        val list = findViewById<RecyclerView>(R.id.list)

        val openApp: (AppEntry) -> Unit = { e ->
            startActivity(
                Intent(this, AppInfoActivity::class.java)
                    .putExtra("pkg", e.pkg).putExtra("userId", userId)
            )
        }
        adapter = AppAdapter(onClick = openApp, onLongClick = openApp)
        list.layoutManager = LinearLayoutManager(this)
        list.addItemDecoration(DividerItemDecoration(this, RecyclerView.VERTICAL))
        list.adapter = adapter

        // 备份目录：点一下复制地址，长按修改
        findViewById<View>(R.id.dirRow).apply {
            setOnLongClickListener {
                editBackupDir()
                true
            }
            setOnClickListener {
                val path = Prefs.backupHome
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("备份目录", path))
                Toast.makeText(this@MainActivity, "备份目录已复制：$path", Toast.LENGTH_SHORT).show()
            }
        }
        // 用户切换
        userText.setOnClickListener { pickUser() }

        loadUsers()
        loadApps()
        showFirstRunGuide()
    }

    /** 首次启动引导：弹出查看新手教程 */
    private fun showFirstRunGuide() {
        if (Prefs.tutorialShown) return
        Prefs.tutorialShown = true
        AlertDialog.Builder(this)
            .setTitle("新手教程")
            .setMessage("第一次使用本工具？\n\n新手教程包含 Root 授权、备份目录、备份/恢复、换机迁移的完整步骤说明。")
            .setPositiveButton("立即查看") { _, _ ->
                startActivity(Intent(this, TutorialActivity::class.java))
            }
            .setNegativeButton("下次再说", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        backupDirPath.text = Prefs.backupHome
        if (allApps.isNotEmpty()) {
            // 备份/恢复/删除过才强制重扫，其余情况走短缓存，避免每次返回首页都全量扫一遍
            val dirty = BackupManager.dataDirty
            BackupManager.dataDirty = false
            loadApps(force = dirty)
        }
    }

    /** 修改备份目录：打开文件夹选择页（与原版一致） */
    private fun editBackupDir() {
        startActivity(Intent(this, FolderPickerActivity::class.java))
    }

    /** 切换用户 */
    private fun pickUser() {
        if (users.size <= 1) return
        val names = users.map { "用户${it.first}:${it.second}" }.toTypedArray()
        val cur = users.indexOfFirst { it.first == userId }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setSingleChoiceItems(names, cur) { d, which ->
                d.dismiss()
                val newUser = users[which].first
                if (newUser != userId) {
                    userId = newUser
                    refreshUserText()
                    loadApps()
                }
            }
            .show()
    }

    private fun refreshUserText() {
        val name = users.firstOrNull { it.first == userId }?.second ?: ""
        userText.text = "用户$userId:$name"
    }

    private fun loadUsers() {
        Thread {
            val u = try { BackupManager.listUsers() } catch (t: Throwable) {
                Logger.log("listUsers", t); listOf(0 to "机主")
            }
            runOnUiThread {
                users = u
                refreshUserText()
            }
        }.start()
    }

    private fun loadApps(force: Boolean = true) {
        // 未强制刷新时，30 秒内复用上次结果
        if (!force && allApps.isNotEmpty() &&
            System.currentTimeMillis() - lastLoadAt < loadCacheMs
        ) return
        // 单飞：已在加载中就直接返回，避免并发重扫
        if (!loading.compareAndSet(false, true)) return
        Thread {
            try {
                val (pkgs, sys, frozen) = BackupManager.listPackages(userId, Prefs.displaySystemApp)
                val backups = try { BackupManager.listBackups() } catch (t: Throwable) {
                    Logger.log("listBackups", t); emptyList()
                }
                val countMap = HashMap<String, Int>()
                for (b in backups) countMap[b.pkg] = b.cpIds.size
                // 加载时检测系统 SSAID 表，有记录的应用在列表里打标签
                val withSsaid = try { BackupManager.ssaidPackages(userId) } catch (t: Throwable) {
                    Logger.log("ssaidPackages", t); emptySet()
                }
                val entries = pkgs.map { pkg ->
                    AppEntry(
                        pkg = pkg,
                        isSystem = pkg in sys,
                        isFrozen = pkg in frozen,
                        backupCount = countMap[pkg] ?: 0,
                        hasSsaid = pkg in withSsaid
                    )
                }.toMutableList()
                // 需要后台补齐图标的条目（应用已卸载时只能从备份包提取，较慢）：
                // 记录 (条目, 用于提取图标的备份 cpId)
                val pendingIcons = ArrayList<Pair<AppEntry, String>>()
                if (userId == 0) {
                    BackupManager.enrichUser0(this, entries)
                    // 图标懒加载到内存（数量不大，直接全载）
                    for (e in entries) e.icon = BackupManager.icon(this, e.pkg)
                    // 有备份的应用缓存图标，卸载后仍能显示
                    for (e in entries) {
                        if (e.backupCount > 0) BackupManager.saveIconCache(this, e.pkg, e.icon)
                    }
                } else {
                    // 非机主用户（双开/多开）：PackageManager 拿不到该用户的应用信息，
                    // 名称/版本/图标优先取备份元数据，避免只显示包名
                    val def = getDrawable(android.R.drawable.sym_def_app_icon)
                    val meta = backups.associateBy { it.pkg }
                    for (e in entries) {
                        val b = meta[e.pkg]
                        if (b != null) {
                            if (b.name.isNotEmpty()) e.label = b.name
                            e.versionName = b.versionName
                            e.versionCode = b.versionCode.toLong()
                            e.icon = BackupManager.loadIconCache(this, e.pkg) ?: def
                            if (e.icon === def) pendingIcons.add(e to b.latestCpId)
                        } else {
                            e.icon = def
                        }
                    }
                    // 备份里没有的应用，用机主包信息兜底（双开应用通常同版本）
                    BackupManager.enrichFallback(this, entries)
                    for (e in entries) {
                        if (e.icon === def) e.icon = BackupManager.icon(this, e.pkg) ?: def
                    }
                }
                // 已卸载但有备份的应用也显示在列表（用于恢复），图标用缓存
                val installedSet = HashSet(pkgs)
                val defIcon = getDrawable(android.R.drawable.sym_def_app_icon)
                for (b in backups) {
                    if (b.pkg !in installedSet && b.cpIds.isNotEmpty()) {
                        // 图标优先缓存，缺失则先用默认图标占位；
                        // 从备份 apk 提取图标很慢（root + 解压整个安装包），放到 backfillIcons 后台补齐
                        val cached = BackupManager.loadIconCache(this, b.pkg)
                        val e = AppEntry(
                            pkg = b.pkg,
                            label = b.name.ifEmpty { b.pkg },
                            versionName = b.versionName,
                            versionCode = b.versionCode.toLong(),
                            backupCount = b.cpIds.size,
                            lastUpdate = b.backupTime,
                            installed = false,
                            hasSsaid = b.cpSsaid.values.any { it },
                            icon = cached ?: defIcon
                        )
                        if (cached == null) pendingIcons.add(e to b.latestCpId)
                        entries.add(e)
                    }
                }
                sort(entries)
                allApps = entries
                runOnUiThread {
                    adapter.setData(entries, Prefs.displayTime)
                }
                lastLoadAt = System.currentTimeMillis()
                // 列表已显示，再后台补齐缺失图标（多为已卸载但有备份的应用）
                backfillIcons(pendingIcons)
            } catch (t: Throwable) {
                Logger.log("loadApps", t)
                runOnUiThread {
                    Toast.makeText(this, "加载失败：${t.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                loading.set(false)
            }
        }.start()
    }

    /** 后台补齐首页缺失的图标（多为已卸载但有备份的应用），完成一个即刷新对应行，不阻塞列表加载 */
    private fun backfillIcons(pending: List<Pair<AppEntry, String>>) {
        for ((e, cpId) in pending) {
            if (isFinishing || isDestroyed) return
            try {
                val icon = BackupManager.loadIconCache(this, e.pkg)
                    ?: BackupManager.iconFromBackup(this, e.pkg, cpId)?.also {
                        BackupManager.saveIconCache(this, e.pkg, it)
                    } ?: continue
                e.icon = icon
                runOnUiThread { if (!isFinishing && !isDestroyed) adapter.notifyIconChanged(e.pkg) }
            } catch (t: Throwable) {
                Logger.log("backfillIcon:${e.pkg}", t)
            }
        }
    }

    /** 只按当前排序规则重排已有数据，不重新扫描应用列表 */
    private fun resortOnly() {
        val list = allApps.toMutableList()
        sort(list)
        allApps = list
        adapter.setData(list, Prefs.displayTime)
    }

    private fun sort(list: MutableList<AppEntry>) {
        when (Prefs.sortBy) {
            0 -> list.sortBy { it.displayLabel.lowercase() }
            1 -> list.sortBy { it.firstInstall }
            2 -> list.sortBy { it.lastUpdate }
            3 -> list.sortBy { it.backupCount }
        }
        if (Prefs.reverseOrder) list.reverse()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // 标题栏搜索（与原版一致）
        val searchItem = menu.add(0, 0, 0, "搜索")
        searchItem.setIcon(android.R.drawable.ic_menu_search)
        searchItem.setShowAsAction(
            MenuItem.SHOW_AS_ACTION_ALWAYS or MenuItem.SHOW_AS_ACTION_COLLAPSE_ACTION_VIEW
        )
        val sv = androidx.appcompat.widget.SearchView(this)
        sv.queryHint = getString(R.string.search_hint)
        sv.setOnQueryTextListener(object : androidx.appcompat.widget.SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(q: String?) = true
            override fun onQueryTextChange(newText: String?): Boolean {
                adapter.applyFilter(newText ?: "")
                return true
            }
        })
        searchItem.actionView = sv
        // 与原版一致的菜单顺序
        menu.add(0, 4, 0, "重新加载")
        menu.add(0, 10, 0, "新建应用备份")
        menu.add(0, 11, 0, "管理应用备份")
        menu.add(0, 6, 0, "运行命令")
        menu.add(0, 7, 0, "设置")
        menu.add(0, 12, 0, "新手教程")
        menu.add(0, 13, 0, "谢谢支持")
        menu.add(0, 9, 0, "关于")
        menu.add(0, 8, 0, "错误日志")
        menu.add(0, 1, 0, "排序").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.add(0, 2, 0, "显示系统应用").setCheckable(true).setChecked(Prefs.displaySystemApp)
        menu.add(0, 3, 0, "倒序").setCheckable(true).setChecked(Prefs.reverseOrder)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            1 -> {
                val names = arrayOf("应用名称", "安装时间", "更新时间", "备份时间")
                AlertDialog.Builder(this)
                    .setTitle("排序")
                    .setSingleChoiceItems(names, Prefs.sortBy) { d, which ->
                        Prefs.sortBy = which
                        d.dismiss()
                        resortOnly()
                    }.show()
            }
            2 -> {
                Prefs.displaySystemApp = !Prefs.displaySystemApp
                item.isChecked = Prefs.displaySystemApp
                // 应用集合变化，需要重扫
                loadApps(force = true)
            }
            3 -> {
                Prefs.reverseOrder = !Prefs.reverseOrder
                item.isChecked = Prefs.reverseOrder
                resortOnly()
            }
            4 -> loadApps()
            6 -> startActivity(Intent(this, RunCmdActivity::class.java))
            7 -> startActivity(Intent(this, SettingsActivity::class.java))
            8 -> startActivity(Intent(this, LogsActivity::class.java))
            9 -> startActivity(Intent(this, AboutActivity::class.java))
            12 -> startActivity(Intent(this, TutorialActivity::class.java))
            13 -> startActivity(Intent(this, SupportActivity::class.java))
            10 -> startActivity(
                Intent(this, AppSelectActivity::class.java)
                    .putExtra("mode", "new").putExtra("userId", userId)
            )
            11 -> startActivity(
                Intent(this, AppSelectActivity::class.java)
                    .putExtra("mode", "manage").putExtra("userId", userId)
            )
        }
        return super.onOptionsItemSelected(item)
    }
}
