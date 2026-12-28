# 冒险纪元：战斗扩展 | BOSS 适配计划

**设计讨论稿 · 2026-12-26**
适用于 Minecraft 1.20.1 Forge 和 1.21.1 NeoForge。工程名为 Advera Combat Expansion，模组 ID 为 `aif`。

> 本文记录第二阶段的首领战设计，作为下一轮开发依据。现有 0.1.0 工程仍排除这些首领。原有机制已对照两版源码，拟议动作、招架窗口和镜头行为尚未实装或进行首领战实测。

## 范围与索引

| 分组 | 编号 | Forge 1.20.1 | NeoForge 1.21.1 |
|---|---|---:|---:|
| [暮色森林](#forest) | 01–08 | 8 | 8 |
| [天境](#sky) | 09–11 | 3 | 3 |
| [灾变正式首领](#cat) | 12–19 | 8 | 8 |
| [灾变小首领](#mini) | 20–30 | 11 | 11 |
| [冰与火首领级生物](#ice) | 31–38 | 8 | 7 |
| **合计** | | **38** | **37** |

幻影骑士六骑按一种首领统计。冰与火按项目约定收录大型首领级生物，恐蚁女皇仅在 Forge 版注册。高地首领与悚怖女皇另列为[占位项](#reserved)。其余普通精英沿用已完成的适配。

[共用战斗规则](#rules) · [待定设计](#choices) · [开发顺序](#batches) · [实测清单](#qa) · [版本与参考](#refs)

<a id="rules"></a>

## 共用战斗规则

每场首领战要让玩家能从动作判断危险、主动选择应对方式，并靠一次成功的应对换取进攻机会。保留原有通关条件、场地、掉落、阶段与成就。玩家没有学会特定的史诗战斗技能时，仍能通过原本的玩法取胜。

| 来袭招式 | 预期应对 | 判定重点 |
|---|---|---|
| 普通剑击、爪击、拳击 | 正面防守、招架、侧闪 | 按武器、防御技能、方向与耐力判断 |
| 蓄力重击 | 高耐力格挡、精准招架或闪避 | 单独指定可招架的攻击段，保留原有禁盾条件 |
| 冲锋 | 举盾撞停、主动迎击或侧滚 | 娜迦、利维坦和远古遗魂各有不同的破绽 |
| 抓取、吞咬、擒抱 | 在接触前脱离攻击范围 | 保留原生抓取资格、骑乘、释放和落地处理 |
| 地震、踏击 | 根据判定跳跃或离开范围 | 仅限原本检查接地的招式可以跳过 |
| 吐息、激光、场地法术 | 走位、利用掩体 | 保留持续伤害和各技能可防御的伤害类型 |
| 特殊弹体 | 挥刀击回、打偏或躲开 | 按弹体自身的归属、方向、爆炸和碰撞规则处理 |

### 攻击、失衡与镜头

- **出招与模型**　暮色森林与天境优先补全近战招式。灾变和冰与火沿用原骨架与阶段，在原动作上加强蓄力、受击和收势。预警必须出现在伤害生效之前，不能用命中事件倒推前摇。
- **命中与同步**　每段伤害由服务端结算一次。保留多段攻击的独立命中，原模组已经处理的弹体、投技和范围伤害不再补伤。客户端只呈现和判定对应的动作。
- **防守与招架**　区别原版举盾、史诗战斗防守、招架、冲击防御和主动挥击。盾牌进入冷却不自动等同于武器破防。招架挡住弹体也不自动把它归给玩家。
- **硬直与反击**　优先复用原生眩晕、疲惫、破盾或停机。只有明确指定的动作才允许新增短暂失衡。避免普通攻击无限打僵首领或跳过强制转场。
- **韧性与处决**　首领韧性条显示在顶部血条下方。每轮按实际参战人数确定上限，每多一人增加单人上限的 60%，四人时为 2.8 倍。中途加入或离开不改变本轮进度。一次破绽中所有人共享一次处决，玻璃剑也须等待允许处决的时机。详见[多人首领与专属破绽](../韧性与处决设计.md#bosses)。
- **部位与镜头**　巨型首领允许选择头部、躯干或弱点。一次攻击的同一段只结算一个有效部位，保留不同受击倍率。传送、隐身和钻地时暂停跟随，掠过头顶时平滑过渡。
- **兼容边界**　保留机电纪元两把能量剑的单手剑动作及开关、耗电，枪械保留射击。武器动作类型不自动授予采掘、破盾、射眼、点燃或电磁脉冲资格。

<a id="choices"></a>

## 三项待定设计

以下是讨论时提出的建议。实施前仍需定稿。

| 议题 | 当前建议 | 对战斗体验的影响 |
|---|---|---|
| 各首领如何破韧 | 人形近战首领可以试用通用削韧。需要击回弹体、撞墙、断头的首领用同一条韧性条显示专属进度 | 逐场设计破韧条件、可受伤时段、处决部位和阶段保护，避免重复显示进度 |
| 哪些首领能主动招架 | 武神女王尝试新反击，焰魔与斯库拉优先接入已有反击与招架 | 让玩家有理由停刀、侧绕、改变连段，限制双方反复互相弹反 |
| 新增招式的尺度 | 暮色森林和天境补充连段。灾变以原招式为主。冰与火以部位、体型与衔接为主 | 避免重做已有完整战斗，也保留原模组辨识度 |

下文的时刻按原招式开始后的游戏刻计，正常速度每秒 20 刻。配置与数据包可能改变阈值。每项的原有机制与适配建议分列，所有新增招式均为提案。

<a id="forest"></a>

## 暮色森林

依次练习撞停、反射、跳震和多目标锁定。

### 01　娜迦 · 辨认冲撞

`twilightforest:naga`　[1.20.1 源码](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/entity/boss/Naga.java) · [1.21.1 源码](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/entity/boss/Naga.java)

**原有机制**　绕圈、威吓、冲撞，也会拆高台。血量越低，身体越短、移动越快。普通冲撞遇到举盾者会把自己撞晕，红色冲撞能让盾进入冷却，自己不会晕。

**动作与反制**　以头为锁定点。普通冲撞前低头拉直颈部，红冲前盘身抬头并发出长嘶。保留举盾撞停，同时允许正面精准招架触发原有眩晕。红冲要横滚让开，再回身追头。

补充短距离突咬和侧甩头。残血加速时缩短绕圈停顿，保留能辨认红冲的起手动作。

**判定细节**　同一次横扫只对蛇身结算一次伤害。同一次冲撞的盾反与招架不能叠加眩晕或反伤。

### 02　巫妖 · 反射破盾

`twilightforest:lich`　[1.20.1 源码](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/entity/boss/Lich.java) · [1.21.1 源码](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/entity/boss/Lich.java)

**原有机制**　默认六层护盾和至多两个分身。符合破盾标签且伤害大于 2 的攻击扣一层。法束能打回，炸弹挨打就爆。盾破后召仆从，低血量还能吸收仆从，召唤耗尽且场上清空后换金剑。

**动作与反制**　法杖平推发法束，高举后抛炸弹。让武器挥击沿玩家瞄准方向打回原法束，炸弹用侧步拉开。中段用短连段抢在吸收前清仆从，末段给金剑突刺、回切各设招架时点。

金剑阶段可补充瞬移斜斩与后撤反击。明确区分法束、炸弹和金剑的起手，避免玩家需要凭颜色猜招。

**判定细节**　锁定不揭示真身。传送隐身时暂停跟随。回击需要转移法束归属，防住一次伤害不扣盾。

### 03　米诺菇 · 跳过震地

`twilightforest:minoshroom`　[1.20.1 源码](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/entity/boss/Minoshroom.java) · [1.21.1 源码](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/entity/boss/Minoshroom.java)

**原有机制**　持斧近劈、低头冲锋、蓄力砸地。砸地蓄力 30 至 59 刻，地震只伤害接地玩家。两版冲锋击退方向有差异。

**动作与反制**　单手撤肩接横劈，双角前压接冲锋，前蹄抬起接砸地。斧刃能招架，冲锋横闪，等前蹄下落再起跳，落地趁拔斧攻侧肋。

**判定细节**　预警跟随实际蓄力长度，保留两端原有抛高或击退。空中玩家不能再吃一次补加的冲击波。

### 04　九头蛇 · 攻击张口的头

`twilightforest:hydra`　[1.20.1 源码](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/entity/boss/Hydra.java) · [1.21.1 源码](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/entity/boss/Hydra.java)

**原有机制**　三头起步，最多七头。张嘴时命中头部可造成完整伤害，合嘴约八分之一。单头累计伤害超过 120 会断头，等候复生时还可能唤醒另一头。重咬、喷火、迫击弹各有独立节奏。

**动作与反制**　可手动换头。后缩露齿准备咬，喉部持续发亮准备喷火，仰头鼓腮准备发炮。横移让开咬击，离开火线，挥击回敬炮弹，优先砍张开的嘴。

给受创的头单独增加退缩动作，避免局部受击打断其余头的喷火和撕咬。

**判定细节**　炮弹沿用原来的爆炸与距离规则。断头后才释放该头的锁定。复生计时按 Forge 100 刻、NeoForge 140 刻分别读取。

### 05　幻影骑士 · 判断出列者

`twilightforest:knight_phantom`　[1.20.1 源码](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/entity/boss/KnightPhantom.java) · [1.21.1 源码](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/entity/boss/KnightPhantom.java)

**原有机制**　六骑按阵型穿行，轮流放大出列。剑骑近身冲击，斧骑定向投斧，镐骑向周围八个方向投镐。末名骑士还能换武器。

**动作与反制**　锁定由玩家选定的骑士，用武器扬起和一声甲响提示另一名出列者。接剑冲、横避飞斧、穿过飞镐间隙，对剑冲的精准招架只影响冲过来的那一骑。

剑骑尝试突刺、交叉斩与穿身回斩。斧骑补近身重劈，镐骑补近身回旋，保留两者原有投掷弹道。

**判定细节**　不因模型放大而强抢镜头，单个骑士的硬直不影响其他骑士。攻击提示读取当前武器，不能按出生顺序固定。

### 06　暮初恶魂 · 借陷阱拉低

`twilightforest:ur_ghast`　[1.20.1 源码](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/entity/boss/UrGhast.java) · [1.21.1 源码](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/entity/boss/UrGhast.java)

**原有机制**　常态一次发射三颗火球。暴怒时落泪雨、召小恶灵，所受伤害降至十分之一。陷阱在附近累计三只濒死的小恶灵后可用红石启动，能把本体拉低并终止暴怒。

**动作与反制**　火球阶段对准其中一颗挥回。暴怒后放松垂直锁定，让玩家看清脚下和陷阱，清小怪充能。陷阱吸住本体后把瞄点降至可及的下缘，留给近战一轮输出。

暴怒时抬起触须，受困后改成挣扎并逐渐垂下触须，分别表现危险和近战时机。

**判定细节**　保留红石与陷阱的真实状态。泪雨按原范围处理，不能靠正面架刀解决，也不强制拉低首领。

### 07　雪怪首领 · 等狂暴结束

`twilightforest:alpha_yeti`　[1.20.1 源码](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/entity/boss/AlphaYeti.java) · [1.21.1 源码](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/entity/boss/AlphaYeti.java)

**原有机制**　会掷冰、抓起玩家抛出。尚不能狂暴且未疲惫时抗投射物。有效受伤后可转狂暴，连续跳砸并震落冰块，随后疲惫 100 刻。

**动作与反制**　张开双臂前探是抓取，双拳抬高和屈膝是跳砸。先近身打一次就撤，狂暴时看脚下及头顶碎冰，坐倒喘气后有约五秒可打完整连段。

**判定细节**　保留投掷载人逻辑和分状态的远程抗性。狂暴时的每次落地都要独立判定，疲惫不能靠招架续期。

### 08　冰雪女王 · 侧切冰束

`twilightforest:snow_queen`　[1.20.1 源码](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/entity/boss/SnowQueen.java) · [1.21.1 源码](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/entity/boss/SnowQueen.java)

**原有机制**　一轮召六只冰晶，同时至多四只。清完后俯冲 2 至 4 次，再放冰束。冰束阶段有效受伤累计达到 25 后回到召唤。六块环盾和一块底盾都能碰撞伤人。

**动作与反制**　召唤时转锁小怪，俯冲前底盾朝地压低，横滚后让开旋转冰盾。放冰束时沿圆弧追到侧面，用上挑或远程打本体，迫使她换阶段。

**判定细节**　七块冰盾保留碰撞，不新增七层可消耗护盾。只有本体实际接受的伤害推进阶段。

<a id="sky"></a>

## 天境

把武器选择、近身决斗和回击弹体分开。

### 09　滑行魔石 · 选对工具

`aether:slider`　[1.20.1 源码](https://github.com/The-Aether-Team/The-Aether/blob/2f0be3a51bae2f434fbf5b5c0aecc56b50f921b7/src/main/java/com/aetherteam/aether/entity/monster/dungeon/boss/Slider.java) · [1.21.1 源码](https://github.com/The-Aether-Team/The-Aether/blob/e07d30e16fbd0f09cc067b39594035e395dcf996/src/main/java/com/aetherteam/aether/entity/monster/dungeon/boss/Slider.java)

**原有机制**　首次有效非致死攻击唤醒、回满并封门。沿单一坐标轴加速冲撞，可垂直变向，剩四分之一血时加速。近战看主手采掘能力或适用物品标签，投射物另有许可标签。

**动作与反制**　即将运动的一面先收紧纹路，出发前石屑沿该轴喷出。横移离开轴线，在撞墙换向的间隙用镐反击。机电纪元钻头逐把走天境原判定。

**判定细节**　保留地牢边界、原唤醒与弹体反向。大剑的高冲击力不能代替采掘资格，只让符合原条件的盾牌进入冷却。

### 10　武神女王 · 空地剑术

`aether:valkyrie_queen`　[1.20.1 源码](https://github.com/The-Aether-Team/The-Aether/blob/2f0be3a51bae2f434fbf5b5c0aecc56b50f921b7/src/main/java/com/aetherteam/aether/entity/monster/dungeon/boss/ValkyrieQueen.java) · [1.21.1 源码](https://github.com/The-Aether-Team/The-Aether/blob/e07d30e16fbd0f09cc067b39594035e395dcf996/src/main/java/com/aetherteam/aether/entity/monster/dungeon/boss/ValkyrieQueen.java)

**原有机制**　正常流程对话交十枚胜利奖章，准备完成后首次有效非致死伤害触发正式战斗。近身攻击、空中突进、瞬移脱困和追踪雷晶并用。受击的雷晶会偏转，仍保留原归属，悬留过久会引雷。

**动作与反制**　为女王设计斜切试探、停拍回刺、收翼俯刺三种剑路。跟着剑尖判断快慢，接住回刺才有短反击机会。瞬移时松开镜头，雷晶挥开后要继续走位。

**候选剑技**

| 剑技 | 动作与应对 |
|---|---|
| 试探斜斩 | 快速切入，试探玩家是否会立刻防守 |
| 双翼连斩 | 左右挥剑后延迟回斩，玩家要观察最后一拍 |
| 圣剑突刺 | 收剑蓄力再沿直线突进，横闪或精准接招 |
| 空中俯刺 | 展翼升空、收翼下刺，落点留出侧移时间 |
| 瞬移反斩 | 传送脱身后从侧面切回，镜头跟随要留出辨认方向的机会 |
| 雷晶追击 | 发出原生雷晶后近身出剑，玩家在打偏雷晶和防守之间取舍 |

若采用主动招架，让女王在玩家持续抢攻时择机格挡反击，玩家接住她的收尾一击后获得短暂优势。

**判定细节**　交章前的锁定和擦碰不触发决斗。雷晶不会因招架自动改为攻击女王。保持原有发动间隔，不增设半血变身。

<a id="sun-spirit"></a>

### 11　烈阳巨灵 · 击回两颗冰晶

`aether:sun_spirit`　[1.20.1 源码](https://github.com/The-Aether-Team/The-Aether/blob/2f0be3a51bae2f434fbf5b5c0aecc56b50f921b7/src/main/java/com/aetherteam/aether/entity/monster/dungeon/boss/SunSpirit.java) · [1.21.1 源码](https://github.com/The-Aether-Team/The-Aether/blob/e07d30e16fbd0f09cc067b39594035e395dcf996/src/main/java/com/aetherteam/aether/entity/monster/dungeon/boss/SunSpirit.java)

**原有机制**　对话开战后每第五发是冰晶，其余是火晶。平时只受符合寒冷标签等条件的伤害。玩家或其他生物打回的冰晶命中后，若巨灵存活，它会冻结 175 刻并召一只烈焰奴仆，期间允许常规攻击。

**动作与反制**　提高冰晶出现频率。巨灵收拢双臂，清脆的结晶声提示玩家准备沿视线水平击回。破韧前生命受保护。第一颗命中后韧性降至一半，火焰减弱。第二颗命中时韧性清空，巨灵降至可近身的高度，躯干结冰并召唤一只烈焰奴仆。两颗冰晶本身均不扣生命。

建议冻结持续 175 刻，约 8.75 秒。期间任意来源的伤害都能生效，全场共用一次处决。队友可以边处决边追击。解冻时若巨灵仍存活，重新保护生命并进入下一轮。详见[冰晶节奏和判定](../韧性与处决设计.md#sun-spirit)。

**判定细节**　保留冰晶回击前可撞墙反弹、回击后再碰墙破碎的差别。每颗只能计一次，打偏不丢已有进度。每颗削去本轮韧性上限的一半，多人仍只需两颗，可以分别由不同玩家击回。普通防守和其他寒冷伤害均不削韧。

<a id="cat"></a>

## 灾变 · 正式首领

让已有的破招方式主导战斗。

### 12　下界合金巨兽 · 控制熔岩位置

`cataclysm:netherite_monstrosity`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/IABossMonsters/NewNetherite_Monstrosity/Netherite_Monstrosity_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/IABossMonsters/NewNetherite_Monstrosity/Netherite_Monstrosity_Entity.java)

**原有机制**　近身砸地、肩撞，远处抛熔岩炸弹。打空弹药后能在熔岩中吸收补给、分次回血。剩 40% 生命时可进入狂暴，火柱加密。

**动作与反制**　双拳高举准备震地，沉肩拧身准备撞击。玩家横移让过肩撞，利用它重新转身的时间打侧面。把巨兽引离熔岩，让它难以补给。狂暴后看地面火柱之间的空隙。

**判定细节**　前臂的直接擦击与地面火柱分开。防住接触伤害也不能掐掉后续地火、狂暴或原生回血。

### 13　末影守卫 · 区分拳与引力

`cataclysm:ender_guardian`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Ender_Guardian_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Ender_Guardian_Entity.java)

**原有机制**　左右重拳、引力牵引、上勾拳接弹幕、践踏、传送砸击及黑洞。戴盔时免疫箭类，半血破盔，毁地大招期间免疫常规伤害。

**动作与反制**　平肩挥拳可以正面招架，遇到下沉蓄力的上勾拳则向外闪。传送时先让镜头留在玩家身后，再由落点粒子提示方向。破盔后让弓手从侧面参与。

**判定细节**　招架只处理拳碰到人的那一下，引力、地板破坏和后续弹幕各自保留。毁地时不能用硬直卡掉阶段。

### 14　焰魔 · 停刀与破盾

`cataclysm:ignis`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Ignis_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Ignis_Entity.java)

**原有机制**　约三分之二、三分之一血量转阶段。有正面盾防、反击架势、盾砸、穿刺挑人及失盾剑技。部分命中叠烙印并回血。把深渊火球有效打回三次可提前破盾。

**动作与反制**　用盾缘前压表示将要盾砸，收剑藏锋表示等玩家出手，剑尖贴低准备穿刺。接普通挥砍，看到反击架势就停刀，侧闪穿刺。失盾后只在剑舞收尾开放一次短反击。

**分阶段设计**

| 战斗阶段 | 重点动作 |
|---|---|
| 第一阶段 | 重盾防御、单手重剑、盾击与蓄力穿刺 |
| 第二阶段 | 火焰强化、连续剑技与原有主动反击 |
| 第三阶段 | 高速剑舞、连续突进与大范围终结技 |

盾牌能被提前打破。有盾与失盾动作由实际盾牌状态选择，不能只根据血量切换。

**判定细节**　普通火球不计入破盾。精准招架不跳过转场，回血只看原攻击实际造成的伤害。保留真实刺穿、释放与转场。

### 15　先驱者 · 把握停机时机

`cataclysm:the_harbinger`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/The_Harbinger_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/The_Harbinger_Entity.java)

**原有机制**　空中追踪弹、冲撞、死亡激光，半血强化后免疫箭类并能快速发射。电磁脉冲可触发 105 刻瘫痪，正在释放死亡激光或已瘫痪时不能再次触发。

**动作与反制**　锁定机身，发射架展开提示弹幕，炮口聚光提示激光。横移避射线，把它引至低空后用电磁脉冲打停，趁停机贴近连击。

**判定细节**　电磁脉冲沿用灾变认可的伤害来源。普通能量剑命中不会触发停机。本体跌落或离地高度仍按原模组结算。

### 16　利维坦 · 迎击冲锋

`cataclysm:the_leviathan`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/The_Leviathan/The_Leviathan_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/The_Leviathan/The_Leviathan_Entity.java)

**原有机制**　上下左右四路触须、舌抓接咬、甩尾和冲锋，另有深渊射线与传送门。半血转阶段。冲锋动作第 38 至 54 刻受到有效伤害可转入 90 刻眩晕。

**动作与反制**　触须先从出招一侧向后卷，舌抓前嘴向内收。锁定点放在头颈，允许自由升降。冲锋时在原有可打断时段让咽喉亮起，玩家可迎面刺入，也可侧游避险。

水下移动与闪避采用侧游和升降，避免直接套用地面翻滚。服务器按有效命中决定是否中断，队友同时迎击不能叠加眩晕时间。

**判定细节**　判据是服务器确认受伤，单纯防守无效。维持水域限制、射线和转场免伤。头部掠过玩家时保持相机平稳。

### 17　远古遗魂 · 诱导冲锋

`cataclysm:ancient_remnant`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/IABossMonsters/Ancient_Remnant/Ancient_Remnant_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/IABossMonsters/Ancient_Remnant/Ancient_Remnant_Entity.java)

**原有机制**　单踩、连踩、咬击、三连尾扫、石碑和沙暴。怒气积满后可发动长冲，撞上障碍或跑完会眩晕 120 刻，只有这时才接受箭类伤害。

**动作与反制**　跟随抬脚侧和尾根扭转判断方向，提早挪到空侧，数完三扫再靠近。冲锋蓄力时引向墙，最后横滚，约六秒内弓手和近战都能集中反攻。

**判定细节**　普通招架不能令它原地停住。墙体判定、冲刺结束和允许弓箭命中的时间，均以原生状态为准。

### 18　咒翼灵骸 · 管理怒气

`cataclysm:maledictus`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/IABossMonsters/Maledictus/Maledictus_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/IABossMonsters/Maledictus/Maledictus_Entity.java)

**原有机制**　地面旋斩与连冲、空中弓射、幻影戟和抓取升空摔击。部分有效命中令怒气提高，最多五层，强化攻击。抓取成功后的数段动作免疫普通伤害。

**动作与反制**　先看他换了什么武器。地面连冲让过前段、接末段，起弓时横跑。张手压低身体是抓人，斜闪到空侧，等抓空落地再打。高怒时更值得守住或拉开。

随怒气上升加强武器和翼部的视觉提示，便于玩家判断当前继续抢攻的风险。

**判定细节**　抓取一旦成功，按原生载人和落地逻辑完成。不能因精准招架、硬直或队友攻击把人留在空中，怒气只认原生结算。

### 19　斯库拉 · 识破反招

`cataclysm:scylla`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/IABossMonsters/Scylla/Scylla_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/IABossMonsters/Scylla/Scylla_Entity.java)

**原有机制**　水矛、雷矛、锚链牵引、跃落、雷鞭、雷云和风暴蛇。三分之二与三分之一血时转阶段。正面有效受击累积招架计数，近战加一、投射物加二，特定招式后段可以还手。

**动作与反制**　锚链绷直前侧移，雷鞭外扬时离开扫击弧。贴身打一两刀，看到收臂格挡就停刀换侧。只给普通近身挥击安排精准招架，远处雷云仍须走位。

**判定细节**　反招只由她原来的状态和计数触发。双方招架不能互相触发，侧击也要按真实朝向计算。

<a id="mini"></a>

## 灾变 · 小首领

用每种敌人最鲜明的招式教会玩家何时收手。

### 20　末影傀儡 · 先退再侧移

`cataclysm:ender_golem`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Ender_Golem_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Ender_Golem_Entity.java)

**原有机制**　左右直击在第 13 刻命中，重震在第 19 刻。施符先于第 22 刻震地，第 28 刻再出成排、近环和散布的虚空符文。休眠及施符时通常减伤，远距离攻击也会衰减。

**动作与反制**　单臂后摆接直击，双拳下沉接重震，掌下紫光汇聚说明还有符文。直击可以招架，施符先退再侧移，等最后一排升起后追进。

**判定细节**　没有额外镐类弱点。符文由原有地形搜索生成，踏空的地方不凭预警补伤。

### 21　炽燃遗魂 · 用斧拆环盾

`cataclysm:ignited_revenant`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Ignited_Revenant_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Ignited_Revenant_Entity.java)

**原有机制**　愤怒且有盾时挡正面。合格斧击达到伤害门槛会消耗一面盾，累计四次。骨风暴分四轮，灰烬吐息会致盲，离吐息过近时绕背也不稳妥。

**动作与反制**　举斧蓄力后砍盾，每碎一面给一次明显的碎裂反馈。剑士可侧绕攻击背部，见它后仰吸气便离开近身范围，等喷完再切回。

**判定细节**　沿用两版各自对实际斧类和攻击值的检查。机电纪元电锯即便使用斧动作，也不自动获得拆盾资格。

### 22　炽燃狂魂 · 记住剑舞末拍

`cataclysm:ignited_berserker`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Ignited_Berserker_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Ignited_Berserker_Entity.java)

**原有机制**　交叉斩先窄斩再扫约 200 度，左右起手各有一套不同节奏的四连斩。部分剑击命中会叠烙印并回血。持续旋转反复判伤，停转后有 40 刻收势。

**动作与反制**　双剑交叉后留一拍再横扫，单侧举刃决定四连斩的快慢。可逐刀化解，精准招架最后一刀才会让它露出破绽。持续旋转退出外缘，趁停转后的两秒反攻。

**判定细节**　左起手的四个判点为第 13、20、25、30 刻，另一侧为第 17、25、28、35 刻，左右以实际动画为准。旋转接触不加剑舞回血。

### 23　紫水晶巨蟹 · 分清咬与震

`cataclysm:amethyst_crab`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Amethyst_Crab_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/AnimationMonster/BossMonsters/Amethyst_Crab_Entity.java)

**原有机制**　咬和单砸能让盾进入冷却。三连砸在第 16、36、56 刻发出地震波，地震波只伤害站在地面的目标。钻地第 10 至 51 刻免疫普通伤害，第 50 刻向周围撒出晶簇。

**动作与反制**　两钳上举提示连震，口器前突提示咬击。按一秒一拍跳过波前，咬击则横移。它潜入地面时释放实体锁定，先走出晶簇再回头出手。

**判定细节**　跳跃只用来躲地震波。保留中立仇恨，不因锁定自动激怒。钻地时相机不能扎进地面。

### 24　珊瑚傀儡 · 判断真正落地

`cataclysm:coral_golem`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/Deepling/Coral_Golem_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/Deepling/Coral_Golem_Entity.java)

**原有机制**　随机左右拳向外震飞。满足条件时会起跳，落地后才进入砸地动作，第 2 刻向外震开。

**动作与反制**　看珊瑚发力侧的小幅下沉预判拳路，平拳迎挡。它压腿时横移，落地后再等一次冲击，随后从侧后方打短连段。

**判定细节**　不按离地后的固定秒数模拟着陆。高低地、入水和被骑乘时分别保留原生动作和乘客位置。

### 25　珊瑚巨像 · 躲完四震

`cataclysm:coralssus`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Coralssus_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Coralssus_Entity.java)

**原有机制**　左右拳交替。吼叫后向前推进，在第 5、17、30、42 刻连震四次。高跳后接地或进入液体都会转入重震。

**动作与反制**　平拳按左右节拍接，听到吼声就从行进线侧面跑开。起跳时观察水面与地面，等重震扩开再靠近。第四震落下前不抢刀。

**判定细节**　四次震击分别判定。水边提前触水也要对齐落地动作，不把离水干涸伤害算作战斗硬直。

### 26　徘徊者 · 等到最后横扫

`cataclysm:the_prowler`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/The_Prowler_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/The_Prowler_Entity.java)

**原有机制**　激光蓄能、三枚追踪弹、突刺及连锯。第 25、32、40 刻连锯后，第 64 刻仍有横扫。电磁脉冲可让它停机 60 刻。

**动作与反制**　锯齿转速和侧向拉臂分别提示连锯与末扫。退出锯刃持续接触范围，再越过末扫贴近。激光看炮口，停机后约三秒集中输出。

**判定细节**　光束有自己的预热时间，机体音效不是判伤信号。防住一次接触不能吞掉整段锯击，也不按屏幕震动补伤。

### 27　骸龙斗士 · 两扫过后再下劈

`cataclysm:kobolediator`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Kobolediator_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Kobolediator_Entity.java)

**原有机制**　休眠和苏醒时免疫普通伤害，醒来回满。待机或防御时挡正面投射物。踏地波、冲锋后重击，以及第 18、36 刻的两次大横扫接第 65 刻窄劈。

**动作与反制**　第一扫后刀身仍横举，第二扫后改为高举。先离开两次约 270 度的横扫，再向窄劈一侧闪入，抓住刀尖落地的收势。

**判定细节**　保留挡箭、毒镖免疫及原有禁盾。不把挡箭改成射回玩家，不在苏醒期提前积累硬直。

### 28　瓦吉特 · 穿过落碑空隙

`cataclysm:wadjet`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Wadjet_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Wadjet_Entity.java)

**原有机制**　长矛刺击带沙暴，另有先刺后扫与连续横扫。法术令五圈石碑由内向外依次落下。待机和防御时可挡正面投射物。

**动作与反制**　沿矛杆后拉辨认直刺，横握表示要扫。错开矛尖后仍须让过沙暴。落碑时等内圈砸完再向里切，利用施法收势近身。

**判定细节**　保留 Forge 苏醒时的常规免伤。NeoForge 的苏醒判定不同，由原模组决定是否受伤。五圈预警跟随实际落点。

### 29　冥行武弁 · 避开抓人冲锋

`cataclysm:aptrgangr`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Draugar/Aptrgangr_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/Draugar/Aptrgangr_Entity.java)

**原有机制**　近处横斩或窄砍并送出五道斧刃。蓄力 24 刻后冲锋抓人，撞墙时乘客吃高伤，没撞墙则释放后上挑。载人冲锋期间免普通伤害。

**动作与反制**　横握斧柄时斜退避开飞刃。肩膀前探时先离墙，等冲锋方向定下再侧滚。没撞墙也要多等一次上挑，挥空才是追击机会。

**判定细节**　冲锋未抓到人时不加免伤。抓取沿用原生伤害、目标资格和强制骑乘，镜头在释放后平滑复位。

### 30　巨钳守卫 · 绕开冲锋正面

`cataclysm:clawdian`　[1.20.1 源码](https://github.com/lender544/new1.20.1/blob/819937203e22b4fa72fdeccc6c56ad415d65eeef/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/AcropolisMonsters/Clawdian_Entity.java) · [1.21.1 源码](https://github.com/lender544/new1.20.1/blob/10e21131b8eb2ce92be416409f91925e8c5decf0/src/main/java/com/github/L_Ender/cataclysm/entity/InternalAnimationMonster/AcropolisMonsters/Clawdian_Entity.java)

**原有机制**　横扫接延迟重砸翻地、两批扇形浪、强推咬击和抓人抛岩。只在特定冲锋中防住正面常规攻击，冲锋转向较慢。

**动作与反制**　钳面相合表示正面冲锋，双钳分开再前探表示抓取。侧移追背，躲过横扫后再等重砸。浪潮分两次穿隙，别在第一波后直接直线冲回。

**判定细节**　抓取要先成功造成指定伤害，举盾挡住咬击仍要考虑位移。保留岩弹载人及落点，不能把正面防御扩到所有动作。

<a id="ice"></a>

## 冰与火 · 首领级生物

考虑体型、部位、视线与驯养关系。

### 三系龙共用的部位规则

五个成长阶段由年龄决定。攻击距离和动作幅度随真实体型变化，保留地面、飞行、悬停和俯冲切换。普通咬击可尝试用较多耐力格挡，叼甩、俯冲以侧闪为主，三次振翼分别走位。幼龙、驯龙、骑手、主人和龙笛指令沿用原有阵营与操控。

| 部位 | 原有受伤倍率 | 锁定用途 |
|---|---:|---|
| 头部 | 1.5 倍 | 吐息收束后的弱点 |
| 颈部与普通尾节 | 1 倍 | 侧面接近时的可选目标 |
| 翅膀 | 0.5 倍 | 减伤部位，避免挥击误算躯干伤害 |
| 躯干 | 基准 | 默认稳定瞄点 |
| 尾尖 | 1.5 倍 | 观察尾根动作后追击的弱点 |

### 31　火龙 · 从火线侧翼切入

`iceandfire:fire_dragon`　[1.20.1 源码](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/EntityFireDragon.java) · [1.21.1 源码](https://github.com/IAFEnvoy/IceAndFire-CE/blob/38b449770fead65164ad60f14392742b4d711c2a/src/main/java/com/iafenvoy/iceandfire/entity/FireDragonEntity.java)

**原有机制**　撕咬、叼甩、扫尾、三次振翼，空中掠袭或悬停。常规火球蓄力第 20 刻发射，落点与吐息能点燃目标、留下火场。火球入水消失。

**动作与反制**　把咬、叼、吐分成短缩颈、低头张口、胸腔持续鼓起。看头部扫向，从火线侧翼接近，吐息收束时斩头。追尾要先看尾根蓄力。

**判定细节**　保留燃烧、地形破坏配置和龙甲减伤。水下拦截单颗火球不等于整条吐息消失。叼住后按原规则释放。

### 32　冰龙 · 把握短蓄力

`iceandfire:ice_dragon`　[1.20.1 源码](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/EntityIceDragon.java) · [1.21.1 源码](https://github.com/IAFEnvoy/IceAndFire-CE/blob/38b449770fead65164ad60f14392742b4d711c2a/src/main/java/com/iafenvoy/iceandfire/entity/IceDragonEntity.java)

**原有机制**　地面冰弹第 15 刻发出，悬停通用蓄力仍是第 20 刻。能入水追击，冻结显著减速并让空中目标下坠。

**动作与反制**　头颈迅速前探发冰弹，持续张口时沿侧面撤出冻结路径。与火龙相比提前横闪，保留一次翻滚的耐力。冻结结束后趁它转身，打尾尖再退。

**判定细节**　冻结时沿用原移动限制，不能用翻滚位移跳过整段冻结。两版分别读取原版冻结数据和社区版状态效果。

### 33　电龙 · 防止被推入险地

`iceandfire:lightning_dragon`　[1.20.1 源码](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/EntityLightningDragon.java) · [1.21.1 源码](https://github.com/IAFEnvoy/IceAndFire-CE/blob/38b449770fead65164ad60f14392742b4d711c2a/src/main/java/com/iafenvoy/iceandfire/entity/LightningDragonEntity.java)

**原有机制**　电弧吐息有连续的落点，常规蓄力弹在第 20 刻发射。范围效果含击退，正常雷击还能为它恢复 15 点生命。

**动作与反制**　让颚间电弧先聚成一点再射出。横向跑出扫射路径，保持背后有退路。低空扑击落地后优先斩头，若它抬翼就等三次拍击结束。

**判定细节**　保留雷击回血。电弧不新增自动连锁、麻痹或锁定必中，强制位移只结算一次。

### 34　独眼巨人 · 射眼后贴身

`iceandfire:cyclops`　[1.20.1 源码](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/EntityCyclops.java) · [1.21.1 源码](https://github.com/IAFEnvoy/IceAndFire-CE/blob/38b449770fead65164ad60f14392742b4d711c2a/src/main/java/com/iafenvoy/iceandfire/entity/CyclopsEntity.java)

**原有机制**　第 14 刻踩踏、第 12 刻踢击，抓起后第 32 刻吞咬。首次以箭伤命中眼睛会造成三倍伤害并致盲，引发怒吼，追踪大幅缩短。

**动作与反制**　弓手可把锁定移到眼部，仍需手动射中。脚向后收是踢，腿直抬是踩，双臂前伸是抓。引出踢击后绕腿反打，失明后利用短追踪距离重新站位。

致盲后加入捂眼、短暂踉跄与近距离试探挥击，保留原有缩短追踪距离的效果。

**判定细节**　锁定眼睛不给自动命中。剑气、普通近战及不符合箭伤类别的枪弹不能代替射眼。

### 35　蛇发女妖 · 让玩家自由移开视线

`iceandfire:gorgon`　[1.20.1 源码](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/EntityGorgon.java) · [1.21.1 源码](https://github.com/IAFEnvoy/IceAndFire-CE/blob/38b449770fead65164ad60f14392742b4d711c2a/src/main/java/com/iafenvoy/iceandfire/entity/GorgonEntity.java)

**原有机制**　双方相互看见且朝向满足条件时，惊吓动作超过第 10 刻仍在对视就可能石化。短暂转头不会清空已开始的动作。蒙眼或失明时可转入带毒近战。

**动作与反制**　凝视开始就停止镜头和攻击自动转向，只给方向音。玩家可转身、借遮挡或戴眼罩。蒙眼近身时以蛇发摆动的声音提示毒爪，开放侧闪和接招。

**判定细节**　不自动重新锁脸，不用精准招架免除石化。锁定、冲刺、连招和闪避收尾都要核实不会强制回头。

### 36　海蟒 · 离开落水区

`iceandfire:sea_serpent`　[1.20.1 源码](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/EntitySeaSerpent.java) · [1.21.1 源码](https://github.com/IAFEnvoy/IceAndFire-CE/blob/38b449770fead65164ad60f14392742b4d711c2a/src/main/java/com/iafenvoy/iceandfire/entity/SeaSerpentEntity.java)

**原有机制**　水下近咬第 6 刻命中，远处可吐气泡。目标浮出水面可诱出跃扑，落水有随体型扩大的范围拍击，还能破船。远古个体属于生成变种。

**动作与反制**　快速缩颈提示咬，先下潜再破水提示跃扑。出水时把瞄点留在水面，通过浪迹判断落点，侧游出去，水花散开后再追头侧。

**判定细节**　半径依真实体型计算。气泡按当前版本的实体轨迹显示，不额外赋予自动追踪。保留船只受击和两端体型差异。

### 37　九头蛇 · 断头后用火

`iceandfire:hydra`　[1.20.1 源码](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/EntityHydra.java) · [1.21.1 源码](https://github.com/IAFEnvoy/IceAndFire-CE/blob/38b449770fead65164ad60f14392742b4d711c2a/src/main/java/com/iafenvoy/iceandfire/entity/HydraEntity.java)

**原有机制**　三头起步，最多九头。近身各头突咬附毒，远处连发毒弹。单头可被斩断，约 100 刻后若仍在燃烧则减头，否则可能增头。多头时有回血和低血量保护。

**动作与反制**　锁定一颗具体头，追踪它缩颈准备咬击的动作。断头后给断颈冒烟、长芽两种提示。改用火源，让本体在再生结算时燃烧，压到单头后尽快收尾。

暮色九头蛇考验张口时机和回击迫击弹。冰火九头蛇考验集中斩首、控制燃烧和及时收尾。两者使用独立的头部状态和弱点判定。

**判定细节**　只检查原实体真实着火状态。机电纪元能量武器的发光效果不算点燃，不能把暮色的张口倍率移植到这里。

### 38　恐蚁女皇（仅 Forge 1.20.1） · 看尾刺保留退路

`iceandfire:myrmex_queen`　[1.20.1 源码](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/EntityMyrmexQueen.java)

**原有机制**　成年后咬和毒刺都在第 6 刻检查攻击框，毒刺双倍伤害并有中毒与抛飞。露天挖巢有 45 刻免伤动作，已有巢穴后按族群条件产卵。

**动作与反制**　低头张颚是快咬，腹部抬起是毒刺。正面接咬，看到腹部拱起便向侧前方闪，等刺收回再反攻。巢道内用短连段留出撤退位置。

**判定细节**　仅 Forge 1.20.1。保留声望、巢群仇恨、挖巢免伤和产卵逻辑，社区版不补造缺失实体。

<a id="reserved"></a>

## 另列的两个占位项

- **暮色森林 · 高地首领**　`twilightforest:plateau_boss` 两版已有实体注册和占位类，尚无完整的专属攻击流程。待上游实装后再设计。[1.20.1 源码](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/entity/boss/PlateauBoss.java) · [1.21.1 源码](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/entity/boss/PlateauBoss.java)
- **冰与火 · 悚怖女皇**　`iceandfire:dread_queen` 两版有实体类和译名，未在对应注册表中发现可用实体。本轮不补造。[1.20.1 源码](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/EntityDreadQueen.java) · [1.21.1 源码](https://github.com/IAFEnvoy/IceAndFire-CE/blob/38b449770fead65164ad60f14392742b4d711c2a/src/main/java/com/iafenvoy/iceandfire/entity/DreadQueenEntity.java) · [Forge 注册表](https://github.com/AlexModGuy/Ice_and_Fire/blob/0526aad94119b705a86207623481b087c4d052ca/src/main/java/com/github/alexthe666/iceandfire/entity/IafEntityRegistry.java) · [NeoForge 注册表](https://github.com/IAFEnvoy/IceAndFire-CE/blob/38b449770fead65164ad60f14392742b4d711c2a/src/main/java/com/iafenvoy/iceandfire/registry/IafEntities.java)

<a id="batches"></a>

## 建议开发顺序

先用前五批的 17 种首领验证共用机制，再分组完成其余 21 种。武神女王、焰魔和三系龙作为剑术决斗、重装多阶段战斗和巨型生物狩猎的重点。

| 批次 | 首领 | 主要验收内容 |
|---|---|---|
| 第一批 | 娜迦、米诺菇、武神女王 | 区分冲锋撞停、跳震和人形剑术。确认蓄力、有效判定与收招一致。 |
| 第二批 | 巫妖、烈阳巨灵、滑行魔石 | 验证弹体反射、打偏、引爆与采掘资格，确保原有通关路径可用。 |
| 第三批 | 炽燃狂魂、骸龙斗士、焰魔、斯库拉 | 测试连续招架、主动反击、延迟攻击、破盾和转场。 |
| 第四批 | 火龙、暮色九头蛇、冰火九头蛇、独眼巨人 | 测试体型、部位锁定、弱点倍率、断头和致盲。 |
| 第五批 | 海蟒、利维坦、蛇发女妖 | 验证水下侧游、垂直镜头、迎击冲锋与自由转头。 |
| 后续 · 暮色森林 | 幻影骑士、暮初恶魂、雪怪首领、冰雪女王 | 分别验证阵型、陷阱、抓投、召唤与阶段切换。 |
| 后续 · 灾变正式首领 | 下界合金巨兽、末影守卫、先驱者、远古遗魂、咒翼灵骸 | 覆盖熔岩补给、破盔毁地、停机、撞墙和抓取升空。 |
| 后续 · 灾变小首领 | 末影傀儡、炽燃遗魂、紫水晶巨蟹、珊瑚傀儡、珊瑚巨像、徘徊者、瓦吉特、冥行武弁、巨钳守卫 | 逐招核对收势、范围、盾牌条件、入水落地和骑乘。 |
| 后续 · 冰与火 | 冰龙、电龙、恐蚁女皇 | 在火龙基础上验证冻结、雷击和水下追击。恐蚁女皇只测 Forge。 |

<a id="qa"></a>

## 各批次实测清单

以下项目留给实现后逐项验收。当前首领战尚未实测。

- [ ] 分别在 Forge 1.20.1 和 NeoForge 1.21.1 进入单人世界和独立服务器。按版本过滤实体，验证只有目标模组存在时才加载对应适配。
- [ ] 通过自然场地和原生开战条件进入战斗，检查奖章、对话、苏醒、仇恨、阶段、掉落、成就、脱战和重战。
- [ ] 逐招检查前摇、命中、收势、朝向和手持物轨迹。玩家离开范围后不得补伤害，多段攻击按原本的段数触发。
- [ ] 用原版盾、不同史诗战斗防御技能、无防御技能、远程和机电纪元武器分别验证。记录能挡、能招架、能打回与必须走位的区别。
- [ ] 用同一次横扫覆盖多个部位，检查伤害只结算一次。多人同时攻击不同头部时，独立的部位状态、断头和伤害来源保持正确。
- [ ] 检查传送、钻地、俯冲、水下、蒙眼、转身、抓取、下线及死亡时镜头与乘客状态的恢复。蛇发女妖不能因自动锁定强制玩家回头。
- [ ] 回归普通怪物、武器和玩家原有存档。隔离测试用代码、临时模组、上游源码和测试世界不得打入正式 JAR。

<a id="refs"></a>

## 版本与参考

| 依赖 | Forge 1.20.1 | NeoForge 1.21.1 |
|---|---|---|
| 史诗战斗 | 20.15.5 | 21.18.0 |
| 暮色森林 | 4.3.2508 | 4.8.3345 |
| 天境 | 1.5.2 | 1.5.10 |
| 灾变 | 3.31 | 3.33 |
| 冰与火 | 原版 2.1.13 beta 5 | 社区版 2.2.3 |

上述版本来自前一轮的本机测试依赖。逐项源码链接固定到本轮核对的提交，版本更新时需再比对实际发行包。项目里的 `tools/verify.py` 保存本轮暂缓范围，`spec/qa/upstreams.md` 记录上游分支、提交和测试依赖。

史诗战斗对末影龙水晶连接和凋灵冲锋的处理，可用于参考如何在指定状态提供破绽。

| 史诗战斗实现 | 1.20.1 | 1.21.1 |
|---|---|---|
| 末影龙 | [EnderDragonPatch](https://github.com/Antikythera-Studios/epicfight/blob/518c03efdbf10de68e4bbe94e3bf85ac54251fd1/src/main/java/yesman/epicfight/world/capabilities/entitypatch/boss/enderdragon/EnderDragonPatch.java) | [EnderDragonPatch](https://github.com/Antikythera-Studios/epicfight/blob/7984532fda61ad16499daf9537c937e1364bf667/src/main/java/yesman/epicfight/world/capabilities/entitypatch/boss/enderdragon/EnderDragonPatch.java) |
| 凋灵 | [WitherPatch](https://github.com/Antikythera-Studios/epicfight/blob/518c03efdbf10de68e4bbe94e3bf85ac54251fd1/src/main/java/yesman/epicfight/world/capabilities/entitypatch/boss/WitherPatch.java) | [WitherPatch](https://github.com/Antikythera-Studios/epicfight/blob/7984532fda61ad16499daf9537c937e1364bf667/src/main/java/yesman/epicfight/world/capabilities/entitypatch/boss/WitherPatch.java) |
| 防守 | [GuardSkill](https://github.com/Antikythera-Studios/epicfight/blob/518c03efdbf10de68e4bbe94e3bf85ac54251fd1/src/main/java/yesman/epicfight/skill/guard/GuardSkill.java) | [GuardSkill](https://github.com/Antikythera-Studios/epicfight/blob/7984532fda61ad16499daf9537c937e1364bf667/src/main/java/yesman/epicfight/skill/guard/GuardSkill.java) |
| 招架 | [ParryingSkill](https://github.com/Antikythera-Studios/epicfight/blob/518c03efdbf10de68e4bbe94e3bf85ac54251fd1/src/main/java/yesman/epicfight/skill/guard/ParryingSkill.java) | [ParryingSkill](https://github.com/Antikythera-Studios/epicfight/blob/7984532fda61ad16499daf9537c937e1364bf667/src/main/java/yesman/epicfight/skill/guard/ParryingSkill.java) |
| 冲击防御 | [ImpactGuardSkill](https://github.com/Antikythera-Studios/epicfight/blob/518c03efdbf10de68e4bbe94e3bf85ac54251fd1/src/main/java/yesman/epicfight/skill/guard/ImpactGuardSkill.java) | [ImpactGuardSkill](https://github.com/Antikythera-Studios/epicfight/blob/7984532fda61ad16499daf9537c937e1364bf667/src/main/java/yesman/epicfight/skill/guard/ImpactGuardSkill.java) |
