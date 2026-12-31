# 体の魔法MOD コードの地図

髪魔法(Magic.HAIR)は J/hair/HairArt.java に全部ある(縛る V・鞭 しゃがみ+V・針 Z・盾 X、髪ゲージ、火に弱い)。見た目は BloodRegistry の hair_*(tools/blood_nf.py)、音は sound_nf.py の hair_*、画面は BodyMagicClient.hairGauge と MagicHud。

音魔法(Magic.VOICE)は J/voice/VoiceArt.java(手拍子 V・大声 しゃがみ+V・指鳴らし Z・舌打ち X、喉ゲージと手のしびれ)。髪と音は型が2つずつ(操り髪/硬め髪、手鳴らし/声使い)。技の名前と説明は J/Moves.java にまとめてあり、画面・手引き・選ぶ画面はそこを読む。型は Magic.type / setType。硬め髪の刀は hair/HairBlade。目魔法(睨み/見抜き)と水魔法(汗/涙)は J/art/EyeArt, WaterArt(共通の道具は art/Meter、ゲージの通信は Net.Meter)。剣が当たった時の手ごたえは art/HitFx(揺れは Net.Shake)と blood/Impact(血しぶき)。当たった時の立体のとげや斬り筋は出さない(ユーザーの希望)。WoM(任意)がある時は wom_pack(blade_nf.pyが作る)で血の刀・大刀・髪の刀の型をWoMに差し替える。WoMは撮影の時だけ -Pwom で読み込む。

コードを直す前にまずこれを読む。直したら、ここの該当する行も一緒に直す。

## 基本
- リポジトリ: sharkfin13/blood-magic-mod の `neoforge` ブランチ(NeoForge 1.21.1 + Epic Fight、GeckoLib同梱)
- MOD ID: `bodymagic` / Javaは `neoforge/src/main/java/com/sharkfin/bodymagic/`(以下 `J/`)
- 版番号: `neoforge/gradle.properties` の `mod_version`(配る時は毎回上げる。上げると起動時の更新に出る)
- 配布: https://github.com/sharkfin13/blood-magic-mod/releases/tag/neoforge
- push すると GitHub が自動でビルド → jar を公開 → 起動して撮影。結果は `nf-shots` ブランチの `log.txt` と png(約10分)
- 手元ではビルドできない。GitHubのビルドが確認になる

## ファイルと役割
| 場所 | 役割 |
|---|---|
| J/BodyMagic.java | 登録の入口。新しい仕組みはここで register する |
| J/Net.java | 画面側とサーバーの通信。キーごとの振り分けもここ |
| J/Magic.java | 血・影・髪。初めて入った時に能力を1つだけ決める(born) |
| J/MagicStone.java | クリエ専用の石。能力を選ぶ画面を開く |
| J/blood/Lineage.java | 血の系統(硬血・変血)と熱・冷の切り替え |
| J/blood/Thermal.java | 変血の温度型(飛ばす・血だまり・一気に変える・温度差) |
| J/blood/Blade.java | 硬血の刃と銃の一覧と数字 |
| J/blood/Gun.java, client/GunClient.java | 硬血の銃型(撃つ / 左クリックと構え) |
| J/blood/Blast.java | 変血の爆型(付ける・血だまり・起爆) |
| J/blood/BloodForge.java | 手を噛んで刃を作る(サーバー側) |
| J/blood/BloodMotion.java | 作る時の血の形(三人称・一人称で共通) |
| J/blood/BloodBlade.java | 刃のアイテム(脆くて砕ける) |
| J/blood/Arts.java | 硬血の起爆、血の瓶、当てていいかの判定 |
| J/blood/Gauge.java | 血ゲージと貧血 |
| J/blood/Mastery.java | 熟練度と刃の解放、血魔法の保存データ、確認用コマンド |
| J/blood/Impact.java | 斬った時の血しぶき |
| J/blood/BloodShapes.java | 血や影の立体を描く共通の道具 |
| J/blood/BloodRegistry.java | 演出用の見た目アイテムと水滴 |
| J/shadow/ShadowArt.java | 影の技の中心(縛る・分身・潜り・纏う・型の切り替え) |
| J/shadow/ShadowStyle.java | 外影(縛り型・分身型)と内影(潜り型・纏い型)。使う影の量 |
| J/shadow/ShadowClone.java, ShadowCloneEntity.java | 分身の動きと攻撃 / 見た目 |
| J/shadow/ShadowSpear.java | 影の槍 |
| J/shadow/ShadowMaw.java | 喰い型の影の口(噛む・丸呑み・矢を喰う) |
| J/shadow/ShadowStore.java | 影にしまう |
| J/client/BodyMagicClient.java | キー登録、サーバーから届く値、ゲージ |
| J/client/MagicHud.java | 画面の技の一覧 |
| J/client/GuideScreen.java | Hの手引き |
| J/client/MenuScreen.java | クリエ専用の能力選び画面。選んだ物は Net.Choose で送る(サーバーでもクリエだけ受け付ける) |
| J/client/ForgeAnim.java, FirstPersonBlood.java, mixin/ | 噛んで作る時の腕と血の見え方 |
| J/client/ShadowClimb.java, ShadowAura.java, ShadowCloneRenderer.java | 壁と天井の移動 / 纏う / 分身の描画 |
| J/client/Updater.java, UpdateScreen.java, WomInstall.java | 起動時の更新と、WoMの取り込み(Modrinthから直接。版を変える時は NAME・URL・SHA512 と build.gradle を揃える) |
| tools/*.py | 絵とモデルを作る(ビルド前に自動で実行) |
| neoforge/shoot/Shoot.java | 撮影テスト(配るjarには入らない) |

## キー
V 武器 / 熱血・冷血を飛ばす / 縛る ・ しゃがみ+V 次の刃 / 熱と冷
Z 血だまり / 分身(硬血はZを使わない) ・ X 起爆 / 一気に温度変更 / 潜り ・ H 手引き ・ C しまう ・ N 槍
(R と G はエピックファイトが使うので使わない)

## 血の数字
- 血ゲージ 100、1秒で1回復、20未満で貧血
- 硬血: 刃は Blade.java。起爆10(罠はなし)
- 変血(温度型): 飛ばす8(射程16)、血だまり15(3つまで)、一気に変える10
  - 熱: 5秒間、1秒ごとに2ダメージ / 冷: 5秒間、移動が大きく鈍る / 付けた時3 / 温度差16
- 型の予定: 硬血=刃(済)・銃(済)・紐・鎧 / 変血=温度(済)・爆(済)・流
- 能力の番号(Lineage.kind): 0 刃、1 温度、2 銃、3 爆
- 銃(しゃがみ+Vで選ぶ。数字は Gun.kind と Blade.java): 拳銃=血20・5ダメージ・16発 / ライフル=血30・12・8発・3人貫く / 散弾銃=血30・2×8粒・8発 / 二丁=血30・3・左右16発ずつ
- 銃だけヘッドショットあり(Gun.HEAD=2倍、目の高さの少し下から上が頭)
- 銃は7種類(拳銃・ライフル・散弾銃・二丁・スナイパー・マシンガン・ロケット)。ロケットの飛行と爆発は blood/Gun.java、飛ぶ弾の絵は client/GunTracer
- 銃の音は tools/sound_nf.py がビルド時に作る(登録は blood/BloodSounds)。撃つ音はCC0の録音(The Free Firearm Sound Library、sfx-lib ブランチ)から切り出し、ロケットと銃を作る音は計算で作る。刃・血の技・影の技の音はCC0の素材(rubberduck、independent.nu、sfx-misc ブランチ)を重ねて作る(sound_nf.py の others_from_samples)。刃の音はマイクラの音のまま
- 撃った後の銃の動き(形の _k1 _k2 を bodymagic:slide で切り替え)と撃ち切った時に崩れる演出は client/GunFx.java。三人称の構えは mixin/HumanoidModelMixin(角度は blade_nf.py の三人称の向き、GunTracer の銃口と対)
- 銃の形は tools/blade_nf.py の pistol, rifle, shotgun。_a _b は組み上がる途中の形(BloodRegistry.gunPart)。握りの位置はモデルの(4, 0.5)で固定
- 銃の反動と左クリックは client/GunClient.java。二丁の腕は mixin/HumanoidModelMixin.java。当たった所には何も出さない。弾の跡と銃口の光は client/GunTracer.java が各自の画面で銃口から描く(一人称の銃口の位置は銃の形と表示位置を変えたら直す)。ライフルは右クリックで覗く
- 爆: 飛ばす8、血だまり15、起爆5。付けた血は30秒残る(8個まで)

## 影の数字
- 影の持ち分100。明るいほど上限が下がる。明るさ7以下が「暗い」
- 型ごとの数字は ShadowStyle.java

## 決まり事
- 能力は1人1つ(硬血の刃・銃 / 変血の温度・爆 / 外影の縛り型・分身型・喰い型 / 内影の潜り型・纏い型)。全部は使えない。新しい型は作ったら抽選に足す
- 系統の共通技: 硬血=起爆、外影=槍(N)、内影=しまう(C)
- 影の技は時間切れなし。Vでオン・オフ、強い光(ブロックの光12以上。日光は含まない)で解除。潜りは暗い所を出ると解除
- キーは最低限にする。切り替えの画面はクリエ専用
- ゲーム内の文字に白は使わない(血 0xFF6070、影 0xB490F0)
- 頼まれていない所は変えない
- 見た目は撮影して確認する

## 直す時のはまりどころ
- push_files: 2000文字未満のファイルは中身を直接書く。大きいファイルは sha256 指定、1回64KBまで、順番に送る
- 説明だけの変更はコミット名に [skip ci] を付ける
- Shoot は今、t=61 で飛ばして確認したい所だけ撮っている(5000: 変血、6000: 分身の向き、7000: 壁と纏い、8000: 回り込み、9000: 切り替え画面、10000: 生まれ持った能力、11000: 影の4つの型、13000: 銃・爆・喰い)。全部撮り直す時はその1行を消す
- 分身の回り込みは shadow/ShadowClone の plan(A*で道探し)と follow(道を進む)。まっすぐ行けるかは direct
- 纏いの黒い体は、スキンの絵の差し替え(client/ShadowSkin と mixin/AbstractClientPlayerMixin)
- GeckoLib の描画は生き物以外の向きを回さない(ShadowCloneRenderer で回している)
- 独自のエンティティは lerpTargetYRot も返さないと、回転が途中で止まる(ShadowCloneEntity)
- record の項目名に `wait` は使えない。通信の composite は6項目まで
- Shoot の `t` は画面を開いている間は進まない
- 分けて送ると版ごとのビルドが並んで走り、古い方が後から撮影結果や jar を上書きすることがある。途中の回のコミット名には [skip ci] を付け、最後の回だけビルドさせる

- 血の刀と髪の刀は blade_nf.py の write() で左右を返して、刃が下・切っ先が上に反る向きにしている。
