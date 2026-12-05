# 美术资产与外包需求文档规范（Spec §7）

本目录用于存放 `LSO Body Modification`（`lsobodymod`）所有**待交付 / 新增**美术资产的外包需求文档。
依据架构规范第 7 节：**开发期间所有需要新增或替换的美术工作，必须同步输出对应的外包需求文档，不得只留口头描述或零散占位**；已完成交付并集成的美术需求会从本目录清理，仅保留当前待办项。

## 1. 当前待交付清单

- [01_sprint_b_batch1_cores_arms_tanks.md](01_sprint_b_batch1_cores_arms_tanks.md)：**Sprint B 第一批（7 件）**——`furnace_core`、`side_furnace_core`、`pneumatic_core`、`andesite_mech_arm`、`brass_mech_arm`、`high_pressure_air_tank`、`copper_fluid_sac`。
- [02_sprint_b_batch2_legs_organs.md](02_sprint_b_batch2_legs_organs.md)：**Sprint B 第二批（9 件）**——`pneumatic_leap_leg`、`anchored_heavy_foot`、`fluid_turbine_foot`、`shear_buffer_pin`、`shoulder_exhaust_vent`、`shoulder_rivet_gun`、`flywheel_accumulator`、`slag_spitter_sac`、`waterjet_nozzle`。
- [03_sprint_b_batch3_hands_weapons.md](03_sprint_b_batch3_hands_weapons.md)：**Sprint B 第三批（4 件）**——`telescopic_mech_hand`、`pile_bunker_fist`、`crusher_saw_claw`、`pneumatic_grenade_hand`。
- [04_sprint_c_endgame_electric_soul.md](04_sprint_c_endgame_electric_soul.md)：**Sprint C 终局电驱与魂电（8 件）**——`electric_drive_core`、`soul_electric_sub_core`、`overclocked_tool_hand`、`railgun_arc_claw`、`electric_exoskeleton_leg`、`forearm_tesla_coil`、`soul_overload_capacitor`、`tactical_scanner_visor`。
- [05_bio_line_organs_and_hand.md](05_bio_line_organs_and_hand.md)：**生物改造线（13 件新增资产）**——`bio_prosthetic_hand`（巧手）、`bio_stabilizer_serum` 与 11 个生物器官原型（`infection_core`、`calcified_core`、`flesh_core`、`bone_claw`、`hook_scythe`、`venom_gland`、`biomass_cannon`、`abyssal_maw`、`brood_pouch`、`fungal_sac`、`martyrs_proof`）。

> 说明：首期 GUI 图集、GeckoLib 基础 3D 模型/动画（含 `mech_interface_socket`）、核心义肢/器官图标、剥离返还原生断肢图标（`native_*`）以及 Sprint A 机械入门阶 32 份 3D/图标资产均已全部交付并集成。后续批次新增资产将按本模板持续补充。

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

## 4. 3D 建模、骨骼枢轴、动画与副手绑定工程规范（强制红线）

所有新增与返修的 GeckoLib 3D 义肢/器官资产、PlayerAnimator 动作资产、挂载配置（`mounts/*.json`）以及副手异形手绑定物品，必须严格遵守以下 6 条工程红线；不符合本节验收标准的资产禁止合入主分支。

### 4.1 右侧解剖零点坐标系规范（Right-Limb Anatomical Zero-Point）

所有义肢 `.geo.json` 必须以 **右侧肢体（Steve 标准 4px 宽手臂/腿）的原生关节枢轴 `[0, 0, 0]`** 为 `root` 原点建模（单位：Bedrock/Blockbench 像素 `1 px = 1/16 block`，`+Y` 向上，`-Y` 沿肢体向末端延伸，`-Z` 朝向玩家正前方）：

| 义肢槽位 | 挂载骨骼 | `root` 枢轴 `[0, 0, 0]` 对应位置 | X 中心与包络范围（px） | Y 纵轴包络范围（px） | Z 纵深包络范围（px） | 交界防穿模要求 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **手臂** (`*_arm`) | `rightArm` | 右肩关节中心 | 中心 `X = +1.0`（范围 `[-1.0, +3.0]`） | `[+2.0, -8.2]` | `[-2.2, +2.2]` | 下端不得低于 `Y = -8.2`，禁止与手部 `wrist_cuff` 重叠 Z-fighting；若内置自带手部子骨，必须命名为 `bio_hand` 以便安装独立手部义肢或断手时自动隐藏 |
| **手部 / 异形手** (`*_hand` / `*_fist` / `*_claw`) | `rightArm` | 右肩关节中心（与手臂共享零点） | 中心 `X = +1.0`（腕套约 `[-1.35, +3.35]`） | 腕套 `[-5.7, -7.7]`，主体/武器末端 `[-8.0, -14.5]` | `[-2.35, +2.35]`（工具/爪可沿 `-Y` 外延） | 与原生/机械/生物手臂在 `Y = -6.0 ~ -8.0` 处自然套合；**禁止**以 `[0, 0, 0]` 为手腕中心再靠 `mounts/*.json` 硬偏补偿 |
| **大腿/小腿** (`*_leg`) | `rightLeg` | 右髋关节中心 | 中心 `X = 0.0`（范围 `[-2.0, +2.0]`） | `[0.0, -12.0]`（有独立足部时脚踝以上止于 `-9.0`） | `[-2.0, +2.0]` | 若自带足部子骨，必须命名为 `foot_base` 以便安装独立足部或断足时自动隐藏 |
| **足部** (`*_foot`) | `rightLeg` | 右髋关节中心（与腿共享零点） | 中心 `X = 0.0`（范围 `[-2.0, +2.0]`） | 踝套 `[-7.2, -10.2]`，脚底齐平地面 `Y = -12.0` | `[-2.5, +2.5]`（爪尖可向前 `-Z` 延伸） | 脚底严格落于 `Y = -12.0`，不得浮空或穿地 |
| **附着器官**（眼/耳/肩/前臂/胸/腹/背） | 对应身体骨骼 | 挂点默认局部原点 | 按器官尺寸居中 | 按器官部位配置 | 按器官部位配置 | 允许在 `mounts/*.json` 中配置精细偏移/缩放，义肢主体则必须保持 `offset: [0, 0, 0]` |

> **细臂（Alex / Slim 3px）适配**：渲染管线会在 `BodyModRenderLayer.applyProstheticGeoTransform` 中自动对细臂施加 `±0.5 px`（`±0.03125 block`）的 X 居中补偿；建模阶段只需严格对齐 Steve 4px 右臂中心 `X = +1.0`，禁止为细臂单独做第二套 `.geo.json`。

### 4.2 工具与武器末端共轴 `-Y` 规范（Coaxial `-Y` Axis）

玩家在第一人称、第三人称持举及挖掘姿态下，手臂的前指方向即是骨骼本地的 **`-Y` 轴**。
- 所有装在手部末端的功能头（钻头 `drill_bit`、圆锯 `saw_blade`、冲压锤 `press_head`、待机爪 `idle_claw`、打桩柱、爪刃、炮口等）必须**沿 `-Y` 轴向末端同轴伸出**（围绕 `X = +1.0, Z = 0.0` 居中），严禁横挂在转盘 `+X / -X / +Z / -Z` 侧面导致工作头穿入手臂或侧向戳空。
- 旋转轴必须与工作头几何中心轴一致：
  - 钻头自转绕 **`Y` 轴**（`[0, 0 -> 360, 0]`）并沿 **`-Y`** 往复推进；
  - 锯片切割绕 **`X` 轴**（`[0 -> 360, 0, 0]`）在 `YZ` 纵剖面旋转；
  - 冲压/打桩沿 **`-Y` 轴**线性往复。

### 4.3 单模型自动镜像与零偏移挂载规范（Single-Model Auto-Mirroring）

- 所有左右对称义肢只交付**一套右侧（`RIGHT`）模型**，禁止复制 `_left.geo.json` 文件。
- 渲染层在绘制 `LimbSide.LEFT` 时统一自动执行 X 轴镜像（`scale(-1, 1, 1)`），`mounts/*.json` 中严禁为义肢填写反手/反向占位偏移来抵消不规范模型原点；义肢默认偏移必须为 `[0, 0, 0]`。
- 若某件尚未交付独立 3D 资产的进阶/终局义肢（例如 Sprint B/C 机械件或 `bio_prosthetic_hand`）需要临时复用同族模型，必须在 `mounts/mech_geo_offsets.json` 或 `mounts/bio_geo_offsets.json` 中显式声明视觉别名字段：
  ```json
  "overclocked_tool_hand": {
    "model": "lsobodymod:geo/mech_tool_hand.geo.json",
    "animation": "lsobodymod:animations/mech_tool_hand.animation.json",
    "texture": "lsobodymod:textures/geo/mech_tool_hand.png",
    "tint": "#66E6FF",
    "offset": [0.0, 0.0, 0.0]
  }
  ```
- **防隐身保护**：`ClientRenderEvents.shouldHideNativeLimb` 仅在肢体被截肢（`AMPUTATED`）或 `BodyModRenderLayer.hasResolvedGeoModel(...)` 确认能加载到有效 `.geo.json` 时才隐藏原生肢体，避免任何未配置资产导致“空臂/左手消失”。

### 4.4 GeckoLib 多工作头动画与循环模式规范

- 同一 `.geo.json` 中共存多个可切换工作头（如 `drill_bit` / `saw_blade` / `press_head` / `idle_claw`）时，**每一个动画剪辑都必须显式写全所有工作头的 `scale` 通道**：当前激活工作头设为 `[1, 1, 1]`（或强调倍率如 `[1.35, 1.45, 1.35]`），其余非激活工作头必须设为 `[0, 0, 0]`，杜绝多头堆叠穿模。
- 过渡剪辑（如 `morph_switch`）设置 `"loop": false`，`BodyModRenderLayer` 将依据 `Animation.LoopType.PLAY_ONCE` / `HOLD_ON_LAST_FRAME` 以状态切换时刻为起点播放单次动画，不得强制对所有剪辑做无限取模循环。
- 调整 `.geo.json` 坐标对齐时，若复用既有贴图，必须完整保留每个 cube 的 `size` 与 `uv`（必要时配合 cube `rotation` 保持 Box-UV 像素映射 100% 一致）。

### 4.5 PlayerAnimator 双臂完整性、躯干稳定与仅手部抖动规范

- `assets/lsobodymod/player_animation/tool_hand_*.json` 必须成对维护 `*_left.json`（工具手在左手）与 `*_right.json`（工具手在右手），且**必须同时显式包含左右双臂（`left_arm` 与 `right_arm`）的 `rotation` 和 `position` 关键帧**：
  - 双臂的 `position` 必须保持 `[0, 0, 0]`，禁止在肩关节处做位移往复以免拉扯躯干/肩窝产生整身抖动。
  - 挖掘/锯切/变形（`drill` / `saw` / `morph`）：工具手臂保持稳态前探瞄准，对侧主手臂锁定在体侧支撑稳态（如 `right_arm` 旋转 `[10, -6, 5]`、`left_arm` 旋转 `[10, 6, -5]`）。
  - 协同加工（`process`）：对侧主手臂抬至胸前稳托待加工物品（`[-48, ±28, ∓6]`），与工具手形成双臂协同冲压姿态。
- **躯干不抖动、仅手部抖动**：
  - 挖掘/加工时的机械高频微振必须严格限制在手部 GeckoLib 模型的腕部及以下骨骼（`wrist_cuff`、`turret_wheel` 与对应工作头），禁止晃动肩部 `root` 或整条上臂 `PoseStack`；
  - 挖掘方块触发 `InputEvent.InteractionKeyMappingTriggered` 时屏蔽原版主手挥动（并保留破坏粒子与 8 tick 破块缓冲窗），右键加工返回 `InteractionResult.CONSUME`，同时由 `HumanoidModelToolHandMixin` 抑制原版 `setupAttackAnimation` 导致的躯干 `body.yRot` 左右扭动（完整保留潜行俯身与行走姿态）。
- 第一人称视角下：
  - 使用副手工具手工作时，`FirstPersonHandMixin` 保持主手 `swingProgress = 0` 且稳定下沉；
  - 处于 PlayerAnimator `FirstPersonMode.THIRD_PERSON_MODEL` 渲染通道时，经由 `ItemInHandLayerFirstPersonMixin` 桥接继续绘制 `BodyModRenderLayer`，防止 PlayerAnimator 过滤图层把义肢一并剔除。

### 4.6 副手绑定异形手（`BoundAlienHandItem`）差异化与 BetterCombat 原型规范

- 所有异形手义肢装备后强制绑定至副手，但**禁止**全部共享同一个静态名称、统一图标和单一战斗动作模板。
- 新增异形手义肢时必须同步检查并接入以下 4 项差异化映射：
  1. **代理物品与 BetterCombat 武器原型**：在 `BoundAlienHandItem.resolveBoundProxyItem` 中按战斗定位分流到对应隐藏代理物品：
     - `bound_alien_hand`（爪/快速连击类：`bettercombat:claw`）
     - `bound_heavy_fist`（重拳/榴弹/重击类：`bettercombat:fist`）
     - `bound_saw_cleaver`（锯刃/重劈类：`bettercombat:axe`）
     - `bound_mech_tool`（民生工具手类：**不配置** `weapon_attributes`，防止被 BetterCombat 劫持为近战双持武器）
  2. **动态 2D 图标委托**：通过 `BoundAlienHandBakedModel` 自动读取 `lsobodymod_source_item` 并委托给源义肢的 2D 物品模型，物品栏/快捷栏中直接显示对应异形手的专属图标；同时 `PlayerItemInHandLayerMixin` 屏蔽第三人称副手把该 2D 贴图额外渲染在 3D 义肢掌心。
  3. **动态名称、Tooltip 与近战面板**：`BoundAlienHandItem` 动态拼接 `%s [副手绑定]` 名称、继承源义肢 Tooltip，并在 `getAttributeModifiers` 中按源物品返回差异化基础攻击力与攻速。
  4. **同步状态条与冷却隔离**：客户端通过 `BoundAlienHandClientHelper` 在快捷栏实时显示对应手部的机械结构耐久条（琥珀/红）或生物稳定度条（青/绯红）；各异形手技能冷却必须调用 `addCooldown(boundStack.getItem(), ...)`，禁止硬编码 `ModItems.BOUND_ALIEN_HAND.get()`。

