# 萌新小莫 root 备份脚本（重写版，兼容旧备份目录结构）
export TMPDIR=/data/local/tmp

_alias() { whence "$1" >/dev/null 2>&1 || alias "$1"="$MX_BB $1"; }
for a in unzip realpath find awk grep killall stat sed sort head tail; do _alias "$a"; done
# 统一用 busybox tar：部分机型(如 Android 10 虚拟机)的系统 tar 遇到超过 100 字节的文件名会报错并漏备
# 这里用变量而不是 alias：libsu 把「. rc.sh; 命令」作为同一行解析，alias 对同一行后续内容不生效
TAR="$MX_BB tar"
zstd(){ "$MX_ZSTD" -T0 -qr --ultra --priority=rt "$@"; }

SDK_INT=$(getprop ro.build.version.sdk)
if [ "$SDK_INT" -ge 34 ] 2>/dev/null; then
	alias pm_install='pm install -r -t -d -i com.android.vending --bypass-low-target-sdk-block'
	alias pm_create='pm install-create -r -t -d -i com.android.vending --bypass-low-target-sdk-block'
else
	alias pm_install='pm install -r -t -d -i com.android.vending'
	alias pm_create='pm install-create -r -t -d -i com.android.vending'
fi

#1 用户ID
#2 备份目录
#3 =1?备份:恢复
#4 =1?兼容模式:默认模式
app_init(){
	sd_android=/data/media/$1/Android
	[ "$1" -eq 0 ] && [ ! -d "$sd_android" ] && sd_android=$(realpath /sdcard)/Android
	[ ! -d "$sd_android" ] && echo '!!未找到用户存储:'$1 && return 1

	if [ "$1" -eq 0 ]; then
		pm_path(){ pm path "$_APP_PKG"; }
	else
		pm_path(){ pm path --user "$_USER_ID" "$_APP_PKG"; }
	fi

	if [ "$3" -eq 1 ]; then
		apk(){ backup_apk && backup apk_obb; }
		data(){ backup data cache; }
		user(){ backup user lib oat cache code_cache no_backup && backup user_de lib oat cache code_cache no_backup; }
		media(){ backup media; }
	else
		apk(){ restore_apk && restore apk_obb; }
		data(){ restore data; }
		user(){ restore_user && restore user_de 1; }
		media(){ restore media; }
		if [ "$4" -eq 1 ]; then
			install_apk(){ cat "$1" | pm_install --user "$_USER_ID" -S $(stat -c%s "$1") 2>&1; }
			install_apks(){ cat "$2" | pm install-write -S $(stat -c%s "$2") "$1" "${2##*/}" - 2>&1; }
		else
			install_apk(){ pm_install --user "$_USER_ID" "$1" 2>&1; }
			install_apks(){ pm install-write "$1" "${2##*/}" "$2" 2>&1; }
		fi
	fi

	_USER_ID=$1
	_BACKUP_HOME=$2
}

#1 压缩包后缀
#2 压缩等级1~19，默认3
compress_init(){
	local format=$(parse_ext "$1")
	[ -z "$format" ] && echo '!!未知备份格式:'$1 && return 1
	if [ "$format" = tar ]; then
		compress_to_file='-f'
	else
		local level=$2
		[ -z "$level" ] && level=3
		[ "$level" -gt 19 ] 2>/dev/null && level=19
		[ "$level" -lt 1 ] 2>/dev/null && level=1
		compress_to_file="| zstd -$level --format=$format -fo"
	fi
	[ ! -f "$_BACKUP_HOME/.nomedia" ] && {
		mkdir -p "$_BACKUP_HOME"
		touch "$_BACKUP_HOME/.nomedia"
	}
	_BACKUP_EXT=$1
}

#1 绝对路径/tar选项
#2 输出路径
#...3 tar排除
compress(){
	local file=$2
	local exclude tar_opts
	if [ "${1#/}" = "$1" ]; then
		tar_opts=$1
		exclude=$3
	else
		local dir=${1%/*} path=${1##*/}
		tar_opts="-C '$dir' '$path'"
		shift 2
		while [ $# -ge 1 ]; do
			exclude="$exclude --exclude='$path/$1'"
			shift 1
		done
	fi
	eval "$TAR -c $tar_opts $exclude $compress_to_file '$file'"
	[ $? -ne 0 ] && echo '错误' && return 1
	echo '完成'
}

#1 压缩包路径
#2 解压路径
#3 tar选项
decompress(){
	local format=$(parse_ext "$1")
	[ -z "$format" ] && echo '!!未知备份格式:'$1 && return 1
	[ -d "$2" ] || mkdir -p "$2"
	if [ "$format" = tar ]; then
		$TAR $3 -xC "$2" -f "$1"
	else
		zstd --format=$format -dc "$1" | $TAR $3 -xC "$2"
	fi
}

backup_apk(){
	echo_n '备份apk:'
	local tar_opts val _C dir
	for val in $(pm_path 2>/dev/null); do
		val=${val#*:}
		case "$val" in
			/data/*) ;;
			*) unzip -lqq "$val" classes.dex >/dev/null 2>&1 || { echo '跳过'; return; } ;;
		esac
		dir=${val%/*}
		if [ "$_C" != "$dir" ]; then
			_C=$dir
			tar_opts="$tar_opts -C '$dir' '${val##*/}'"
		else
			tar_opts="$tar_opts '${val##*/}'"
		fi
	done
	[ -n "$tar_opts" ] || { echo '!!未找到安装目录:'$_APP_PKG; return 1; }
	rm -f "${CP_prefix}apk.tar"*
	compress "$tar_opts" "${CP_prefix}apk${_BACKUP_EXT}"
}

#1 备份
#...2 tar排除
backup(){
	echo_n "备份$1:"
	eval "local path=\$app_$1_path"
	[ -d "$path" ] || { echo '跳过'; return; }
	rm -f "$CP_prefix${1}.tar"*
	local file=$CP_prefix$1$_BACKUP_EXT
	shift 1
	compress "$path" "$file" "$@"
}

restore_apk(){
	echo_n '恢复apk:'; not_file "$apk_CP" '跳过' && return
	rm -f "$TMPDIR/"*.apk
	decompress "$apk_CP" "$TMPDIR"; local S=$?
	if [ $S -eq 0 ]; then
		local out apks=$(find "$TMPDIR" -maxdepth 1 -name '*.apk' -type f)
		case $(echo "$apks" | grep -c .) in
			0) echo '没有apk！';;
			1) echo_n '安装apk:'; out=$(install_apk "$apks"); S=$?;;
			*)
				echo_n '安装split apk:'
				local session=$(pm_create --user "$_USER_ID" | grep -o '[0-9]*')
				[ -z "$session" ] && echo '!!无法创建安装会话' && return 1
				local apk
				for apk in $apks; do
					out=$(install_apks "$session" "$apk"); S=$?
					[ $S -ne 0 ] && { pm install-abandon "$session" >/dev/null 2>&1; break; }
				done
				[ $S -eq 0 ] && { out=$(pm install-commit "$session" 2>&1); S=$?; }
		;;
		esac
	fi
	[ $S -ne 0 ] && echo "错误:$out" && return 1
	stop_app(){ return; }
	echo '完成'
}

#1 名称
#2 -n 恢复selinux安全上下文
restore(){
	echo_n "恢复$1:"; eval "local CP=\$$1_CP"
	not_file "$CP" '跳过' && return
	get_app_uid || { [ -n "$FORCE_RESTORE" ] || return 1; echo '!!uid获取失败，强制继续'; }
	stop_app
	eval "local path=\$app_$1_path"
	mv "$path" "${path}_old" 2>/dev/null
	if decompress "$CP" "${path%/*}" -o; then
		rm -rf "${path}_old"
		[ -n "$app_uid" ] && [ -e "$path" ] && chown -hR "$app_uid:$app_uid" "$path"
		[ -n "$2" ] && recon "$path"
		echo '完成'
	elif [ -n "$FORCE_RESTORE" ]; then
		# 强制恢复：保留已写入的数据，尽量修复属主与安全上下文，不回滚
		mkdir -p "$path"
		[ -n "$app_uid" ] && [ -e "$path" ] && chown -hR "$app_uid:$app_uid" "$path"
		[ -n "$2" ] && recon "$path"
		rm -rf "${path}_old"
		echo '完成(强制)'
	else
		rm -rf "$path"
		mv "${path}_old" "$path" 2>/dev/null
		echo '错误'; return 1
	fi
}

restore_user(){
	echo_n '恢复user:'; not_file "$user_CP" '跳过' && return
	get_app_uid || { [ -n "$FORCE_RESTORE" ] || return 1; echo '!!uid获取失败，强制继续'; }
	stop_app
	local app_lib=$app_user_path/lib
	[ -h "$app_lib" ] && local app_libD=$(realpath "$app_lib")

	local old="${app_user_path}_old"
	mv "$app_user_path" "$old" 2>/dev/null
	if decompress "$user_CP" "${app_user_path%/*}" -o; then
		rm -rf "$old"
		[ -d "$app_user_path" ] || mkdir -p "$app_user_path"
		[ -n "$app_libD" ] && ln -s "$app_libD" "$app_lib"
		[ -n "$app_uid" ] && [ -e "$app_user_path" ] && chown -hR "$app_uid:$app_uid" "$app_user_path"
		recon "$app_user_path"
		echo '完成'
	elif [ -n "$FORCE_RESTORE" ]; then
		# 强制恢复：保留已写入的数据，不回滚；目标目录缺失时补建
		mkdir -p "$app_user_path"
		[ -n "$app_uid" ] && [ -e "$app_user_path" ] && chown -hR "$app_uid:$app_uid" "$app_user_path"
		recon "$app_user_path"
		rm -rf "$old"
		echo '完成(强制)'
	else
		rm -rf "$app_user_path"
		mv "$old" "$app_user_path" 2>/dev/null
		echo '错误'; return 1
	fi
}

#1 应用包名
#2 CPId|压缩包前缀
app_path_init(){
	echo '开始:'$1
	_APP_PKG=$1
	_CPId=$2
	app_data_path=$sd_android/data/$_APP_PKG
	app_apk_obb_path=$sd_android/obb/$_APP_PKG
	app_media_path=$sd_android/media/$_APP_PKG

	app_user_path=/data/user/$_USER_ID/$_APP_PKG
	app_user_de_path=/data/user_de/$_USER_ID/$_APP_PKG
	save_path=$_BACKUP_HOME/AppBackup/$_APP_PKG
	CP_prefix=$save_path/$_CPId-
}

#1 包名
#2 CPId
#3 应用备份模式
app_backup(){
	app_path_init "$1" "$2"
	[ -d "$save_path" ] || mkdir -p "$save_path"
	killall -s STOP "$_APP_PKG" 2>/dev/null
	eval "$3"
	local S=$?
	killall -s CONT "$_APP_PKG" 2>/dev/null
	[ $S -ne 0 ] && echo '备份错误' && return 1
	backup_ssaid
	echo '备份完成'
}

#1 包名
#2 CPId
#3 应用恢复模式
app_restore(){
	app_path_init "$1" "$2"

	local f n='*'
	for f in "$CP_prefix"*.tar*; do
		[ -f "$f" ] || continue
		n=${f##*${2}-}
		n=${n%.tar*}
		eval "${n}_CP='$f'"
	done
	[ "$n" = '*' ] && echo '!!未找到备份:'$_CPId && return 1

	stop_app(){
		am force-stop --user "$_USER_ID" "$_APP_PKG"
		stop_app(){ return; }
	}

	eval "$3"
	local S=$?
	unset app_uid apk_CP apk_obb_CP user_CP user_de_CP data_CP media_CP
	rm -f "$TMPDIR/"*.apk
	[ $S -ne 0 ] && echo '恢复错误' && return 1
	echo '恢复完成'
}

# ---------- SSAID ----------
# Android 8+ 的 SSAID 存在 /data/system/users/<user>/settings_ssaid.xml。
# 兼容两种写法：AOSP 单行 <setting id=".." name="pkg" value=".." ... />
# 和 ColorOS 多行（id-long / name 是数字 / package 才是包名）。
# 备份只存 value；恢复改回原值后需要重启 system_server 才会重新加载。
ssaid_file(){ echo "/data/system/users/$_USER_ID/settings_ssaid.xml"; }

# 新版 SettingsProvider 的 settings_ssaid.xml 是 ABX 二进制 XML（文件头 ABX），
# 需要系统自带的 abx2xml / xml2abx 转成文本再改，否则 cat/grep 全是乱码。
ssaid_is_abx(){ [ "$(head -c 3 "$1" 2>/dev/null)" = "ABX" ]; }

ssaid_to_text(){
	if ssaid_is_abx "$1"; then
		command -v abx2xml >/dev/null 2>&1 || return 2
		abx2xml "$1" "$2" >/dev/null 2>&1 || return 3
	else
		cp -f "$1" "$2" || return 4
	fi
}

# 把多行 <setting .../> 合并成单条记录后再解析：
# AOSP 单行、ColorOS 多行（id-long / name 是数字 / 包名在 package 属性）都能命中
ssaid_value(){
	"$MX_BB" awk -v pkg="$1" '
		{ L[NR]=$0 }
		END{
			n=0
			for(i=1;i<=NR;i++){
				l=L[i]
				if (l ~ /<setting/ && l !~ /<settings/) {
					while (i<NR && L[i] !~ /\/>/) { i++; l = l " " L[i] }
				}
				n++; R[n]=l
			}
			for(j=1;j<=n;j++){
				if (R[j] ~ ("name=\"" pkg "\"") || R[j] ~ ("package=\"" pkg "\"")) {
					if (match(R[j], /value="[^"]*"/)) {
						print substr(R[j], RSTART+7, RLENGTH-8)
						exit
					}
				}
			}
		}
	' "$2" 2>/dev/null
}

backup_ssaid(){
	local f=$(ssaid_file) tex=/data/local/tmp/mx_ssaid.xml v
	[ -f "$f" ] || return 0
	if ! ssaid_to_text "$f" "$tex"; then
		echo '!!ssaid:读取失败(ABX需要系统abx2xml)'
		rm -f "$tex"
		return 0
	fi
	v=$(ssaid_value "$_APP_PKG" "$tex")
	rm -f "$tex"
	[ -n "$v" ] || return 0
	# 值交给 Kotlin 写进 AppBackup.Info，不额外生成文件
	echo "ssaid:$_APP_PKG:$v"
}

ssaid_restore_value(){
	local pkg="$1" v="$2" f=$(ssaid_file) cur isabx=0
	local tin=/data/local/tmp/mx_ssaid_in.xml tout=/data/local/tmp/mx_ssaid_out.xml tabx=/data/local/tmp/mx_ssaid_out.abx
	[ -n "$pkg" ] && [ -n "$v" ] || return 0
	[ -f "$f" ] || { echo '!!ssaid:找不到settings_ssaid.xml'; return 1; }

	if ssaid_is_abx "$f"; then
		isabx=1
		if ! command -v abx2xml >/dev/null 2>&1 || ! command -v xml2abx >/dev/null 2>&1; then
			echo '!!ssaid:缺少abx2xml/xml2abx，无法还原'
			return 1
		fi
		abx2xml "$f" "$tin" >/dev/null 2>&1 || { echo '!!ssaid:abx2xml失败'; return 1; }
	else
		cp -f "$f" "$tin" || { echo '!!ssaid:读取失败'; return 1; }
	fi

	cur=$(ssaid_value "$pkg" "$tin")
	if [ "$cur" = "$v" ]; then
		rm -f "$tin" "$tout" "$tabx"
		echo 'ssaid:已是原值'
		return 0
	fi

	"$MX_BB" awk -v pkg="$pkg" -v val="$v" '
		{ L[NR]=$0 }
		END{
			n=0
			for(i=1;i<=NR;i++){
				l=L[i]
				if (l ~ /<setting/ && l !~ /<settings/) {
					while (i<NR && L[i] !~ /\/>/) { i++; l = l " " L[i] }
				}
				n++; R[n]=l
			}
			maxid=-1
			for(j=1;j<=n;j++){
				if (R[j] ~ /id-long="[0-9]+"/) {
					match(R[j], /id-long="[0-9]+"/)
					id=substr(R[j],RSTART+9,RLENGTH-10)+0
					if(id>maxid) maxid=id
				} else if (R[j] ~ / id="[0-9]+"/) {
					match(R[j], / id="[0-9]+"/)
					id=substr(R[j],RSTART+5,RLENGTH-6)+0
					if(id>maxid) maxid=id
				}
			}
			done=0
			for(j=1;j<=n;j++){
				l=R[j]
				if (l ~ /<setting/ && (l ~ ("name=\"" pkg "\"") || l ~ ("package=\"" pkg "\""))) {
					if (l ~ /value="/) { sub(/value="[^"]*"/, "value=\"" val "\"", l); done=1 }
					# value 和 defaultValue 一起改，系统重新生成/比对时才会认这个值
					if (l ~ /defaultValue="/) sub(/defaultValue="[^"]*"/, "defaultValue=\"" val "\"", l)
				}
				if (l ~ /<\/settings>/ && !done) {
					print "  <setting id=\"" (maxid+1) "\" name=\"" pkg "\" value=\"" val "\" package=\"" pkg "\" defaultValue=\"" val "\" />"
					done=1
				}
				print l
			}
		}
	' "$tin" > "$tout"
	if [ ! -s "$tout" ] || ! grep -Fq "$v" "$tout"; then
		rm -f "$tin" "$tout" "$tabx"
		echo "!!ssaid:写入失败 pkg=$pkg val=$v cur=$cur"
		return 1
	fi

	# 改系统文件前留底，出问题可恢复
	cp -f "$f" /data/local/tmp/settings_ssaid.bak 2>/dev/null
	if [ $isabx -eq 1 ]; then
		if ! xml2abx "$tout" "$tabx" >/dev/null 2>&1 || [ ! -s "$tabx" ]; then
			rm -f "$tin" "$tout" "$tabx"
			echo '!!ssaid:xml2abx失败'
			return 1
		fi
		cat "$tabx" > "$f"
	else
		cat "$tout" > "$f"
	fi
	rm -f "$tin" "$tout" "$tabx"
	chown system:system "$f" 2>/dev/null
	chmod 600 "$f"
	restorecon "$f" 2>/dev/null
	echo 'ssaid:已还原(重启系统界面后生效)'
}

get_app_uid(){
	[ -n "$app_uid" ] && return
	app_uid=$(stat -c%u "$app_user_path" 2>/dev/null) \
		&& [ -n "$app_uid" ] && [ "$app_uid" != 0 ] && return
	app_uid=$(cat /config/sdcardfs/$_APP_PKG/appid 2>/dev/null) \
		&& app_uid=$_USER_ID$app_uid && return
	app_uid=$(grep -o "^$_APP_PKG [0-9]*" /data/system/packages.list 2>/dev/null) \
		&& app_uid=$_USER_ID${app_uid#* } && return
	# 兜底：应用目录缺失时从 pm / dumpsys 解析 uid（force 恢复常见场景）
	app_uid=$(pm list packages -U --user "$_USER_ID" 2>/dev/null \
		| sed -n "s/^package:$_APP_PKG uid:\([0-9][0-9]*\).*/\1/p" | head -1)
	[ -n "$app_uid" ] && return
	app_uid=$(dumpsys package "$_APP_PKG" 2>/dev/null \
		| sed -n 's/.*userId=\([0-9][0-9]*\).*/\1/p' | head -1)
	[ -n "$app_uid" ] && return
	echo '!!应用uid获取失败:'$_APP_PKG; return 1
}

echo_n(){ printf '%s' "$*"; }
parse_ext(){
	case "$1" in
		*.tar) echo 'tar';;
		*.tar.gz) echo 'gzip';;
		*.tar.xz) echo 'xz';;
		*.tar.zst) echo 'zstd';;
		*.tar.lz4) echo 'lz4';;
	esac
}
recon(){
	restorecon -F "$1" 2>/dev/null
	local ctx=$(/system/bin/ls -Zd "$1" 2>/dev/null | awk '{print $1}')
	[ -n "$ctx" ] && /system/bin/chcon -R "${ctx%:c*}" "$1" 2>/dev/null
}
not_file(){
	[ ! -f "$1" ] && { [ $# -lt 2 ] || echo "$2"; }
}

# ---------- 文件备份 ----------
#1 源路径(绝对)
#2 输出目录
file_backup(){
	local src=$1 outdir=$2
	[ -e "$src" ] || { echo '!!文件不存在:'$src; return 1; }
	[ -d "$outdir" ] || mkdir -p "$outdir"
	local name=${src%/}; name=${name##*/}
	local dir=${src%/*}; [ "$dir" = "$src" ] && dir=/
	echo_n "备份文件:$name:"
	compress "-C '$dir' '$name'" "$outdir/$name${_BACKUP_EXT}"
}

#1 压缩包
#2 目标目录
file_restore(){
	echo_n '恢复文件:'
	decompress "$1" "$2" && echo '完成'
}

echo '0'
