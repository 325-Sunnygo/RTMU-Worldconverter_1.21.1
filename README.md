# RTMU-Worldconverter_1.21.1

[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-62b47a)](https://www.minecraft.net/)
[![RTMUnofficial](https://img.shields.io/badge/RTMUnofficial-1.1.0%EF%BD%9E-ffb6ca)](https://github.com/325-Sunnygo/RealTrainModUnofficial)
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1%EF%BD%9E-e07a2e)](https://neoforged.net/)
[![Fabric](https://img.shields.io/badge/Fabric-0.16.14%EF%BD%9E-c6a97a)](https://fabricmc.net/)
[![Release](https://img.shields.io/github/v/release/325-Sunnygo/RTMU-Worldconverter_1.21.1?label=Release&color=2ea44f)](https://github.com/325-Sunnygo/RTMU-Worldconverter_1.21.1/releases/latest)

## 概要 / About

1.7.10・1.12.2のRTMのワールドを、RealTrainModUnofficialでそのまま開けるようにする追加modです。<br>
ワールドフォルダを `saves` に入れて開くだけで使えます。<br>
<br>
An add-on for RealTrainModUnofficial that lets you open RTM worlds from 1.7.10 and 1.12.2 as they are.<br>
Just put the world folder into `saves` and open it.<br>
<br>
このmodは Claude Code、Codex を使用して制作しています。<br>
This mod was made using Claude Code and Codex.

## 注意事項 / Notice

このmodはワールドを複製せず、**フォルダの中身を直接書き換えます**。一度開いたワールドは、元のバージョンには戻せません。<br>
開く前に、**必ずワールドデータのバックアップを取ってください**。<br>
このmodの使用によって生じた損害や損失について、作者は一切責任を負いません。<br>
<br>
This mod does not copy the world. **It rewrites the world folder directly**, and an opened world cannot go back to its old version.<br>
**Make sure to back up your world data** before opening it.<br>
The author is not responsible for any damage or loss caused by using this mod.

## ダウンロード / Download

- [最新リリース / Latest Release](https://github.com/325-Sunnygo/RTMU-Worldconverter_1.21.1/releases/latest)
- [RTMU本体 / RealTrainModUnofficial](https://github.com/325-Sunnygo/RealTrainModUnofficial/releases/latest) (必須 / Required)

## 対応するワールド / Supported worlds

- KaizPatchX (1.7.10)
- RealTrainMod (1.7.10)
- AppleExtended (1.12.2)
- fixRTM (1.12.2)

## 機能 / Features

### ● その場で変換

チャンクを読み込んだ時に、その場所だけを変換します。まだ行っていない場所は、次に近づいた時に変換されます。<br>
Each chunk is converted when it is loaded. Places you have not visited yet are converted when you get there.

- レール、分岐、坂、転車台 / Rails, switches, slopes and turntables
- 架線柱、碍子、架線、信号機、コネクタ、信号変換器 / Poles, insulators, wires, signals, connectors and signal converters
- 踏切、照明、転轍機、改札、券売機、看板、足場など / Crossing gates, lights, points, ticket gates, vendors, signboards, scaffolds and more
- 列車、台車、編成、車止め、列車検知器 / Trains, bogies, formations, bumping posts and train detectors
- チェストやプレイヤーが持つRTMのアイテム / RTM items in chests and player inventories
- バニラのブロックとエンティティ (Minecraft自身の変換を使用) / Vanilla blocks and entities (using Minecraft's own upgrade)

モデルパックは変換されません。元のワールドで使っていたパックを、RTMUにも入れてください。<br>
Model packs are not converted. Install the packs used in the old world into RTMU as well.

### ● 変換できなかった物の一覧

ワールドフォルダの `rtmu_worldconverter/report.txt` に、変換先がなかった物の名前と個数が書かれます。<br>
Things that could not be converted are listed in `rtmu_worldconverter/report.txt` inside the world folder.

### ● 他のmodのブロックの置き換え

RTM以外のmodのブロックは空気になります。`rtmu_worldconverter/block_mapping.txt` に書くと、好きなブロックに置き換えられます。<br>
変換済みの場所には効かないので、ワールドを開く前に書いてください。<br>
Blocks of other mods become air. You can choose replacements in `rtmu_worldconverter/block_mapping.txt`.<br>
Write it before opening the world, because it does not affect places that are already converted.

```
examplemod:concrete = minecraft:light_gray_concrete
examplemod:slab@8 = minecraft:stone_slab[type=top]
```

`@` の後ろはメタデータです。 / The number after `@` is the metadata.

## 変換されない物 / Not converted

- RTM以外のmodのブロック、アイテム、エンティティ / Blocks, items and entities of other mods
- modが追加したディメンション / Dimensions added by mods
- MCTEのアイテム / MCTE items

## 導入方法 / How to install

[RTMU本体](https://github.com/325-Sunnygo/RealTrainModUnofficial) **1.1.0以降**を導入した状態で、使うローダーに合う `.jar` を同じ `mods` フォルダに入れます。<br>
Install [RealTrainModUnofficial](https://github.com/325-Sunnygo/RealTrainModUnofficial) **1.1.0 or later** first, then put the `.jar` for your loader into the same `mods` folder.

- NeoForge : `RTMU-Worldconverter_1.21.1-neoforge-x.x.x.jar`
- Fabric : `RTMU-Worldconverter_1.21.1-fabric-x.x.x.jar` ※1

まだ変換していない場所が残っている間は、このmodを外さないでください。外して開いた場所のRTMのブロックは失われます。<br>
Do not remove this mod while unconverted places remain. RTM blocks in places opened without it are lost.

※1:[Fabric API](https://modrinth.com/mod/fabric-api) も必要です。<br>
[Fabric API](https://modrinth.com/mod/fabric-api) is also required.

## 開発 / Development

[RTMU本体のリポジトリ](https://github.com/325-Sunnygo/RealTrainModUnofficial)の直下に、`worldconverter` という名前で置いてビルドします。Java 21が必要です。<br>
Clone this repository into the [RealTrainModUnofficial repository](https://github.com/325-Sunnygo/RealTrainModUnofficial) as `worldconverter` and build it there. Java 21 is required.

```sh
git clone https://github.com/325-Sunnygo/RealTrainModUnofficial.git
cd RealTrainModUnofficial
git clone https://github.com/325-Sunnygo/RTMU-Worldconverter_1.21.1.git worldconverter
./gradlew :worldconverter:assemble                 # NeoForge
(cd fabric && ./gradlew :worldconverter:assemble)  # Fabric
```

## クレジット / Credits

- RealTrainMod : ngt5479
- KaizPatchX : Kaiz_JP
- 制作 / Author : [325-Sunnygo](https://github.com/325-Sunnygo)

## License

RTMUと同じライセンスです。 / Same license as RTMU. See [LICENSE](LICENSE) for details.
