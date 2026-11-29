# XBack

一个免费、无广告的 Android 应用备份工具（需 Root），用来把应用本体和它的数据完整打包、随时还原。

## 备份的是哪些东西

| 分区 | 内容 |
| --- | --- |
| `apk` | 应用本体，含 Split 分包，恢复时直接装回 |
| `user` | 应用私有数据 `/data/user/0/<包名>`：账号、登录状态、存档、设置 |
| `data` | 外部数据 `Android/data/<包名>`：缓存、模型、下载的资源 |
| `media` | `Android/media/<包名>`：图片、音频等媒体文件 |

四个分区可以单独勾选，也可以全选。有 SSAID 记录的应用会自动带上 SSAID，恢复时一并写回（`value` 与 `defaultValue`），重启系统界面后生效。

## 功能

- 备份 / 恢复 apk、user、data、media 任意组合
- 自动备份 SSAID，界面上有标签提示
- 支持其他用户 / 多开空间下的应用
- 备份到 SD 卡、OTG（U 盘）
- 备份记录自定义备注名
- 应用列表搜索、排序、显示系统应用
- 最低支持 Android 8，兼容最新 Android 版本

## 使用说明

1. 手机需已获取 Root 权限（Magisk / KernelSU 等）
2. 首次启动按新手教程设置备份目录（选 `AppBackup` 所在的那一层，不要进到 `AppBackup` 里面）
3. 主页点应用即可备份，进应用详情可查看每次备份、恢复或改备注
4. 恢复时不要改备份文件名，否则无法识别

备份保存在 `备份目录/AppBackup/包名/`，采用 tar + zstd 压缩，`AppBackup.Info` 记录版本、备注和 SSAID。

## 编译

需要 JDK 17、Android SDK 34、Gradle 8.10.2：

```bash
./gradlew assembleRelease
```

签名从环境变量读取，缺省回退到工程自带的 `debug.keystore`：

```bash
KEYSTORE_FILE=/path/to/release.jks \
KEYSTORE_PASSWORD=****** \
KEY_ALIAS=youralias \
KEY_PASSWORD=****** \
./gradlew assembleRelease
```

## 发布

仓库自带手动 workflow（`.github/workflows/release.yml`）：Actions → Release APK → Run workflow，可选填 versionName / versionCode / tag，构建、校验签名后自动发布 Release。签名密钥通过仓库 Secrets 注入（`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`）。

## 技术栈

- Kotlin + AndroidX，minSdk 26 / targetSdk 34
- Root 执行：[libsu](https://github.com/topjohnwu/libsu)
- 备份归档：busybox / tar / zstd（以 `lib*.so` 形式随 APK 分发）

## 致谢

感谢小莫，XBack 的备份脚本与数据备份内核来自他最初的作品。

## 开源协议

本项目基于 [Apache License 2.0](LICENSE) 开源。
