# CloneSpace 分身空间

<img src="assets/logo.png" width="128" alt="CloneSpace logo" />

把任意应用克隆成多个分身，每个分身放在独立的「空间」里运行，数据互不干扰。微信双开、游戏小号、购物账号隔离，一个应用搞定。免 Root。

> CloneSpace clones any app into isolated spaces on Android — run multiple accounts of the
> same app side by side, no root required. Android 13+, arm64.

## 功能

- **无限分身**：空间和分身数量不设上限，想开几个开几个
- **数据隔离**：每个空间独立存储，账号、聊天记录、设置互不串号
- **桌面快捷方式**：分身可以直接放到桌面，像普通应用一样点开
- **虚拟定位**：每个空间可以单独设置定位
- **GMS 支持**：空间内可管理 Google 服务，依赖 GMS 的应用也能跑
- **隐藏 Root**：对分身应用隐藏 Root 状态
- **守护进程**：保持分身后台运行，减少被系统杀掉
- **禁用 Flag Secure**：允许对分身应用截图
- **分享互通**：分身里分享文字、图片、文件和链接，可以调起空间外的应用
- **分身管理**：改备注名、拖动排序、清除数据、停止运行、卸载，一键完成
- **中英文界面**：跟随系统语言，支持简体中文、繁体中文和英文

## 下载

到 [Releases](https://github.com/aiyakuaile/SiloSpace/releases) 下载最新版 APK 安装即可。

要求：Android 13 或更高版本，64 位处理器（arm64）。不需要 Root。

## 使用

1. 打开分身空间，点「添加应用」，从已安装应用里选择要克隆的应用
2. 克隆完成后点图标即可运行，和原应用同时在线、互不影响
3. 点分身卡片右上角的「···」可以创建桌面快捷方式、清除数据、停止或卸载
4. 需要更多账号时，横滑到最右边的「新空间」再添加，空间之间完全隔离

小提示：

- 创建桌面快捷方式时，如果桌面没出现图标，到系统设置 → 应用 → 分身空间 → 权限，打开「创建桌面快捷方式」后重试
- 用微信/QQ 登录其他应用时，把微信/QQ 也克隆进同一个空间，在空间内完成授权
- 32 位应用不支持克隆；银行、支付类应用可能检测到虚拟环境而拒绝运行

## 从源码构建

```bash
./gradlew assembleDebug
```

需要 JDK 21、Android SDK Platform 35、NDK 29.0.13846066。

## 许可证

[Apache License 2.0](LICENSE)。基于开源项目 BlackBox / NewBlackbox 开发，归属声明见 [NOTICE](NOTICE)，第三方组件见 [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES)。
