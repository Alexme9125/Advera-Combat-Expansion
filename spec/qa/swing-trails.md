# 挥击剑迹核对与实测

2026 年 12 月 27 日 · 0.5.1-trails 测试记录，以 0.5.1 为对照

0.5.3 已将天境的惊雷飞刀改为投掷物，下文保留当时的近战测试结果。当前用法和两版实测见[惊雷飞刀与处决复测](finishers-0.5.3.md)。

纳米剑通电后沿剑身发出绿色弧光，关闭后没有拖尾。曜铜剑补上了贴着剑刃的铜金色弧光，飞出去的剑气仍然独立结算。已有剑迹的动画沿用原来的颜色和时间。两版的服务端武器配置均与 0.5.1 逐字节一致。

| 检查项 | Forge 1.20.1 | NeoForge 1.21.1 |
|---|---:|---:|
| 原适配表内的近战武器和工具 | 156 | 144 |
| 其中已有静态剑迹 | 70 | 64 |
| 其中本次补上静态剑迹 | 84 | 78 |
| 其中按开关动态绘制 | 2 | 2 |
| 另补外观的曜铜装备 | 5 | 5 |
| 实际加载且能与动画时段组合的静态剑迹 | 159 | 147 |
| 客户端全部外观检查 | 198 / 198 | 184 / 184 |
| 服务端全部武器和工具检查 | 195 / 195 | 181 / 181 |

两把动态武器中，量子光剑原已有剑迹，本次补的是纳米剑。客户端外观总数还包括保留原生显示的远程装备和盾牌。两版数量相差的六项新增剑迹来自冰与火的蚁甲工具。

## 动作检查

- 珊瑚钺的首段普攻有 0.30 秒起手过渡，正式动作中的攻击时段在 0.16 秒结束。先前按过渡时间提前结束了粒子，客户端没有画出轨迹。改用正式动作的时间后，两版的连续三击都生成了轨迹。
- 惊雷飞刀起手、青铜剑冲刺、曜铜斧跳劈都补出了轨迹。双冰剑和双仪式匕首跳劈时，左右手分别生成一条。原版铁剑使用相同的冲刺动作时，扩展没有额外补绘。
- 混持纳米剑和曜铜剑，第一击为主手绿光，第二击为副手铜金光，收尾时两把武器同时出手。量子光剑的单持、双持也分别复测。
- 拳套只跟随实际出拳的手。曜铜三叉戟沿用当前版本的原有动作和三叉戟渲染器。它的起手使用空手，第二击才轮到持戟手，此时可见轨迹。五种已配置三叉戟预设的投掷武器使用各自的近战剑迹。
- 在独立的平坦测试世界中，两版各跑了 23 组。测试客户端检查了实际生成的轨迹顶点，并对照第三人称截图。冲刺和跳劈由测试程序直接播放相应攻击动画。全表另做物品注册和渲染检查，未逐件逐招录制，也未检查全部第三方资源包、光影或第一人称视角。

## 与 0.5.2 一起复测

在包含新处决动作的 0.5.2 工程中，Forge 和 NeoForge 各追加 9 组，覆盖纳米剑的通电、关剑、曜铜剑单持、两剑混持、珊瑚钺三连击、双冰剑跳劈、双匕首跳劈和量子光剑单持、双持。Forge 首次连接超时，换用独立实例后完成全部 9 组。两版测试包里的运行类及物品资源均与对应的无测试代码构建一致。

## 逐项清单

以下按物品 ID 统计，列出原适配表内补上的剑迹和另外五件曜铜装备。仅补动作时段的已有剑迹不重复计入。

### 机电纪元

| 物品 | 注册 ID | 适用版本 |
|---|---|---|
| 纳米剑 | `mhera:nano_saber` | 两版 |
| 青铜镐 | `mhera:bronze_pickaxe` | 两版 |
| 青铜锄 | `mhera:bronze_hoe` | 两版 |
| 青铜铲 | `mhera:bronze_shovel` | 两版 |
| 链锯 | `mhera:chainsaw` | 两版 |
| 采矿钻头 | `mhera:drill` | 两版 |
| 钻石钻头 | `mhera:diamond_drill` | 两版 |
| 铱钻头 | `mhera:iridium_drill` | 两版 |

### 冒险纪元

| 物品 | 注册 ID | 适用版本 |
|---|---|---|
| 曜铜剑 | `avera:radiant_copper_sword` | 两版 |
| 曜铜斧 | `avera:radiant_copper_axe` | 两版 |
| 曜铜镐 | `avera:radiant_copper_pickaxe` | 两版 |
| 曜铜锹 | `avera:radiant_copper_shovel` | 两版 |
| 曜铜锄 | `avera:radiant_copper_hoe` | 两版 |

### 暮色森林

| 物品 | 注册 ID | 适用版本 |
|---|---|---|
| 铁木镐 | `twilightforest:ironwood_pickaxe` | 两版 |
| 铁木锹 | `twilightforest:ironwood_shovel` | 两版 |
| 铁木锄 | `twilightforest:ironwood_hoe` | 两版 |
| 钢叶镐 | `twilightforest:steeleaf_pickaxe` | 两版 |
| 迷宫破坏者 | `twilightforest:mazebreaker_pickaxe` | 两版 |
| 钢叶锹 | `twilightforest:steeleaf_shovel` | 两版 |
| 钢叶锄 | `twilightforest:steeleaf_hoe` | 两版 |
| 链锤 | `twilightforest:block_and_chain` | 两版 |
| 巨人镐 | `twilightforest:giant_pickaxe` | 两版 |

### 天境

| 物品 | 注册 ID | 适用版本 |
|---|---|---|
| 天根木镐 | `aether:skyroot_pickaxe` | 两版 |
| 圣石镐 | `aether:holystone_pickaxe` | 两版 |
| 天根木锹 | `aether:skyroot_shovel` | 两版 |
| 圣石锹 | `aether:holystone_shovel` | 两版 |
| 天根木锄 | `aether:skyroot_hoe` | 两版 |
| 圣石锄 | `aether:holystone_hoe` | 两版 |
| 紫晶镐 | `aether:zanite_pickaxe` | 两版 |
| 紫晶锹 | `aether:zanite_shovel` | 两版 |
| 紫晶锄 | `aether:zanite_hoe` | 两版 |
| 重力晶镐 | `aether:gravitite_pickaxe` | 两版 |
| 武神圣镐 | `aether:valkyrie_pickaxe` | 两版 |
| 重力晶锹 | `aether:gravitite_shovel` | 两版 |
| 武神圣锹 | `aether:valkyrie_shovel` | 两版 |
| 重力晶锄 | `aether:gravitite_hoe` | 两版 |
| 武神圣锄 | `aether:valkyrie_hoe` | 两版 |
| 创世者飞锤 | `aether:hammer_of_kingbdogz` | 两版 |
| 惊雷飞刀 | `aether:lightning_knife` | 两版 |

### 灾变

| 物品 | 注册 ID | 适用版本 |
|---|---|---|
| 黑钢镐 | `cataclysm:black_steel_pickaxe` | 两版 |
| 黑钢锹 | `cataclysm:black_steel_shovel` | 两版 |
| 黑钢锄 | `cataclysm:black_steel_hoe` | 两版 |
| 珊瑚长矛 | `cataclysm:coral_spear` | 两版 |
| 珊瑚钺 | `cataclysm:coral_bardiche` | 两版 |
| 守卫者护手 | `cataclysm:gauntlet_of_guard` | 两版 |
| 壁垒护手 | `cataclysm:gauntlet_of_bulwark` | 两版 |
| 漩涡护手 | `cataclysm:gauntlet_of_maelstrom` | 两版 |
| 潮汐利爪 | `cataclysm:tidal_claws` | 两版 |
| 歼灭战锤 | `cataclysm:the_annihilator` | 两版 |
| 献祭者 | `cataclysm:the_immolator` | 两版 |
| 虚空锻锤 | `cataclysm:void_forge` | 两版 |
| 炼狱锻锤 | `cataclysm:infernal_forge` | 两版 |
| 掣雷巨锤 | `cataclysm:brontes` | 两版 |
| 神怒长槊 | `cataclysm:astrape` | 两版 |
| 霆浪锚戟 | `cataclysm:ceraunus` | 两版 |
| 绞肉锯 | `cataclysm:meat_shredder` | 两版 |

### 冰与火

| 物品 | 注册 ID | 适用版本 |
|---|---|---|
| 铜镐 | `iceandfire:copper_pickaxe` | 两版 |
| 铜锹 | `iceandfire:copper_shovel` | 两版 |
| 铜锄 | `iceandfire:copper_hoe` | 两版 |
| 银镐 | `iceandfire:silver_pickaxe` | 两版 |
| 银锹 | `iceandfire:silver_shovel` | 两版 |
| 银锄 | `iceandfire:silver_hoe` | 两版 |
| 龙骨镐 | `iceandfire:dragonbone_pickaxe` | 两版 |
| 龙骨锹 | `iceandfire:dragonbone_shovel` | 两版 |
| 龙骨锄 | `iceandfire:dragonbone_hoe` | 两版 |
| 龙炎钢镐 | `iceandfire:dragonsteel_fire_pickaxe` | 两版 |
| 龙霜钢镐 | `iceandfire:dragonsteel_ice_pickaxe` | 两版 |
| 龙霆钢镐 | `iceandfire:dragonsteel_lightning_pickaxe` | 两版 |
| 龙炎钢锹 | `iceandfire:dragonsteel_fire_shovel` | 两版 |
| 龙霜钢锹 | `iceandfire:dragonsteel_ice_shovel` | 两版 |
| 龙霆钢锹 | `iceandfire:dragonsteel_lightning_shovel` | 两版 |
| 龙炎钢锄 | `iceandfire:dragonsteel_fire_hoe` | 两版 |
| 龙霜钢锄 | `iceandfire:dragonsteel_ice_hoe` | 两版 |
| 龙霆钢锄 | `iceandfire:dragonsteel_lightning_hoe` | 两版 |
| 沙漠蚁甲镐 | `iceandfire:myrmex_desert_pickaxe` | 仅 1.20.1 |
| 丛林蚁甲镐 | `iceandfire:myrmex_jungle_pickaxe` | 仅 1.20.1 |
| 沙漠蚁甲锹 | `iceandfire:myrmex_desert_shovel` | 仅 1.20.1 |
| 丛林蚁甲锹 | `iceandfire:myrmex_jungle_shovel` | 仅 1.20.1 |
| 沙漠蚁甲锄 | `iceandfire:myrmex_desert_hoe` | 仅 1.20.1 |
| 丛林蚁甲锄 | `iceandfire:myrmex_jungle_hoe` | 仅 1.20.1 |
| 死亡蠕虫手甲 | `iceandfire:deathworm_gauntlet_yellow` | 两版 |
| 死亡蠕虫手甲 | `iceandfire:deathworm_gauntlet_white` | 两版 |
| 死亡蠕虫手甲 | `iceandfire:deathworm_gauntlet_red` | 两版 |
| 海潮三叉戟 | `iceandfire:tide_trident` | 两版 |
| 鱼叉 | `iceandfire:fishing_spear` | 两版 |
| 食人妖的树干 | `iceandfire:troll_weapon_trunk` | 两版 |
| 食人妖的霜冻树干 | `iceandfire:troll_weapon_trunk_frost` | 两版 |
| 食人妖的石柱 | `iceandfire:troll_weapon_column` | 两版 |
| 食人妖的苔石柱 | `iceandfire:troll_weapon_column_forest` | 两版 |
| 食人妖的霜冻石柱 | `iceandfire:troll_weapon_column_frost` | 两版 |

## 复测方法

用 `./gradlew -PaifProbe check :forge:reobfJar :neoforge:jar` 构建测试包。只在临时世界里使用，准备顶面高度为 85 的平台，测试角色名为 `AifTester`。两端启用 `-Daif.auditWeapons=true -Daif.audit=true -Daif.trailTest=true -Daif.poiseTest=true`，服务端另加 `-Daif.skills=70,77,66,67,78,82,83,84,85,86,68,69,71,72,73,74,75,76,79,80,81,0,59`，进入世界后执行 `/aifqa skills`。对照客户端截图和日志中的 `AIF_SKINS`、`AIF_BLADE`、`AIF_SWING`。本次额外使用的粒子顶点记录器只放在临时测试工程中。

日常构建使用 `./gradlew spotlessApply check build`。安装包不包含测试命令、截图工具或粒子记录器。
