# 冒险纪元：战斗扩展 4.1.0 实测

[项目主页](../../README.md) · [技能和获取条件](../独有技能与技能书设计.md) · [English summary](#english-summary)

| Minecraft | 加载器 | Java | 史诗战斗 |
| --- | --- | --- | --- |
| 1.20.1 | Forge 47.4.28 | 17 | 20.15.5 |
| 1.21.1 | NeoForge 21.1.265 | 21 | 21.18.0 |

所有测试都在新的临时世界里运行。客户端通过本机网络加入独立服务端。Forge 使用正式启动器，NeoForge 使用开发启动器，从实例的 `mods/` 加载已构建的 JAR。

## 正式包

| 安装组合 | Forge 1.20.1 | NeoForge 1.21.1 |
| --- | --- | --- |
| 史诗战斗与本扩展 | 入服和发书通过 | 入服和发书通过 |
| 加入公开版机电纪元、冒险纪元和四个冒险模组 | 入服和发书通过，匹配 194 件武器与工具 | 入服和发书通过，匹配 180 件武器与工具 |

发书检查由服务端向已连接的玩家发放带“盘鳞步”技能的史诗战斗技能书，同时在客户端确认服务器消息。正式包不含测试命令。两组测试使用的成品与下方列出的 JAR 校验值一致。

Forge 版曾在机电纪元的量子夜视代码加载时崩溃。史诗战斗把光照纹理字段改为公开可见，机电纪元 4.1.0 的旧写法通过别名访问它。战斗扩展在加载这段代码时改用实际字段名。新版机电纪元如果已经移除此别名，就会跳过该处理。复测沿用同一份公开的机电纪元 JAR，客户端能进服。此次未另外测量量子头盔的夜视亮度。

## 带测试程序的构建

- 只安装史诗战斗和扩展，两个版本各通过 16 项学习检查。生存模式下逐本打开技能书，点击学习并选择槽位，验证学习记录、装备状态和书本消耗。缺少防守或跨步时，对应进阶书不会被消耗。
- 安装四个冒险模组和包含新武器的纪元开发版，两个客户端组队，每版通过 41 项检查。包括“碎晶三叩”共削去 84 点韧性、“楔骨”给队友的第一刀额外增加 18 点削韧，以及“留弧”拦箭扣除 800 FE。还测试了参战分书、丢书补领和背包满时暂存奖励。
- Forge 的 85 种生物与 153 个动作、NeoForge 的 80 种生物与 141 个动作均完成模型绑定检查。该检查只核对资源和关节匹配。
- 测试程序控制了人物输入和站位。部分敌人关闭了自主行动或降低了生命值。巫妖、武神女王、斯库拉和成年野龙的发书测试直接触发实体死亡事件。本轮未完整打完所有首领战，也未逐个完成全部可选挑战。

构建时加 `-PaifProbe` 才会编译 `src/qa/`。本轮逐项比对两个构建中正式包包含的文件，类文件和资源内容一致。测试场景详见 [ManualProbe.java](../../src/qa/shared/java/com/advera/aif/ManualProbe.java) 和 [ManualClientProbe.java](../../src/qa/shared/java/com/advera/aif/ManualClientProbe.java)。测试脚本会改动背包和场地，只适合使用独立测试世界。

## 版本与文件

四个冒险模组依次使用暮色森林 4.3.2508 / 4.8.3345、天境 1.5.2 / 1.5.10、灾变 3.31 / 3.33、冰与火 2.1.13 beta 5 / 社区版 2.2.3。斜线左侧为 Forge，右侧为 NeoForge。

[机电纪元 4.1.0](https://github.com/Alexme9125/Machinera/releases/tag/v4.1.0) 和 [冒险纪元 4.1.0](https://github.com/Alexme9125/Advera/releases/tag/v4.1.0) 的公开文件与之后的同版本号开发构建不同。公开包有纳米剑，可以获得“留弧”。量子光剑、曜铜剑及“折光”的正常获取需要包含对应武器的构建。扩展不会额外注册这些物品。

| 本次测试所用文件 | SHA-256 |
| --- | --- |
| `aif-forge-1.20.1-4.1.0.jar` | `6a36a0ad0905556d73990502a451c79d2efe6885f419485f04924534f26f188f` |
| `aif-neoforge-1.21.1-4.1.0.jar` | `cbca8429a2013172d37e7c87aabb19674df851ea6c027974297e83c5f43c2bda` |
| 公开版 `mhera-forge-1.20.1-4.1.0.jar` | `aa5488998e1bf808da8435c5e039bd753fef87bad6b8003c034c3b1bdcca5cc7` |
| 公开版 `mhera-neoforge-1.21.1-4.1.0.jar` | `6ce5438e306233cdfd3434d2f782afa8fde22628da3d76e1c78a85f5f12e24b9` |
| 公开版 `avera-forge-1.20.1-4.1.0.jar` | `13ba30e80b688b6c31bedeea7c533e03cbbfe9b09d4398b27b2877ae5ec97338` |
| 公开版 `avera-neoforge-1.21.1-4.1.0.jar` | `7c6f1826e5859cd0a9fc35f2f2a789be294d54f7ae4fcd3d3924dfeb693e4a5c` |

## English summary

Both release JARs passed a client connection and skill book grant on a dedicated server with Epic Fight alone, and again with the public Era builds and four adventure mods. The Forge add-on handles the legacy Machinera lightmap field alias at load time. The original dependency files are unchanged.

The instrumented builds passed 16 book checks and 41 multiplayer checks per version. The multiplayer checks used later development builds of Machinera and Advera with the quantum saber and radiant copper sword. Some boss rewards were tested by triggering death events directly. These checks do not cover every boss fight or optional challenge.
