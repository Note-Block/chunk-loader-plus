# ChunkLoaderPlus

> Paper/Purpur 1.21.11 插件 · 仓库 `chunk-loader-plus` · 版本 `1.1.0`

## 简介

让掉落物和盔甲架加载区块，并限制掉落物加载区块的数量。所有开关和可调数值都在 `config.yml` 中，并使用中文注释。

## 功能

- 掉落物默认加载 3×3 区块，半径可配置为 0–3；物品区块上限默认 512。
- 玩家自己加载的区块不计入本插件上限。
- 盔甲架加载的区块可跨重启保留；可配置是否自动清理已无盔甲架的区块记录及启动保护期。
- 物品区块超时卸载时间与 Paper 的 10 秒延迟设置保持一致。
- 达到上限时可按 `random`（随机）或 `oldest`（最久未更新）策略卸载一个物品区块。
- 支持首次扫描延迟、扫描间隔、清理间隔、日志详细程度等配置。

## 命令

| 命令 | 用法 | 说明 | 权限 |
| --- | --- | --- | --- |
| `chunkloaderplus` | `/chunkloaderplus status` | 查看当前物品/盔甲架区块数量 | `chunkloaderplus.admin` |
| `chunkloaderplus` | `/chunkloaderplus reload` | 重载配置 | `chunkloaderplus.admin` |
| `chunkloaderplus` | `/chunkloaderplus limit <数量>` | 动态修改物品区块上限并写入配置 | `chunkloaderplus.admin` |
| `chunkloaderplus` | `/chunkloaderplus armorstand list\|clear` | 查看/清空盔甲架常加载记录 | `chunkloaderplus.admin` |

命令别名：`clp`、`chunkloader`。

## 权限

| 权限 | 说明 | 默认 |
| --- | --- | --- |
| `chunkloaderplus.admin` | 使用 `/chunkloaderplus` 管理命令 | `op` |

## 配置

默认配置见 [`src/main/resources/config.yml`](src/main/resources/config.yml)，所有注释均为中文。首次启动后在 `plugins/ChunkLoaderPlus/config.yml` 生成。

主要配置段：

- `enabled`：总开关。
- `item.*`：掉落物加载开关、半径、区块上限、超时和卸载策略。
- `armor-stand.*`：盔甲架加载开关、持久化、自动清理和清理保护期。
- `scan-interval-ticks`、`initial-scan-delay-ticks`、`cleanup-interval-ticks`：扫描/清理节奏。
- `verbose`：调试日志。

数据文件 `plugins/ChunkLoaderPlus/armor-stands.yml` 保存盔甲架常加载区块。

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
- `-LibsDir` 会加入目录下所有 `.jar`，其中需要包含 Paper API 的传递依赖（Adventure、Gson、bungeecord-chat 等）。
- 产物：`dist/ChunkLoaderPlus.jar`；仓库中已包含由当前源码构建的产物。

## 源码结构

```text
src/main/java/      Java 源码
src/main/resources/ plugin.yml、默认 config.yml
build.ps1           构建脚本
dist/               编译后的插件 jar
```
