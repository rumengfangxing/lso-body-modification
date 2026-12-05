# 美术外包需求单 05：生物改造线（巧手义肢 + 抗排异血清 + 11 生物器官原型）

- **所属批次**：生物改造线（`todolist.txt` 第四节，共 13 件待新增美术资产）
- **风格参考**：暗黑生物血肉 / 真菌寄生工业有机体（Biomancy / Spore 风格：深绯红肌纤维、骨白几丁质外甲、荧光孢子囊泡与脉动生物发光管路）
- **既有已交付资产说明（无需重复制作）**：以下 5 件生物底座已具备完整 `.geo.json`、`.animation.json`、`textures/geo/` 与 `textures/item/` 资产并完成集成，请保持画风一致即可：
  - `bio_prosthetic_arm`（共生血肉义臂）
  - `bio_prosthetic_leg`（共生血肉义腿）
  - `bio_prosthetic_foot`（共生血肉义足）
  - `alien_claw_hand`（异形裂爪——锁副手异形手，**切勿与巧手 `bio_prosthetic_hand` 混用**）
  - `bionic_interface_node`（仿生神经接口）

---

## 1. 资产清单与槽位规格（共 13 件）

| 序号 | 英文程序 ID (`lsobodymod:*`) | 中文展示名 | 用途与槽位归属 | 绑定骨骼 | 分辨率 / UV 规格 | 所需 GeckoLib 动画剪辑（全小写蛇形） |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | `bio_prosthetic_hand` | 共生血肉巧手 | `HAND` 生物巧手（保留主手/手持物品功能，与 `alien_claw_hand` 严格区分） | `leftArm` / `rightArm` | `32×32` Geo + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 2 | `bio_stabilizer_serum` | 仿生抗排异血清 | 物品图标（无 3D 穿戴模型；含荧光翠绿与血肉抑制液玻璃瓶） | 无 | `16×16` 物品图标（可选 `.mcmeta` 微脉动） | 无 |
| 3 | `infection_core` | 感染核心 | `CHEST` / `LEFT_ABDOMEN` / `RIGHT_ABDOMEN` 生物主/副核 | `body` | `64×64` Geo + `_glowmask.png` + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 4 | `calcified_core` | 钙化核心 | `CHEST` / `LEFT_ABDOMEN` / `RIGHT_ABDOMEN` 骨甲主/副核 | `body` | `64×64` Geo + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 5 | `flesh_core` | 血肉核心 | `CHEST` / `LEFT_ABDOMEN` / `RIGHT_ABDOMEN` 再生主/副核 | `body` | `64×64` Geo + `_glowmask.png` + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 6 | `bone_claw` | 骨爪 | `LEFT/RIGHT_FOREARM`（前臂弹出骨刃）/ `LEFT/RIGHT_SHOULDER`（肩甲骨刺） | `leftArm` / `rightArm` | `32×32` Geo + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 7 | `hook_scythe` | 钩镰 | `LEFT/RIGHT_FOREARM`（肌腱钩爪）/ `BACK`（背生螳螂镰刃） | `leftArm` / `rightArm` / `body` | `64×64` Geo + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 8 | `venom_gland` | 毒腺 | `LEFT/RIGHT_FOREARM` / `EYE` / `LEFT/RIGHT_ABDOMEN` | `leftArm` / `rightArm` / `head` / `body` | `32×32` Geo + `_glowmask.png` + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 9 | `biomass_cannon` | 生物质炮 | `LEFT/RIGHT_SHOULDER`（肩载酸液臼炮）/ `LEFT/RIGHT_FOREARM`（前臂骨针机关炮） | `leftArm` / `rightArm` | `64×64` Geo + `_glowmask.png` + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 10 | `abyssal_maw` | 深渊巨口 | `CHEST`（胸腔裂口利齿）/ `LEFT/RIGHT_ABDOMEN`（腹腔吞噬胃囊） | `body` | `64×64` Geo + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 11 | `brood_pouch` | 育儿袋 | `LEFT/RIGHT_ABDOMEN`（共生育囊）/ `BACK`（背负蜂巢卵囊） | `body` | `64×64` Geo + `_glowmask.png` + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 12 | `fungal_sac` | 菌囊 | `BACK`（背生孢子喷口）/ `LEFT/RIGHT_ABDOMEN`（腹腔生物质蓄囊） | `body` | `64×64` Geo + `_glowmask.png` + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |
| 13 | `martyrs_proof` | 殉道者之证 | `CHEST`（血契荆棘圣印）/ `EYE`（血瞳圣痕）/ `EAR`（痛觉共鸣耳蜗） | `body` / `head` | `32×32` Geo + `_glowmask.png` + `16×16` 图标 | `steady_pulse`（循环）, `restless_twitch`（循环）, `rejection_spasm`（循环） |

---

## 2. 可选 `player_animation` 第三人称玩家动作清单（`FirstPersonMode.DISABLED`）

以下动作文件为第三人称主动技能增强演出，按 `PlayerAnimator` 1.20 JSON 规范交付：
- `src/main/resources/assets/lsobodymod/player_animation/alien_claw_pounce_left.json`
- `src/main/resources/assets/lsobodymod/player_animation/alien_claw_pounce_right.json`
- `src/main/resources/assets/lsobodymod/player_animation/hook_scythe_pull_left.json`
- `src/main/resources/assets/lsobodymod/player_animation/hook_scythe_pull_right.json`
- `src/main/resources/assets/lsobodymod/player_animation/abyssal_maw_bite.json`

---

## 3. 最终交付路径与命名规范

对上表除 `bio_stabilizer_serum` 外的 12 件穿戴资产 `<id>`：
- GeckoLib 模型：`src/main/resources/assets/lsobodymod/geo/<id>.geo.json`
- GeckoLib 贴图：`src/main/resources/assets/lsobodymod/textures/geo/<id>.png`
- 自发光遮罩（标有 `_glowmask` 项）：`src/main/resources/assets/lsobodymod/textures/geo/<id>_glowmask.png`
- GeckoLib 动画：`src/main/resources/assets/lsobodymod/animations/<id>.animation.json`
- 物品图标（全部 13 件）：`src/main/resources/assets/lsobodymod/textures/item/<id>.png`
- 挂点微调文件（已预置多槽位 `overrides` 模板）：`src/main/resources/assets/lsobodymod/mounts/bio_geo_offsets.json`
