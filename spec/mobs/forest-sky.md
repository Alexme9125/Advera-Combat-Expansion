# 暮色森林与天境的怪物动作

1.20.1 和 1.21.1 共用两张动作表。每个版本覆盖 47 种战斗生物，包含原有 61 招和 16 个近战变体。普通近战按距离、侧移和上一招选择攻击，每次出招只判定一次。原生招式则按实际攻击信号选用。源模组继续选择攻击目标、处理伤害和掉落。

| 动作表 | 史诗战斗近战 | 史诗战斗远程 | 保留原攻击时序 | 独立动作 |
|---|---:|---:|---:|---:|
| [暮色森林](twilightforest.json) | 25 | 4 | 9 | 65 |
| [天境](aether.json) | 3 | 2 | 4 | 12 |

三类动作的判定方式不同。近战在有效帧复核目标、朝向、距离与视线，再通过史诗战斗调用原生 `doHurtTarget`。远程在出手时调用 `performRangedAttack`，飞行和命中由原来的投射物处理。保留原攻击时序的生物只在侦测到原攻击信号时叠加动作，不再补一次伤害。迷宫史莱姆朝目标跃进或骷髅德鲁伊准备发射时会提前蓄势，真正出手仍由接触或弹体信号触发。详见[近战选招与预警](motion.md)。

## 源码与注册范围

| 模组 | 1.20.1 来源与核验包 | 1.21.1 来源与核验包 |
|---|---|---|
| 暮色森林 | [TFEntities.java](https://github.com/TeamTwilight/twilightforest/blob/1bc3a4c21213bc443967e92125613cb9ef47891e/src/main/java/twilightforest/init/TFEntities.java) · 4.3.2508 | [TFEntities.java](https://github.com/TeamTwilight/twilightforest/blob/98924520632df2033ba7682b8f0d833bd47283d1/src/main/java/twilightforest/init/TFEntities.java) · 4.8.3345 |
| 天境 | [AetherEntityTypes.java](https://github.com/The-Aether-Team/The-Aether/blob/2f0be3a51bae2f434fbf5b5c0aecc56b50f921b7/src/main/java/com/aetherteam/aether/entity/AetherEntityTypes.java) · 1.5.2 | [AetherEntityTypes.java](https://github.com/The-Aether-Team/The-Aether/blob/e07d30e16fbd0f09cc067b39594035e395dcf996/src/main/java/com/aetherteam/aether/entity/AetherEntityTypes.java) · 1.5.10 |

暮色森林从 `TFEntityNames` 取得实际标识符，核对 `TFEntities` 中 50 个怪物注册项。天境从原版及天境自定义的怪物分类筛出 14 项。下列对象不走普通怪动作表。首领使用独立的战斗规则。

- 暮色森林的娜迦、巫妖、米诺菇、九头蛇、幻影骑士、暮初恶魂、雪怪首领、冰雪女王和高地首领占位实体。天境的滑行魔石、武神女王和烈阳巨灵。普通牛头人、雪怪、女武神和首领召唤的杂兵分别使用自己的实体 ID。
- 暮色森林的 `rising_zombie` 是破土后转换为原版僵尸的过渡实体。`harbinger_cube` 没有攻击目标行为以外的出招逻辑，`roving_cube` 只寻找红石图形。`boggard` 对应的注册在两个源码分支中都已注释。
- 天境的 `whirlwind` 和 `evil_whirlwind` 只靠粒子与范围推力移动物体，不接受攻击，也没有可动的身体模型。`cloud_minion` 是玩家操纵的肩部道具效果，射出的云晶属于玩家。其他动物、载具、弹体和机关不主动添加攻击行为。

## 暮色森林

下表所列类位于 `twilightforest/entity/monster` 和 `twilightforest/entity/ai/goal`。每行都保留其他高优先级行为，装备、特殊伤害和命中附加效果由原实体决定。

| 实体 | 原生依据 | 动作与判定 |
|---|---|---|
| 狗头人、红帽矮人、红帽工兵 | `Kobold`、`Redcap`、`RedcapSapper` | 勾击与探身、举镐下凿、低扫回敲。保留逃散、夺面包、点火、布置和躲避炸药。 |
| 巨人矿工、武装巨人 | `GiantMiner`、`ArmoredGiant` | 巨人矿工可停镐后重砸，也可用镐柄横扫。武装巨人可横扫和斜劈。两者的基础距离分别为 3.90 与 4.08 格，横扫按 89% 计算，重砸按 97% 计算，再加目标半宽。 |
| 牛头人、巨钳甲虫 | `ChargeAttackGoal`、两者各自的 `doHurtTarget` | 替换平砍和夹击，高优先级冲锋继续独立执行。原实体负责斧击、夹持、骑乘限制。 |
| 恶狼、迷雾狼、寒冬狼、喷火甲虫 | `HostileWolf`、`MistWolf`、`WinterWolf`、`FireBeetle` | 分别用前扑、左右撕咬、沉肩扑咬和缩头抵咬。失明仍检查难度与亮度，两种 `BreathAttackGoal` 依旧在五格内发动。 |
| 树篱蜘蛛、集群蜘蛛、砷铅铁雏虫、国王蜘蛛 | `HedgeSpider`、`SwarmSpider`、`TowerBroodling`、`KingSpider` | 张足扑咬、单侧掠咬、弓背收足、重足交替。小蜘蛛及雏虫保留四分之一的随机伤害机会，国王蜘蛛低幅度转身以保持骑手稳定。 |
| 塔木蛀虫、骑居蟹、蚊群 | `TowerwoodBorer`、`HelmetCrab`、`MosquitoSwarm` | 躯干逐节扭转、转壳夹钳、虫群向内聚合。保留呼叫同伴、扑跃和饥饿。 |
| 巫妖仆从、忠诚的僵尸 | `LichMinion`、`LoyalZombie` | 左右抓挠和双臂推击。失去巫妖的仆从仍会死亡，友方召唤物保持主人和跟随逻辑。 |
| 游魂 | `Wraith`、`SimplifiedAttackGoal` | 只移除简化挥击行为，追逐交给 `FlyTowardsTargetGoal` 和穿墙飞行控制器。 |
| 砷铅铁傀儡、冰雪守卫 | `CarminiteGolem`、`SnowGuardian` | 上挑和横臂撞击沿用击飞回调。冰雪守卫使用透明的人形本体，盔甲和持剑层跟随直刺或斜切。 |
| 冰晶、不稳定冰晶核 | `IceCrystal`、`UnstableIceCore` | 四向钻刺和晶刺错转。召唤时限、死亡爆炸及方块变化由源模组决定。 |
| 黏液甲虫、冰晶核、死灵书、信徒 | 各自的 `RangedAttackGoal` 与 `performRangedAttack` | 两节尾巴甩弹、对称发射冰球、书页翻展开火、展袖施法。保持攻击间隔 30、20、100、60 游戏刻，射程分别为 10、10、5、10 格。死灵书讲台伏击仍走原路径。 |
| 骷髅德鲁伊、巨魔 | `SkeletonDruid.reassessWeaponGoal`、`Troll.setCombatTask` | 武器和携石状态会重新注册攻击行为。德鲁伊持锄瞄准时先抬手，弹体生成时收手，幼体挥动木棍时改用斜摆。巨魔在挥击时拧肩，保留举石投掷。 |
| 链锤哥布林、上下两名哥布林骑士、雪怪 | `ThrowSpikeBlockGoal`、`HeavySpearAttackGoal`、`RiderSpearAttackGoal`、`ThrowRiderGoal` | 投锤观察 `isThrowing`，近身回旋观察 `isSwingingChain`。骑士和雪怪观察挥击。锤头碰撞、双人重矛、骑乘锁定和抛投向量由原 AI 控制。 |
| 迷宫史莱姆、砷铅铁恶魂守卫、砷铅铁恶灵 | `MazeSlime`、`GhastguardAttackGoal` | 史莱姆跳向目标时收紧，接触后回弹，保留分裂。两种恶魂使用同步的 `getAttackTimer`，大个体收拢触须，小个体歪头甩尾。 |

## 天境

源码位于 `com/aetherteam/aether/entity/monster` 及其 `dungeon` 子目录。注意天境的鸡蛇与冰与火的同名生物具有不同的模型和攻击方式。

| 实体 | 原生依据 | 动作与判定 |
|---|---|---|
| 女武神 | `Valkyrie`、`AbstractValkyrie` | 收剑横斩、踏步前刺。保留中立仇恨、传送、空中突进和对话。 |
| 拟箱怪、烈焰奴仆 | `Mimic`、`FireMinion`、`ContinuousMeleeAttackGoal` | 翻盖咬合与双臂合击。保留拟箱怪的音效判断和奴仆的雪球弱点。 |
| 箭毒花、鸡蛇 | `AechorPlant`、`Cockatrice` | 箭毒花扎根并收拢花瓣，鸡蛇抬颈展翅。均以 60 游戏刻为攻击间隔，在十格内调用原发射方法。 |
| 天蓝史维特、金黄史维特 | `Swet.HuntGoal`、`Swet.ConsumeGoal` | `hasPrey` 且未进入友方骑乘时，分别前倾弹起、侧旋收拢。保留吞入、连续弹跳和放开乘客的逻辑。 |
| 爆破哨石 | `Sentry.tick`、`Sentry.explodeAt` | 检测 `isAwake`，醒来时校准朝向，原生碰撞决定是否引爆。 |
| 西风啸云 | `Zephyr.ZephyrShootSnowballGoal` | `getChargeTime` 由非正值转正时抬尾蓄势。经典模型只使用躯体旋转，现代模型还会收尾鼓腮。 |

## 模型与复核

按两个版本的默认渲染器校准节点。四种生物的模型在两端有不同的命名和结构，动作表用 `versions` 分开声明。它们采用相同的时序和攻击判定，仅改变模型节点。角度均为原生姿势的增量。

| 生物 | Forge 1.20.1 | NeoForge 1.21.1 |
|---|---|---|
| 喷火甲虫 | 前足为 `leg_5`、`leg_6` | 前足为 `right_leg_1`、`left_leg_1` |
| 巨钳甲虫 | 双颚用 `*_jaw_bottom`，后足用 `leg_1`、`leg_2` | 双颚用 `*_pincher`，后足用 `right_leg_1`、`left_leg_1` |
| 寄居蟹或骑居蟹 | `right_arm` 驱动单钳 | `right_claw` 和 `left_claw` 分别驱动双钳 |
| 黏液甲虫 | `tail1`、`tail2` | `tail_bottom`、`tail_top` |

狗头人统一通过 `jaw` 访问下颚。爆破哨石仅有外壳，使用 `cube` 整体转动。可选重绘包可能替换模型结构，缺少的部位会跳过，不额外生成替代模型。

在工程根目录执行下列命令，可核验注册范围、原攻击行为、原生信号名称、动作时长和节点参数。参考目录需要 `tf-1.20.1`、`tf-1.21.1`、`aether-1.20.1`、`aether-1.21.1` 四个源码目录。可选的 `--mods20` 和 `--mods21` 分别指向测试实例的模组目录，此时脚本还会借助 JDK 的 `javap` 核对发行包中的实体类、信号方法签名和注册名称对应的语言键。

```sh
python3 spec/mobs/verify_forest_sky.py --sources ../upstream
```

静态复核无法确认画面和命中时机。实机重点查看武装巨人横扫时的剑尖、骑手与甲虫乘客的位置、女武神收剑后的空中突进、接触爆炸是否只触发一次。使用箭毒花时先放置可供扎根的天境土壤，测试巫妖仆从时需要保留主人。
