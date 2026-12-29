<h1 align="center">Edge Glass</h1>

<p align="center">为 ColorOS 17 上的 Microsoft Edge 加入三段式悬浮底栏和渐变状态栏。</p>

<p align="center">
  <a href="https://github.com/liu-baia/EdgeGlass/releases/download/v0.1.11/EdgeGlass-LSPosed-0.1.11.apk"><strong>下载 APK · v0.1.11</strong></a>
  · <a href="https://github.com/liu-baia/EdgeGlass/releases">版本记录</a>
  · <a href="delivery/使用说明.md">使用说明</a>
</p>

<p align="center">
  <a href="docs/preview.jpg"><img src="docs/preview.jpg" width="318" alt="一加 Ace 6 上的 Edge Glass 实机截图。网页延伸到状态栏和底栏下方，底部悬浮返回键、地址栏和标签页按钮。"></a>
</p>

## 安装前确认

| 项目 | 适配范围 |
| --- | --- |
| 浏览器 | Microsoft Edge 安卓版 **158.0.4370.56**，版本代码 `437005605` |
| 系统 | ColorOS 17，实测设备为一加 Ace 6 |
| 框架 | 支持 Xposed API 102 的 LSPosed |
| 作用域 | 仅 Microsoft Edge（`com.microsoft.emmx`） |

模块依赖这版 Edge 的内部布局。版本号或版本代码不匹配时保留原生界面。新标签页也保留原生界面。

1. 从 [Releases](https://github.com/liu-baia/EdgeGlass/releases/latest) 下载并安装模块 APK。
2. 在 LSPosed 中启用 Edge Glass，作用域只勾选 Microsoft Edge。
3. 保存正在编辑的内容，强行停止 Edge，重新打开并访问普通网页。

打开桌面上的 Edge Glass 可调整底栏位置、回弹力度和模糊范围。要停用模块，在 LSPosed 中禁用后重启 Edge 即可，无需清除浏览器数据。

## 常用手势

| 操作 | 效果 |
| --- | --- |
| 在网页上滑 / 下滑 | 收为域名胶囊 / 展开底栏，停止滑动后保持当前状态 |
| 点按小胶囊 | 展开底栏 |
| 点按返回键 / 长按返回键 | 返回上一页 / 打开历史记录 |
| 点按中间的域名 / 长按域名 | 编辑地址 / 暂时恢复原生栏 |
| 在中间胶囊上滑 / 下滑 | 打开菜单 / 切换底部留位 |
| 在中间胶囊左右滑 | 切换标签页 |
| 点按标签页按钮 / 长按按钮 | 管理标签页 / 新建标签页 |

DeepSeek 等聊天页会自动为输入框留出空间。遇到其他带固定底栏的网页，可在中间胶囊下滑手动留位。

## 实现与隐私

Edge Glass 是独立的 LSPosed 模块。它在 Edge 窗口内组合 OPlus 材质接口与 Android 窗口模糊，自行实现控件布局、跟手拖动和回弹。系统关闭窗口模糊时，控件会使用更实的底色。

模块在本地读取当前网址以显示域名、判断是否留位。模块自身不申请网络权限，不保存网页画面，日志不记录网址、页面内容或输入文字。

## 从源码构建

在 Windows 上准备 PowerShell 7、Python 3、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。设置 `JAVA_HOME` 和 `ANDROID_HOME`，在仓库根目录运行

```powershell
./module/prepare.ps1
./module/build.ps1
```

第一步从 Maven Central 下载 libxposed 102.0.0 并校验 SHA-256。第二步编译、签名并校验 APK，输出到 `delivery/`。首次构建会在 `module/build/` 生成本地签名文件。请妥善备份，勿提交或分享。自行构建的签名与发布版不同，无法直接覆盖安装发布版。

本项目使用 [libxposed API](https://github.com/libxposed/api) 和 [libxposed Service](https://github.com/libxposed/service)，两者均采用 [Apache License 2.0](docs/third-party/Apache-2.0.txt)。
