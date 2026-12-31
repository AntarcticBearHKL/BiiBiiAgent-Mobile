<p align="center">
  <img src="docs/banner-iphone.png" alt="哔哔姬 BiiBiiAgent：刷 B 站，带上一个 Agent">
</p>

<h1 align="center">哔哔姬 · BiiBiiAgent</h1>

<p align="center"><b>刷 B 站，带上一个 Agent。</b><br>能陪你看、帮你找，也能替你动手的原生 B 站客户端。</p>

<p align="center">
  <a href="https://github.com/AntarcticBearHKL/BiiBiiAgent-Mobile/releases/latest"><b>下载 Android 最新版</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/AntarcticBearHKL/BiiBiiAgent-Mobile/releases">更新日志</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/AntarcticBearHKL/BiiBiiAgent-Desktop">桌面版</a>
</p>

---

## 先说人话

每天刷 B 站，总有几个瞬间想找个 AI 搭把手：

- 首页刷了半天，还是不知道看什么；
- 视频太长，只想先知道它讲了什么、高能在哪；
- 看到一半有个地方没看懂，截图、切 App、再打字描述一遍，太麻烦；
- 收藏夹乱了、想找上次看过的视频、想总结关注的人都在聊什么……懒得翻。

哔哔姬就是为这些瞬间做的。

它不是给网页套个壳，也不是塞了一个只会聊天的机器人。**Agent 就住在 B 站里：看得见首页、读得懂视频、记得住你，还能真的动手办事。**

## 一个真能替你干活的 Agent

从底部 AI 入口进来，就是一个完整的 Agent 对话页。不用背指令，想到什么直接说：

> “从首页推荐里挑 3 个值得看的视频。”
>
> “总结一下今天首页的热门内容。”
>
> “这个视频讲了什么？高能在哪？”

它会自己决定用哪些工具、按什么顺序做，然后把结果端给你。**内置 45 个工具**，大致能办这些事：

- **看懂视频**：标题、简介、字幕、弹幕、评论、分 P、视频内搜索、高能时间段、逐段抽帧拼图，还能顺手做张海报草稿。
- **帮你找和整理**：翻首页、搜索、热门和榜单，看 UP 主与投稿，分析你的口味和观看统计，也能联网搜索、查知识库、读写工作区文件。
- **直接动手**：管理收藏夹、翻历史、看动态和消息；像收藏、投币、点赞、三连这类操作，也可以一句话交给它。
- **边看边问**：提问时它能实时读取当前视频最新的速览、进阶分析和时间轴，不是拿着过时摘要硬答。

模型也不绑死一家：支持 OpenCode Go、HKL（ANTARCTICBEAR），也可以接自己的 OpenAI 兼容服务。思考过程、工具调用和结果都能展开看；每次对话的 token、耗时和估算费用有记录，请求中途可以取消。**所有对话都保存在本机**，按会话继续聊、重命名、删除或清空都行。

## 实机长这样

下面都是 Android 1.2.6 实机截图，完整放在 iPhone 灵动岛外框里展示，屏幕里的界面没有后期替换。推荐流用的是通用内容，不露头像、昵称这些账号信息。

| 一句话，让它从首页挑视频 | 看得见思考过程，回答里直接带视频卡 | 时间轴标出每一段在讲什么，点一下就能跳 |
| --- | --- | --- |
| [![Agent 首页](docs/screenshots/agent-home-iphone.png)](docs/screenshots/agent-home-iphone.png) | [![Agent 对话](docs/screenshots/agent-chat-iphone.png)](docs/screenshots/agent-chat-iphone.png) | [![AI 时间轴](docs/screenshots/video-ai-timeline-iphone.png)](docs/screenshots/video-ai-timeline-iphone.png) |

## 陪看：把视频读薄，再陪你看到细处

打开一个带 BV 号的视频，哔哔姬会顺手给它建一份 AI 分析记录，然后一边看一边补完：

- **速览**：几十秒摸清这期视频值不值得看。
- **分析**：把内容拆成几段，讲了什么、有什么信息量，直接看重点。
- **时间轴**：每一段的时间范围、标题和一句话概括都在，点一下跳过去。
- **提问**：想到什么随时问，不用等分析跑完。

分析是边生成边更新的，关掉视频也不会取消；它会继续在后台做完，之后在「视频分析」里接着看。**看视频时两根手指在画面上圈一下**，圈里的内容会连同当前画面一起发给 AI，哪块没看懂就问哪块。

## 当然，它首先是个好用的 B 站客户端

Agent 是加分项，日常刷视频的底子也没糊弄：

- **两种刷法**：B 站模式是双列推荐，抖音模式是全屏单列；抖音模式下有「无摩擦」滑行，松手后还会顺着惯性再滑一会儿。
- **单手模式**：拇指不用够到屏幕最上面。滑动切换半屏/全屏、首页滑出搜索、底部滑切标签、无摩擦模式可以分别开关，还能调滚动速度。
- **播放器顺手**：上滑拉评论、下滑回首页，横过来全屏；长按 2 倍速，进度轮盘精确拖；左右滑切相关推荐和详情，双指画圈问 AI。
- **该有的都有**：实时模糊背景、小窗播放、锁屏播放、后台音频、10 段均衡器、音量统一、广告分段自动跳过、续播和播完自动下一条。
- **弹幕和评论是原生的**：滚动/顶部/底部弹幕、字重、透明度、字号、速度、显示区域、屏蔽规则和智能云屏蔽都能调；评论区有楼层、图片、排序和展开回复，不挤不糊。
- **日常也齐**：扫码登录不跳网页，搜索热榜和联想，动态、私信、通知，收藏夹、历史和稍后再看，会员中心和 UP 主页，浅色/深色主题，稳定版/测试版更新通道。

<p align="center">
  <a href="docs/screenshots/feed-home-iphone.png"><img src="docs/screenshots/feed-home-iphone.png" width="360" alt="首页推荐流实机截图"></a>
</p>
<p align="center"><sub>首页推荐流 · Android 实机截图</sub></p>

## 下载

- **Android**：到 [Releases](https://github.com/AntarcticBearHKL/BiiBiiAgent-Mobile/releases/latest) 下载最新 APK 安装即可，当前版本 1.2.6。它和旧包名 `com.bibiagent.app` 是两个应用，装之前建议先卸载旧版；旧数据不会自动迁移。
- **iOS**：`ios-native/` 里有原生工程源码，需要自己用 Xcode 构建并签名安装；发布节奏以 Android 为主。
- **桌面版**：[BiiBiiAgent-Desktop](https://github.com/AntarcticBearHKL/BiiBiiAgent-Desktop) 是同一个名字的桌面版，视频播放和弹幕同样不走网页。

## 最后

哔哔姬还在长。它会继续变顺手，也会继续把 Agent 往「真能帮上忙」的方向做，而不是只多几个按钮。

如果它让你的 B 站舒服了一点，欢迎点个 Star。用着别扭、发现 Bug、或者就是想要某个功能，直接来 [Issues](https://github.com/AntarcticBearHKL/BiiBiiAgent-Mobile/issues) 说——骂可以，最好骂得具体一点。

<details>
<summary>技术细节与构建</summary>

- [ARCHITECTURE.md](ARCHITECTURE.md)：原生分层、播放流程和数据流
- [NATIVE_SPEC.md](NATIVE_SPEC.md)：双端页面、交互和间距规范
- [SIGNING.md](SIGNING.md)：Android 签名、更新通道和 iOS 构建说明

</details>
