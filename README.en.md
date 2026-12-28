<h1><img src="assets/brand/icon.png" width="56" height="56" align="absmiddle" alt=""> Advera Combat Expansion (冒险纪元：战斗扩展)</h1>

[简体中文](README.md) · **English**

![Advera Combat Expansion project cover](assets/brand/cover.png)

> `main` tracks 4.x. The mod ID remains `aif`. When upgrading from a 0.x test build, remove the old JAR and update the client and server together.

Advera Combat Expansion is an independent [Epic Fight](https://github.com/Antikythera-Studios/epicfight) add-on. A poise bar appears below an enemy's health bar. Use combos or parries to break its poise, then step in with a grounded basic attack to execute it. Execution animations and timing depend on your weapon.

Installing only Epic Fight and this add-on gives you poise breaks and executions on ordinary mobs, plus the Read Poise and Close In skill books. The other ten books come from encounters in adventure mods or from using Era equipment. Advera and Machinera are both optional.

## Gallery

Click an image to view it at full size. The dual saber screenshot uses a development build of Machinera with dyeable quantum sabers.

<table>
  <tr>
    <td align="center">
      <a href="docs/gallery/01-dual-sabers.jpg"><img src="docs/gallery/01-dual-sabers.jpg" alt="Dual quantum sabers against the Valkyrie Queen" width="260"></a><br>
      Dual quantum sabers against the Valkyrie Queen
    </td>
    <td align="center">
      <a href="docs/gallery/02-hammer.png"><img src="docs/gallery/02-hammer.png" alt="Hammer execution" width="260"></a><br>
      Hammer execution
    </td>
    <td align="center">
      <a href="docs/gallery/03-crystal-cadence.png"><img src="docs/gallery/03-crystal-cadence.png" alt="Crystal Cadence skill book" width="260"></a><br>
      Crystal Cadence skill book
    </td>
  </tr>
</table>

## Download and installation

Choose the Epic Fight and Advera Combat Expansion JARs from the same row and place both in `mods/`. Use matching versions on the client and server.

| Minecraft | Loader | Java | Epic Fight | Download |
| --- | --- | ---: | --- | --- |
| 1.20.1 | Forge 47.4.28 | 17 | [20.15.5](https://www.curseforge.com/minecraft/mc-mods/epic-fight-mod/files/10509594) | [`aif-forge-1.20.1-4.1.0.jar`](https://github.com/Alexme9125/Advera-Combat-Expansion/releases/download/v4.1.0/aif-forge-1.20.1-4.1.0.jar) |
| 1.21.1 | NeoForge 21.1.265 | 21 | [21.18.0](https://www.curseforge.com/minecraft/mc-mods/epic-fight-mod/files/10567689) | [`aif-neoforge-1.21.1-4.1.0.jar`](https://github.com/Alexme9125/Advera-Combat-Expansion/releases/download/v4.1.0/aif-neoforge-1.21.1-4.1.0.jar) |

[Release notes and checksums](https://github.com/Alexme9125/Advera-Combat-Expansion/releases/tag/v4.1.0) · [Tested configurations](spec/qa/release-4.1.0.md)

## Combat and skill books

In Epic Fight's combat mode, reduce an ordinary mob's poise with the final hit of a ground combo or break its poise to earn Read Poise. Right-click the book to learn and equip it, and the poise bar will show how much poise your next hit can remove.

- Ordinary enemies stay down for four seconds. The player who broke the target's poise gets the first 1.5 seconds to start an execution. After that, a teammate can take over.
- When a boss's poise breaks, wait until its exposed weak point comes within reach. The Valkyrie Queen can block the first frontal strike while guarding. Circle around her and strike as she lowers her sword.
- Tide Anchor, Crystal Cadence and Dragon Tail Sweep share the Identity slot. Press `V` to use the equipped skill, or change the binding in Controls. Dodging and guarding use Epic Fight's controls.

[Combat guide](docs/combat.md) · [All 12 skill books](spec/独有技能与技能书设计.md) · [Boss encounters](spec/bosses/首领韧性与处决设计.md) · [Weapon support](spec/weapons/README.md) (guides in Chinese)

## Era mod ecosystem

| Optional mod | Encounter or equipment | Skills |
| --- | --- | --- |
| [Advera](https://github.com/Alexme9125/Advera) | Bounce a radiant copper sword wave off a wall while sneaking | Prism Cut |
| [Machinera](https://github.com/Alexme9125/Machinera) | Sidestep with a powered nano or quantum saber to intercept an arrow | Arc Screen |
| The Twilight Forest | Defeat the Naga or the Lich | Coiling Step, Mirror Guard |
| The Aether | Defeat the Valkyrie Queen or personally kill a Zephyr | Silver Riposte, Catch the Wind |
| L_Ender's Cataclysm | Defeat Scylla or an Amethyst Crab | Tide Anchor, Crystal Cadence |
| Ice and Fire | Defeat a hostile wild dragon at stage 3 or above, or a Cyclops | Dragon Tail Sweep, Bone Wedge |

Advera itself requires Machinera, and weapon skills depend on the items available in your installation. Although some development builds also use the 4.1.0 version number, the public Machinera 4.1.0 and Advera 4.1.0 builds do not include the quantum saber and radiant copper sword, respectively. Use the original Ice and Fire on 1.20.1 and the Community Edition on 1.21.1.

## License and notices

Alex9125 and the Era Ecosystem contributors maintain this independent add-on. Install Epic Fight separately; its models and other assets remain subject to the [upstream terms](https://github.com/Antikythera-Studios/epicfight#license).

- Source code is licensed under [GNU GPL version 3 only](LICENSE) (`GPL-3.0-only`).
- Original assets are licensed under [CC BY-SA 4.0](LICENSE-ASSETS). See the [asset credits](assets/SOURCES.md) and [notices](NOTICE.md).

## Contributing and building from source

Install Python 3 and JDKs 17 and 21. Run the Gradle Wrapper with JDK 21. The first command downloads and verifies the two Epic Fight dependencies in `.aif-libs/` next to the checkout.

```sh
python3 tools/get_epicfight.py
./gradlew spotlessApply check
./gradlew build
```

On Windows, use `gradlew.bat`. The JARs appear under `src/forge/build/libs/` and `src/neoforge/build/libs/`. Run `python3 tools/weapons.py` to regenerate resources after editing the weapon table.

[Report an issue](https://github.com/Alexme9125/Advera-Combat-Expansion/issues/new) · [Open a pull request](https://github.com/Alexme9125/Advera-Combat-Expansion/compare)

## Acknowledgments

Thanks to the [Epic Fight](https://github.com/Antikythera-Studios/epicfight) team for the combat framework and integration APIs. The [upstream project list](spec/qa/upstreams.md) links to the four adventure mods and records their versions.
