<h1><img src="assets/brand/icon.png" width="56" height="56" align="absmiddle" alt=""> 冒险纪元：战斗扩展 (Advera Combat Expansion)</h1>

**简体中文** · [English](README.en.md)

![冒险纪元：战斗扩展 (Advera Combat Expansion) 项目封面](assets/brand/cover.png)

> `main` 分支维护 4.x。本模组沿用测试版的模组 ID `aif`。从 0.x 升级时，请移走旧版 JAR，客户端和服务端需一起更新。

冒险纪元：战斗扩展是 [史诗战斗 (Epic Fight)](https://github.com/Antikythera-Studios/epicfight) 的独立扩展。敌人的血条下会出现一条韧性条。连击和招架能削减韧性。敌人倒地后，靠近它再按一次地面普攻就能处决。匕首、重锤和双剑各有不同的出手动作。

只安装史诗战斗和本扩展即可体验普通怪物的韧性与处决，并获得“听劲”和“追隙”。其余十本技能书需在冒险模组战斗中或使用纪元生态装备获得。冒险纪元与机电纪元均为可选联动。

## 游戏画廊

点击图片可查看实机原图。双持光剑截图使用了支持量子光剑染色的机电纪元开发版。

<table>
  <tr>
    <td align="center">
      <a href="docs/gallery/01-dual-sabers.jpg"><img src="docs/gallery/01-dual-sabers.jpg" alt="双持量子光剑迎战武神女王" width="260"></a><br>
      双持量子光剑迎战武神女王
    </td>
    <td align="center">
      <a href="docs/gallery/02-hammer.png"><img src="docs/gallery/02-hammer.png" alt="重锤处决" width="260"></a><br>
      重锤处决
    </td>
    <td align="center">
      <a href="docs/gallery/03-crystal-cadence.png"><img src="docs/gallery/03-crystal-cadence.png" alt="碎晶三叩技能书" width="260"></a><br>
      碎晶三叩技能书
    </td>
  </tr>
</table>

## 下载与安装

按游戏版本选择同一行的史诗战斗与本扩展，将两个 JAR 放入 `mods/`。多人联机时，客户端和服务端需安装相同版本。

| Minecraft | 加载器 | Java | 史诗战斗 | 构建产物 |
| --- | --- | ---: | --- | --- |
| 1.20.1 | Forge 47.4.28 | 17 | [20.15.5](https://www.curseforge.com/minecraft/mc-mods/epic-fight-mod/files/10509594) | [`aif-forge-1.20.1-4.1.0.jar`](https://github.com/Alexme9125/Advera-Combat-Expansion/releases/download/v4.1.0/aif-forge-1.20.1-4.1.0.jar) |
| 1.21.1 | NeoForge 21.1.265 | 21 | [21.18.0](https://www.curseforge.com/minecraft/mc-mods/epic-fight-mod/files/10567689) | [`aif-neoforge-1.21.1-4.1.0.jar`](https://github.com/Alexme9125/Advera-Combat-Expansion/releases/download/v4.1.0/aif-neoforge-1.21.1-4.1.0.jar) |

[4.1.0 发布说明与校验值](https://github.com/Alexme9125/Advera-Combat-Expansion/releases/tag/v4.1.0) · [安装组合与实测范围](spec/qa/release-4.1.0.md)

## 战斗与技能书

切换到史诗战斗的战斗模式，用地面连击的最后一击削减普通怪物的韧性，或把它的韧性打到零，即可获得“听劲”。右键使用技能书，学会并装备后就能预览下一击的削韧量。

- 普通怪物破韧后倒地 4 秒。前 1.5 秒由破韧的玩家优先处决，随后队友也能接手。
- 首领破韧后，等标出的弱点进入近战范围再出手。武神女王架剑时能挡住正面的第一下近战攻击，可绕到侧面，等她收剑时反击。
- “回潮锚”“碎晶三叩”和“龙摆尾”共用属性槽。战技键默认是 `V`，可在按键设置里修改。闪避和格挡沿用史诗战斗的按键。

[玩法指南](docs/combat.md) · [12 本技能书的获取与操作](spec/独有技能与技能书设计.md) · [首领攻略](spec/bosses/首领韧性与处决设计.md) · [武器适配表](spec/weapons/README.md)

## 纪元（Era）模组生态

| 可选模组 | 战斗内容 | 相关技能 |
| --- | --- | --- |
| [冒险纪元 (Advera)](https://github.com/Alexme9125/Advera) | 潜行时让曜铜剑气沿墙面反弹一次 | 折光 |
| [机电纪元 (Machinera)](https://github.com/Alexme9125/Machinera) | 用通电的纳米剑或量子光剑侧闪，留下能拦箭的电弧 | 留弧 |
| 暮色森林 | 击败娜迦或巫妖 | 盘鳞步、镜返 |
| 天境 | 击败武神女王，或亲手击败西风啸云 | 银翼还锋、借风 |
| 灾变 | 击败斯库拉或紫水晶巨蟹 | 回潮锚、碎晶三叩 |
| 冰与火 | 击败三阶及以上的敌对野龙或独眼巨人 | 龙摆尾、楔骨 |

冒险纪元本体需要机电纪元。装备技能要求对应的武器已在游戏中注册。部分开发版也标为 4.1.0，公开版机电纪元和冒险纪元分别尚未包含量子光剑和曜铜剑。1.20.1 使用冰与火原版模组，1.21.1 使用冰与火社区版。

## 开源协议与声明

本项目由 Alex9125 和纪元生态贡献者独立维护。史诗战斗需要单独安装，其美术、模型与音效遵循[上游许可条款](https://github.com/Antikythera-Studios/epicfight#license)。

- 源代码采用 [GNU GPL 3.0](LICENSE)（`GPL-3.0-only`）。
- 原创资源采用 [CC BY-SA 4.0](LICENSE-ASSETS)，详见[素材来源清单](assets/SOURCES.md)和[署名说明](NOTICE.md)。

## 参与开发与源码构建

构建需要 Python 3 以及 JDK 17 和 21，请使用 JDK 21 运行 Gradle Wrapper。首次执行依赖脚本时会下载并核对两个版本的史诗战斗，文件保存在与仓库同级的 `.aif-libs/` 目录。

```sh
python3 tools/get_epicfight.py
./gradlew spotlessApply check
./gradlew build
```

Windows 下使用 `gradlew.bat`。构建产物位于 `src/forge/build/libs/` 和 `src/neoforge/build/libs/`。修改装备表后执行 `python3 tools/weapons.py` 重新生成资源。

[提交问题](https://github.com/Alexme9125/Advera-Combat-Expansion/issues/new) · [提交 Pull Request](https://github.com/Alexme9125/Advera-Combat-Expansion/compare)

## 鸣谢与友情链接

感谢 [Epic Fight](https://github.com/Antikythera-Studios/epicfight) 团队提供战斗系统和扩展接口。四个冒险模组的项目地址与联动版本见[上游项目清单](spec/qa/upstreams.md)。
