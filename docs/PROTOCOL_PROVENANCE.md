# 协议与常量溯源

本项目以可读 Kotlin 重写用户提供的“万能钥匙”1.1.50（versionCode 250926）所需协议，
未加载或复制原应用的 SO、DEX、JAR、会话、设备身份或密码数据。

## 接口

所有请求发送至 `https://api.ttwifi.net/mapi2`，明文为“业务路径 + 换行 + 紧凑JSON”，
请求体为 AES-256-CBC/PKCS7 密文，Content-Type 字面值为 `octet-stream`。

- `/user/token`：匿名身份和客户端密钥交换；
- `/wifi/status`：提交扫描结果和位置，读取字段7的共享密码状态；
- `/wifi/spotInfo`：提交目标网络、附近网络及位置，解密密码数组后交给系统连接接口。

响应头 `x-cypher-type` 为 `1` 时使用交换种子解密，为 `2` 时使用本次匿名会话返回的
服务器种子解密。业务响应字段1为状态码，字段5为数据。

## 固定字符串来源

原件为归档内 `lib/arm64-v8a/liblink-foundation.so`，其 SHA-256 为
`eefa9be13e145ae4341cc167b44530ef9c8a26fe25467fee0fd0db6eb8602df4`。
以下偏移是原库解包后模块内相对地址；解包过程和完整研究材料保留在交付目录之外的 `work`。

| 字符串 | 来源及处理 |
|---|---|
| `api.ttwifi.net` | 模块 0xaf570 的 HTTPS URL，主机从 0xaf578 开始 |
| `/mapi2` | 模块传输字符串及 0x2e4f60 的模式2路径 |
| `octet-stream` | 模块 0xafe54，0x2e084c–0x2e0868 设置请求头 |
| `Jk2u#nfP8mJ@9dq%Wcbqvgt89qRNe5v!` | 0xaeda8 起32字节，经 0x30d7a4/0x2a9620 循环异或恢复；匿名交换种子 |
| `9a929a7c118749588b51bb179e358638` | 0xaece8 起32字节，经同一处理恢复；sv种子 |
| `sb250916` | 0xaca48 起8字节，经同一处理恢复；sv版本 |
| `TT0088` | `smali_classes6/wu/g7.smali` 字段配置 |
| `wklite` | `smali_classes6/wu/g7.smali` 字段配置 |
| `tencent` | 原归档 `assets/build.channel.data` |

交换种子、服务器种子及 sv 种子均以32字节 ASCII 为 AES key，前16个 ASCII 字节为 IV。
客户端种子由 UUID v4 去连字符生成；0x2e38e8 构造同样的32字符值，0x2e391c/0x2b7324
截取其前16个 ASCII 字节作为 IV。`secretKey` 是交换种子加密客户端种子后的标准 Base64。

安装身份在首次启动用 UUID v4 本地生成。重置按钮生成新的 UUID，并清除内存中的匿名会话。
每次新的匿名会话独立生成客户端种子；token、服务器种子、dhid 均只取自该次响应。
密码只保存在当前调用栈中，用于构造 `WifiNetworkSpecifier`，不会显示或持久化。
