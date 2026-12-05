# 美术外包需求：Sprint C（终局电驱 + Goety 魂电，共 8 件）

本需求单对应 `lsobodymod` Sprint C 终局机械与魂电改造线的 **8 件** 部件。

---

## 1. `electric_drive_core`（电驱核心）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `electric_drive_core` / 电驱核心 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `CHEST`（主核心），绑定玩家骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64` + 必填 `_glowmask.png` 电弧自发光层 |
| **风格参考** | 高压工业电驱核：黄铜/黑钢高压线圈外壳 + 中心青蓝特斯拉电弧反应室 + 无线受电感应环 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，感应环缓旋）、`overload`（循环，高频电弧脉动）、`low_durability_spark`（循环，短路闪烁） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/electric_drive_core.png`<br>`src/main/resources/assets/lsobodymod/geo/electric_drive_core.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/electric_drive_core.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/electric_drive_core_glowmask.png`<br>`src/main/resources/assets/lsobodymod/animations/electric_drive_core.animation.json` |

---

## 2. `soul_electric_sub_core`（魂电副核）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `soul_electric_sub_core` / 魂电副核 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_ABDOMEN` / `RIGHT_ABDOMEN`（副核心），绑定玩家骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64` + 必填 `_glowmask.png` 幽蓝魂火自发光层 |
| **风格参考** | Goety 诡厄魂能 × 工业电驱混搭：黑铁符文整流笼 + 玻璃灵魂虹吸罐 + 幽青电弧导管 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环，魂火剧烈脉动）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/soul_electric_sub_core.png`<br>`src/main/resources/assets/lsobodymod/geo/soul_electric_sub_core.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/soul_electric_sub_core.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/soul_electric_sub_core_glowmask.png`<br>`src/main/resources/assets/lsobodymod/animations/soul_electric_sub_core.animation.json` |

---

## 3. `overclocked_tool_hand`（超频工具手 · 异形手）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `overclocked_tool_hand` / 超频工具手 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；异形手槽位 `LEFT_HAND` / `RIGHT_HAND`，绑定骨骼 `leftArm` / `rightArm`（复用既有 `tool_hand_*` `player_animation` 动作） |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64` + `_glowmask.png` 高频等离子刃/钻头发光层 |
| **风格参考** | `mech_tool_hand` 的终局电驱进化版：黄铜深铁精密外壳 + 高压电磁线圈环绕旋转钻头与链锯 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`、`unpowered_lock`、`morph_switch`、`work_drill`、`work_saw`、`work_process_mainhand`、`overload`、`low_durability_spark` |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/overclocked_tool_hand.png`<br>`src/main/resources/assets/lsobodymod/geo/overclocked_tool_hand.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/overclocked_tool_hand.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/overclocked_tool_hand_glowmask.png`<br>`src/main/resources/assets/lsobodymod/animations/overclocked_tool_hand.animation.json` |

---

## 4. `railgun_arc_claw`（磁轨电弧爪 · 异形手）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `railgun_arc_claw` / 磁轨电弧爪 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型 + 可选 PlayerAnimator 蓄力动作；异形手槽位 `LEFT_HAND` / `RIGHT_HAND`，绑定骨骼 `leftArm` / `rightArm` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64` + 必填 `_glowmask.png` 磁轨蓝白电弧层 |
| **风格参考** | 工业电磁炮爪：双平行导电磁轨爪指 + 腕部高压电容阵 + 蓝白跳动电弧 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环，磁轨蓄能展开震颤）、`low_durability_spark`（循环）<br>可选 `player_animation` 文件名：`railgun_claw_charge_left.json`、`railgun_claw_charge_right.json` |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/railgun_arc_claw.png`<br>`src/main/resources/assets/lsobodymod/geo/railgun_arc_claw.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/railgun_arc_claw.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/railgun_arc_claw_glowmask.png`<br>`src/main/resources/assets/lsobodymod/animations/railgun_arc_claw.animation.json` |

---

## 5. `electric_exoskeleton_leg`（电驱外骨腿）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `electric_exoskeleton_leg` / 电驱外骨腿 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；义肢槽位 `LEFT_LEG` / `RIGHT_LEG`，绑定骨骼 `leftLeg` / `rightLeg`（下肢层 `setUpperPart(false)`） |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64` + `_glowmask.png` 动能回收指示灯 |
| **风格参考** | 精密伺服外骨骼腿：深铁骨架 + 黄铜伺服电机关节 + 膝部动能回收线圈 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环，疾跑伺服高频运转）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/electric_exoskeleton_leg.png`<br>`src/main/resources/assets/lsobodymod/geo/electric_exoskeleton_leg.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/electric_exoskeleton_leg.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/electric_exoskeleton_leg_glowmask.png`<br>`src/main/resources/assets/lsobodymod/animations/electric_exoskeleton_leg.animation.json` |

---

## 6. `forearm_tesla_coil`（前臂特斯拉线圈）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `forearm_tesla_coil` / 前臂特斯拉线圈 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_FOREARM` / `RIGHT_FOREARM`，绑定骨骼 `leftArm` / `rightArm` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64` + 必填 `_glowmask.png` 顶部放电环发光层 |
| **风格参考** | 微型工业特斯拉线圈：铜线绕组 + 顶部环形放电电极 + 绝缘瓷环 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环，放电环高速脉动）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/forearm_tesla_coil.png`<br>`src/main/resources/assets/lsobodymod/geo/forearm_tesla_coil.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/forearm_tesla_coil.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/forearm_tesla_coil_glowmask.png`<br>`src/main/resources/assets/lsobodymod/animations/forearm_tesla_coil.animation.json` |

---

## 7. `soul_overload_capacitor`（魂电过载电容）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `soul_overload_capacitor` / 魂电过载电容 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_ABDOMEN` / `RIGHT_ABDOMEN`，绑定骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64` + 必填 `_glowmask.png` 灵魂电弧电容发光层 |
| **风格参考** | 诡厄灵魂莱顿瓶组：双联黑曜石/黄铜灵魂电容管 + 幽青过载电弧桥 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/soul_overload_capacitor.png`<br>`src/main/resources/assets/lsobodymod/geo/soul_overload_capacitor.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/soul_overload_capacitor.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/soul_overload_capacitor_glowmask.png`<br>`src/main/resources/assets/lsobodymod/animations/soul_overload_capacitor.animation.json` |

---

## 8. `tactical_scanner_visor`（战术扫描义眼）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `tactical_scanner_visor` / 战术扫描义眼 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `EYE`，绑定骨骼 `head` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64` + 必填 `_glowmask.png` 青红战术目镜发光层 |
| **风格参考** | `mech_eye_visor` 的终局战术升级版：黑钢流线型双目/单目战术瞄准护目镜 + 侧置激光测距仪 + 青绿扫描视窗 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，扫描光条微移）、`overload`（循环）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/tactical_scanner_visor.png`<br>`src/main/resources/assets/lsobodymod/geo/tactical_scanner_visor.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/tactical_scanner_visor.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/tactical_scanner_visor_glowmask.png`<br>`src/main/resources/assets/lsobodymod/animations/tactical_scanner_visor.animation.json` |
