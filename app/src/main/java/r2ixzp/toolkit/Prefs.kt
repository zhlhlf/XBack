package r2ixzp.toolkit

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private val sp: SharedPreferences by lazy {
        App.instance.getSharedPreferences("settings", Context.MODE_PRIVATE)
    }

    var backupHome: String
        get() = sp.getString("backup_home", "/sdcard/备份工具箱") ?: "/sdcard/备份工具箱"
        set(v) = sp.edit().putString("backup_home", v).apply()

    var backupExt: String
        get() = sp.getString("backup_ext", ".tar.zst") ?: ".tar.zst"
        set(v) = sp.edit().putString("backup_ext", v).apply()

    var compressLevel: Int
        get() = sp.getInt("compress_level", 3)
        set(v) = sp.edit().putInt("compress_level", v.coerceIn(1, 19)).apply()

    var backupSelf: Boolean
        get() = sp.getBoolean("backup_self", false)
        set(v) = sp.edit().putBoolean("backup_self", v).apply()

    var displayTime: Boolean
        get() = sp.getBoolean("display_time", true)
        set(v) = sp.edit().putBoolean("display_time", v).apply()

    var displaySystemApp: Boolean
        get() = sp.getBoolean("display_system_app", false)
        set(v) = sp.edit().putBoolean("display_system_app", v).apply()

    var reverseOrder: Boolean
        get() = sp.getBoolean("reverse_order", false)
        set(v) = sp.edit().putBoolean("reverse_order", v).apply()

    var sortBy: Int
        get() = sp.getInt("sort", 0)
        set(v) = sp.edit().putInt("sort", v).apply()

    var compatibilityMode: Boolean
        get() = sp.getBoolean("compatibility_mode", false)
        set(v) = sp.edit().putBoolean("compatibility_mode", v).apply()

    var introShown: Boolean
        get() = sp.getBoolean("show_app_description", false)
        set(v) = sp.edit().putBoolean("show_app_description", v).apply()

    var tutorialShown: Boolean
        get() = sp.getBoolean("tutorial_shown", false)
        set(v) = sp.edit().putBoolean("tutorial_shown", v).apply()

    /** 权限中心是否已处理过（授权完成或用户主动跳过） */
    var permissionCenterDone: Boolean
        get() = sp.getBoolean("permission_center_done", false)
        set(v) = sp.edit().putBoolean("permission_center_done", v).apply()
}
