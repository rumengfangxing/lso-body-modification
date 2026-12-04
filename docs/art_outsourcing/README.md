# 美术资产与外包需求文档规范（Spec §7）

本目录用于存放 `LSO Body Modification`（`lsobodymod`）所有**待交付 / 新增**美术资产的外包需求文档。
依据架构规范第 7 节：**开发期间所有需要新增或替换的美术工作，必须同步输出对应的外包需求文档，不得只留口头描述或零散占位**；已完成交付并集成的美术需求会从本目录清理，仅保留当前待办项。

## 1. 当前待交付清单

- **当前无待交付美术外包项（0 项待办）**。

> 说明：首期 GUI 图集、GeckoLib 基础 3D 模型/动画、核心义肢/器官图标、剥离返还原生断肢图标（`native_*`）以及 Sprint A 机械入门阶 32 份 3D/图标资产均已全部交付并集成，对应需求文档已清理。后续 Sprint B/C 新增资产将按本模板补充。

## 2. 单份外包文档必填模板

每份外包需求文档必须包含以下字段：

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | 英文程序 ID（与 `lsobodymod` 注册名一致）及中文展示名 |
| **用途与槽位归属** | GUI / GeckoLib 3D 模型 / 物品图标 / 粒子，及对应的解剖槽位或玩家骨骼（`head` / `body` / `leftArm` / `rightArm` / `leftLeg` / `rightLeg`） |
| **分辨率 / UV 规格** | 贴图尺寸（如 `16×16`、`32×32`、`64×64`、`512×256` GUI 图集）、像素密度与 UV 对齐要求 |
| **风格参考** | 暗黑生物血肉（Biomancy / Spore 风格）或 机械动力工业风（Create 黄铜/铸铁/齿轮风格） |
| **所需动画帧或状态列表** | 列出所有状态贴图、帧动画或 GeckoLib `.animation.json` 剪辑名与循环方式 |
| **最终交付路径与命名规范** | 精确到 `src/main/resources/assets/lsobodymod/...` 下的相对路径与文件名 |

## 3. 交付目录约定

- GUI 贴图：`src/main/resources/assets/lsobodymod/textures/gui/`
- 物品图标：`src/main/resources/assets/lsobodymod/textures/item/`
- GeckoLib 模型：`src/main/resources/assets/lsobodymod/geo/`
- GeckoLib 贴图：`src/main/resources/assets/lsobodymod/textures/geo/`
- GeckoLib 动画：`src/main/resources/assets/lsobodymod/animations/`
- 粒子/弹射物贴图：`src/main/resources/assets/lsobodymod/textures/particle/`、`textures/entity/`
