package r2ixzp.toolkit

import android.content.Context
import android.os.Build
import java.io.File

/**
 * 运行环境：
 * busybox / zstd 以 lib*.so 形式打进 APK 的 lib/<abi>/，
 * 安装后就是 nativeLibraryDir 下的可执行文件，直接按路径调用，不再复制到 /data/local/tmp。
 * 少数机型 root 域不允许执行 apk 目录时，自动回退到 /data/local/tmp/mxtoolkit。
 */
object Env {
    private const val ENV_VERSION = "14"
    private const val MARK = "env_dir.txt"

    @Volatile var binDir: String = "/data/local/tmp/mxtoolkit"
    @Volatile var rcPath: String = "$binDir/rc.sh"

    fun bb(): String = "$binDir/libbusybox.so"
    fun zstd(): String = "$binDir/libzstd.so"

    /** 每次执行备份/恢复前注入的环境：脚本变量 + source rc.sh */
    fun envPrefix(): String =
        "export MX_BB='${bb()}'; export MX_ZSTD='${zstd()}'; . '${rcPath}' >/dev/null 2>&1"

    /** 进程启动时从 files/env_dir.txt 恢复上次选定的目录 */
    fun init(ctx: Context) {
        val f = File(ctx.filesDir, MARK)
        if (!f.isFile) return
        val p = f.readText().trim().split('|')
        if (p.size >= 3 && p[0] == ENV_VERSION) {
            binDir = p[1]
            rcPath = p[2]
        }
    }

    fun isReady(ctx: Context): Boolean {
        init(ctx)
        if (!Root.isRoot) return false
        val v = Root.suString("cat '$binDir/.ver' 2>/dev/null").trim()
        return v == ENV_VERSION
    }

    fun install(ctx: Context): Boolean {
        try {
            if (!Build.SUPPORTED_ABIS.contains("arm64-v8a")) {
                Logger.log("Env.install", "unsupported abi: ${Build.SUPPORTED_ABIS.joinToString()}")
                return false
            }
            val libDir = ctx.applicationInfo.nativeLibraryDir
            // rc.sh 放应用私有目录（root 可读），也不放 /data/local/tmp
            val rc = File(ctx.filesDir, "bin/rc.sh")
            rc.parentFile?.mkdirs()
            ctx.assets.open("root_shrc.sh").use { rc.writeBytes(it.readBytes()) }

            var dir = libDir
            var log = selftest(dir, rc)
            var ok = log.contains("Zstandard", true)
            if (!ok) {
                // 回退：root 域不能执行 apk 目录时，把两个二进制复制到 tmp
                val tmp = "/data/local/tmp/mxtoolkit"
                Root.su(
                    "mkdir -p '$tmp'",
                    "cp -f '$libDir/libbusybox.so' '$tmp/libbusybox.so'",
                    "cp -f '$libDir/libzstd.so' '$tmp/libzstd.so'",
                    "chmod 755 '$tmp/libbusybox.so' '$tmp/libzstd.so'"
                )
                val log2 = selftest(tmp, rc)
                if (log2.contains("Zstandard", true)) {
                    dir = tmp
                    log = log2
                    ok = true
                }
            }
            if (!ok) {
                Logger.log("Env.install", "selftest failed: $log")
                return false
            }

            binDir = dir
            rcPath = rc.absolutePath
            Root.su("echo $ENV_VERSION > '$dir/.ver'")
            File(ctx.filesDir, MARK).writeText("$ENV_VERSION|$dir|${rc.absolutePath}")
            return true
        } catch (e: Throwable) {
            Logger.log("Env.install", e)
            return false
        }
    }

    private fun selftest(dir: String, rc: File): String {
        val cmd = "export MX_BB='$dir/libbusybox.so'; export MX_ZSTD='$dir/libzstd.so'; " +
            ". '${rc.absolutePath}' >/dev/null 2>&1; echo R=\$?; " +
            "'$dir/libbusybox.so' true 2>&1; echo M=\$?; " +
            "'$dir/libzstd.so' --version 2>&1"
        return Root.suString(cmd)
    }
}
