# 美术外包需求：Sprint B 第一批（进阶机械核心 / 机械臂 / 气罐与储液囊，共 7 件）

本需求单对应 `lsobodymod` Sprint B 第一批新增的 **7 件** 机械改造部件。
> 注：`mech_interface_socket`（重型机械接口插座）已具备完整 3D/贴图/动画/图标资产，无需外包补做。

---

## 1. `furnace_core`（熔炉核心）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `furnace_core` / 熔炉核心 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `CHEST`（主核心），绑定玩家骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`（可选 `_glowmask.png` 炉火自发光层），像素密度对齐原版 16px/格 |
| **风格参考** | Create 机械动力工业风：铸铁炉膛框架 + 黄铜压力表 + 铜管导热歧管 + 栅格内可见橙红炽热煤火/烈焰核心 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名（全小写蛇形）：`gear_idle`（循环，齿轮缓转与炉火微呼吸）、`overload`（循环，炉膛高频脉动与蒸汽阀抖动）、`low_durability_spark`（循环，卡顿偏摆） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/furnace_core.png`<br>`src/main/resources/assets/lsobodymod/geo/furnace_core.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/furnace_core.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/furnace_core_glowmask.png`（可选）<br>`src/main/resources/assets/lsobodymod/animations/furnace_core.animation.json` |

---

## 2. `side_furnace_core`（(副)侧炉）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `side_furnace_core` / (副)侧炉 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_ABDOMEN` / `RIGHT_ABDOMEN`（副核心），绑定玩家骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`（可选 `_glowmask.png`），体积较主炉紧凑贴合侧腹 |
| **风格参考** | Create 机械动力工业风：小型侧挂式黄铜/铸铁辅助锅炉，带散热鳍片与细导气管，强调保温取暖质感 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/side_furnace_core.png`<br>`src/main/resources/assets/lsobodymod/geo/side_furnace_core.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/side_furnace_core.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/side_furnace_core_glowmask.png`（可选）<br>`src/main/resources/assets/lsobodymod/animations/side_furnace_core.animation.json` |

---

## 3. `pneumatic_core`（气动核心）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `pneumatic_core` / 气动核心 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `CHEST`（主核心），绑定玩家骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`（可选 `_glowmask.png` 气压指示灯） |
| **风格参考** | Create 机械动力工业风：铜制高压活塞泵 + 双联气压表 + 青白气体护盾发生环，与 Create 铜背罐风格统一 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，活塞往复泵气）、`overload`（循环，高速加压震动）、`low_durability_spark`（循环，泄压卡顿） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/pneumatic_core.png`<br>`src/main/resources/assets/lsobodymod/geo/pneumatic_core.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/pneumatic_core.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/pneumatic_core_glowmask.png`（可选）<br>`src/main/resources/assets/lsobodymod/animations/pneumatic_core.animation.json` |

---

## 4. `andesite_mech_arm`（安山机械臂）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `andesite_mech_arm` / 安山机械臂 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；义肢槽位 `LEFT_ARM` / `RIGHT_ARM`，绑定玩家骨骼 `leftArm` / `rightArm`（需适配第一人称与第三人称） |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`，臂长与原版玩家手臂一致，肩部与前臂预留视觉接口卡槽 |
| **风格参考** | Create 安山合金风格：灰蓝安山合金外壳 + 原木衬板 + 外露传动齿轮与铆钉结构 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，肘部小齿轮缓转）、`overload`（循环，高频驱动抖动）、`low_durability_spark`（循环，关节错位卡顿） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/andesite_mech_arm.png`<br>`src/main/resources/assets/lsobodymod/geo/andesite_mech_arm.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/andesite_mech_arm.png`<br>`src/main/resources/assets/lsobodymod/animations/andesite_mech_arm.animation.json` |

---

## 5. `brass_mech_arm`（黄铜机械臂）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `brass_mech_arm` / 黄铜机械臂 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；义肢槽位 `LEFT_ARM` / `RIGHT_ARM`，绑定玩家骨骼 `leftArm` / `rightArm`（需适配第一人称与第三人称） |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`（可选 `_glowmask.png` 精密电子管微光） |
| **风格参考** | Create 精密黄铜风格：抛光黄铜装甲板 + 深色胡桃木内衬 + 精密差分齿轮与液压伺服连杆，明显高级于安山机械臂 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，精密齿轮顺滑旋转）、`overload`（循环，伺服高速微振）、`low_durability_spark`（循环，电弧漏电卡顿） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/brass_mech_arm.png`<br>`src/main/resources/assets/lsobodymod/geo/brass_mech_arm.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/brass_mech_arm.png`<br>`src/main/resources/assets/lsobodymod/textures/geo/brass_mech_arm_glowmask.png`（可选）<br>`src/main/resources/assets/lsobodymod/animations/brass_mech_arm.animation.json` |

---

## 6. `high_pressure_air_tank`（内置高压气罐）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `high_pressure_air_tank` / 内置高压气罐 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `BACK`，绑定玩家骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`，贴合背部中心不遮挡双臂摆动 |
| **风格参考** | Create 工业气动风格：双联嵌入式铜制高压气瓶 + 顶部减压阀与供氧软管，工业紧实感强 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，指针微摆）、`overload`（循环，安全阀高频轻震）、`low_durability_spark`（循环，管路抖动） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/high_pressure_air_tank.png`<br>`src/main/resources/assets/lsobodymod/geo/high_pressure_air_tank.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/high_pressure_air_tank.png`<br>`src/main/resources/assets/lsobodymod/animations/high_pressure_air_tank.animation.json` |

---

## 7. `copper_fluid_sac`（铜制储液囊）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `copper_fluid_sac` / 铜制储液囊 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_ABDOMEN` / `RIGHT_ABDOMEN`，绑定玩家骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`（带透明/半透明玻璃视窗表现储液结构） |
| **风格参考** | Create 流体管道风格：铜制加固液罐 + 中央条形玻璃视窗 + 顶部单向注液接头（呼应站立在注液器下直接灌液的机制） |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，液囊轻微起伏）、`overload`（循环，加压脉动）、`low_durability_spark`（循环，泄压抖动） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/copper_fluid_sac.png`<br>`src/main/resources/assets/lsobodymod/geo/copper_fluid_sac.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/copper_fluid_sac.png`<br>`src/main/resources/assets/lsobodymod/animations/copper_fluid_sac.animation.json` |
