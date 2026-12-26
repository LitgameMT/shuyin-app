package com.baijiu.shuyin.data

data class ChangelogRelease(
    val versionName: String,
    val versionCode: Int,
    val date: String,
    val title: String,
    val highlights: List<String>
)

object ChangelogData {
    val releases: List<ChangelogRelease> = listOf(
        ChangelogRelease(
            versionName = "2.3.0",
            versionCode = 19,
            date = "2026-12-26",
            title = "自定义下载路径、下载队列与进度条、电脑端一键打开文件夹",
            highlights = listOf(
                "设置中新增「下载管理」，支持分别设置视频与音频的下载保存位置（内置常用目录快捷切换 + 自定义文件夹选择器 + 一键恢复默认）",
                "全新下载队列：支持多任务排队与实时进度条、已下载大小、下载速度显示，支持取消、重试、删除与打开已完成文件",
                "电脑版「鼠音电脑版.exe」支持原生文件夹选择、流式下载进度与取消，并可在应用内一键打开视频/音频下载所在文件夹（完成记录支持在资源管理器中高亮定位文件）"
            )
        ),
        ChangelogRelease(
            versionName = "2.2.0",
            versionCode = 18,
            date = "2026-12-25",
            title = "网易云高清直链门禁、CDN 节点兜底与过期自动刷新",
            highlights = listOf(
                "设置抽屉新增「高级 · 解析口令」（仅存本机，不硬编码进安装包），支持私域朋友开启 320K 高清直链解析",
                "云端接入网易云 V3 详情与播放接口，新增 authSecret CDN 节点自动切换兜底与歌单/专辑链接拦截提示",
                "音乐直链过期（约 20 分钟）后，点播或下载时自动无感刷新最新直链；试听片段自动显眼标注「试听片段」",
                "补齐私域用途说明与频率防抖保护，零凭据入库"
            )
        ),
        ChangelogRelease(
            versionName = "2.1.0",
            versionCode = 17,
            date = "2026-12-25",
            title = "网易云音乐解析、苹果风轻简播放器与后台通知栏播控",
            highlights = listOf(
                "支持直接粘贴或分享网易云音乐链接（music.163.com / y.music.163.com / 163cn.tv），自动解析歌名、歌手、专辑封面与 MP3 直链，群聊内展示专属音乐卡片",
                "全新苹果音乐风格 × 鼠音森林配色轻量播放器：封面播放缩放动效、进度条拖动、LRC 同步歌词、列表循环/单曲循环/随机播放与悬浮迷你播放条",
                "音乐默认支持后台播放（可在播放器菜单或设置中随时关闭），接入标准 Media3 MediaSessionService，适配小米/华为/荣耀/OPPO/vivo 等国产机型通知栏、锁屏与控制中心播控",
                "支持一键下载 MP3 到手机 Music/Shuyin 或电脑 下载\\Shuyin，直连网易云 CDN 零服务器流量消耗，VIP/版权受限曲目自动友好提示"
            )
        ),
        ChangelogRelease(
            versionName = "2.0.1",
            versionCode = 16,
            date = "2026-12-22",
            title = "新增消息时间戳与时段分隔线",
            highlights = listOf(
                "根据用户反馈，每条消息气泡上方均新增发送时间戳（当天显示时:分，昨天显示昨天 时:分，更早显示日期与时间）",
                "聊天消息间隔超过 5 分钟或跨天时，自动插入居中时间分隔标签，回顾上下文更清晰",
                "群精华、查找聊天内容与全屏查看文字详情页同步显示消息发送时间"
            )
        ),
        ChangelogRelease(
            versionName = "2.0.0",
            versionCode = 15,
            date = "2026-12-13",
            title = "全端直链下载保存到本地相册（零服务器流量负担）",
            highlights = listOf(
                "手机端新增「下载视频 / 保存图集」：长按频道视频气泡或播放菜单一键保存无水印视频至系统相册 Movies/Shuyin（图集保存至 Pictures/Shuyin）",
                "智能复用本地缓存：已看过的视频优先从本地磁盘缓存直接导出，未缓存部分直连原平台 CDN 下载，完全不消耗自建服务器流量",
                "支持过期直链自动刷新重试，陈年老视频也能一键保存成功",
                "电脑端「鼠音电脑版.exe」同步支持直链一键下载到电脑「下载/Shuyin」文件夹"
            )
        ),
        ChangelogRelease(
            versionName = "1.9.3",
            versionCode = 14,
            date = "2026-12-13",
            title = "直链复制升级（替代原平台链接）",
            highlights = listOf(
                "聊天消息气泡与播放器内的链接复制全面升级为「复制直链」（直接复制无水印视频/图集直链地址，替代原抖音/B站分享页链接）",
                "优先读取本地已刷新的最新直链缓存，过期后可在播放菜单点击「刷新直链」再复制"
            )
        ),
        ChangelogRelease(
            versionName = "1.9.0",
            versionCode = 11,
            date = "2026-12-11",
            title = "撤回修复、已下载安装包复用与群成员列表",
            highlights = listOf(
                "修复消息撤回报错「List is empty」的问题，撤回后频道内实时居中显示「XX 撤回了一条消息」",
                "优化更新弹窗按钮排版，修复文字超限截断问题，跨任意版本均直接升级至最新版",
                "应用内下载安装包支持本地完整性校验与复用：已下载好的安装包若中途退出安装，下次点击直接拉起安装不再重复消耗流量",
                "群「聊天信息」页新增「群聊成员」列表，直观查看频道内所有成员",
                "全新定位升级：鼠音 — 轻量全平台聚合播放轻社交软件，抖音/B站等多平台视频聚合一处、点开即看"
            )
        ),
        ChangelogRelease(
            versionName = "1.8.0",
            versionCode = 10,
            date = "2026-12-11",
            title = "B站短链修复、深色气泡菜单、撤回、群精华与聊天搜索",
            highlights = listOf(
                "修复 B 站短链（https://b23.tv/...）被当成普通消息发出的问题，手机端与云端同步修复",
                "长按消息操作全面改版为轻量深色悬浮气泡（Popconfirm），不再霸屏弹窗",
                "新增「撤回消息」（仅本人可撤回，频道内实时同步）与「设置/取消群精华」功能",
                "频道右上角改为「···」更多按钮，点进独立「聊天信息」页，集成修改群名称、群精华、查找聊天内容",
                "新增「群精华」页面与「查找聊天内容」页面（支持关键词模糊搜索及视频/图片分类快速浏览）"
            )
        ),
        ChangelogRelease(
            versionName = "1.7.0",
            versionCode = 9,
            date = "2026-12-11",
            title = "自动/手动检查更新与双通道下载",
            highlights = listOf(
                "新增版本更新检测：打开软件自动静默检查新版本，设置抽屉内新增「检查更新」随时手动检测",
                "支持双下载通道：既可一键跳转 GitHub Releases 下载最新版（推荐，节省免费服务器流量），也支持应用内带进度条一键下载并调起安装器无缝覆盖更新",
                "鼠音项目仓库已公开并接入自动发布流水线，每次更新自动同步安卓与电脑绿色版安装包"
            )
        ),
        ChangelogRelease(
            versionName = "1.6.0",
            versionCode = 8,
            date = "2026-12-11",
            title = "抽屉设置、本地极速缓存与引用定位",
            highlights = listOf(
                "设置界面全新改版为右侧滑出抽屉，点击进入「账号信息」「更新日志」「缓存设置」独立页面",
                "版本更新后首次进入自动弹出更新公告，随时可在更新日志中回顾历史版本",
                "本地缓存全面升级：支持 512MB 视频流磁盘缓存、200MB 封面头像持久缓存，以及点赞与评论数据本地持久化，历史视频秒开、不重复转圈",
                "新增缓存管理页：分类查看视频、图片、数据缓存占用，支持分类清理与一键清空",
                "引用体验升级：点击引用块直接打开视频、全屏看图或整屏阅读文字；长按引用块弹出「定位到原文位置」，一键滚动并高亮原文"
            )
        ),
        ChangelogRelease(
            versionName = "1.5.0",
            versionCode = 7,
            date = "2026-12-10",
            title = "沉浸手势、视频锐评与 B站解析支持",
            highlights = listOf(
                "长按视频下半屏开启 2 倍速，下滑松手即可锁定 2 倍速",
                "长按视频上半屏呼出深色菜单：自由切倍速、清屏播放、自动连播、后台播放（默认关闭）",
                "双指外滑进入清屏播放（带横屏全屏、±5秒快进退与倍速底栏），双指内滑退出清屏",
                "播放页底部新增「在此处对视频锐评」，随时一键引用当前视频发到频道",
                "新增 B站（bilibili.com / b23.tv / BV号）视频无水印解析与评论区支持"
            )
        ),
        ChangelogRelease(
            versionName = "1.4.0",
            versionCode = 6,
            date = "2026-12-10",
            title = "头像补全、上下切视频与引用回复",
            highlights = listOf(
                "补全视频作者头像与评论区用户头像显示",
                "支持在频道视频流中上下滑动无缝切换下一个视频",
                "新增引用会话/视频回复、长按复制消息与点进大图长按保存到相册",
                "引入内存缓存与播放叠加层架构，从视频返回频道零重载不转圈"
            )
        ),
        ChangelogRelease(
            versionName = "1.3.0",
            versionCode = 5,
            date = "2026-12-10",
            title = "B站风格沉浸播放页与永久签名",
            highlights = listOf(
                "重构沉浸式播放界面为 B站风格排布，完整展示标题、简介、作者与互动数据",
                "启用永久正式版签名证书，后续所有版本均支持无缝覆盖安装"
            )
        ),
        ChangelogRelease(
            versionName = "1.2.0",
            versionCode = 4,
            date = "2026-12-10",
            title = "免登录评论区与稳定解析引擎",
            highlights = listOf(
                "新增免登录抖音精选评论区抽屉（含昵称、点赞数、IP属地与回复数）",
                "升级抖音短链免 Cookie 解析引擎，绕过游客分享页风控限制"
            )
        ),
        ChangelogRelease(
            versionName = "1.1.0",
            versionCode = 3,
            date = "2026-12-10",
            title = "极简账号同步与电脑绿色版",
            highlights = listOf(
                "新增免邮箱/免手机号的极简账号系统，手机与电脑消息统一归属、频道云端同步",
                "推出鼠音电脑绿色版（支持 Windows 与鸿蒙电脑浏览器直开）",
                "支持自定义频道名称与全新鼠音专属图标"
            )
        ),
        ChangelogRelease(
            versionName = "1.0.0",
            versionCode = 1,
            date = "2026-12-10",
            title = "鼠音初版发布",
            highlights = listOf(
                "私密暗号频道聊天，支持文字、图片与抖音无水印高清视频/图集卡片",
                "支持剪贴板自动识别抖音链接与系统「分享 → 鼠音」一键投递"
            )
        )
    )

    val latest: ChangelogRelease get() = releases.first()
}
