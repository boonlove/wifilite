# 万能钥匙接口

- `POST https://api.ttwifi.net/mapi2`：统一的加密传输入口，实际业务路径写在加密明文首行。
- `/user/token`：用应用首次启动生成的匿名设备标识申请 token、服务端会话种子和 `dhid`。
- `/wifi/status`：提交当前位置和扫描到的 Wi-Fi 列表，查询各 BSSID 是否存在共享密码。
- `/wifi/spotInfo`：提交目标 Wi-Fi、当前位置和附近网络列表，获取目标网络的加密密码数据。

## 传输加解密

请求明文由“业务路径、换行符、按键名排序的 JSON”拼接而成，再使用
`AES-256-CBC/PKCS5Padding` 加密；32 字节种子作为 AES 密钥，其前 16 字节作为 IV。
加密结果以 `application/octet-stream` 原始字节发送。匿名登录使用固定交换种子，登录后请求使用
服务端返回的会话种子，并通过 `x-http-token` 携带 token。

响应可能先经过 gzip 解压。`x-cypher-type: 1` 表示使用固定交换种子解密，值为 `2` 时使用当前会话种子。
登录 token 数据及密码数组还会先进行 Base64 解码，再按对应种子执行相同的 AES-CBC 解密。
