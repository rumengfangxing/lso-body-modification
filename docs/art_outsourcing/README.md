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
