# 鼠音 (Shuyin)

> 作者：**白玖**  
> 一款极简、无推流、无广告、无后台常驻的私人抖音分享聊天 App。好友无需下载抖音、无需注册账号，即可在清爽的聊天流里直接观看带封面预览的无水印抖音视频与图文作品。

## 功能特性

- **极简聊天流**：支持文字、图片（端侧自动压缩上传）与抖音作品封面预览卡片；前台 WebSocket 实时秒收，退出后零后台常驻。
- **抖音一键投递**：在抖音 App 中点击「分享 → 更多 → 鼠音」，选择频道并可选附带一句留言，一键投递。
- **纯净全屏播放器**：基于 Android Media3 (ExoPlayer)，支持双击暂停、进度条拖拽、0.75x–2.0x 倍速、横竖屏切换，以及图文多图滑动 + BGM 播放。
- **历史视频自动续期**：若旧视频播放直链过期，播放器自动静默刷新云端直链，几周前发过的视频也能正常观看。
- **链接快播 + 剪贴板识别**：复制微信/QQ 里的抖音分享口令后打开鼠音，顶部自动轻提示一键播放。
- **轻量多频道扩展**：输入昵称 + 房间暗号即可创建或加入频道，后续随时拉更多朋友进来。
- **0 元免费云端全托管**：基于 Supabase 免费版（Postgres + Storage + Realtime + Edge Functions）+ GitHub Actions 每日自动保活；后续抖音若改接口，仅需更新云端函数，好友无需重装 APK。

---

## 目录结构

```text
shuyin-app/
├── supabase/
│   ├── config.toml
│   ├── migrations/001_init.sql             # 建表、RLS、Realtime、图片存储桶与保活 RPC
│   └── functions/
│       ├── parse-douyin/index.ts           # 抖音短链/视频/图集云端解析函数
│       └── health/index.ts                 # 保活健康检查函数
├── android/                                # 原生 Android 客户端 (Kotlin + Compose + Media3)
└── .github/workflows/
    ├── build-android-apk.yml               # 云端自动构建 Release APK
    └── keep-supabase-alive.yml             # 每天定时保活防 7 天休眠
```

---

## 快速部署（全程免费，约 10 分钟）

### 1. 初始化 Supabase 云端

1. 打开 [Supabase](https://supabase.com/) 并新建一个免费项目（Region 建议选 `Singapore` 或 `Northeast Asia (Tokyo)`，国内直连延迟较低）。
2. 进入项目左侧 **SQL Editor**，新建查询，完整粘贴 [001_init.sql](supabase/migrations/001_init.sql) 的内容并点击 **Run**。
3. 在项目 **Settings → API** 中记下两项信息：
   - **Project URL**（形如 `https://xxxx.supabase.co`）
   - **anon public key**
4. 部署两个 Edge Functions（任选一种方式）：
   - **方式 A（推荐，使用 CLI）**：
     ```powershell
     npx supabase login
     npx supabase link --project-ref <你的项目Ref>
     npx supabase functions deploy parse-douyin --no-verify-jwt
     npx supabase functions deploy health --no-verify-jwt
     ```
   - **方式 B（网页控制台）**：在 Supabase 左侧 **Edge Functions** 中依次新建 `parse-douyin` 和 `health`，粘贴对应 `index.ts` 代码并部署（记得关闭 JWT 校验）。

### 2. 云端自动编译 APK 并开启每日保活

1. 将本仓库推送到你的 GitHub（公开或私有仓库均可）。
2. 在 GitHub 仓库的 **Settings → Secrets and variables → Actions** 中新增两个 Repository secrets：
   - `SHUYIN_SUPABASE_URL`：填入你的 Supabase Project URL
   - `SHUYIN_SUPABASE_ANON_KEY`：填入你的 Supabase anon public key
3. 进入仓库的 **Actions** 页：
   - 点击 **Build Shuyin Android APK → Run workflow**，等待约 2–3 分钟，完成后在底部 **Artifacts** 下载 `shuyin-android-apk` 解压即可得到安装文件（已自动预置云端配置，好友装完零配置直接用）。
   - **Keep Supabase Alive** 会每天自动运行一次，防止免费项目休眠。

### 3. 日常使用

1. 你先打开「鼠音」，起一个称呼，点右下角 **+** 创建一个频道（例如暗号 `shuyin88`，名称 `摸鱼专递`）。
2. 把 APK 和暗号发给好友：好友安装打开 → 填一个称呼 → 输入暗号 `shuyin88` 加入频道。
3. 以后刷抖音看到好玩的视频，直接点 **分享 → 更多 → 鼠音**，选频道一键投递即可！

---

## 本地编译（可选）

如果本机已安装 JDK 17、Android SDK 与 Gradle 8.9，可在 `android/local.properties` 中添加：

```properties
sdk.dir=D\:\\Android
SHUYIN_SUPABASE_URL=https://xxxx.supabase.co
SHUYIN_SUPABASE_ANON_KEY=你的anon_key
```

然后执行 `gradle assembleRelease` 即可在 `android/app/build/outputs/apk/release/` 下产出 APK。
