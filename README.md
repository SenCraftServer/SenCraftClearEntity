# SenCraftClearEntity
> [!Tip]
> 本插件的代码70%来源于服务器之前的Clearentity和dreamclear（梦卫士）  
> 合并了两个代码，并且修复了众多BUG（感谢AI大人）  
> 由古法编写代码和AI大人合作，AI写的每一行代码都经过了人工审核

`SenCraftClearEntity` 为 Paper/Spigot 服务器提供定时清理和实体过密清理。插件配置、命令和规则均由本项目维护。

| 项目 | 当前值 |
| --- | --- |
| 插件版本 | 26.2 |
| API 版本 | 26.2 |
| Java 运行版本 | 17 |
| 主类 | `com.sencraft.clearentity.SenCraftClearEntityPlugin` |
| 构建产物 | `build/libs/SenCraftClearEntity-26.2.jar` |

## 默认清理策略

| 模块 | 默认设置 | 默认影响范围 |
| --- | --- | --- |
| 定时清理 | 默认启用，每 360 秒检查一次，实体选择器为空 | 不会删除实体，需配置 `ClearEntityList` |
| `Dense` 非生物过密清理 | 已启用，范围 8 格，阈值 200 | 掉落物、经验球、坠落方块、箭和雪球 |
| `Gather` 生物过密清理 | 默认关闭，范围 6 格，阈值 128 | 开启后按生物类别及保护规则处理 |

过密范围是以触发位置为中心、每轴向半径为 `scope` 的立方体。阈值统计范围内的全部实体，包括玩家。玩家实体自身始终不会删除，玩家周围没有额外豁免半径。达到阈值后，清理数量上限为超出阈值的数量加 8。没有匹配配置类别或命中显式保护规则的实体不会占用该清理数量上限。

`Dense` 和 `Gather` 在同一个服务中共用空间查询、实体快照和延迟复检，同时保留各自的范围、阈值、世界列表和分类规则。扫描、判断和删除都在服务器主线程执行。

创造服默认启用高阈值的非生物清理，保留展示框、船、矿车和画等类别。生物过密清理默认关闭，避免影响展示生物、宠物和建筑用途。默认阈值可在配置中调整。

## 配置

服务器首次启动会生成 `plugins/SenCraftClearEntity/config.yml`。
> [!Warning] 
> （如有配置文件更新，请手动删除旧的文件，以防止发生问题）
### config.yml
```yaml
# SenCraftClearEntity configuration
# Reload with /sce reload. Invalid changes leave the active settings in place.

# 插件聊天消息的统一前缀, 支持 & 颜色代码。
Prefix: '&b雪风大人 &8| &f'

# 世界别名: 过密清理提示中的 <name> 占位符会使用这里的显示名,
# 未配置的世界直接显示世界原名。示例:
# WorldAlias:
#   world: '主世界'
WorldAlias: {}

# 是否保护所有盔甲架。true 时定时清理/过密清理都不会删除盔甲架。
# 默认保护所有盔甲架。
ProtectArmorStands: true

# ============================================================
# 定时清理
# ============================================================

# 是否启用自动定时清理。关闭后仍可使用 /sce clear 手动执行。
ScheduledCleanupEnabled: true

# 定时清理的间隔, 单位秒。
ClearEntitySecondTime: 43200

# 是否广播定时清理公告与倒计时提示。关闭不影响清理本身。
# 提示偏移量从每个清理周期的开始计算, 达到或超过清理间隔的偏移会被忽略。
Broadcast: true
BroadcastPromptSecondTime:
  - 43170
  - 43180
  - 43190
BroadcastPrompt: '<prefix>&a无用实体将在 &e{remainingSecondTime} 秒 &a后清除nanoda！'
BroadcastClearEntityMessage: '<prefix>&a本次清理了 &d{entityAmount} &a个实体nanoda'

# 命名实体处理规则:
# true : 使用 ClearEntityList 清理命名实体, 但排除 NoCleanNamedEntities 中列出的类型/分类。
# false: 只清理 MustCleanNamedEntities 中明确列出的命名实体。
CleanNamedEntities: false
NoCleanNamedEntities: []
MustCleanNamedEntities: []

# 是否保护已驯服的宠物(狼/猫/马/鹦鹉等)。即使其类型在 ClearEntityList 中也不会被删除。
# 只有在你明确希望清理宠物时才改为 false。
ProtectTamedAnimals: true

# 掉落物排除列表: 材质键写在这里的掉落物不会被定时清理删除。
# 示例: minecraft:diamond
IgnoreCleanDropItems: []

# 实体总量阈值设置。LimitAllEntities 控制所有选中实体;
# 否则只有 LimitEntities 中列出的选择器受阈值限制。
TotalEntityAmountThreshold: 1200
LimitAllEntities: false
LimitEntities: []

# 定时清理要删除的实体类型。选择器可以是命名空间键或分类:
#   animals, monster, projectile, minecraft:item, minecraft:arrow
# 默认为空, 即不清理任何实体; 请按需配置。
ClearEntityList: []

# ============================================================
# 过密自动清理
#
# Dense 与 Gather 共用实体快照，保留各自的范围、阈值和规则。
# ============================================================
Dense:
  # 是否启用掉落物及其他非生物的过密自动清理。
  enable: true
  # 检测半径。
  scope: 2.0
  # 范围内的实体总数超过该值时检查可清理实体。
  amount: 60
  # 触发后全服提示的发送次数(0 = 不发送提示)。
  # 注意: 为满足"触发时向全服发送提示"的要求, 默认 1 次。
  remind: 1
  # 世界过滤开关:
  # true  = 白名单, 只有 world 列表中的世界才检测。
  # false = 黑名单, world 列表中的世界不检测。
  check: false
  # 参与检测(或排除)的世界名。使用 check: true 时请把需要检测的世界加入此列表。
  world: []
  # 不清理的物品材质名称, 精准检测(不区分大小写)。
  type: []
  # 不清理的物品材质名称, 模糊检测(包含即保护)。
  vaguetype: []
  # 不清理的物品显示名称, 精准检测(支持 & 颜色代码)。
  name: []
  # 不清理的物品显示名称, 模糊检测(包含即保护)。
  vaguename: []
  # 不清理的物品 Lore, 精准检测(某一行完全匹配即保护)。
  lore: []
  # 不清理的物品 Lore, 模糊检测(包含即保护)。
  vaguelore: []
  # 可清理的实体类别。
  item:
    # 掉落物
    item: true
    # 展示框
    frame: false
    # 船(船上有乘客时不清理)
    boat: true
    # 经验球
    exp: true
    # 正在坠落的方块
    fallingblock: true
    # 画
    painting: false
    # 矿车
    minecart: true
    # 箭
    arrow: true
    # 雪球
    snowball: true
    # 火球(含凋零头、龙息球)
    fireball: true
    # 潜影贝导弹
    shulkerbullet: true
  # 触发时的全服提示。占位符:
  #   <prefix> 前缀  <n> 清理数量  <world> 世界名  <name> 世界别名
  #   <xyz> 触发坐标  <players> 附近玩家名
  message: '<prefix>&a检测到 &e<name>&a 坐标 &e<xyz>&a 附近实体过密(附近玩家: &e<players>&a)，已自动清理 &e<n>&a 个实体nanoda！'

# 生物使用独立范围和更宽松的阈值, 避免玩家搭建和展示造成意外清理。
Gather:
  # 是否启用生物过密清理
  enable: true
  # 生物检测半径。默认关闭，启用后仅处理小范围内的高密度聚集。
  scope: 6.0
  # 创造服常有展示与建造用途的生物，启用后使用较高阈值。
  amount: 15
  # 触发后全服提示的发送次数(0 = 不发送提示), 默认 1 次。
  remind: 1
  # 世界过滤开关, 含义同 Dense.check。
  check: false
  # 参与检测(或排除)的世界名。
  world: []
  # 是否清理已驯服的生物。false = 保护宠物(默认), true = 参与清理。
  tameable: false
  name:
    # 是否启用名字检测。
    # false: 任何有自定义名字的生物都受保护。
    # true : 只有名字命中下方列表的生物受保护, 其余命名生物仍可被清理。
    enable: false
    # 不清理的生物名字, 精准检测(支持 & 颜色代码)。
    name: []
    # 不清理包含的生物名字, 模糊检测。
    vaguename: []
  # 必须清理的生物类型, 精准检测(用于检测 MOD 生物), 如 VEX。
  entity: []
  # 必须清理的生物类型, 模糊检测(包含即命中)。
  vagueentity: []
  # 不清理的生物类型, 精准检测, 如 ZOMBIE。
  type: []
  # 不清理包含的生物类型, 模糊检测。
  vaguetype: []
  # 可清理的生物类别。
  mobs:
    # 水生生物
    watermob: true
    # 怪物(包含凋零)
    monster: true
    # 动物(可繁殖生物, 含赤足兽、海龟)
    animals: true
    # NPC(仅村民和商人)
    npc: true
    # 飞行生物(仅恶魂和幻翼)
    flying: true
    # 魔像(雪人、铁傀儡和潜影盒)
    golem: true
    # 史莱姆和岩浆怪
    slime: true
    # 环境生物(蝙蝠)
    ambient: true
  # 触发时的全服提示, 占位符同 Dense.message。
  message: '<prefix>&a检测到 &e<name>&a 坐标 &e<xyz>&a 附近生物过密(附近玩家: &e<players>&a)，已自动清理 &e<n>&a 个生物nanoda！'


```


## 命令

| 命令 | 权限 | 功能 |
| --- | --- | --- |
| `/sce` | `sce.help` | 显示帮助 |
| `/sce entity` | `sce.entity` | 按类型统计全服实体 |
| `/sce clear` | `sce.clear` | 立即执行一次实体清理 |
| `/sce reload` | `sce.reload` | 校验并应用配置 |

权限 `sce.*` 默认授予管理员并包含全部子权限。单项权限默认关闭。

## Build and Install

使用 JDK 25 运行 Gradle 构建。编译目标为 Java 17，服务器不需要 Java 25。

```powershell
.\gradlew.bat clean jar
```

构建成功后将 `build/libs/SenCraftClearEntity-26.2.jar` 放入服务器的 `plugins` 目录。

