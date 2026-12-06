## Explainstone and Songmelyn 2.0.0

支持 Minecraft **26.1–26.1.2 / 26.2**（Fabric + NeoForge）与 **1.21–1.21.1**（Fabric + NeoForge）。

### 新增
- **高级广播发信器**：白色外壳，信号范围 **1024 格**（普通发信器 512）。配方：8 金锭 + 1 个广播发信器。

### 修复
- **独立服务端无法连接**：NeoForge 的 S2C 数据包（`speaker_audio`、`speaker_audio_chunk`、`speaker_import_reply`、`speaker_broadcast` 等）
  之前只在客户端专用类里注册，独立服务端缺少通道导致握手被拒。现在改为在两端公共网络类注册。
- **播放完不循环**：流式音频读到 EOF 时正确结束，客户端按播放模式（顺序/单曲/随机）自动续播；
  服务端广播也会在曲目播完后推进，收信端不再停在第一首。
- 文件选择器在纯 Wayland 环境改用 zenity/kdialog 原生对话框（AWT 兜底）。

### 兼容性
- 模组 id、方块 id、存档数据保持兼容
- Fabric 与 NeoForge 是两个独立 jar，不能同时放进同一个实例
- Java 25（26.x）/ Java 21（1.21）
