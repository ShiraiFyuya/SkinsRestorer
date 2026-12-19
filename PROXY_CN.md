# SkinsRestorer 出站代理版（Paper）

本分支在上游 [SkinsRestorer](https://github.com/SkinsRestorer/SkinsRestorer) 的
`2c21ce7` 基础上增加了出站 HTTP / SOCKS5 代理支持。版本号为 `15.12.8-proxy.1`。

这个“代理”是 **SkinsRestorer 访问外部 HTTPS 服务时使用的网络代理**，和
`server.proxyMode` 里的 BungeeCord/Velocity 代理模式没有关系。

## 构建产物

| 文件 | 用途 |
|---|---|
| [`dist/SkinsRestorer-Paper-15.12.8-proxy.1.jar`](dist/SkinsRestorer-Paper-15.12.8-proxy.1.jar) | **推荐 Paper 使用**。由 Bukkit/Paper 平台模块打出的完整包，已包含全部依赖。要求服务端 Java 25。 |
| [`dist/SkinsRestorer-Universal-15.12.8-proxy.1.jar`](dist/SkinsRestorer-Universal-15.12.8-proxy.1.jar) | 上游同款通用合并包，含 Bukkit/Paper、BungeeCord、Velocity 平台，字节码降级到 Java 8，同样包含代理功能。 |

两个包在 `config.yml` 里都使用相同的 `network.proxy` 配置。日常 Paper 服直接覆盖
`plugins/SkinsRestorer.jar` 即可，不需要安装其他依赖。

## 快速配置

启动一次服务器后编辑 `plugins/SkinsRestorer/config.yml`：

```yaml
network:
  proxy:
    enabled: true
    type: HTTP          # HTTP 或 SOCKS
    host: 127.0.0.1
    port: 7890
    username: ''
    password: ''
```

- `type: HTTP`：通过 HTTP `CONNECT` 隧道访问 HTTPS 目标，适合 Clash / Mihomo 的混合端口
  （常见 `7890`）、v2rayN 的 HTTP 端口（常见 `10809`）等。
- `type: SOCKS`：使用 SOCKS5，支持由代理解析目标域名；常见端口为 `1080`、`10808`。
- `host` 只填主机名或 IP，不要带 `http://`，也不要把端口写进 `host`。IPv6 可写
  `::1` 或 `[::1]`；HTTP 和 SOCKS5 代理均已用 IPv6 回环地址实测（含用户名/密码认证）。
- 代理不需要认证时，`username` 和 `password` 留空。需要认证时填写对应账号密码。
- 修改后执行 `/sr reload` 或重启服务器。成功时控制台会输出类似：

  ```text
  [Config] Outbound HTTP proxy enabled: 127.0.0.1:7890
  ```

  启用认证时末尾会显示 `(authentication configured)`，不会输出密码。
- 执行 `/sr status`，应显示 UUID API 和皮肤 API 可用。例如实测输出：

  ```text
  Available UUID APIs: 2/2
  Available profile APIs: 2/2
  All required services are available.
  ```

代理已启用但配置不合法时，启动日志会输出
`[Config] Invalid outbound proxy configuration: ...`，网络请求会直接失败，**不会回退成直连**。
因此排查时先看控制台日志，再检查代理软件是否监听对应地址和端口。

## 哪些请求会走代理

启用 `network.proxy.enabled` 后，SkinsRestorer 自身发起的 HTTPS 请求统一经过该代理：

| 用途 | 地址 |
|---|---|
| Mojang 用户名批量查 UUID（主接口） | `https://api.minecraftservices.com/minecraft/profile/lookup/bulk/byname` |
| Mojang 用户名批量查 UUID（旧接口兜底） | `https://api.mojang.com/profiles/minecraft` |
| Mojang 玩家皮肤档案 | `https://sessionserver.mojang.com/session/minecraft/profile/{uuid}?unsigned=false` |
| SkinsRestorer Eclipse UUID 兜底 | `https://eclipse.skinsrestorer.net/mojang/uuid/{playerName}` |
| SkinsRestorer Eclipse 皮肤兜底 | `https://eclipse.skinsrestorer.net/mojang/skin/{uuid}` |
| Ely.by UUID（需开启 `api.elyByEnabled`） | `https://account.ely.by/api/mojang/profiles/{playerName}` |
| Ely.by 皮肤档案（需开启 `api.elyByEnabled`） | `https://account.ely.by/api/minecraft/session/profile/{uuid}` |
| Ely.by 签名皮肤（需开启 `api.elyByEnabled`） | `https://skinsystem.ely.by/textures/signed/{playerName}` |
| MineSkin 生成 URL 皮肤 | `https://api.mineskin.org/v2/generate` |
| Axolotl 加密皮肤链接解密 | `https://axolotl.skinsrestorer.net/mineskin/decrypt-url?encryptedUrl=...` |
| 推荐皮肤列表（可用 `api.fetchRecommendedSkins: false` 关闭） | `https://cool-skins.skinsrestorer.net/list.json` |
| `/sr dump` 上传诊断数据 | `https://bytebin.lucko.me/post` |

补充说明：

- **bStats**：此代理构建不初始化 bStats。bStats 内部使用独立的 `HttpsURLConnection`，无法遵循
  `network.proxy` 设置；禁用后也避免它绕过代理直连 `https://bstats.org/api/v2/data/bukkit`。
  原版默认会访问该地址。
- **上游自动更新**：本代理构建已禁用上游自动更新检查与下载，避免不带代理功能的上游 JAR
  覆盖本版本。原版会访问 `https://api.github.com/repos/SkinsRestorer/SkinsRestorer/releases/latest`
  以及返回的 GitHub Release 下载地址；本版默认不会访问它们。升级请手动替换 JAR。
- **不会由服务端插件直接访问的地址**：`https://textures.minecraft.net/texture/...` 是写入玩家
  Profile 后由 Minecraft 客户端下载的纹理地址；`https://s.namemc.com/...` 这类图片链接是作为
  参数交给 MineSkin，由 MineSkin 下载。聊天、提示中的文档/Modrinth/NameMC 链接也只有玩家点击时
  才在客户端打开。
- **不受影响的部分**：MySQL/PostgreSQL 数据库连接、Minecraft 入站连接、BungeeCord/Velocity
  跨服转发、Paper 自身的网络访问，都不经过这个代理设置。
- `/sr dump` 会排除 `network.proxy.username` 和 `network.proxy.password`；控制台和调试日志
  也不会输出密码。不过 `config.yml` 中的代理密码是明文保存的，请限制该文件的访问权限。

## 实现说明

- 新增配置类：`net.skinsrestorer.shared.config.NetworkConfig`
- 新增代理配置校验 / 解析：`net.skinsrestorer.shared.connections.http.NetworkProxyOptions`
- `HttpClient` 改为使用 Apache HttpClient 5.6.5（shadow 时重定位到 `net.skinsrestorer.shadow`），
  以便可靠支持 HTTP 代理认证、SOCKS5 认证、超时和远端 DNS。
- SOCKS5 用户名/密码认证使用 JDK 的默认 `Authenticator`（这是 JDK SOCKS 客户端的限制）；
  如果同一 JVM 中其他插件也同时覆盖默认 `Authenticator`，两者可能互相影响。HTTP 代理认证
  按连接单独配置，不受此限制。
- GitHub 更新下载器也改用同一 `HttpClient`，因此如果以后重新启用更新流程，下载同样会走代理。

## 验证记录

- 新增 19 个代理相关单元测试：配置校验、密码脱敏、HTTP CONNECT、HTTP Basic 认证、
  SOCKS5 无认证、SOCKS5 认证与远端 DNS、IPv6 HTTP/SOCKS5 代理、代理不可达时不回退直连等。
- 在 `Paper 26.4.1-74`（Java 25）实机加载并运行 `/sr status`：
  HTTP 代理（带用户名/密码）和 SOCKS5 代理（带用户名/密码）均返回
  `Available UUID APIs: 2/2`、`Available profile APIs: 2/2`、`All required services are available.`。
- `::1` / `[::1]` 形式的 IPv6 代理地址分别通过 HTTP CONNECT（Basic 认证）和 SOCKS5
  （用户名/密码认证、远端 DNS）测试。
- 实机测试中，代理访问日志只出现 Mojang、Eclipse、推荐皮肤等预期域名，未出现
  `api.github.com`、`bstats.org` 或 `bytebin.lucko.me`。
- 关闭代理后的直连模式同样在 Paper 26.4.1 通过 `/sr status`。
- 相关 Gradle 测试套件（共享模块、Bukkit/Paper、集成测试模块）全部通过。

## 本地重新构建

需要 JDK 25：

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-25'
.\gradlew.bat :skinsrestorer-bukkit:shadowJar
.\gradlew.bat :skinsrestorer:shadeDowngradedApi
```

- Paper 平台包：`bukkit/build/libs/SkinsRestorer-Bukkit-15.12.8-proxy.1-all.jar`
- 通用包：`build/libs/SkinsRestorer.jar`

本地代理相关测试：

```powershell
.\gradlew.bat :test:test --tests "net.skinsrestorer.connections.http.*"
```
