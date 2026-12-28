# 冒险纪元：战斗扩展素材来源

本项目原创资源由 Alex9125 与纪元生态贡献者按 [CC BY-SA 4.0](../LICENSE-ASSETS) 发布。转载或改编时请注明作者，附上[项目地址](https://github.com/Alexme9125/Advera-Combat-Expansion)和[许可链接](https://creativecommons.org/licenses/by-sa/4.0/)，注明改动并以相同许可分享改编作品。

## 项目标识

| 文件 | 用途 | 来源 |
| --- | --- | --- |
| [assets/brand/cover.png](brand/cover.png) | 中英文 README 封面 | 采用冒险纪元的封面排版，使用本项目新绘制的双剑图标和中英文名称 |
| [assets/brand/icon.png](brand/icon.png) | 512 × 512 透明图标 | 参考纪元系列的深色圆角底板、半齿轮和晶体，改为红蓝双剑交叉的图案 |
| [assets/brand/logo.png](brand/logo.png) | 128 × 128 游戏内模组图标 | 由本项目图标缩小，打包到两个版本 JAR 的根目录 |

本项目使用 OpenAI ImageGen 辅助制作图标和封面。视觉参考来自 [Advera](https://github.com/Alexme9125/Advera/tree/main/assets/brand) 与 [Machinera](https://github.com/Alexme9125/Machinera/tree/main/assets/brand)。原项目的标识仍按各自的条款使用。

## 游戏资源

除表中标有完整路径的文件外，以下路径均相对于 [src/shared/src/main/resources/assets/aif](../src/shared/src/main/resources/assets/aif)。

| 路径 | 内容和来源 |
| --- | --- |
| `textures/gui/skills/`、`textures/item/` | 12 张技能图标及 12 张技能书封面，依据[本项目的技能设计](../spec/独有技能与技能书设计.md)制作 |
| `models/item/` | 12 份技能书物品模型，引用本项目的封面 |
| `animmodels/animations/execution/data/` | 处决动作和剑迹参数，与本项目编写的动作代码配合使用 |
| `sounds/`、`sounds.json` | 4 个处决音效和 10 个光剑音效。光剑音效可用[合成脚本](../tools/saber_sounds.py)生成 |
| `lang/` | 技能、操作提示与战斗消息的中英文文本 |
| [`era_wiki/`](../src/shared/src/main/resources/assets/aif/era_wiki) | 百科纪元的中英文战斗指南和技能书词条，使用本项目的技能书封面 |
| `src/*/generated/resources/aif_skins/` | [武器工具](../tools/weapons.py)根据[装备表](../spec/weapons/mapping.csv)生成的物品渲染和剑迹配置 |

模型、动画和材质的外部资源名指向玩家安装的[史诗战斗和联动模组](../spec/qa/upstreams.md)。这些资源由相应模组提供。

## 游戏截图

| 文件 | 实机来源 |
| --- | --- |
| [01-dual-sabers.jpg](../docs/gallery/01-dual-sabers.jpg) | 0.5.3 武神女王双持量子光剑战斗录像的第三人称画面 |
| [02-hammer.png](../docs/gallery/02-hammer.png) | 0.2.1 重锤处决实测 |
| [03-crystal-cadence.png](../docs/gallery/03-crystal-cadence.png) | 4.1.0 Forge 1.20.1 版“碎晶三叩”学习界面 |

截图用于展示游戏玩法。Minecraft 和各模组在画面中出现的内容仍由各自权利人持有，参见[署名说明](../NOTICE.md)。
