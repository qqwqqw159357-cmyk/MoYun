# 从源码构建

这个项目不用 Gradle，用 `aapt2` + `ecj` + `d8` + `apksigner` 直接拼出 APK。

## 依赖

| 依赖 | 说明 |
|---|---|
| JDK 8+ | 提供 `java`、`keytool` |
| ecj | Eclipse 编译器。Debian/Ubuntu：`apt install libecj-java`；其他平台从 eclipse 官网下 `ecj-*.jar` |
| Android SDK | 需要 `platforms/android-34/android.jar`、`build-tools/*/d8`、`build-tools/*/lib/apksigner.jar` |
| aapt2 | 必须能在本机运行。SDK 自带的若是交叉架构（例如 arm64 机器上的 x86_64 版），改装系统包 |

环境变量 `ANDROID_SDK`（或 `ANDROID_HOME`）指向 SDK 根目录。

## 为什么不用 javac

JDK 21 的 `javac` 产出的字节码会让 `d8` 内部 NPE。必须用 ecj。

## 为什么 dex 里要排除 `de/robv`

LSPosed 拒绝加载"把 Xposed API 类编译进自身"的模块：

```
Cannot load module: The Xposed API classes are compiled into the module's APK
```

`de/robv` 下的 stub 只在编译期用，运行时由框架提供。`build.sh` 里 `d8` 只输入
`classes/com` 目录就是这个原因。

## 构建

```sh
./scripts/build.sh
```

产物：`build/moyun.apk`

## 签名

首次构建会在项目根生成 `keystore.jks`，口令取 `KS_PASS` 环境变量（未设置时用脚本内的默认值），
别名默认 `moyun`。自己发版请务必改成自己的口令，并备份好密钥。

可以用环境变量指定自己的密钥：

```sh
KEYSTORE=/path/to/my.jks KS_PASS=xxxx KEY_ALIAS=mykey KEY_PASS=xxxx ./scripts/build.sh
```

**升级必须用同一个签名**，否则系统会拒绝覆盖安装，用户得先卸载。

## 安装后

如果模块更新后微信里没有生效，通常是 LSPosed 记录的 APK 路径变了：
在 LSPosed 管理器里把「墨韵」开关关掉再打开，然后强制停止微信即可。
