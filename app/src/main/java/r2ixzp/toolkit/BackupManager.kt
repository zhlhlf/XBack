package r2ixzp.toolkit

import android.content.Context
import android.content.pm.PackageManager
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupManager {
    private fun ENV(): String = Env.envPrefix()
    private val cpIdFmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)

    /** 与原版一致：cpId 用毫秒时间戳 */
    fun newCpId(): String = System.currentTimeMillis().toString()

    fun backupHome(): String = Prefs.backupHome.trimEnd('/')

    // ---------------- 应用列表 ----------------

    fun listUsers(): List<Pair<Int, String>> {
        val out = Root.suString("pm list users 2>/dev/null")
        val users = ArrayList<Pair<Int, String>>()
        val re = Regex("UserInfo\\{(\\d+):([^:}]+)")
        for (m in re.findAll(out)) {
            val id = m.groupValues[1].toInt()
            var name = m.groupValues[2]
            // 厂商双开用户内部名不统一（double_lay_zte_clone / XSpace 等），统一显示为「应用双开」
            if (id == 999 || name.contains("clone", true) || name.contains("double_lay", true) ||
                name.contains("xspace", true)) name = "应用双开"
            users.add(id to name)
        }
        if (users.isEmpty()) users.add(0 to "机主")
        return users
    }

    fun listPackages(userId: Int, showSystem: Boolean): Triple<List<String>, Set<String>, Set<String>> {
        val all = Root.su("pm list packages --user $userId 2>/dev/null")
            .map { it.removePrefix("package:").trim() }.filter { it.isNotEmpty() }
        val sys = Root.su("pm list packages -s --user $userId 2>/dev/null")
            .map { it.removePrefix("package:").trim() }.toSet()
        val frozen = Root.su("pm list packages -d --user $userId 2>/dev/null")
            .map { it.removePrefix("package:").trim() }.toSet()
        val filtered = if (showSystem) all else all.filter { it !in sys }
        return Triple(filtered, sys, frozen)
    }

    /** 当前用户有 SSAID 记录的应用包名；新版系统 settings_ssaid.xml 是 ABX 二进制，先转文本 */
    fun ssaidPackages(userId: Int): Set<String> {
        val path = "/data/system/users/$userId/settings_ssaid.xml"
        val tmp = "/data/local/tmp/mx_ssaid_detect.xml"
        // 注意：这里不能依赖 Env.BIN_DIR 里的 busybox（ssaidPackages 没走 ENV 前缀），
        // 用系统自带的 toybox head/grep；abx2xml 的报错也收进 out 便于排查
        val cmd = "f=$path; t=$tmp; " +
            "if head -c 3 \"\$f\" 2>/dev/null | grep -q ABX; then " +
            "if command -v abx2xml >/dev/null 2>&1; then abx2xml \"\$f\" \"\$t\" 2>&1 && cat \"\$t\"; rm -f \"\$t\"; " +
            "else echo __NO_ABX_TOOL__; fi; else cat \"\$f\"; fi"
        val out = Root.suString(cmd)
        if (out.contains("__NO_ABX_TOOL__")) {
            Logger.log("ssaid", "系统缺少 abx2xml，无法解析 ABX 格式")
            return emptySet()
        }
        if (out.isBlank() || !out.contains("<setting")) {
            val meta = Root.su("ls -l $path 2>&1; wc -c $path 2>&1; getenforce 2>&1; command -v abx2xml 2>&1; command -v xml2abx 2>&1")
            Logger.log("ssaid", "read=$path meta=${meta.joinToString(" | ")} out=${out.take(120)}")
            return emptySet()
        }
        val re = Regex("package=\"([A-Za-z0-9_.]+)\"")
        var set = re.findAll(out).map { it.groupValues[1] }.toSet()
        if (set.isEmpty()) {
            val re2 = Regex("name=\"([A-Za-z0-9_.]+\\.[A-Za-z0-9_.]+)\"")
            set = re2.findAll(out).map { it.groupValues[1] }.toSet()
        }
        Logger.log("ssaid", "user=$userId packages=${set.size} bytes=${out.length}")
        return set
    }

    /** user0 用 PackageManager 补全名称/图标/版本；其他用户仅用包名 */
    fun enrichUser0(ctx: Context, entries: List<AppEntry>) {
        val pm = ctx.packageManager
        val infos = try {
            pm.getInstalledPackages(PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS)
        } catch (e: Throwable) {
            Logger.log("enrich", e); emptyList()
        }
        val map = infos.associateBy { it.packageName }
        // 部分 ROM（Android 17 / 定制隐私保护）批量接口只返回极少数包（如 1 个），
        // 这里对缺包的应用逐个兜底查询，保证名称/版本/图标都能取到；
        // 不再把「批量数量偏少」当成异常写入错误日志
        var missed = 0
        for (e in entries) {
            // 批量结果缺包时逐个兜底查询
            val pi = map[e.pkg] ?: try {
                pm.getPackageInfo(e.pkg, 0)
            } catch (t: Throwable) {
                missed++
                null
            } ?: continue
            try {
                val ai = pi.applicationInfo
                var label = pm.getApplicationLabel(ai)?.toString().orEmpty()
                if (label.isEmpty()) label = ai.loadLabel(pm)?.toString().orEmpty()
                e.label = label
                e.versionName = pi.versionName ?: ""
                e.versionCode = pi.longVersionCode
                e.firstInstall = pi.firstInstallTime
                e.lastUpdate = pi.lastUpdateTime
            } catch (t: Throwable) {
                Logger.log("enrich:${e.pkg}", t)
            }
        }
        // 只有当确有应用连逐个查询都取不到信息时才记录一次，便于定位（正常设备为 0，不写日志）
        if (missed > 0) Logger.log("enrichUser0", "有 $missed 个应用无法读取包信息（批量接口返回 ${infos.size} 个）")
    }

    /** 非机主用户兜底：备份里没有元数据时用当前用户包信息补名称/版本，至少不显示包名 */
    fun enrichFallback(ctx: Context, entries: List<AppEntry>) {
        val pm = ctx.packageManager
        for (e in entries) {
            if (e.label.isNotEmpty() && e.versionName.isNotEmpty()) continue
            val pi = try { pm.getPackageInfo(e.pkg, 0) } catch (t: Throwable) { continue }
            try {
                if (e.label.isEmpty()) e.label = pm.getApplicationLabel(pi.applicationInfo)?.toString().orEmpty()
                if (e.versionName.isEmpty()) {
                    e.versionName = pi.versionName ?: ""
                    e.versionCode = pi.longVersionCode
                }
            } catch (t: Throwable) {
                Logger.log("enrichFallback:${e.pkg}", t)
            }
        }
    }

    fun icon(ctx: Context, pkg: String): android.graphics.drawable.Drawable? {
        return try {
            ctx.packageManager.getApplicationIcon(pkg)
        } catch (t: Throwable) {
            null
        }
    }

    // ---------------- 图标缓存（已卸载应用的备份仍显示原图标） ----------------

    fun saveIconCache(ctx: Context, pkg: String, icon: android.graphics.drawable.Drawable?) {
        if (icon == null) return
        try {
            val bmp = if (icon is android.graphics.drawable.BitmapDrawable) {
                icon.bitmap
            } else {
                val b = android.graphics.Bitmap.createBitmap(
                    96, 96, android.graphics.Bitmap.Config.ARGB_8888
                )
                val c = android.graphics.Canvas(b)
                icon.setBounds(0, 0, 96, 96)
                icon.draw(c)
                b
            }
            java.io.File(ctx.filesDir, "icons").mkdirs()
            java.io.FileOutputStream(java.io.File(ctx.filesDir, "icons/$pkg.png")).use {
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        } catch (t: Throwable) {
            Logger.log("saveIconCache", t)
        }
    }

    fun loadIconCache(ctx: Context, pkg: String): android.graphics.drawable.Drawable? {
        return try {
            val f = java.io.File(ctx.filesDir, "icons/$pkg.png")
            if (f.isFile) android.graphics.drawable.BitmapDrawable(
                ctx.resources, android.graphics.BitmapFactory.decodeFile(f.absolutePath)
            ) else null
        } catch (t: Throwable) {
            null
        }
    }

    /** 缓存没有时，从备份的 apk 压缩包里提取 base.apk 解析图标 */
    fun iconFromBackup(ctx: Context, pkg: String, cpId: String): android.graphics.drawable.Drawable? {
        return try {
            val dir = "${backupHome()}/AppBackup/$pkg"
            val tar = Root.su("ls ${Root.esc(dir)}/$cpId-apk.tar* 2>/dev/null | head -1")
                .firstOrNull()?.trim()
            if (tar.isNullOrEmpty()) return null
            val work = java.io.File(ctx.cacheDir, "apkicon")
            work.mkdirs()
            val tarOut = java.io.File(work, "$pkg.tar")
            val apkOut = java.io.File(work, "$pkg.apk")
            Root.suLines(
                listOf(
                    ENV(),
                    "decompress ${Root.esc(tar)} ${Root.esc(tarOut.absolutePath)} >/dev/null 2>&1",
                    "tar -xf ${Root.esc(tarOut.absolutePath)} -C ${Root.esc(work.absolutePath)} base.apk 2>/dev/null",
                    "mv ${Root.esc(work.absolutePath + "/base.apk")} ${Root.esc(apkOut.absolutePath)} 2>/dev/null",
                    "rm -f ${Root.esc(tarOut.absolutePath)}",
                    "chmod 644 ${Root.esc(apkOut.absolutePath)}"
                )
            ) {}
            if (!apkOut.isFile) return null
            val ai = ctx.packageManager
                .getPackageArchiveInfo(apkOut.absolutePath, 0)?.applicationInfo ?: return null
            ai.sourceDir = apkOut.absolutePath
            ai.publicSourceDir = apkOut.absolutePath
            val d = ctx.packageManager.getApplicationIcon(ai)
            apkOut.delete()
            d
        } catch (t: Throwable) {
            Logger.log("iconFromBackup", t)
            null
        }
    }

    // ---------------- 备份信息 AppBackup.Info ----------------

    private fun jsonEscape(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")

    fun writeBackupInfo(pkg: String, e: AppEntry, cpId: String) {
        val path = "${backupHome()}/AppBackup/$pkg/AppBackup.Info"
        val time = if (cpId.length == 14 && cpId.startsWith("20")) {
            try { cpIdFmt.parse(cpId)?.time ?: System.currentTimeMillis() } catch (t: Throwable) {
                System.currentTimeMillis()
            }
        } else cpId.toLongOrNull() ?: System.currentTimeMillis()
        // 已存在则保留 note 和 cpNotes
        val oldRaw = readBackupInfoRaw(pkg)
        val o = try {
            if (oldRaw != null) JSONObject(oldRaw) else JSONObject()
        } catch (t: Throwable) { JSONObject() }
        o.put("backupTime", time)
        o.put("backupTime2", e.lastUpdate)
        o.put("name", e.displayLabel)
        o.put("versionCode", e.versionCode)
        o.put("versionName", e.versionName)
        if (!o.has("note")) o.put("note", "")
        if (!o.has("cpNotes")) o.put("cpNotes", JSONObject())
        Root.su("printf '%s' ${Root.esc(o.toString())} > ${Root.esc(path)}")
    }

    /** 备份时把 SSAID 直接记进该应用目录下的 AppBackup.Info：ssaid 是一个值，包名由目录确定 */
    private fun recordSsaid(pkg: String, cpId: String, value: String) {
        if (pkg.isEmpty() || value.isEmpty()) return
        val dir = "${backupHome()}/AppBackup/$pkg"
        val path = "$dir/AppBackup.Info"
        val raw = readBackupInfoRaw(pkg) ?: return
        try {
            val o = JSONObject(raw)
            o.put("ssaid", value)
            Root.su(
                "printf '%s' ${Root.esc(o.toString())} > ${Root.esc(path)}",
                // 清掉旧版本留下的 <cpId>-ssaid 文件，不再单独存一份
                "rm -f ${Root.esc("$dir")}/*-ssaid 2>/dev/null"
            )
        } catch (t: Throwable) {
            Logger.log("recordSsaid", t)
        }
    }

    /** 该应用的 SSAID：Info 里一个值即可（兼容旧版按备份ID存的 map，以及 <cpId>-ssaid 文件） */
    private fun ssaidValueFor(pkg: String, cpId: String): String? {
        readBackupInfoRaw(pkg)?.let { raw ->
            try {
                val o = JSONObject(raw)
                val v = when (val any = o.opt("ssaid")) {
                    is String -> any
                    is JSONObject -> any.optString(cpId).ifEmpty {
                        any.keys().asSequence().maxOrNull()?.let { any.optString(it) }.orEmpty()
                    }
                    else -> ""
                }
                if (v.isNotEmpty()) return v
            } catch (_: Throwable) {
            }
        }
        val old = Root.suString("cat ${Root.esc("${backupHome()}/AppBackup/$pkg/$cpId-ssaid")} 2>/dev/null").trim()
        return old.ifEmpty { null }
    }

    private fun readBackupInfoRaw(pkg: String): String? {
        val p = "${backupHome()}/AppBackup/$pkg/AppBackup.Info"
        val out = Root.suString("cat ${Root.esc(p)} 2>/dev/null")
        return out.trim().ifEmpty { null }
    }

    // ---------------- 备份 / 恢复 ----------------

    /** 备份 / 恢复 / 删除发生后置为 true，首页 onResume 才需要全量重扫 */
    @Volatile
    var dataDirty = false

    /** mode 形如 "apk; user; data"；cpIdOverride 用于覆盖备份（沿用原 cpId） */
    fun backupApps(
        userId: Int, apps: List<AppEntry>, mode: String,
        cpIdOverride: String? = null,
        onLine: (String) -> Unit
    ): Boolean {
        dataDirty = true
        val cpIds = HashMap<String, String>()
        val cmds = ArrayList<String>()
        cmds.add(ENV())
        cmds.add("app_init $userId ${Root.esc(backupHome())} 1 0")
        cmds.add("compress_init ${Root.esc(Prefs.backupExt)} ${Prefs.compressLevel}")
        for (a in apps) {
            val cpId = cpIdOverride ?: newCpId()
            cpIds[a.pkg] = cpId
            cmds.add("app_backup ${a.pkg} $cpId ${Root.esc(mode)}")
        }
        var failed = false
        val ssaidMap = HashMap<String, String>()
        val ok = Root.suLines(cmds) { line ->
            if (line.startsWith("!!") || line.contains("错误")) failed = true
            if (line.startsWith("ssaid:")) {
                val rest = line.removePrefix("ssaid:")
                val i = rest.indexOf(':')
                if (i > 0) {
                    ssaidMap[rest.substring(0, i)] = rest.substring(i + 1).trim()
                    Logger.log("ssaid", "backup $rest")
                    onLine("SSAID: ${rest.substring(i + 1).trim()}")
                }
                return@suLines
            }
            onLine(line)
        }
        if (ok && !failed) {
            for (a in apps) {
                val cpId = cpIds[a.pkg] ?: ""
                writeBackupInfo(a.pkg, a, cpId)
                ssaidMap[a.pkg]?.let { recordSsaid(a.pkg, cpId, it) }
            }
        }
        return ok && !failed
    }

    fun restoreApps(
        userId: Int, targets: List<Pair<AppEntry, String>>, mode: String,
        force: Boolean = false,
        onLine: (String) -> Unit
    ): Boolean {
        dataDirty = true
        val compat = if (Prefs.compatibilityMode) 1 else 0
        val cmds = ArrayList<String>()
        cmds.add(ENV())
        // 强制恢复：脚本里解析/解压失败也不回滚，继续尽力恢复
        if (force) cmds.add("FORCE_RESTORE=1")
        cmds.add("app_init $userId ${Root.esc(backupHome())} 0 $compat")
        for ((a, cpId) in targets) {
            if (cpId.isEmpty()) {
                onLine("!!未找到备份:${a.pkg}")
                return false
            }
            cmds.add("app_restore ${a.pkg} $cpId ${Root.esc(mode)}")
            val sv = ssaidValueFor(a.pkg, cpId)
            if (!sv.isNullOrEmpty()) {
                cmds.add("ssaid_restore_value ${Root.esc(a.pkg)} ${Root.esc(sv)}")
            }
        }
        var failed = false
        val ok = Root.suLines(cmds) { line ->
            if ((line.startsWith("!!") || line.contains("错误")) && !force) failed = true
            onLine(line)
        }
        return ok && !failed
    }

    /** 应用管理操作：freeze=pm disable, thaw=pm enable, uninstall, clear, stop */
    fun appOp(op: String, userId: Int, pkg: String): String {
        val cmd = when (op) {
            "stop" -> "am force-stop --user $userId $pkg"
            "freeze" -> "pm disable --user $userId $pkg"
            "thaw" -> "pm enable --user $userId $pkg"
            "uninstall" -> "pm uninstall --user $userId $pkg"
            "clear" -> "pm clear --user $userId $pkg"
            else -> return "unknown op"
        }
        return Root.suString("$cmd 2>&1; echo exit=\$?")
    }

    fun launch(pkg: String): String {
        return Root.suString("monkey -p $pkg -c android.intent.category.LAUNCHER 1 2>&1 | tail -2")
    }

    // ---------------- 备份列表 / 管理 ----------------

    private val fileRe = Regex("^(.+)-(apk|apk_obb|user|user_de|data|media)\\.tar(\\.\\w+)?$")

    fun listBackups(): List<BackupEntry> {
        val home = backupHome()
        val script = ENV() + "; H=${Root.esc(home)}; " +
            "[ -d \"\$H/AppBackup\" ] || exit 0; cd \"\$H/AppBackup\" || exit 0; " +
            "for d in */; do d=\${d%/}; echo \"===\$d\"; " +
            "[ -f \"\$d/AppBackup.Info\" ] && cat \"\$d/AppBackup.Info\"; echo; echo '---'; " +
            "ls -1 \"\$d\"; done"
        val lines = Root.su(script)
        val out = ArrayList<BackupEntry>()
        var cur: BackupEntry? = null
        var inFiles = false
        var allCpSsaid = false
        val infoBuf = StringBuilder()
        fun flush() {
            val c = cur ?: return
            val raw = infoBuf.toString().trim()
            if (raw.startsWith("{")) {
                try {
                    val o = JSONObject(raw)
                    c.name = o.optString("name")
                    c.note = o.optString("note")
                    c.versionName = o.optString("versionName")
                    c.versionCode = o.optInt("versionCode")
                    c.backupTime = o.optLong("backupTime")
                    // 解析每次备份的独立备注
                    val cn = o.optJSONObject("cpNotes")
                    if (cn != null) {
                        val it = cn.keys()
                        while (it.hasNext()) {
                            val k = it.next()
                            c.cpNotes[k] = cn.optString(k)
                        }
                    }
                    // Info 里记录的 SSAID 也标记出来（即使旧的 -ssaid 文件被清掉）
                    when (val any = o.opt("ssaid")) {
                        is String -> if (any.isNotEmpty()) allCpSsaid = true
                        is JSONObject -> {
                            val it = any.keys()
                            while (it.hasNext()) c.cpSsaid[it.next()] = true
                        }
                    }
                } catch (t: Throwable) {
                    Logger.log("parseInfo", t)
                }
            }
            c.cpIds.sortDescending()
            if (allCpSsaid) for (cp in c.cpIds) c.cpSsaid[cp] = true
            allCpSsaid = false
            out.add(c)
        }
        for (line in lines) {
            when {
                line.startsWith("===") -> {
                    flush()
                    cur = BackupEntry(line.removePrefix("==="))
                    infoBuf.setLength(0)
                    inFiles = false
                }
                line == "---" -> inFiles = true
                inFiles -> {
                    val s = line.trim()
                    val sm = Regex("^(.+)-ssaid$").matchEntire(s)
                    if (sm != null) {
                        cur!!.cpSsaid[sm.groupValues[1]] = true
                        continue
                    }
                    val m = fileRe.matchEntire(s)
                    if (m != null) {
                        val cp = m.groupValues[1]
                        if (cp !in cur!!.cpIds) cur!!.cpIds.add(cp)
                        val part = when (m.groupValues[2]) {
                            "apk", "apk_obb" -> "apk"
                            "user", "user_de" -> "user"
                            "media" -> "media"
                            else -> "data"
                        }
                        cur!!.cpParts.getOrPut(cp) { HashSet() }.add(part)
                    }
                }
                else -> infoBuf.append(line)
            }
        }
        flush()
        return out
    }

    fun deleteBackup(pkg: String, cpId: String?) {
        dataDirty = true
        val dir = "${backupHome()}/AppBackup/$pkg"
        if (cpId == null) {
            Root.su("rm -rf ${Root.esc(dir)}")
        } else {
            Root.su("rm -f ${Root.esc(dir)}/$cpId-*.tar*")
        }
    }

    /** 只删除某次备份的指定分区；删完若目录只剩 AppBackup.Info 则整目录删除 */
    fun deleteBackupParts(pkg: String, cpId: String, parts: Set<String>) {
        dataDirty = true
        val dir = "${backupHome()}/AppBackup/$pkg"
        val pats = ArrayList<String>()
        if ("apk" in parts) { pats.add("$cpId-apk.tar*"); pats.add("$cpId-apk_obb.tar*") }
        if ("user" in parts) { pats.add("$cpId-user.tar*"); pats.add("$cpId-user_de.tar*"); pats.add("$cpId-ssaid") }
        if ("data" in parts) pats.add("$cpId-data.tar*")
        if (pats.isEmpty()) return
        val script = buildString {
            append("D=${Root.esc(dir)}; rm -f")
            for (p in pats) append(" \"\$D\"/$p")
            append("; left=\$(ls -1A \"\$D\" 2>/dev/null); ")
            append("if [ -z \"\$left\" ] || [ \"\$left\" = \"AppBackup.Info\" ]; then rm -rf \"\$D\"; fi")
        }
        Root.su(script)
    }

    /** 应用当前在磁盘上的各分区大小（字节），key: apk/user/data/media */
    fun appPartSizes(userId: Int, pkg: String): Map<String, Long> {
        val map = linkedMapOf("apk" to 0L, "user" to 0L, "data" to 0L, "media" to 0L)
        val q = Root.esc(pkg)
        // 安装包：pm path 列出的 base/split 文件 + obb
        val apkOut = Root.su(
            "pm path --user $userId $q 2>/dev/null | sed 's/^package://'" +
                " | xargs -r stat -c%s 2>/dev/null"
        )
        for (l in apkOut) map["apk"] = (map["apk"] ?: 0L) + (l.trim().toLongOrNull() ?: 0L)
        val du = Root.su(
            // 大目录（微信等）du 可能跑很久，兜底限时 60 秒，避免 root 调用挂死；
            // 正常情况下几秒内返回，界面侧另有 10 秒降级显示
            "timeout 60 du -sk /data/user/$userId/$q /data/user_de/$userId/$q" +
                " /sdcard/Android/data/$q /sdcard/Android/media/$q /sdcard/Android/obb/$q 2>/dev/null"
        )
        for (line in du) {
            val parts = line.trim().split(Regex("\\s+"), 2)
            val kb = parts.getOrNull(0)?.toLongOrNull() ?: continue
            val path = parts.getOrNull(1) ?: continue
            val key = when {
                path.contains("/obb/") -> "apk"
                path.contains("/Android/data/") -> "data"
                path.contains("/Android/media/") -> "media"
                else -> "user"
            }
            map[key] = (map[key] ?: 0L) + kb * 1024
        }
        return map
    }

    /** 某次备份各部分(apk/user/data/media)的压缩包总大小（字节） */
    fun backupPartSizes(pkg: String, cpId: String): Map<String, Long> {
        val dir = "${backupHome()}/AppBackup/$pkg"
        val out = Root.su(
            "cd ${Root.esc(dir)} 2>/dev/null && for f in $cpId-*.tar*; do " +
                "[ -f \"\$f\" ] && echo \"\$f \$(stat -c%s \"\$f\")\"; done"
        )
        val map = linkedMapOf("apk" to 0L, "user" to 0L, "data" to 0L, "media" to 0L)
        for (line in out) {
            val sp = line.lastIndexOf(' ')
            if (sp <= 0) continue
            val name = line.substring(0, sp)
            val size = line.substring(sp + 1).trim().toLongOrNull() ?: continue
            val key = when {
                name.contains("-apk.") || name.contains("-apk_obb.") -> "apk"
                name.contains("-user.") || name.contains("-user_de.") -> "user"
                name.contains("-data.") -> "data"
                name.contains("-media.") -> "media"
                else -> continue
            }
            map[key] = (map[key] ?: 0L) + size
        }
        return map
    }

    fun setBackupNote(pkg: String, note: String) {
        val p = "${backupHome()}/AppBackup/$pkg/AppBackup.Info"
        val raw = readBackupInfoRaw(pkg)
        val json = try {
            val o = if (raw != null) JSONObject(raw) else JSONObject()
            o.put("note", note)
            if (!o.has("name")) o.put("name", pkg)
            o.toString()
        } catch (t: Throwable) {
            """{"name":"${jsonEscape(pkg)}","note":"${jsonEscape(note)}"}"""
        }
        Root.su("printf '%s' ${Root.esc(json)} > ${Root.esc(p)}")
    }

    /** 设置某次备份(cpId)的自定义名称；note 为空时清除 */
    fun setBackupCpNote(pkg: String, cpId: String, note: String) {
        val p = "${backupHome()}/AppBackup/$pkg/AppBackup.Info"
        val raw = readBackupInfoRaw(pkg)
        val json = try {
            val o = if (raw != null) JSONObject(raw) else JSONObject()
            if (!o.has("name")) o.put("name", pkg)
            val cn = if (o.has("cpNotes")) o.getJSONObject("cpNotes") else JSONObject()
            if (note.isEmpty()) cn.remove(cpId) else cn.put(cpId, note)
            o.put("cpNotes", cn)
            o.toString()
        } catch (t: Throwable) {
            val cnObj = JSONObject()
            if (note.isNotEmpty()) cnObj.put(cpId, note)
            """{"name":"${jsonEscape(pkg)}","cpNotes":$cnObj}"""
        }
        Root.su("printf '%s' ${Root.esc(json)} > ${Root.esc(p)}")
    }

    // ---------------- 文件备份 ----------------

    data class FsItem(val path: String, val name: String, val isDir: Boolean)

    fun listDir(path: String): List<FsItem> {
        val p = if (path.isEmpty()) "/sdcard" else path
        val out = Root.su("ls -1Ap ${Root.esc(p)} 2>/dev/null")
        val items = ArrayList<FsItem>()
        for (line in out) {
            if (line.isBlank()) continue
            val isDir = line.endsWith("/")
            val name = line.trimEnd('/')
            if (name == "." || name == "..") continue
            items.add(FsItem(p.trimEnd('/') + "/" + name, name, isDir))
        }
        return items.sortedWith(compareBy({ !it.isDir }, { it.name.lowercase() }))
    }

    fun backupFiles(sources: List<String>, onLine: (String) -> Unit): Boolean {
        val outDir = "${backupHome()}/FileBackup"
        val cmds = ArrayList<String>()
        cmds.add(ENV())
        cmds.add("compress_init ${Root.esc(Prefs.backupExt)} ${Prefs.compressLevel}")
        for (s in sources) {
            cmds.add("file_backup ${Root.esc(s)} ${Root.esc(outDir)}")
        }
        var failed = false
        val ok = Root.suLines(cmds) { line ->
            if (line.startsWith("!!") || line.contains("错误")) failed = true
            onLine(line)
        }
        return ok && !failed
    }

    fun restoreFile(archive: String, targetDir: String, onLine: (String) -> Unit): Boolean {
        val cmds = listOf(ENV(), "file_restore ${Root.esc(archive)} ${Root.esc(targetDir)}")
        var failed = false
        val ok = Root.suLines(cmds) { line ->
            if (line.startsWith("!!") || line.contains("错误")) failed = true
            onLine(line)
        }
        return ok && !failed
    }
}
