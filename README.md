# ChunkLoaderPlus

> Paper/Purpur 1.21.11 插件 · 仓库 `chunk-loader-plus` · 版本 `1.0.0`

## 简介

让掉落物和盔甲架加载区块，并限制掉落物加载区块的数量。

## 功能

- 掉落物默认加载 3×3 区块，半径可配置为 0–3，物品区块上限默认 512。
- 玩家自己加载的区块不计入上限。
- 盔甲架加载的区块可跨重启保留；盔甲架被破坏后自动移除记录。
- 物品区块超时卸载时间与 Paper 的 10 秒延迟设置保持一致。

## 命令

| 命令 | 用法 | 说明 | 权限 |
| --- | --- | --- | --- |
| `chunkloaderplus` | `/chunkloaderplus <status\|reload\|limit\|armorstand>` | 区块加载管理（别名: clp, chunkloader） | `chunkloaderplus.admin` |

## 权限

| 权限 | 说明 | 默认 |
| --- | --- | --- |
| `chunkloaderplus.admin` | 管理区块加载 | `op` |

## 配置

默认配置见 [`src/main/resources/config.yml`](src/main/resources/config.yml)。插件首次启动后在服务器 `plugins/` 对应数据目录生成 `config.yml`。

- `item.enabled`、`item.radius`：掉落物区块加载开关和半径。
- `armor-stand.enabled`、`armor-stand.persist`：盔甲架区块加载和持久化。
- `max-chunks`、`ticket-timeout-seconds`、`scan-interval-ticks`：上限与扫描/过期参数。
- `verbose`：调试日志开关。

## 构建

### 环境要求

- JDK 21
- Paper API 1.21.11（`paper-api-1.21.11-R0.1-SNAPSHOT.jar`）
- Paper API 的传递依赖（Adventure 4.26.1、Gson 2.13.2 等）；通过 `-LibsDir` 指定所在目录

### 编译

在仓库根目录执行：

```powershell
pwsh ./build.ps1 `
  -JdkHome "C:\path\to\jdk-21" `
  -PaperApiJar "C:\path\to\paper-api-1.21.11-R0.1-SNAPSHOT.jar" `
  -LibsDir "C:\path\to\libs"
```

说明：
- 如果 JDK 21 的 `javac` 已在 `PATH` 中，可以省略 `-JdkHome`。
- `-LibsDir` 会加入目录下所有 `.jar`；其中需要包含 Paper API 的传递依赖（Adventure、Gson、bungeecord-chat 等）。仓库不包含 Paper API 及其传递依赖。
- 构建脚本会把 `src/main/resources` 的内容打到 jar 根目录。
- 产物：`dist/ChunkLoaderPlus.jar`；仓库中已包含一次由当前源码构建的产物。

## 源码结构

```text
src/main/java/      Java 源码
src/main/resources/ plugin.yml、默认配置等资源
build.ps1           构建脚本
dist/               编译后的插件 jar
```
