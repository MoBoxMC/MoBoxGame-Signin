# MoBoxGame-Signin

当前版本：`0.1.1`。

仅用于生存大服的本地每日签到插件。签到数据保存在本机 SQLite，奖励、周期、菜单和全部提示文案均可通过配置修改。

## 功能概览

- 每日签到与连续签到天数统计。
- 本地 SQLite 保存玩家签到和奖励领取记录，同一天不会重复领取。
- 支持每日基础奖励、周期内每天奖励和连续签到里程碑奖励。
- 奖励支持物品、控制台命令和可选经济命令。
- 玩家菜单 `/signin`（别名 `/qd`），支持 27 格或 54 格布局。
- 管理员可重载配置、重置玩家记录、查看数据库与玩家状态。
- GUI 使用 `MoBoxGame-Menu` 的统一会话、点击、拖拽与跨版本材质适配。
- `MoBoxGame-Lib` 提供共享日志与全局消息前缀；Lib 或 Menu 缺失时签到数据和管理命令仍可加载，但 GUI 会明确禁用并提示。

## 安装

### 环境要求

- Paper 1.8.8 或 Paper 26.3（仅部署在生存大服）。
- 一个可写的插件数据目录。
- `MoBoxGame-Lib` 与 `MoBoxGame-Menu`：使用签到 GUI 时必须安装并启用。

### 安装步骤

1. 将 `MoBoxGame-Signin.jar` 放入生存大服 `plugins` 目录。
2. 将 `MoBoxGame-Lib-Spigot.jar` 与 `MoBoxGame-Menu.jar` 放入同一 `plugins` 目录。
3. 启动服务器，插件会释放默认文件：

```text
plugins/MoBoxGame-Signin/
├─ config.yml
├─ messages.yml
└─ data/signin.db
```

4. 按需编辑 `config.yml`、`messages.yml`，重启或执行 `/signinadmin reload` 使配置生效。

首次启动只会释放缺失的模板文件，不会覆盖已有配置和消息文件。

## SQLite 数据

默认数据库路径为：

```text
plugins/MoBoxGame-Signin/data/signin.db
```

- 路径由 `config.yml` 的 `database.path` 控制，必须位于插件数据目录内。
- 插件启动时自动创建 `signin_players` 和 `signin_claims` 表，无需手工建库。
- 数据库使用 WAL 模式，运行时可能同时出现 `signin.db-wal` 和 `signin.db-shm` 文件。
- 备份时建议先停服，或在确认没有写入时同时复制数据库及 `-wal`、`-shm` 文件。
- 数据库只保存在当前生存大服节点，不与其他服务器同步；请勿让多个服务端实例共用同一个数据库文件。
- 插件不使用 Redis、MySQL 或外部签到插件。

## 签到规则

### 时区与每日重置点

```yaml
time:
  time-zone: "Asia/Shanghai"
  reset-time: "00:00"
```

- 签到日期按 `time.time-zone` 指定的时区计算，默认 `Asia/Shanghai`。
- `time.reset-time` 使用 24 小时制 `HH:mm`，默认 `00:00`。
- 到达每日重置点后算作新的一天；重置点之前仍算前一天。
- 例如重置点为 `04:00` 时，当天 `03:59` 仍属于前一天，`04:00` 起属于新的一天。

### 连续签到与周期

- 同一天只能签到一次；重复点击不会重复发放奖励。
- 连续签到天数逐日累加；中间断签后，下次签到从第 1 天重新计算。
- 累计签到天数记录玩家历史成功签到总次数，不会因为断签清零。
- `rewards.cycle-length` 控制连续签到周期，默认 7 天。
- 周期奖励按“第 1 天到第 N 天”循环发放；例如 7 天周期下，第 8 天对应第 2 个周期的第 1 天。
- 每日基础奖励 `rewards.base` 在每次成功签到时发放，与周期天数无关。
- 里程碑奖励 `rewards.milestones` 在连续签到达到对应天数时随当日签到发放；同一玩家每个里程碑终身只发放一次。

## 奖励配置

所有奖励都在 `config.yml` 的 `rewards` 节点配置。

```yaml
rewards:
  cycle-length: 7

  base:
    enabled: true
    display-name: "每日基础奖励"
    icon: "CHEST"
    items:
      - material: "BREAD"
        amount: 8
        name: "&f生存补给面包"
        lore:
          - "&7每日签到基础补给"
        enchantments: {}
        unbreakable: false
        glow: false
    commands: []
    economy-commands: []
    daily-message: "&a每日基础奖励已发放：&f{reward}"

  cycle:
    "1":
      enabled: true
      display-name: "第 1 天奖励"
      icon: "IRON_INGOT"
      items:
        - material: "IRON_INGOT"
          amount: 2
          name: "&f第 1 天补给"
      commands: []
      economy-commands: []
      streak-message: "&a连续签到第 {day} 天奖励：&f{reward}"

  milestones:
    "7":
      enabled: true
      display-name: "七日里程碑"
      icon: "NETHER_STAR"
      items:
        - material: "DIAMOND"
          amount: 8
          name: "&b七日里程碑礼包"
      commands: []
      economy-commands: []
      streak-message: "&e达成连续签到 {day} 天里程碑：&f{reward}"
```

### 奖励字段说明

| 字段 | 说明 |
| --- | --- |
| `enabled` | `false` 时不发放该奖励，菜单中也按空奖励显示 |
| `display-name` | 奖励展示名称，支持 `&` 颜色代码 |
| `icon` | 菜单图标材质，例如 `CHEST`、`DIAMOND`、`NETHER_STAR`；由 Menu 统一适配新旧版本 |
| `icon-data` | 可选旧版 data 值，例如彩色玻璃图标配合 `STAINED_GLASS_PANE` 使用 |
| `items` | 奖励物品列表，可为空 |
| `commands` | 普通控制台命令列表，可为空 |
| `economy-commands` | 可选经济命令列表，与普通命令一样由控制台执行，可为空 |
| `daily-message` | `base` 的奖励提示；留空时使用 `messages.yml` 的 `reward.daily` |
| `streak-message` | `cycle` 和 `milestones` 的奖励提示；留空时使用对应默认消息 |

### 物品格式

每个物品支持以下字段：

| 字段 | 默认值 | 说明 |
| --- | --- | --- |
| `material` | 必填 | 现代 Bukkit 材质名称，例如 `DIAMOND`、`IRON_INGOT` 或 `minecraft:diamond` |
| `amount` | `1` | 发放数量，1-6400；超过单组上限时自动拆分多组 |
| `name` | 无 | 物品显示名称，支持 `&` 颜色代码 |
| `lore` | 空 | 物品描述文本列表 |
| `enchantments` | 空 | 附魔映射，例如 `sharpness: 5`；使用命名空间时写成 `"minecraft:sharpness": 5` |
| `unbreakable` | `false` | 是否设置为无法破坏 |
| `glow` | `false` | 是否添加附魔光效并隐藏附魔提示 |

示例附魔：

```yaml
enchantments:
  unbreaking: 3
  mending: 1
```

### 命令占位符

`commands` 和 `economy-commands` 都由控制台逐条执行，不要在命令开头写 `/`。支持以下占位符：

| 占位符 | 说明 |
| --- | --- |
| `{player}` | 玩家名称 |
| `{uuid}` | 玩家 UUID |
| `{streak}` | 签到后的连续天数 |
| `{total}` | 签到后的累计天数 |
| `{day}` | 当前周期天数或里程碑阈值 |
| `{cycle_day}` | 当前周期内天数 |
| `{cycle}` | 当前周期序号 |
| `{date}` | 本次签到日期 |
| `{reward}` | 奖励展示名称 |
| `{reward_summary}` | 奖励内容汇总文本 |

经济命令仅作为可配置的命令文本执行，插件不直接调用 XConomy、Vault 或其他经济插件的方法。示例：

```yaml
economy-commands:
  - "xconomy add {player} 100"
```

请确认对应命令存在，并先在小范围测试后再启用。

### 发放规则

- 玩家点击签到后，插件先在 SQLite 中写入签到记录和本次奖励记录，再在主线程发放奖励。
- 物品会先放入玩家背包；背包已满时，剩余物品掉落在玩家当前位置。
- 奖励命令只由控制台执行，不会以玩家身份执行。
- 同一天、同周期或同一里程碑的领取记录都有唯一约束，并发重复点击不会重复发奖。
- 如果签到已记录但某个奖励命令返回失败，插件会记录日志并将该领取记录标记为发放异常，不会自动再次发放，避免重复奖励。

## 菜单配置

`config.yml` 的 `gui` 节点控制签到菜单：

```yaml
gui:
  size: 54
  title: "&b每日签到 &8- &f{player}"
  filler:
    enabled: true
    material: "STAINED_GLASS_PANE"
    data: 7
    name: " "
  slots:
    status: 4
    base: 2
    streak: 0
    total: 8
    claim-button: 49
    back-button: 45
    cycle: [10, 11, 12, 13, 14, 15, 16]
    milestones: [28, 29, 30]
```

- `size` 只允许 `27` 或 `54`。
- `title` 支持 `&` 颜色代码以及 `{player}`、`{viewer}` 占位符。
- 所有槽位必须在菜单范围内且不能重复；`back-button` 可设为 `-1` 隐藏。
- 返回按钮由 `MoBoxGame-Menu` 的返回栈处理：有上级菜单时返回，没有上级时关闭。
- 顶层点击、拖拽、Shift 点击和数字键交互由 Menu 统一保护。
- `cycle` 槽位数量必须不少于 `rewards.cycle-length`。
- `milestones` 槽位数量必须不少于启用的里程碑数量。
- 菜单展示今日状态、连续/累计天数、每日基础奖励、周期各天奖励和里程碑奖励状态。
- 可领取时点击底部领取按钮签到；已领取时显示已签到状态；管理员查看他人时为只读模式。

## 命令

| 命令 | 说明 | 权限 |
| --- | --- | --- |
| `/signin`、`/qd` | 打开自己的签到菜单 | `moboxgame.signin.use` |
| `/signin <玩家>` | 管理员只读查看指定玩家签到菜单；控制台执行时输出文本状态 | `moboxgame.signin.admin.status` |
| `/signinadmin reload` | 重载配置、奖励与消息 | `moboxgame.signin.admin.reload` |
| `/signinadmin reset <玩家>` | 清除玩家签到、连续天数、累计天数和全部领取记录 | `moboxgame.signin.admin.reset` |
| `/signinadmin status` | 查看 SQLite 服务状态与领取记录统计 | `moboxgame.signin.admin.status` |
| `/signinadmin status <玩家>` | 查看指定玩家签到状态 | `moboxgame.signin.admin.status` |

命令和子命令均提供 Tab 补全。管理权限只按权限节点判断，不使用 OP 兜底。打开 GUI 还需要 `moboxgame.menu.use` 或 `moboxgame.menu.admin` 权限。

## 权限

| 权限节点 | 默认 | 说明 |
| --- | --- | --- |
| `moboxgame.signin.use` | `true` | 使用 `/signin`、`/qd` 并领取自己的签到奖励 |
| `moboxgame.signin.admin` | `op` | 管理命令父节点，默认包含以下三个子节点 |
| `moboxgame.signin.admin.reload` | `op` | 允许 `/signinadmin reload` |
| `moboxgame.signin.admin.reset` | `op` | 允许 `/signinadmin reset <玩家>` |
| `moboxgame.signin.admin.status` | `op` | 允许查看其他玩家状态与数据库状态 |
| `moboxgame.menu.use` | `true` | Menu 提供的通用菜单使用权限 |
| `moboxgame.menu.admin` | `op` | Menu 提供的通用菜单管理权限，也可用于打开 GUI |

建议通过 LuckPerms 统一维护权限。已通过父节点以外的单独子节点授权时，可只授予实际需要的子节点。

## 热重载说明

执行 `/signinadmin reload` 会重新读取并生效：

- 奖励配置与奖励提示文案
- 周期天数
- 时区与每日重置点
- 菜单大小、标题、槽位、填充物与返回按钮
- 会注销并重新注册 MenuProvider；已打开的旧签到菜单会被关闭，之后重新打开使用新配置
- `messages.yml` 中的全部玩家可见文本

以下修改需要重启服务器后生效：

- `messages.file`
- `database.path`
- `database.busy-timeout-millis`
- `async.queue-capacity`
- `async.shutdown-timeout-millis`

如果这些需要重启的项目被修改，热重载会取消并提示管理员，重启后新值才会生效。配置和消息中的未知键会原样保留，不会被自动删除。

## 常见问题

### 为什么点击签到没有反应或提示今天已签到？

同一天只允许签到一次。按当前时区和每日重置点计算，如果今天已经成功签到，菜单会显示为已签到状态，重复点击不会再次发放奖励。

### 修改时区或重置点后什么时候生效？

在 `/signinadmin reload` 后立即生效。跨日边界会按新设置重新计算，请避免在接近重置点时频繁切换时区或重置点。

### 没有安装 MoBoxGame-Lib 或 MoBoxGame-Menu 会怎样？

插件核心数据、命令和管理功能仍会加载；如果没有安装并启用 Menu，签到 GUI 会被明确禁用，`/signin` 会提示菜单不可用，控制台会记录具体原因。Lib 缺失时回退到本地日志与消息前缀。

### 背包满了奖励会丢失吗？

不会消失。物品优先放入背包，放不下的部分会掉落在玩家当前位置；请提醒玩家在领取前留出背包空间。

### 提示部分奖励发放异常怎么办？

签到和领取记录已经写入 SQLite，因此不会自动重复发放。管理员可查看控制台日志确认是哪条物品或命令失败，再决定是否手动补偿，或用 `/signinadmin reset <玩家>` 清除该玩家记录后重新签到。

### 如何备份签到数据？

默认数据库是 `plugins/MoBoxGame-Signin/data/signin.db`。建议停服备份，并同时保留同目录下的 `signin.db-wal` 和 `signin.db-shm` 文件（如存在）。恢复时也应整套还原。

### 重载提示失败怎么办？

检查修改后的 `config.yml` 和 `messages.yml` 是否符合 YAML 格式、材质名和槽位是否有效，以及是否修改了需要重启才能生效的数据库或异步队列配置。控制台会输出具体的中文失败原因。