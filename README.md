# Gemini 国际版（Android）

一个界面复刻 Gemini 网页版首页的安卓客户端：内置 API Key，装完即用，**不需要在应用里填任何密钥**，也没有配置入口。

- 首页：`Gemini` 标识 + 模型胶囊、渐变 `Hello` / `What should we do today?`、四张建议卡片、底部 `Ask Gemini` 输入条
- 模型切换：**点顶部模型名本身**即可弹出列表切换（已按要求去掉 `Change model` 按钮）
- 对话：真实流式后端调用，多轮上下文，回答可选中复制
- 仅调用 Gemini 系列模型，不做跨厂商回落
- 应用图标使用提供的四芒星渐变图

## 下载

只发布 Android 版本，请从仓库 [Releases](../../releases) 页面下载 `Gemini-Intl-v1.0.0.apk`（Android 7.0+，minSdk 24，targetSdk 34）。
iOS / 桌面端不提供下载。

## 构建

```bash
./build.sh <你的 apibox key>
```

构建脚本不依赖 Gradle，直接调用 `aapt2 + kotlinc + d8 + zipalign + apksigner`，
需要一份 Android SDK（`build-tools/34.0.0`、`platforms/android-34`）与 Kotlin 编译器，
可用环境变量 `SDK` / `KT` 指定路径。

仓库里的 `app/src/com/geminiintl/app/Config.kt` 保留 `__APIBOX_KEY__` 占位符，
真实密钥只在本地打包时注入，不进入 Git 历史。

## 接口

```
POST https://api.apibox.cc/v1/chat/completions
GET  https://api.apibox.cc/v1/models
```

应用启动后会拉取该 Key 实际可访问的 Gemini 模型列表刷新切换菜单，拉不到时使用内置兜底列表。

## 说明

把密钥打进 APK 意味着拿到安装包的人都可以提取它。自用 / 小范围分发没问题，
公开传播前建议给这个 Key 设置额度上限或换发专用 Key。
