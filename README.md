<div align="center">

# Hay Day Wiki

### A bilingual desktop encyclopedia & toolkit for Hay Day
### Hay Day 中英双语桌面百科与实用工具

<p>
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Desktop-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Java Swing" src="https://img.shields.io/badge/UI-Java%20Swing-5382A1">
  <img alt="Language" src="https://img.shields.io/badge/Language-English%20%7C%20简体中文-2F855A">
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Windows%20%7C%20macOS%20%7C%20Linux-4A5568">
</p>

**Browse items, explore recipes and sources, and keep useful farm calculators close at hand.**  
**查阅物品、配方与来源，并在一个桌面应用中使用农场实用计算工具。**

</div>

---

## Screenshots
## 软件截图

<p align="center">
  <img src="image/intro1.png" alt="Main encyclopedia view / 百科主界面" width="32%">
  <img src="image/intro2.png" alt="Item detail view / 物品详情界面" width="32%">
  <img src="image/intro3.png" alt="Tools view / 实用工具界面" width="32%">
</p>

---

## Overview
## 项目简介

Hay Day Wiki is a lightweight desktop reference app built with Kotlin and Java Swing. Its catalogs are backed by local CSV files, so browsing and cross-referencing game items does not require an online service.

Hay Day Wiki 是一款使用 Kotlin 和 Java Swing 编写的轻量桌面百科。图鉴数据由本地 CSV 文件提供，查阅物品和关联信息无需连接在线服务。

The interface supports English and Simplified Chinese, light and dark themes, search, sorting, and clickable links between related entries.

界面支持英文与简体中文、浅色与深色主题、搜索和排序，并可在相关图鉴条目之间点击跳转。

Keyboard shortcuts: **1–9** open the corresponding sidebar catalog, **0** opens the tenth, and **Ctrl+0** opens the eleventh. Use **Ctrl+L** to switch language and **Ctrl+N** to switch light/dark theme. Number shortcuts pause while typing in text fields or while a dropdown menu is open.

键盘快捷键：按 **1–9** 打开侧栏中对应顺序的图鉴，按 **0** 打开第十项，按 **Ctrl+0** 打开第十一项。按 **Ctrl+L** 切换语言，按 **Ctrl+N** 切换浅色/深色主题。文本输入或下拉菜单展开时，数字快捷键不会触发。

## Catalogs
## 图鉴内容

| Catalog | 图鉴 |
| --- | --- |
| Goods, recipes, ingredients, and production sources | 商品、配方、原材料与生产来源 |
| Machines and their products | 生产机器及其商品 |
| Pets and voucher costs | 宠物与票券花费 |
| Farm animals and animal products | 农场动物与动物产品 |
| Animal shelters and pet shelters | 动物居所和宠物居所 |
| Fish, bait, and fishing spots | 鱼类、鱼饵与钓鱼点 |
| Trees, bushes, and crops | 果树、灌木与农作物 |
| Sanctuary animals and unlock order | 野生动物与解锁顺序 |
| Town buildings, reputation, and price | 小镇建筑、声望与价格 |
| Non-goods and their known uses | 其他物品及其关联用途 |

Item detail views connect related information where data is available—for example, recipes link to ingredients and products, pets link to their vouchers, and upgrade materials link to buildings.

在数据可用时，详情页会展示关联信息：例如配方可跳转至原料和成品，宠物可跳转至所需票券，升级建材可跳转至相关建筑。

## Tools
## 实用工具

| Tool | 功能 |
| --- | --- |
| Land calculator | 土地计算器 |
| Warehouse upgrade days | 仓库升级天数 |
| Building material uses | 建材用途一览 |
| Machine slot calculator | 机器槽位计算器 |
| Experience level | 经验等级查询 |
| Time calculator | 时间计算器 |

The building-material view groups upgradeable buildings on the left and their required materials on the right. Select a building to inspect its materials; select a material to open its encyclopedia entry.

建材用途页在左侧列出可升级建筑，在右侧展示所需建材。选择建筑可查看建材，点击建材可打开对应图鉴详情。

## Getting Started
## 开始使用

### Requirements
### 运行环境

- JDK 17 or newer.
- Kotlin command-line compiler (`kotlinc`) to build from source.

- JDK 17 或更高版本。
- 从源码构建需要 Kotlin 命令行编译器（`kotlinc`）。

### Run the packaged application
### 运行已打包程序

Open a terminal in the project root (`HayDayWiki/`) and run:

在项目根目录（`HayDayWiki/`）打开终端并运行：

```shell
java -jar HayDayWiki.jar
```

### Build from source
### 从源码构建

Run these commands from the same project root:

在同一项目根目录中运行以下命令：

```shell
kotlinc src/Main.kt -include-runtime -d HayDayWiki.jar
java -jar HayDayWiki.jar
```

On Windows PowerShell, the equivalent commands are:

Windows PowerShell 下可使用：

```powershell
kotlinc .\src\Main.kt -include-runtime -d .\HayDayWiki.jar
java -jar .\HayDayWiki.jar
```

**Important:** launch the application from the project root. The app resolves `data/` and `image/` relative to the current working directory.

**注意**请从项目根目录启动程序。应用会根据当前工作目录读取 `data/` 和 `image/`。

## Project Layout
## 项目结构

```text
HayDayWiki/
├── data/
│   ├── hayday_*.csv       # Catalogs, recipes, pets, buildings, and supplies
│   └── translations.json  # Simplified Chinese translations
├── image/
│   ├── animals/
│   ├── crops/
│   ├── goods/
│   ├── machine/
│   ├── non_goods/
│   ├── town/
│   └── intro1.png         # Optional README screenshots (intro1–intro3)
├── src/
│   └── Main.kt
├── HayDayWiki.jar
└── README.md
```

```text
HayDayWiki/
├── data/                  # 图鉴、配方、宠物、建筑与建材 CSV
│   └── translations.json  # 简体中文翻译
├── image/                 # 各分类图片资源
│   └── intro1.png         # README 截图预留位置（intro1–intro3）
├── src/
│   └── Main.kt            # Kotlin 主程序
├── HayDayWiki.jar
└── README.md
```

### Data files
### 数据文件

Catalog data is stored in `data/`. The building-material reference reads `hayday_building_supplies.csv`; use a `Building` column and numbered material columns such as `Material 1`, `Material 2`, and `Material 3`. The app also accepts a fourth material column for entries that need it.

图鉴数据保存在 `data/`。建材用途页读取 `hayday_building_supplies.csv`，建议使用 `Building`、`Material 1`、`Material 2`、`Material 3` 等列名；程序也支持需要时提供第四种建材。

Translations are maintained separately in `data/translations.json`, keeping interface text in the source code English-first.

翻译内容单独维护在 `data/translations.json` 中，主代码中的界面文案以英文为准。

## Technology
## 技术栈

- Kotlin
- Java Swing
- Local CSV and JSON files

- Kotlin
- Java Swing
- 本地 CSV 与 JSON 文件

---

<div align="center">

Unofficial community reference project. Hay Day and related game assets are the property of their respective owners.

非官方社区参考项目。Hay Day 及相关游戏素材归其各自权利人所有。

</div>
