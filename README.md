# HidPad · 蓝牙触控板

把旧 Android 手机变成**蓝牙鼠标**，去控制另一台设备。被控端**无需安装任何 App**——系统会把它当成普通蓝牙鼠标，连上自动出现指针。

## 原理

使用 Android 9（API 28）起开放的 `BluetoothHidDevice` API，让本机注册成标准 HID 鼠标设备，被控端的系统输入栈直接接收。

- HID Report Descriptor：标准鼠标（按键 3bit + X + Y + 滚轮），Report ID 1
- 触摸手势：单指移动、双指滚动、三键独立按下
- 无需 root，无需被控端配合

## 使用

1. 旧手机安装 APK 并打开，App 会注册为名为 `Nebula Pad` 的蓝牙鼠标
2. 被控手机：设置 → 蓝牙 → 搜索设备 → 配对 `Nebula Pad`
3. 回到 App 点「连接」，选择被控设备
4. 连上后被控端自动出现鼠标指针

## 限制

- 发送端需 Android 9 及以上
- 部分厂商 ROM 阉割了 HID Device 功能，会表现为「注册失败」
- 被控端需支持蓝牙鼠标（Android 8+ 通常可以，iOS 不行）
- 当前仅实现鼠标，键盘模式待加

## 构建

```
bash build.sh
```

使用 aapt2 + javac + d8 + zipalign + apksigner 离线构建，不依赖 Gradle。

> 注意：旧版 d8 在 JDK 25 产物上处理匿名内部类会触发 NPE，因此工程内所有回调均为具名静态嵌套类。
