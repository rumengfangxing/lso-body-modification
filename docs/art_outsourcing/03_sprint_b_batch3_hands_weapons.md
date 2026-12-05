# 美术外包需求：Sprint B 第三批（上肢巧手与重型机械武装，共 4 件）

本需求单对应 `lsobodymod` Sprint B 第三批（收官批）新增的 **4 件** 手部义肢。

---

## 1. `telescopic_mech_hand`（伸缩机械手 · 巧手）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `telescopic_mech_hand` / 伸缩机械手 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；巧手义肢槽位 `LEFT_HAND` / `RIGHT_HAND`，绑定玩家骨骼 `leftArm` / `rightArm`（需适配第一人称与第三人称） |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`，支持与手持物品自然贴合 |
| **风格参考** | Create 机械伸展臂（Extendo Grip）同源黄铜剪叉伸缩结构 + 精密多指巧手 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，剪叉节微调呼吸）、`overload`（循环）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/telescopic_mech_hand.png`<br>`src/main/resources/assets/lsobodymod/geo/telescopic_mech_hand.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/telescopic_mech_hand.png`<br>`src/main/resources/assets/lsobodymod/animations/telescopic_mech_hand.animation.json` |

---

## 2. `pile_bunker_fist`（工业打桩拳 · 异形手）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `pile_bunker_fist` / 工业打桩拳 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型 + 可选 PlayerAnimator 蓄压动作；异形手槽位 `LEFT_HAND` / `RIGHT_HAND`，绑定玩家骨骼 `leftArm` / `rightArm` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`（可选 `_glowmask.png` 泄压槽橙红微光） |
| **风格参考** | 重工业气动打桩机拳套：厚重铸铁护拳 + 中心粗大钨钢打桩撞针 + 双侧黄铜加压气缸 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环，撞针蓄压后退震颤）、`low_durability_spark`（循环）<br>可选 `player_animation` 文件名：`pile_bunker_charge_left.json`、`pile_bunker_charge_right.json` |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/pile_bunker_fist.png`<br>`src/main/resources/assets/lsobodymod/geo/pile_bunker_fist.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/pile_bunker_fist.png`<br>`src/main/resources/assets/lsobodymod/animations/pile_bunker_fist.animation.json`<br>`src/main/resources/assets/lsobodymod/player_animation/pile_bunker_charge_left.json` / `right.json` |

---

## 3. `crusher_saw_claw`（重型粉碎锯爪 · 异形手）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `crusher_saw_claw` / 重型粉碎锯爪 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型 + 可选 PlayerAnimator 绞杀动作；异形手槽位 `LEFT_HAND` / `RIGHT_HAND`，绑定玩家骨骼 `leftArm` / `rightArm` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`，双对向锯齿钳爪与中置旋转圆锯片 |
| **风格参考** | Create 粉碎轮/动力锯工业武器风：对向咬合链锯钳 + 暗钢齿刃 + 铆接护手罩 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，锯片怠速慢转）、`overload`（循环，高速旋转绞杀震动）、`low_durability_spark`（循环）<br>可选 `player_animation` 文件名：`crusher_saw_channel_left.json`、`crusher_saw_channel_right.json` |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/crusher_saw_claw.png`<br>`src/main/resources/assets/lsobodymod/geo/crusher_saw_claw.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/crusher_saw_claw.png`<br>`src/main/resources/assets/lsobodymod/animations/crusher_saw_claw.animation.json`<br>`src/main/resources/assets/lsobodymod/player_animation/crusher_saw_channel_left.json` / `right.json` |

---

## 4. `pneumatic_grenade_hand`（气动重榴弹手 · 异形手）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `pneumatic_grenade_hand` / 气动重榴弹手 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型 + 可选 PlayerAnimator 击发后坐动作；异形手槽位 `LEFT_HAND` / `RIGHT_HAND`，绑定玩家骨骼 `leftArm` / `rightArm` |
| **分辨率 / UV 规格** | 物品图标 `16×16`（同时兼作飞行榴弹临时图标渲染）；GeckoLib 贴图 `64×64` |
| **风格参考** | Create 铜制气动迫击炮臂炮：大口径铜黄铜混合炮管 + 侧置气压缓冲筒 + 旋转装填弹鼓 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环，弹鼓预旋蓄压）、`low_durability_spark`（循环）<br>可选 `player_animation` 文件名：`grenade_hand_fire_left.json`、`grenade_hand_fire_right.json` |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/pneumatic_grenade_hand.png`<br>`src/main/resources/assets/lsobodymod/geo/pneumatic_grenade_hand.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/pneumatic_grenade_hand.png`<br>`src/main/resources/assets/lsobodymod/animations/pneumatic_grenade_hand.animation.json`<br>`src/main/resources/assets/lsobodymod/player_animation/grenade_hand_fire_left.json` / `right.json` |
