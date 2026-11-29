# 小莫备份工具

一个免费、无广告的 Android 应用备份工具，支持备份和恢复应用的 APK 与数据（需 Root）。

## 功能

- 备份应用 APK、数据（apk / user / data / media 分区可选）
- 自动备份/恢复 SSAID（有记录的应用会打标签）
- 支持备份其他用户/多开空间下的应用
- 备份到 SD 卡、OTG（U 盘）
- 备份记录自定义备注名
- 局域网互传：同一 WiFi 下两台手机直接互传备份，无需数据线
- 应用列表搜索、排序、显示系统应用
- 内置新手教程与常见问题提示
- 最低支持 Android 8，兼容最新 Android 版本

## 使用说明

1. 手机需已获取 Root 权限（Magisk / KernelSU 等）
2. 首次启动按新手教程设置备份目录（注意选择 AppBackup 所在的那一层目录，不要选进 AppBackup 里面）
3. 主页点击应用即可备份，长按备份记录可恢复或修改备注
4. 恢复时请勿随意修改备份文件名，否则无法识别

备份数据保存在 `备份目录/AppBackup/包名/` 下，采用 tar + zstd 压缩。

## 编译

需要 JDK 21、Android SDK 34、Gradle 8.10.2。

```bash
gradle assembleRelease
```

产物位于 `app/build/outputs/apk/release/app-release.apk`（使用 debug 密钥签名，如需分发请自行配置正式签名）。

## 技术栈

- Kotlin + AndroidX，minSdk 26 / targetSdk 34
- Root 执行：[libsu](https://github.com/topjohnwu/libsu)
- 备份归档：busybox / tar / zstd

## 开源协议

本项目基于 [Apache License 2.0](LICENSE) 开源。
