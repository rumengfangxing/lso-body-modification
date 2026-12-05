# 美术外包需求：Sprint B 第二批（下肢义肢 3 件 + 肩/前臂/背/腹器官 6 件，共 9 件）

本需求单对应 `lsobodymod` Sprint B 第二批新增的 **9 件** 进阶机械改造部件。

---

## 1. `pneumatic_leap_leg`（气动跃动腿）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `pneumatic_leap_leg` / 气动跃动腿 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；义肢槽位 `LEFT_LEG` / `RIGHT_LEG`，绑定玩家骨骼 `leftLeg` / `rightLeg` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`，贴合玩家腿部骨骼比例与下肢分离层（`setUpperPart(false)`） |
| **风格参考** | Create 气动工业风：铜制气压推杆 + 弹簧减震骨架 + 侧置喷气阀 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，气压杆轻缓伸缩）、`overload`（循环，高压蓄力高频轻震）、`low_durability_spark`（循环，关节错位卡顿） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/pneumatic_leap_leg.png`<br>`src/main/resources/assets/lsobodymod/geo/pneumatic_leap_leg.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/pneumatic_leap_leg.png`<br>`src/main/resources/assets/lsobodymod/animations/pneumatic_leap_leg.animation.json` |

---

## 2. `anchored_heavy_foot`（锚定重足）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `anchored_heavy_foot` / 锚定重足 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；义肢槽位 `LEFT_FOOT` / `RIGHT_FOOT`，绑定玩家骨骼 `leftLeg` / `rightLeg` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`，脚底加厚锚爪造型 |
| **风格参考** | Create 重工铸铁风：厚重铸铁抓地战靴 + 液压防震踝环 + 可展开地面锚爪 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/anchored_heavy_foot.png`<br>`src/main/resources/assets/lsobodymod/geo/anchored_heavy_foot.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/anchored_heavy_foot.png`<br>`src/main/resources/assets/lsobodymod/animations/anchored_heavy_foot.animation.json` |

---

## 3. `fluid_turbine_foot`（流体涡轮推进足）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `fluid_turbine_foot` / 流体涡轮推进足 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；义肢槽位 `LEFT_FOOT` / `RIGHT_FOOT`，绑定玩家骨骼 `leftLeg` / `rightLeg` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`（可选 `_glowmask.png` 喷口微光） |
| **风格参考** | Create 铜管流体推进风：脚跟双联铜制螺旋桨/水射流喷口 + 流体导流鳍片 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，叶轮缓转）、`overload`（循环，涡轮高速喷射旋转）、`low_durability_spark`（循环，叶轮卡顿） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/fluid_turbine_foot.png`<br>`src/main/resources/assets/lsobodymod/geo/fluid_turbine_foot.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/fluid_turbine_foot.png`<br>`src/main/resources/assets/lsobodymod/animations/fluid_turbine_foot.animation.json` |

---

## 4. `shear_buffer_pin`（剪切缓冲销）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `shear_buffer_pin` / 剪切缓冲销 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_SHOULDER` / `RIGHT_SHOULDER`，绑定玩家骨骼 `leftArm` / `rightArm` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`，紧凑贴合肩关节外侧 |
| **风格参考** | 机械安全栓风格：黄黑警示条纹保险销 + 铜制缓冲阻尼套筒 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/shear_buffer_pin.png`<br>`src/main/resources/assets/lsobodymod/geo/shear_buffer_pin.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/shear_buffer_pin.png`<br>`src/main/resources/assets/lsobodymod/animations/shear_buffer_pin.animation.json` |

---

## 5. `shoulder_exhaust_vent`（肩部泄压排气管）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `shoulder_exhaust_vent` / 肩部泄压排气管 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_SHOULDER` / `RIGHT_SHOULDER`，绑定玩家骨骼 `leftArm` / `rightArm` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`，斜向后上方伸出的双管蒸汽烟囱 |
| **风格参考** | Create 蒸汽机排气风：带活动风门盖的黄铜/铸铁排气管 + 散热百叶 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，风门微颤）、`overload`（循环，风门大开喷气震动）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/shoulder_exhaust_vent.png`<br>`src/main/resources/assets/lsobodymod/geo/shoulder_exhaust_vent.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/shoulder_exhaust_vent.png`<br>`src/main/resources/assets/lsobodymod/animations/shoulder_exhaust_vent.animation.json` |

---

## 6. `shoulder_rivet_gun`（肩载铆钉速射炮）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `shoulder_rivet_gun` / 肩载铆钉速射炮 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_SHOULDER` / `RIGHT_SHOULDER`，绑定玩家骨骼 `leftArm` / `rightArm` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`（可选 `_glowmask.png` 枪口红热铆钉） |
| **风格参考** | Create 机械重工炮塔：微型肩挂黄铜转轮炮管 + 弹链供弹盒 + 加热线圈 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，炮管微调）、`overload`（循环，高速旋管后坐）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/shoulder_rivet_gun.png`<br>`src/main/resources/assets/lsobodymod/geo/shoulder_rivet_gun.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/shoulder_rivet_gun.png`<br>`src/main/resources/assets/lsobodymod/animations/shoulder_rivet_gun.animation.json` |

---

## 7. `flywheel_accumulator`（高压飞轮蓄能器）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `flywheel_accumulator` / 高压飞轮蓄能器 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `BACK`，绑定玩家骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64` |
| **风格参考** | Create 标志性黄铜飞轮（Flywheel）：背部竖置大型黄铜重型飞轮 + 离合制动钳与传动轴 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环，飞轮匀速旋转）、`overload`（循环，满蓄能高速狂转）、`low_durability_spark`（循环，偏心抖动） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/flywheel_accumulator.png`<br>`src/main/resources/assets/lsobodymod/geo/flywheel_accumulator.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/flywheel_accumulator.png`<br>`src/main/resources/assets/lsobodymod/animations/flywheel_accumulator.animation.json` |

---

## 8. `slag_spitter_sac`（熔渣喷射囊）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `slag_spitter_sac` / 熔渣喷射囊 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_ABDOMEN` / `RIGHT_ABDOMEN`，绑定玩家骨骼 `body` |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`（可选 `_glowmask.png` 熔渣裂隙自发光） |
| **风格参考** | 高炉熔渣囊风格：铸铁隔热笼罩 + 暗红炽热熔渣压力囊 + 前向导流喷口 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环，高压鼓动）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/slag_spitter_sac.png`<br>`src/main/resources/assets/lsobodymod/geo/slag_spitter_sac.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/slag_spitter_sac.png`<br>`src/main/resources/assets/lsobodymod/animations/slag_spitter_sac.animation.json` |

---

## 9. `waterjet_nozzle`（高压水射流喷嘴）

| 字段 | 说明 |
| :--- | :--- |
| **资产名称与 ID** | `waterjet_nozzle` / 高压水射流喷嘴 |
| **用途与槽位归属** | 物品图标 + GeckoLib 3D 模型；解剖槽位 `LEFT_FOREARM` / `RIGHT_FOREARM`，绑定玩家骨骼 `leftArm` / `rightArm`（需适配第一人称小臂挂点） |
| **分辨率 / UV 规格** | 物品图标 `16×16`；GeckoLib 贴图 `64×64`，贴合小臂外侧并朝向腕部前方 |
| **风格参考** | Create 铜管加压喷枪风：铜制收缩喷嘴 + 侧面压力阀 + 连接上臂的软管接口 |
| **所需动画帧或状态列表** | GeckoLib 剪辑名：`gear_idle`（循环）、`overload`（循环，喷口震动加压）、`low_durability_spark`（循环） |
| **最终交付路径与命名规范** | `src/main/resources/assets/lsobodymod/textures/item/waterjet_nozzle.png`<br>`src/main/resources/assets/lsobodymod/geo/waterjet_nozzle.geo.json`<br>`src/main/resources/assets/lsobodymod/textures/geo/waterjet_nozzle.png`<br>`src/main/resources/assets/lsobodymod/animations/waterjet_nozzle.animation.json` |
