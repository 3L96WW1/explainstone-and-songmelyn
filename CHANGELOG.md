# Changelog

### 优化
- **大幅降低服务端/客户端流量**（对齐 26.x / 1.21 的实现）：
  - 客户端按 sha1 本地缓存音频，**本地已有就不再请求**（此前同一首歌每次重播都整首重下）
  - 断点续传：请求带上已收到的分片数，中断后不必从头再来
  - 停播/切歌时发送 `CancelAudio`，服务端立刻停止下发剩余分片
  - 服务端下发改为 `TransferManager` 队列：**每 tick 48 KB 预算**，不再把整首歌塞进同一 tick
  - 导入前先 `ImportQuery`：服务端已有相同 sha1 时**一块都不用传**
  - 音频仓库改用 `ServerAudioStore`（内容寻址 + 索引 + GC），放在 `config/explainstone/audio`，
    不再跟随存档复制；旧存档里的音频启动时自动迁移


## 2.0.0 — 高级发信器 / 独立服务端修复 / 流量优化 — 高级发信器与独立服务端修复

### 新增
- **高级广播发信器**：白色外壳，信号范围 1024 格；配方 8 金锭 + 1 个广播发信器

### 修复
- 独立服务端握手失败：NeoForge 的 S2C 包改为两端公共注册（`speaker_audio` 等通道不再缺失）
- 播放结束不循环：流读到 EOF 即结束并按模式续播；广播曲目播完由服务端推进
- 纯 Wayland 下文件选择器改用 zenity/kdialog


## 1.1.0-beta+1.20.1 — Minecraft 1.20.1 / Fabric + Forge

### 重构
- 项目拆分为 `common` / `fabric` / `forge` 三个模块，共享逻辑不再依赖单一加载器
- 新增 **Forge 47.4.28+** 支持；Fabric 支持 Loader ≥ 0.16.9
- 音频改为 Minecraft SoundEngine 流式 `SoundInstance` 播放：
  - 不再创建第二套 OpenAL device/context
  - Ogg 在后台流式读取，不再整首解码成 PCM
  - 1.20.1 使用 `OggAudioStream` / `FabricSoundInstance`
- 网络层按 1.20.1 API 重写：
  - Fabric 使用 `PacketByteBuf` + `ServerPlayNetworking`
  - Forge 使用 `SimpleChannel` + `FriendlyByteBuf`
  - 使用 1.20.1 的旧网络 API，不使用 `StreamCodec` / `CustomPacketPayload`

### 同步与播放
- 本地多台讲解石播放同一首曲目时，保持公共时间轴
- 广播包包含 `session` 与 `elapsedSeconds`，新加入的收信讲解石从当前广播进度开始
- 收信进度、本地进度与暂停/恢复后的时间轴统一

### 性能
- 渲染线程不再执行 OpenAL 调用和整首音频解码
- 降低音频线程阻塞和 OpenAL 设备竞争导致的卡顿
- 播放更流畅，CPU/内存占用明显下降

### 兼容性
- 方块 id、存档中的 block entity 数据保持兼容
- 支持 Minecraft **1.20.1**（Fabric + Forge）
- Fabric 与 Forge 是两个独立 jar，不能放进同一个实例的 `mods/`
