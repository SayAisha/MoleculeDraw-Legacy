# MoleculeDraw Legacy

Draws chemical structure diagrams in the tooltips of GregTech and Supersymmetry materials, Alloys get a composition pie chart. (Client sided) Minecraft 1.12.2

Port of [GregTech Molecule Drawings](https://github.com/RubenVerg/gregtech-molecule-drawings) by RubenVerg. Same renderer and molecule JSON format.

![aspirin](docs/img/aspirin.png)

## Features

- 676 molecule drawings, polymers shown as [ ]ₙ
- pie charts for 91 alloys
- works on dusts, ingots and fluids
- hold Shift on an item or fluid to show its drawing
- Material Structures page in JEI/HEI. Left click or R on a drawing shows recipes, right click or U shows uses
- config screen in the mods menu

## Requirements

- Forge 1.12.2
- GregTech CEu 2.8.10
- MixinBooter
- JEI or HEI
- Obscure Tooltips (optional, strongly recommended. SuSy ships it)

## Config

`onlyShowOnShift` is on by default. Turn it off to always show the drawing.

`color.defaultColor` sets the colour for bonds, brackets and unlabelled carbons. It takes:

- a Minecraft colour code: `§` followed by one character, `0`–`9` or `a`–`f` (upper or lower case). For example `§e` is yellow (the default), `§f` is white, `§b` is aqua and `§c` is red. Formatting codes like `§l` or `§k` don't count.
- a hex colour: `#` followed by exactly 6 hex digits, like `#FFFF55` or `#80C0FF`. Short forms like `#FFF` and alpha forms like `#FFFFFF55` aren't accepted.

Anything else falls to yellow.

## Adding drawings

Drawings are loaded from `assets/<namespace>/molecules/<material>.json`, so a resource pack can add or replace them. Format is in [docs/adding-molecules.md](docs/adding-molecules.md).

The bundled drawings are generated from `data/`. Run `python tools/build.py` from inside `data/` (needs RDKit), then copy `data/out/<namespace>/` into `src/main/resources/assets/<namespace>/molecules/`. The structures themselves live in `data/results*/` as SMILES.

## Building

Needs JDK 17 or higher to run Gradle; the mod itself targets Java 8.

`libs/` isn't in the repo. Copy these jars into it from a SuSy instance, with exactly these names:

```
gregtech-1.12.2-2.8.10-beta.jar
obscure_tooltips-forge-1.12.2-3.10.2.jar
CodeChickenLib-1.12.2-3.2.3.358-universal.jar
modularui-3.1.6.jar
hei.jar
```

Then `./gradlew build`. The mod jar is `build/libs/moleculedraw-legacy-1.0.0.jar`.

## License

LGPL-3.0, see [LICENSE](LICENSE) and [COPYING](COPYING) (the GPL-3 text it builds on). Credits are in [NOTICE.md](NOTICE.md).

## References

- [GregTech Molecule Drawings](https://github.com/RubenVerg/gregtech-molecule-drawings) by RubenVerg
- [Supersymmetry](https://github.com/SymmetricDevs/Supersymmetry)
- [GregTech CEu](https://github.com/GregTechCEu/GregTech)
- [RDKit](https://www.rdkit.org)
- [PubChem](https://pubchem.ncbi.nlm.nih.gov)
