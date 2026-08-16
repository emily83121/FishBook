# 鱼书 (FishBook)

基于 Jetpack Compose 的 Android 文件共享工具，将本地文件夹、远程 FTP、永硕 E 盘（YS168）统一挂载为一个本机 FTP 服务器，方便在局域网内通过任意 FTP 客户端访问，内置 FTP 客户端与终端模式。

## 功能

- **FTP 服务器**：将多个挂载点聚合成一个本机 FTP 服务器（默认端口 2121），支持匿名访问
- **本地文件夹挂载**：通过 SAF（Storage Access Framework）选择文件夹，共享到局域网
- **远程 FTP 挂载**：将远程 FTP 服务器代理到局域网统一访问
- **永硕 E 盘挂载**：将 YS168 网盘挂载为 FTP 目录，支持浏览、下载、上传、重命名、删除
- **FTP 客户端**：内置 FTP 客户端，支持连接历史记录
- **终端模式**：内置终端界面

## 环境要求

- Android Studio（或命令行 Gradle）
- JDK 17
- Android SDK，compileSdk 36 / minSdk 24
- 已连接的 Android 设备或模拟器

## 构建

```bash
# 命令行构建 Debug 包
./gradlew assembleDebug
```

APK 输出路径：`app/build/outputs/apk/debug/app-debug.apk`

## 安装

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 权限说明

- `INTERNET`：FTP 服务与网络访问

## 声明

- YS168 客户端基于永硕 E 盘网页协议实现，仅供个人学习与研究使用
- FTP 服务基于 Apache FtpServer，FTP 客户端基于 Apache Commons Net

## 许可

本项目以 [MIT 许可证](LICENSE) 开源。