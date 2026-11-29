package r2ixzp.toolkit

import android.graphics.drawable.Drawable

@Suppress("DEPRECATION")
data class AppEntry(
    val pkg: String,
    var label: String = "",
    var versionName: String = "",
    var versionCode: Long = 0,
    var isSystem: Boolean = false,
    var isFrozen: Boolean = false,
    var installed: Boolean = true,
    var firstInstall: Long = 0,
    var lastUpdate: Long = 0,
    var backupCount: Int = 0,
    var icon: Drawable? = null,
    var checked: Boolean = false,
    var hasSsaid: Boolean = false
) {
    val displayLabel: String get() = label.ifEmpty { pkg }
}

data class BackupEntry(
    val pkg: String,
    var name: String = "",
    var note: String = "",
    var versionName: String = "",
    var versionCode: Int = 0,
    var backupTime: Long = 0,
    val cpIds: MutableList<String> = mutableListOf(),
    /** 每次备份实际存在的分区：cpId -> {apk,user,data,media} */
    val cpParts: MutableMap<String, MutableSet<String>> = mutableMapOf(),
    /** 每次备份是否包含 SSAID：cpId -> true */
    val cpSsaid: MutableMap<String, Boolean> = mutableMapOf(),
    /** 每次备份独立的自定义名称：cpId -> 备注 */
    val cpNotes: MutableMap<String, String> = mutableMapOf()
) {
    fun cpNote(cpId: String): String = cpNotes[cpId].orEmpty()
    val displayName: String get() = name.ifEmpty { pkg }
    val latestCpId: String get() = cpIds.maxOrNull() ?: ""
}
