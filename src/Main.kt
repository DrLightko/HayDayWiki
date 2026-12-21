import java.awt.*
import java.awt.event.*
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.imageio.ImageIO
import java.awt.image.BufferedImage
import javax.swing.*
import javax.swing.border.EmptyBorder
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.text.JTextComponent
import javax.swing.plaf.basic.BasicButtonUI
import javax.swing.plaf.basic.BasicCheckBoxUI
import javax.swing.plaf.basic.BasicComboBoxUI
import javax.swing.plaf.basic.BasicRadioButtonUI
import javax.swing.plaf.basic.BasicScrollBarUI
import javax.swing.plaf.basic.BasicSliderUI
import javax.swing.plaf.basic.BasicSpinnerUI
import javax.swing.plaf.basic.BasicTabbedPaneUI
import javax.swing.plaf.basic.BasicSplitPaneUI
import javax.swing.plaf.basic.BasicSplitPaneDivider
import kotlin.math.max

// Centralized palette: every screen and custom-painted component reads the active theme.
private object ThemePalette {
    @Volatile var dark = false

    val bg get() = if (dark) Color(18, 24, 34) else Color(236, 242, 248)
    val nav get() = if (dark) Color(23, 32, 45) else Color(227, 236, 246)
    val white get() = if (dark) Color(29, 39, 54) else Color.WHITE
    val ink get() = if (dark) Color(224, 232, 242) else Color(32, 45, 59)
    val muted get() = if (dark) Color(153, 169, 188) else Color(103, 119, 136)
    val line get() = if (dark) Color(52, 67, 86) else Color(186, 202, 219)
    val accent get() = if (dark) Color(105, 169, 231) else Color(0, 92, 180)
    val primaryButton get() = if (dark) Color(38, 110, 174) else accent
    val accentSoft get() = if (dark) Color(37, 61, 88) else Color(218, 234, 250)
    val hover get() = if (dark) Color(34, 49, 68) else Color(229, 240, 251)
    val input get() = if (dark) Color(25, 35, 49) else Color(242, 247, 251)
    val result get() = if (dark) Color(25, 36, 51) else Color(231, 239, 247)
    val tile get() = if (dark) Color(34, 47, 64) else Color(247, 250, 254)
    val imageFallback get() = if (dark) Color(39, 57, 78) else Color(230, 242, 254)
    val button get() = if (dark) Color(43, 58, 77) else Color(231, 239, 247)
    val controlBorder get() = if (dark) Color(66, 84, 106) else Color(163, 183, 204)
    val selection get() = if (dark) Color(48, 82, 119) else Color(205, 228, 250)
    val selectionText get() = if (dark) Color(245, 248, 252) else Color(25, 45, 65)

}

private val BG get() = ThemePalette.bg
private val NAV get() = ThemePalette.nav
private val WHITE get() = ThemePalette.white
private val INK get() = ThemePalette.ink
private val MUTED get() = ThemePalette.muted
private val LINE get() = ThemePalette.line
private val ACCENT get() = ThemePalette.accent
private val ACCENT_SOFT get() = ThemePalette.accentSoft

private class FluentNavButton(text: String) : JButton(text) {
    init {
        isContentAreaFilled = false
        isBorderPainted = false
        isFocusPainted = false
        isRolloverEnabled = true
        horizontalAlignment = SwingConstants.LEFT
    }

    override fun paintComponent(graphics: Graphics) {
        val g = graphics.create() as Graphics2D
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val active = getClientProperty("active") as? Boolean ?: false
        if (active || model.isRollover || model.isArmed) {
            g.color = if (active) ACCENT_SOFT else ThemePalette.hover
            g.fillRoundRect(0, 0, width, height, 14, 14)
        }
        g.dispose()
        super.paintComponent(graphics)
    }
}

private class ThemedSliderUI(slider: JSlider) : BasicSliderUI(slider) {
    override fun paintTrack(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = ThemePalette.line
        if (slider.orientation == JSlider.HORIZONTAL) {
            val y = trackRect.y + trackRect.height / 2
            g2.fillRoundRect(trackRect.x, y - 3, trackRect.width, 6, 6, 6)
            val filled = thumbRect.x + thumbRect.width / 2 - trackRect.x
            g2.color = ACCENT
            g2.fillRoundRect(trackRect.x, y - 3, filled.coerceIn(0, trackRect.width), 6, 6, 6)
        } else {
            val x = trackRect.x + trackRect.width / 2
            g2.fillRoundRect(x - 3, trackRect.y, 6, trackRect.height, 6, 6)
            val filled = thumbRect.y + thumbRect.height / 2 - trackRect.y
            g2.color = ACCENT
            g2.fillRoundRect(x - 3, filled.coerceIn(0, trackRect.height), 6, (trackRect.height - filled).coerceIn(0, trackRect.height), 6, 6)
        }
        g2.dispose()
    }

    override fun paintThumb(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = ACCENT
        g2.fillOval(thumbRect.x + 1, thumbRect.y + 1, thumbRect.width - 2, thumbRect.height - 2)
        g2.color = if (ThemePalette.dark) Color(220, 235, 250) else Color(255, 255, 255)
        g2.stroke = BasicStroke(2f)
        g2.drawOval(thumbRect.x + 2, thumbRect.y + 2, thumbRect.width - 4, thumbRect.height - 4)
        g2.dispose()
    }
}

private class TranslationRenderer(private val translate: (String) -> String) : DefaultListCellRenderer() {
    override fun getListCellRendererComponent(
        list: JList<*>?,
        value: Any?,
        index: Int,
        isSelected: Boolean,
        cellHasFocus: Boolean
    ): Component {
        val component = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus) as JLabel
        component.text = translate(value?.toString().orEmpty())
        component.background = if (isSelected) ThemePalette.selection else ThemePalette.input
        component.foreground = if (isSelected) ThemePalette.selectionText else ThemePalette.ink
        return component
    }
}

private class FluentTile(layout: LayoutManager) : JPanel(layout) {
    init {
        isOpaque = false
    }

    override fun paintComponent(graphics: Graphics) {
        val g = graphics.create() as Graphics2D
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = background
        g.fillRoundRect(0, 0, width - 1, height - 1, 16, 16)
        g.dispose()
    }
}

// FlowLayout with a preferred width based on the viewport, so cards wrap instead of
// forcing the scroll pane to treat the entire collection as one very wide row.
private class WrapLayout(align: Int = FlowLayout.LEFT, hgap: Int = 12, vgap: Int = 12) : FlowLayout(align, hgap, vgap) {
    override fun preferredLayoutSize(target: Container): Dimension = layoutSize(target, true)
    override fun minimumLayoutSize(target: Container): Dimension = layoutSize(target, false)
    
    private fun layoutSize(target: Container, preferred: Boolean): Dimension {
        synchronized(target.treeLock) {
            val insets = target.insets
            var width = target.width
            if (width <= 0) {
                val parent = target.parent
                width = parent?.width ?: 0
                if (width <= 0) width = 900
            }
            width -= insets.left + insets.right + hgap * 2
            val maxWidth = width.coerceAtLeast(1)
            val components = target.components.filter { it.isVisible }
            var rowWidth = 0
            var rowHeight = 0
            var totalHeight = 0
            var rowCount = 0
            var usedWidth = 0
            
            for (c in components) {
                val d = if (preferred) c.preferredSize else c.minimumSize
                if (rowWidth > 0 && rowWidth + hgap + d.width > maxWidth) {
                    usedWidth = maxOf(usedWidth, rowWidth)
                    totalHeight += rowHeight + vgap
                    rowCount++
                    rowWidth = 0
                    rowHeight = 0
                }
                if (rowWidth > 0) rowWidth += hgap
                rowWidth += d.width
                rowHeight = maxOf(rowHeight, d.height)
            }
            if (rowWidth > 0) {
                usedWidth = maxOf(usedWidth, rowWidth)
                totalHeight += rowHeight
                rowCount++
            }
            val contentWidth = if (rowCount <= 1) usedWidth else maxWidth
            return Dimension(contentWidth + insets.left + insets.right + hgap * 2, totalHeight + insets.top + insets.bottom + vgap * 2)
        }
    }
}

private class AsyncIconView(private val logicalSize: Int, private val fallback: String) : JComponent() {
    @Volatile
    private var loaded: Image? = null

    init {
        preferredSize = Dimension(logicalSize, logicalSize)
        minimumSize = preferredSize
        maximumSize = preferredSize
        isOpaque = false
        toolTipText = fallback
    }

    fun setLoaded(image: Image?) {
        loaded = image
        repaint()
    }

    override fun paintComponent(graphics: Graphics) {
        val g = graphics.create() as Graphics2D
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        val image = loaded
        if (image != null) {
            val side = minOf(width, height)
            g.drawImage(image, (width - side) / 2, (height - side) / 2, side, side, null)
        } else {
            g.color = ThemePalette.imageFallback
            g.fillRoundRect(1, 1, width - 2, height - 2, 12, 12)
            g.color = ACCENT
            g.font = Font("Dialog", Font.BOLD, max(20, logicalSize / 2))
            val fm = g.fontMetrics
            val text = fallback
            g.drawString(text, (width - fm.stringWidth(text)) / 2, (height + fm.ascent - fm.descent) / 2)
        }
        g.dispose()
    }
}

private class AsyncPhotoView(private val logicalWidth: Int, private val logicalHeight: Int) : JComponent() {
    @Volatile
    private var loaded: Image? = null

    init {
        preferredSize = Dimension(logicalWidth, logicalHeight)
        minimumSize = Dimension(280, 220)
        maximumSize = Dimension(Int.MAX_VALUE, logicalHeight)
        isOpaque = true
        background = WHITE
    }

    fun setLoaded(image: Image?) {
        loaded = image
        repaint()
    }

    override fun paintComponent(graphics: Graphics) {
        val g = graphics.create() as Graphics2D
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        val image = loaded
        if (image != null) {
            g.drawImage(image, 0, 0, width, height, null)
        } else {
            g.color = ThemePalette.imageFallback
            g.fillRoundRect(0, 0, width, height, 14, 14)
            g.color = ACCENT
            g.font = Font("Dialog", Font.BOLD, 28)
            val t = "🎣"
            val fm = g.fontMetrics
            g.drawString(t, (width - fm.stringWidth(t)) / 2, (height + fm.ascent - fm.descent) / 2)
        }
        g.dispose()
    }
}

data class Row(val values: Map<String, String>) {
    operator fun get(k: String) = values[k] ?: ""
}

data class SupplyMaterial(val name: String, val quantity: String)
data class BuildingSupply(val name: String, val materials: List<SupplyMaterial>)
data class ShelterRecord(
    val name: String,
    val animalNames: List<String>,
    val petNames: List<String>,
    val prices: List<String>,
    val unlockLevel: Int
) {
    val types: List<String>
        get() = buildList {
            if (animalNames.isNotEmpty()) add("Animal Shelter")
            if (petNames.isNotEmpty()) add("Pet Shelter")
        }
}

private object Patterns {
    val camelCaseBoundary = Regex("([a-z0-9])([A-Z])")
    val keySeparators = Regex("[^a-z0-9]+")
    val machineVariant = Regex("\\s*\\(\\d+\\)$")
    val needs = Regex("([^()]+)\\(([^)]+)\\)")
    val imageExtension = Regex("\\.(png|jpg|jpeg|gif|bmp|webp)$")
    val trailingNumber = Regex("[0-9]+$")
    val locationDelimiters = Regex("\\s*[,;|]\\s*")
    val fishingSpot = Regex("Spot\\s*#?([0-9]+)", RegexOption.IGNORE_CASE)
    val duration = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(days?|d|hours?|hrs?|h|minutes?|mins?|min|m|seconds?|secs?|sec|s)\\b", RegexOption.IGNORE_CASE)
    val masteryDuration = Regex("^Achieved after\\s+(.+?)\\.$", RegexOption.IGNORE_CASE)
    val area = Regex("([0-9.]+)\\s*[x×]\\s*([0-9.]+)", RegexOption.IGNORE_CASE)
    val number = Regex("[0-9]+(?:\\.[0-9]+)?")
    val itemAmount = Regex("^\\s*(?:(\\d+)\\s+)?(.+?)\\s*$")
    val htmlBreaks = Regex("[&<>]")
}

object Data {
    private fun dataFile(name: String): File = File("data/$name")

    fun csv(name: String): List<Row> {
        val f = dataFile(name)
        val raw = if (f.exists()) {
            runCatching { f.readText().removePrefix("\uFEFF") }.getOrNull()
        } else {
            javaClass.getResourceAsStream("/data/$name")?.bufferedReader()?.use { it.readText() }
        }
        val lines = raw?.lines() ?: return emptyList()
        fun split(s: String): List<String> {
            val a = mutableListOf<String>()
            val b = StringBuilder()
            var q = false
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '"') {
                    if (q && i + 1 < s.length && s[i + 1] == '"') {
                        b.append('"')
                        i++
                    } else {
                        q = !q
                    }
                } else if (c == ',' && !q) {
                    a.add(b.toString().trim())
                    b.setLength(0)
                } else {
                    b.append(c)
                }
                i++
            }
            a.add(b.toString().trim())
            return a
        }
        
        val h = split(lines[0]).map { it.trim().lowercase() }
        return lines.drop(1).filter { it.isNotBlank() }.map { line ->
            val v = split(line)
            Row(h.mapIndexed { i, k -> k to (v.getOrNull(i) ?: "") }.toMap())
        }
    }

    private fun readResource(name: String): String? {
        val candidates = listOf(File("data/$name"), File("src/main/resources/data/$name"))
        candidates.firstOrNull { it.isFile }?.let { return runCatching { it.readText() }.getOrNull() }
        return javaClass.getResourceAsStream("/data/$name")?.bufferedReader()?.use { it.readText() }
    }

    val zh: Map<String, String> by lazy {
        val source = readResource("translations.json") ?: return@lazy emptyMap()
        val block = Regex("\\\"zh\\\"\\s*:\\s*\\{(.*?)(?:\\n\\s*})", RegexOption.DOT_MATCHES_ALL)
            .find(source)?.groupValues?.get(1) ?: return@lazy emptyMap()
        Regex("\\\"((?:\\\\.|[^\\\"])*)\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"])*)\\\"")
            .findAll(block).associate { match ->
                val key = key(match.groupValues[1])
                val value = match.groupValues[2].replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\")
                key to value
            }
    }

    val goods = csv("hayday_goods.csv")
    val crops = csv("hayday_crop.csv")
    val machines = csv("hayday_machines.csv")
    val animals = csv("hayday_animal.csv")
    val pets = csv("hayday_pets.csv")
    val fishes = csv("hayday_fish.csv")
    val sanctuary = csv("hayday_sanctuary_animals.csv")
    val buildings = csv("hayday_service_buildings.csv")
    val mastery = csv("hayday_masteries.csv")
    val others = csv("hayday_others.csv")
    val buildingSupplies: List<BuildingSupply> by lazy {
        csv("hayday_building_supplies.csv").mapNotNull { row ->
            val building = listOf("building", "building name", "name", "machine", "machine name", "structure").firstNotNullOfOrNull {
                row[it].takeIf(String::isNotBlank)
            } ?: return@mapNotNull null

            val materials = (1..4).mapNotNull { index ->
                val valueKeys = listOf(
                    "material $index", "material$index", "upgrade material $index", "upgrade material$index",
                    "supply $index", "supply$index", "item $index", "item$index"
                )
                var raw = valueKeys.firstNotNullOfOrNull { row[it].takeIf(String::isNotBlank) }.orEmpty()
                var quantity = listOf(
                    "material $index quantity", "material$index quantity", "quantity $index", "quantity$index",
                    "material $index amount", "material$index amount", "amount $index", "amount$index",
                    "qty $index", "qty$index", "count $index", "count$index"
                ).firstNotNullOfOrNull { row[it].takeIf(String::isNotBlank) }.orEmpty()

                if (raw.isBlank()) return@mapNotNull null
                val suffix = Regex("^(.*?)\\s*(?:\\(\\s*(\\d+)\\s*\\)|[x×]\\s*(\\d+))$", RegexOption.IGNORE_CASE)
                    .matchEntire(raw)
                val prefix = Regex("^(\\d+)\\s*[x×]?\\s+(.+)$", RegexOption.IGNORE_CASE).matchEntire(raw)
                if (suffix != null) {
                    raw = suffix.groupValues[1].trim()
                    if (quantity.isBlank()) quantity = suffix.groupValues.drop(2).firstOrNull(String::isNotBlank).orEmpty()
                } else if (prefix != null) {
                    if (quantity.isBlank()) quantity = prefix.groupValues[1]
                    raw = prefix.groupValues[2].trim()
                }
                SupplyMaterial(raw, quantity)
            }
            BuildingSupply(building, materials)
        }.filter { it.materials.isNotEmpty() }
            .distinctBy { key(it.name) }
            .sortedBy { if (key(it.name) == "field") 1 else 0 }
    }

    fun key(s: String): String {
        val camel = s.trim().replace(Patterns.camelCaseBoundary, "$1 $2")
        return camel.lowercase().replace(Patterns.keySeparators, "_").trim('_')
    }

    val shelters: List<ShelterRecord> by lazy {
        val grouped = linkedMapOf<String, MutableList<Pair<String, Row>>>()
        animals.forEach { row ->
            row["shelter"].takeIf { it.isNotBlank() && !it.equals("N/A", true) }?.let { shelter ->
                grouped.getOrPut(key(shelter)) { mutableListOf() }.add("Animals" to row)
            }
        }
        pets.forEach { row ->
            row["shelter"].takeIf { it.isNotBlank() && !it.equals("N/A", true) }?.let { shelter ->
                grouped.getOrPut(key(shelter)) { mutableListOf() }.add("Pets" to row)
            }
        }
        grouped.values.map { entries ->
            ShelterRecord(
                name = entries.first().second["shelter"].trim(),
                animalNames = entries.filter { it.first == "Animals" }.map { it.second["animal name"] }.distinct(),
                petNames = entries.filter { it.first == "Pets" }.map { it.second["name"] }.distinct(),
                prices = entries.mapNotNull { (_, row) -> row["shelter price"].takeIf(String::isNotBlank) }.distinct(),
                unlockLevel = entries.mapNotNull { (_, row) ->
                    Regex("[0-9]+").find(row["level"])?.value?.toIntOrNull()
                }.minOrNull() ?: Int.MAX_VALUE
            )
        }
    }

    // Cache translations to avoid repeated normalization during rendering.
    private val trCache = ConcurrentHashMap<String, String>()
    fun tr(s: String, cn: Boolean): String = if (!cn || s.isBlank()) s else trCache.computeIfAbsent(s) {
        val k = key(it)
        zh[k] ?: zh[k.replace("_", "")] ?: it
    }

    fun parseNeeds(s: String): List<Pair<String, String>> =
        Patterns.needs.findAll(s).map { it.groupValues[1].trim() to it.groupValues[2].trim() }.toList()

    private data class GoodsIndexes(
        val ingredients: Map<String, List<Pair<String, String>>>,
        val outputs: Map<String, List<String>>
    )

    private val goodsIndexes: GoodsIndexes by lazy {
        val ingredients = linkedMapOf<String, List<Pair<String, String>>>()
        val outputs = linkedMapOf<String, MutableList<String>>()
        goods.forEach { g ->
            val parsedNeeds = parseNeeds(g["needs"])
            ingredients[key(g["name"])] = parsedNeeds
            parsedNeeds.forEach { (ingredient, _) ->
                outputs.getOrPut(key(ingredient)) { mutableListOf() }.add(g["name"])
            }
        }
        GoodsIndexes(ingredients, outputs.mapValues { it.value.distinct() })
    }

    fun ingredients(n: String): List<Pair<String, String>> = goodsIndexes.ingredients[key(n)].orEmpty()

    fun outputs(n: String): List<String> =
        goodsIndexes.outputs[key(n)].orEmpty().filter { key(it) != key(n) }

    fun machineBase(s: String) = s.replace(Patterns.machineVariant, "").trim()

    // Prebuilt indexes avoid repeated full-table scans.
    val cropByName: Map<String, Row> by lazy { crops.associateBy { key(it["name"]) } }
    val animalGoodNames: Set<String> by lazy { animals.map { key(it["product name"]) }.filter { it.isNotBlank() }.toSet() }
    private val animalsByProduct: Map<String, List<Row>> by lazy {
        animals.filter { it["product name"].isNotBlank() }.groupBy { key(it["product name"]) }
    }

    fun animalsForProduct(product: String): List<String> =
        animalsByProduct[key(product)].orEmpty().map { it["animal name"] }.distinct()
}

object Images {
    private val extensions = setOf("png", "jpg", "jpeg", "gif", "bmp", "webp")
    private val categories = listOf("animals", "crops", "fish", "goods", "machine", "non_goods", "pets", "shelter", "sanctuary", "town")
    private val roots = categories.map { File("image/$it") }

    private fun norm(s: String) = s.lowercase().replace(Patterns.imageExtension, "").replace(Patterns.keySeparators, "")

    @Volatile
    private var indexed = false
    private val fileIndex = linkedMapOf<String, MutableList<File>>()

    private val executor = Executors.newFixedThreadPool(5) { r -> Thread(r, "HayDay-ImageLoader").apply { isDaemon = true } }

    private val iconCache = object : LinkedHashMap<String, ImageIcon>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageIcon>?) = size > 480
    }
    private val photoCache = object : LinkedHashMap<String, ImageIcon>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageIcon>?) = size > 8
    }

    private val pending = ConcurrentHashMap<String, CompletableFuture<ImageIcon?>>()

    private val resolvedFiles = ConcurrentHashMap<String, File>()
    private val missingFiles = ConcurrentHashMap.newKeySet<String>()

    private fun resolve(name: String, kind: String): File? {
        val k = norm(name) + "|" + kind.lowercase()
        resolvedFiles[k]?.let { return it }
        if (missingFiles.contains(k)) return null
        val file = find(name, kind)
        if (file != null) resolvedFiles[k] = file else missingFiles.add(k)
        return file
    }

    private fun ensureIndex() {
        if (indexed) return
        synchronized(this) {
            if (indexed) return
            roots.distinctBy { it.absolutePath }.filter { it.exists() }.forEach { root ->
                val indexedFiles = runCatching {
                    root.walkTopDown().filter { it.isFile && it.extension.lowercase() in extensions }.forEach { f ->
                        fileIndex.getOrPut(norm(f.nameWithoutExtension)) { mutableListOf() }.add(f)
                    }
                }
                if (indexedFiles.isFailure) System.err.println(indexedFiles.exceptionOrNull()?.message)
            }
            indexed = true
        }
    }

    private fun find(name: String, kind: String): File? {
        val k = kind.lowercase().replace(' ', '_')
        val target = norm(name)
        val directRoots = roots.filter { it.name.equals(k, true) } + roots.filter { it.name.equals(kind, true) }
        val snake = name.trim().lowercase().replace(Patterns.keySeparators, "_").trim('_')
        
        for (root in directRoots.distinctBy { it.absolutePath }) {
            val stems = listOf(snake, name.trim().lowercase().replace(" ", ""), target).distinct()
            for (stem in stems) {
                for (ext in extensions) {
                    val f = File(root, "$stem.$ext")
                    if (f.isFile) return f
                }
            }
        }
        ensureIndex()
        val candidates = fileIndex[target].orEmpty()
        candidates.firstOrNull { it.parentFile.name.equals(k, true) }?.let { return it }

        val aliases = listOf(target, "item$target", "product$target", "${target}icon", "${target}img")
        for (a in aliases) {
            fileIndex[a].orEmpty().firstOrNull { it.parentFile.name.equals(k, true) }?.let { return it }
        }
        return fileIndex.entries.firstOrNull { (key, values) ->
            key.removePrefix("item").removePrefix("product").removeSuffix("icon").removeSuffix("img").replace(Patterns.trailingNumber, "") == target && values.any { it.parentFile.name.equals(k, true) }
        }?.value?.firstOrNull { it.parentFile.name.equals(k, true) }
    }

    private fun loadIcon(file: File, size: Int): ImageIcon? {
        val key = file.absolutePath + "|icon"
        synchronized(iconCache) { iconCache[key]?.let { return it } }
        val icon = runCatching {
            ImageIO.createImageInputStream(file).use { input ->
                val readers = ImageIO.getImageReaders(input)
                if (!readers.hasNext()) return@runCatching null
                val reader = readers.next()
                try {
                    reader.input = input
                    val w = reader.getWidth(0)
                    val h = reader.getHeight(0)
                    val canonical = 256
                    val sample = maxOf(1, maxOf(w, h) / (canonical * 2))
                    val param = reader.defaultReadParam
                    param.setSourceSubsampling(sample, sample, 0, 0)
                    val image = reader.read(0, param) ?: return@runCatching null
                    val scale = minOf(canonical.toDouble() / image.width, canonical.toDouble() / image.height)
                    val nw = maxOf(1, (image.width * scale).toInt())
                    val nh = maxOf(1, (image.height * scale).toInt())
                    val out = java.awt.image.BufferedImage(canonical, canonical, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                    val g = out.createGraphics()
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                    g.drawImage(image, (size - nw) / 2, (size - nh) / 2, nw, nh, null)
                    g.dispose()
                    ImageIcon(out)
                } finally {
                    reader.dispose()
                }
            }
        }.getOrNull()
        if (icon != null) synchronized(iconCache) { iconCache[key] = icon }
        return icon
    }

    private fun loadPhoto(file: File, width: Int, height: Int): ImageIcon? {
        val key = file.absolutePath + "|photo|$width|$height"
        synchronized(photoCache) { photoCache[key]?.let { return it } }
        val icon = runCatching {
            ImageIO.createImageInputStream(file).use { input ->
                val readers = ImageIO.getImageReaders(input)
                if (!readers.hasNext()) return@runCatching null
                val reader = readers.next()
                try {
                    reader.input = input
                    val w = reader.getWidth(0)
                    val h = reader.getHeight(0)
                    val sample = maxOf(1, maxOf(w / (width * 2), h / (height * 2)))
                    val param = reader.defaultReadParam
                    param.setSourceSubsampling(sample, sample, 0, 0)
                    val image = reader.read(0, param) ?: return@runCatching null
                    val scale = minOf(width.toDouble() / image.width, height.toDouble() / image.height)
                    val nw = maxOf(1, (image.width * scale).toInt())
                    val nh = maxOf(1, (image.height * scale).toInt())
                    val out = java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                    val g = out.createGraphics()
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                    g.drawImage(image, (width - nw) / 2, (height - nh) / 2, nw, nh, null)
                    g.dispose()
                    ImageIcon(out)
                } finally {
                    reader.dispose()
                }
            }
        }.getOrNull()
        if (icon != null) synchronized(photoCache) { photoCache[key] = icon }
        return icon
    }

    fun photo(name: String, kind: String, width: Int, height: Int): JComponent {
        val view = AsyncPhotoView(width, height)
        val resolvedKey = norm(name) + "|" + kind.lowercase()
        resolvedFiles[resolvedKey]?.let { file ->
            val cacheKey = file.absolutePath + "|photo|${width * 2}|${height * 2}"
            synchronized(photoCache) { photoCache[cacheKey]?.let { view.setLoaded(it.image); return view } }
        }
        val taskKey = norm(name) + "|" + kind.lowercase() + "|photo|$width|$height"
        val future = pending.computeIfAbsent(taskKey) {
            CompletableFuture.supplyAsync({
                val file = resolve(name, kind)
                if (file != null) loadPhoto(file, width * 2, height * 2) else null
            }, executor)
        }
        future.whenComplete { ic, _ ->
            pending.remove(taskKey, future)
            SwingUtilities.invokeLater { view.setLoaded(ic?.image) }
        }
        return view
    }

    fun icon(name: String, kind: String, size: Int): JComponent {
        val fallback = if (kind == "machine") "⚙" else if (kind == "fish") "🎣" else "✿"
        val view = AsyncIconView(size, fallback)
        val resolvedKey = norm(name) + "|" + kind.lowercase()
        resolvedFiles[resolvedKey]?.let { file ->
            synchronized(iconCache) { iconCache[file.absolutePath + "|icon"]?.let { view.setLoaded(it.image); return view } }
        }
        val taskKey = norm(name) + "|" + kind.lowercase() + "|icon|256"
        val future = pending.computeIfAbsent(taskKey) {
            CompletableFuture.supplyAsync({
                val file = resolve(name, kind)
                if (file != null) loadIcon(file, 256) else null
            }, executor)
        }
        future.whenComplete { ic, _ ->
            pending.remove(taskKey, future)
            SwingUtilities.invokeLater { view.setLoaded(ic?.image) }
        }
        return view
    }
}

private fun createAppIcon(): Image {
    // Optional user-provided override: image/app_icon.png, app_icon.png, or bundled /app_icon.png.
    val candidates = listOf(File("image/app_icon.png"), File("image/icon.png"), File("app_icon.png"))
    for (file in candidates) {
        if (file.isFile) runCatching { ImageIO.read(file) }.getOrNull()?.let { return it }
    }
    runCatching { App::class.java.getResourceAsStream("/app_icon.png")?.use { ImageIO.read(it) } }
        .getOrNull()?.let { return it }

    // Built-in fallback icon so the application never shows Swing's Java coffee-cup icon.
    val image = BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB)
    val g = image.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.color = Color(20, 42, 66)
    g.fillRoundRect(3, 3, 122, 122, 30, 30)
    g.color = Color(52, 112, 153)
    g.fillRoundRect(10, 10, 108, 108, 24, 24)
    g.color = Color(231, 244, 250)
    g.fillOval(25, 27, 78, 72)
    g.color = Color(68, 139, 94)
    val leaf = Polygon(intArrayOf(63, 48, 78, 87), intArrayOf(75, 35, 38, 67), 4)
    g.fillPolygon(leaf)
    g.color = Color(239, 190, 85)
    g.fillOval(48, 68, 32, 32)
    g.color = Color(255, 255, 255)
    g.font = Font("Dialog", Font.BOLD, 20)
    g.drawString("HD", 48, 119)
    g.dispose()
    return image
}

class App : JFrame("Hay Day Wiki") {
    private var chinese = false
    private var darkMode = false
    private val themeButton: JButton
    private val languageButton: JButton
    private var updatingFilters = false
    private var current = "Goods"
    private val search = JTextField()
    private val category = JComboBox<String>()
    private val locationFilter = JComboBox<String>()
    private val body = JPanel(BorderLayout())
    private val status = JLabel()
    private val brandSub = JLabel()
    private val navButtons = linkedMapOf<String, FluentNavButton>()
    private var sortKey = "level"
    private var sortDescending = false
    private var selectedToolTab = 0
    private var selectedSupplyBuilding = ""
    // Sidebar order is the declaration order of this map.
    private val navIcons = linkedMapOf(
        "Goods" to "🍩",
        "Machines" to "🏠",
        "Animals" to "🐄",
        "Pets" to "🐱",
        "Shelters" to "🏡",
        "Fishes" to "🐟",
        "Trees & Bushes" to "🌳",
        "Sanctuary" to "🐬",
        "Town" to "🏠",
        "Non-goods" to "💎",
        "Tools" to "💼"
    )
    private val nav = navIcons.keys.toList()
    private var sortFields: List<Pair<String, String>> = emptyList()
    private val sortBar = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
    private val main = JPanel(BorderLayout())
    private val searchDebounce = Timer(180) { render() }

    init {
        ThemePalette.dark = darkMode
        iconImage = createAppIcon()
        defaultCloseOperation = EXIT_ON_CLOSE
        minimumSize = Dimension(1080, 720)
        size = Dimension(1500, 960)
        contentPane.background = BG
        
        val root = JPanel(BorderLayout())
        root.background = BG
        contentPane.add(root)
        installKeyboardControls()

        // Sidebar
        val side = JPanel(BorderLayout())
        side.preferredSize = Dimension(246, 0)
        side.minimumSize = Dimension(230, 0)
        side.background = NAV
        side.border = EmptyBorder(10, 8, 10, 8)
        
        val brand = JPanel()
        brand.background = NAV
        brand.layout = BoxLayout(brand, BoxLayout.Y_AXIS)
        brand.border = EmptyBorder(4, 8, 12, 4)
        val logo = JLabel("HAY DAY")
        logo.font = Font("Dialog", Font.BOLD, 32)
        logo.foreground = Color(35, 111, 75)
        logo.alignmentX = Component.LEFT_ALIGNMENT
        brandSub.font = Font("Dialog", Font.BOLD, 15)
        brandSub.foreground = MUTED
        brandSub.alignmentX = Component.LEFT_ALIGNMENT
        brand.add(logo)
        brand.add(Box.createVerticalStrut(2))
        brand.add(brandSub)
        side.add(brand, BorderLayout.NORTH)

        val navPanel = JPanel()
        navPanel.background = NAV
        navPanel.layout = GridLayout(nav.size, 1, 0, 2)
        navPanel.border = EmptyBorder(4, 0, 4, 0)
        nav.forEach { n ->
            val b = FluentNavButton("${navIcons.getValue(n)}    ${label(n)}")
            b.font = Font("Dialog", Font.BOLD, 19)
            b.foreground = INK
            b.margin = Insets(0, 8, 0, 8)
            b.border = EmptyBorder(0, 16, 0, 8)
            b.preferredSize = Dimension(214, 47)
            b.minimumSize = Dimension(214, 44)
            b.maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
            b.alignmentX = Component.LEFT_ALIGNMENT
            b.addActionListener {
                current = n
                sortKey = sortFieldsForPage().firstOrNull()?.first ?: "name"
                sortDescending = false
                render()
            }
            navButtons[n] = b
            navPanel.add(b)
        }
        side.add(navPanel, BorderLayout.CENTER)
        
        val footerButtons = JPanel(GridLayout(1, 2, 6, 0))
        footerButtons.background = NAV
        footerButtons.border = EmptyBorder(6, 2, 2, 2)

        languageButton = JButton("🌐  ${Data.tr("Lang", chinese)}").apply {
            horizontalAlignment = SwingConstants.CENTER
            isFocusPainted = false
            putClientProperty("theme.footer", true)
            addActionListener { toggleLanguage() }
        }

        themeButton = JButton()
        themeButton.horizontalAlignment = SwingConstants.CENTER
        themeButton.isFocusPainted = false
        themeButton.putClientProperty("theme.footer", true)
        themeButton.addActionListener { toggleTheme() }
        updateThemeButton()
        footerButtons.add(languageButton)
        footerButtons.add(themeButton)
        side.add(footerButtons, BorderLayout.SOUTH)
        root.add(side, BorderLayout.WEST)

        // Main Content
        main.background = BG
        val top = JPanel()
        top.background = WHITE
        top.layout = BoxLayout(top, BoxLayout.Y_AXIS)
        top.border = EmptyBorder(12, 16, 8, 16)
        
        val searchRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0))
        searchRow.background = WHITE
        searchRow.alignmentX = Component.LEFT_ALIGNMENT
        search.font = Font("Dialog", Font.PLAIN, 17)
        search.preferredSize = Dimension(360, 40)
        search.minimumSize = Dimension(200, 40)
        search.putClientProperty("JTextField.placeholderText", Data.tr("Search name, source, ingredients", chinese))
        search.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(7, 10, 7, 10))
        searchRow.add(search)

        category.font = Font("Dialog", Font.PLAIN, 16)
        category.preferredSize = Dimension(165, 40)
        category.renderer = TranslationRenderer { raw ->
            if (raw.startsWith("Spot ", true)) Data.tr("Fishing spot {0}", chinese).replace("{0}", raw.substringAfter(" ").trim())
            else Data.tr(raw, chinese)
        }
        searchRow.add(category)
        locationFilter.font = Font("Dialog", Font.PLAIN, 16)
        locationFilter.preferredSize = Dimension(165, 40)
        locationFilter.renderer = TranslationRenderer { Data.tr(it, chinese) }
        searchRow.add(locationFilter)
        top.add(searchRow)
        top.add(Box.createVerticalStrut(6))
        sortBar.background = WHITE
        sortBar.alignmentX = Component.LEFT_ALIGNMENT
        top.add(sortBar)
        main.add(top, BorderLayout.NORTH)
        
        body.background = BG
        body.border = EmptyBorder(6, 10, 8, 10)
        main.add(body, BorderLayout.CENTER)
        
        status.foreground = MUTED
        status.border = EmptyBorder(4, 18, 7, 18)
        main.add(status, BorderLayout.SOUTH)
        root.add(main, BorderLayout.CENTER)

        searchDebounce.isRepeats = false
        search.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent) { searchDebounce.restart() }
            override fun removeUpdate(e: DocumentEvent) { searchDebounce.restart() }
            override fun changedUpdate(e: DocumentEvent) { searchDebounce.restart() }
        })
        category.addActionListener { if (!updatingFilters) render() }
        locationFilter.addActionListener { if (!updatingFilters) render() }
        applyTheme()
    }

    private fun updateThemeButton() {
        themeButton.text = if (darkMode) "☀  ${Data.tr("Day", chinese)}" else "☾  ${Data.tr("Night", chinese)}"
        themeButton.toolTipText = Data.tr("Switch theme", chinese)
    }

    private fun toggleLanguage() {
        chinese = !chinese
        languageButton.text = "🌐  ${Data.tr("Lang", chinese)}"
        updateThemeButton()
        render()
        applyThemeToWindow(this)
    }

    private fun toggleTheme() {
        darkMode = !darkMode
        applyTheme()
    }

    private fun navigateTo(index: Int) {
        val destination = nav.getOrNull(index) ?: return
        current = destination
        sortKey = sortFieldsForPage().firstOrNull()?.first ?: "name"
        sortDescending = false
        render()
    }

    private fun installKeyboardControls() {
        val inputMap = rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
        val actions = rootPane.actionMap
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_DOWN, 0), "catalog.pageDown")
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP, 0), "catalog.pageUp")
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_F, KeyEvent.CTRL_DOWN_MASK), "catalog.focusSearch")
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_L, KeyEvent.CTRL_DOWN_MASK), "catalog.toggleLanguage")
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_N, KeyEvent.CTRL_DOWN_MASK), "catalog.toggleTheme")
        actions.put("catalog.pageDown", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = scrollCurrentView(1)
        })
        actions.put("catalog.pageUp", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = scrollCurrentView(-1)
        })
        actions.put("catalog.focusSearch", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) {
                if (search.isVisible) search.requestFocusInWindow()
            }
        })
        actions.put("catalog.toggleLanguage", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = toggleLanguage()
        })
        actions.put("catalog.toggleTheme", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = toggleTheme()
        })

        val dispatcher = KeyEventDispatcher { event ->
            if (event.id != KeyEvent.KEY_PRESSED) return@KeyEventDispatcher false
            val focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: return@KeyEventDispatcher false
            if (SwingUtilities.getWindowAncestor(focus) !== this) return@KeyEventDispatcher false
            if (focus is JTextComponent || focus is JSpinner) return@KeyEventDispatcher false
            if (focus is JComboBox<*> && focus.isPopupVisible) return@KeyEventDispatcher false

            val digit = when (event.keyCode) {
                KeyEvent.VK_1, KeyEvent.VK_NUMPAD1 -> 0
                KeyEvent.VK_2, KeyEvent.VK_NUMPAD2 -> 1
                KeyEvent.VK_3, KeyEvent.VK_NUMPAD3 -> 2
                KeyEvent.VK_4, KeyEvent.VK_NUMPAD4 -> 3
                KeyEvent.VK_5, KeyEvent.VK_NUMPAD5 -> 4
                KeyEvent.VK_6, KeyEvent.VK_NUMPAD6 -> 5
                KeyEvent.VK_7, KeyEvent.VK_NUMPAD7 -> 6
                KeyEvent.VK_8, KeyEvent.VK_NUMPAD8 -> 7
                KeyEvent.VK_9, KeyEvent.VK_NUMPAD9 -> 8
                KeyEvent.VK_0, KeyEvent.VK_NUMPAD0 -> if (event.isControlDown) 10 else 9
                else -> return@KeyEventDispatcher false
            }
            navigateTo(digit)
            true
        }
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(dispatcher)
        addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent) {
                KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(dispatcher)
            }
        })
    }

    private fun scrollCurrentView(direction: Int) {
        fun findScrollPane(component: Component): JScrollPane? {
            if (component is JScrollPane) return component
            if (component is Container) {
                component.components.forEach { child ->
                    findScrollPane(child)?.let { return it }
                }
            }
            return null
        }

        val focused = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
        var ancestor = focused
        while (ancestor != null && ancestor !is JScrollPane) ancestor = ancestor.parent
        val scroll = if (ancestor is JScrollPane) ancestor else findScrollPane(body) ?: return
        scrollView(scroll, direction)
    }

    private fun bindPageNavigation(scroll: JScrollPane) {
        val inputMap = scroll.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_DOWN, 0), "catalog.pageDown")
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP, 0), "catalog.pageUp")
        scroll.actionMap.put("catalog.pageDown", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = scrollView(scroll, 1)
        })
        scroll.actionMap.put("catalog.pageUp", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = scrollView(scroll, -1)
        })
    }

    private fun scrollView(scroll: JScrollPane, direction: Int) {
        val viewport = scroll.viewport
        val view = viewport.view ?: return
        val extent = viewport.extentSize
        val maximumY = (view.height - extent.height).coerceAtLeast(0)
        val nextY = (viewport.viewPosition.y + direction * (extent.height * 0.85).toInt())
            .coerceIn(0, maximumY)
        viewport.viewPosition = Point(viewport.viewPosition.x, nextY)
    }

    private fun enableKeyboardActivation(component: JComponent, accessibleName: String, action: () -> Unit) {
        component.isFocusable = true
        component.accessibleContext.accessibleName = accessibleName
        component.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "activate")
        component.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "activate")
        component.actionMap.put("activate", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = action()
        })
        val originalBorder = component.border
        component.addFocusListener(object : FocusAdapter() {
            override fun focusGained(e: FocusEvent) {
                component.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ACCENT, 1), originalBorder)
            }
            override fun focusLost(e: FocusEvent) { component.border = originalBorder }
        })
    }

    private fun applyTheme() {
        ThemePalette.dark = darkMode
        UIManager.put("Panel.background", BG)
        UIManager.put("control", BG)
        UIManager.put("text", INK)
        UIManager.put("Text.background", ThemePalette.input)
        UIManager.put("Text.foreground", INK)
        UIManager.put("Label.foreground", INK)
        UIManager.put("Button.background", ThemePalette.button)
        UIManager.put("Button.foreground", INK)
        UIManager.put("ToggleButton.background", ThemePalette.button)
        UIManager.put("ToggleButton.foreground", INK)
        UIManager.put("CheckBox.background", BG)
        UIManager.put("CheckBox.foreground", INK)
        UIManager.put("RadioButton.background", BG)
        UIManager.put("RadioButton.foreground", INK)
        UIManager.put("TextField.background", ThemePalette.input)
        UIManager.put("TextField.foreground", INK)
        UIManager.put("TextField.caretForeground", INK)
        UIManager.put("TextField.selectionBackground", ThemePalette.selection)
        UIManager.put("TextField.selectionForeground", ThemePalette.selectionText)
        UIManager.put("TextArea.background", ThemePalette.input)
        UIManager.put("TextArea.foreground", INK)
        UIManager.put("TextArea.caretForeground", INK)
        UIManager.put("TextArea.selectionBackground", ThemePalette.selection)
        UIManager.put("TextArea.selectionForeground", ThemePalette.selectionText)
        UIManager.put("ComboBox.background", ThemePalette.input)
        UIManager.put("ComboBox.foreground", INK)
        UIManager.put("ComboBox.selectionBackground", ThemePalette.selection)
        UIManager.put("ComboBox.selectionForeground", ThemePalette.selectionText)
        UIManager.put("List.background", ThemePalette.input)
        UIManager.put("List.foreground", INK)
        UIManager.put("List.selectionBackground", ThemePalette.selection)
        UIManager.put("List.selectionForeground", ThemePalette.selectionText)
        UIManager.put("Spinner.background", ThemePalette.input)
        UIManager.put("Spinner.foreground", INK)
        UIManager.put("Spinner.arrowButtonBackground", ThemePalette.button)
        UIManager.put("Slider.background", BG)
        UIManager.put("Slider.foreground", ACCENT)
        UIManager.put("Slider.trackColor", LINE)
        UIManager.put("Slider.thumb", ACCENT)
        UIManager.put("ScrollBar.background", BG)
        UIManager.put("ScrollBar.track", BG)
        UIManager.put("ScrollBar.thumb", ThemePalette.button)
        UIManager.put("ScrollBar.thumbDarkShadow", LINE)
        UIManager.put("ScrollBar.thumbHighlight", ThemePalette.hover)
        UIManager.put("TabbedPane.background", BG)
        UIManager.put("TabbedPane.foreground", INK)
        UIManager.put("OptionPane.background", BG)
        UIManager.put("OptionPane.messageForeground", INK)
        updateThemeButton()
        // Reinstall Swing delegates so native controls pick up the new UI defaults.
        // Component-specific styling is reapplied immediately afterwards.
        Window.getWindows().filter { it.isDisplayable }.forEach {
            SwingUtilities.updateComponentTreeUI(it)
            applyThemeToWindow(it)
        }
        render()
        applyThemeToWindow(this)
    }

    private fun installThemedTabbedPaneUI(tabs: JTabbedPane) {
        tabs.setUI(object : BasicTabbedPaneUI() {
            override fun installDefaults() {
                super.installDefaults()
                tabAreaInsets = Insets(0, 0, 0, 0)
                contentBorderInsets = Insets(0, 0, 0, 0)
            }
            override fun paintContentBorder(g: Graphics, tabPlacement: Int, selectedIndex: Int) = Unit
            override fun paintTabBackground(g: Graphics, tabPlacement: Int, tabIndex: Int, x: Int, y: Int, w: Int, h: Int, isSelected: Boolean) {
                g.color = if (isSelected) ThemePalette.selection else BG
                g.fillRect(x, y, w, h)
            }
            override fun paintTabBorder(g: Graphics, tabPlacement: Int, tabIndex: Int, x: Int, y: Int, w: Int, h: Int, isSelected: Boolean) {
                if (isSelected) {
                    g.color = ACCENT
                    g.fillRect(x, y + h - 3, w, 3)
                }
            }
        })
        tabs.background = BG
        tabs.foreground = INK
        tabs.isOpaque = true
        for (i in 0 until tabs.tabCount) tabs.setForegroundAt(i, INK)
    }

    private fun applyThemeToWindow(window: Window, componentRoot: Component? = null) {
        fun recolor(component: Component) {
            when (component) {
                is FluentNavButton -> {
                    component.background = NAV
                    component.foreground = if (component.getClientProperty("active") == true) ACCENT else INK
                }
                is FluentTile -> {
                    component.background = WHITE
                    component.isOpaque = false
                }
                is JPanel -> {
                    component.background = when (component.background.rgb and 0xFFFFFF) {
                        0xF4F8FC, 0x121822, 0xECF2F8 -> BG
                        0xEFF6FD, 0x17202D, 0xE3ECF6 -> NAV
                        0xFFFFFF, 0x1D2736 -> WHITE
                        0xF8FBFE, 0xF7FBFF, 0xF7FAFE, 0xF9FAFC, 0x192433, 0xE7EFF7 -> ThemePalette.result
                        0x222F40 -> ThemePalette.tile
                        0xE6F2FE, 0x27394E -> ThemePalette.imageFallback
                        else -> component.background
                    }
                }
                is JLabel -> {
                    component.foreground = when (component.foreground.rgb and 0xFFFFFF) {
                        0x202D3B, 0xE0E8F2 -> INK
                        0x677788, 0x99A9BC -> MUTED
                        0x005CB4, 0x0078D4, 0x69A9E7, 0x5BA6E0 -> ACCENT
                        0x236F4B -> if (darkMode) Color(126, 190, 151) else Color(35, 111, 75)
                        else -> component.foreground
                    }
                }
                is JTextField, is JTextArea, is JPasswordField -> {
                    component.background = if (component is JTextArea && !component.isEditable) ThemePalette.result else ThemePalette.input
                    component.foreground = INK
                    val textComponent = component
                    textComponent.isOpaque = true
                    textComponent.caretColor = INK
                    textComponent.selectionColor = ThemePalette.selection
                    textComponent.selectedTextColor = ThemePalette.selectionText
                    if (component.getClientProperty("theme.calculatorControl") == true) {
                        component.border = BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(ThemePalette.controlBorder, 1, true),
                            EmptyBorder(6, 9, 6, 9)
                        )
                    }
                }
                is JComboBox<*> -> {
                    component.setUI(BasicComboBoxUI())
                    component.background = ThemePalette.input
                    component.foreground = INK
                    component.isOpaque = true
                    if (component.getClientProperty("theme.calculatorControl") == true) {
                        component.border = BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(ThemePalette.controlBorder, 1, true),
                            EmptyBorder(5, 9, 5, 9)
                        )
                    }
                }
                is JSlider -> {
                    component.setUI(ThemedSliderUI(component))
                    component.background = BG
                    component.foreground = ACCENT
                    component.isOpaque = true
                }
                is JSpinner -> {
                    component.setUI(BasicSpinnerUI())
                    component.background = ThemePalette.input
                    component.foreground = INK
                    component.isOpaque = true
                    (component.editor as? JSpinner.DefaultEditor)?.textField?.apply {
                        background = ThemePalette.input
                        foreground = INK
                        caretColor = INK
                        selectionColor = ThemePalette.selection
                        selectedTextColor = ThemePalette.selectionText
                        isOpaque = true
                    }
                }
                is JCheckBox -> {
                    component.setUI(BasicCheckBoxUI())
                    component.foreground = INK
                    component.background = BG
                    component.isOpaque = true
                }
                is JRadioButton -> {
                    component.setUI(BasicRadioButtonUI())
                    component.foreground = INK
                    component.background = BG
                    component.isOpaque = true
                }
                is JButton -> {
                    if (component !is FluentNavButton) component.setUI(BasicButtonUI())
                    if (component.getClientProperty("theme.primary") == null) {
                        component.putClientProperty("theme.primary", false)
                    }
                    if (component.getClientProperty("theme.footer") == true) {
                        component.background = ThemePalette.button
                        component.foreground = INK
                        component.border = BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(ThemePalette.controlBorder, 1, true),
                            EmptyBorder(6, 5, 6, 5)
                        )
                        component.isContentAreaFilled = true
                        component.isOpaque = true
                    } else if (component.isContentAreaFilled) {
                        val primary = component.getClientProperty("theme.primary") == true
                        component.background = if (primary) ThemePalette.primaryButton else ThemePalette.button
                        component.foreground = if (primary) Color.WHITE else INK
                        component.isOpaque = true
                        if (component.getClientProperty("theme.calculatorButton") == true) {
                            val borderColor = if (primary) {
                                if (darkMode) Color(73, 128, 180) else Color(0, 65, 132)
                            } else {
                                ThemePalette.controlBorder
                            }
                            val padding = if (primary) Insets(10, 20, 10, 20) else Insets(7, 12, 7, 12)
                            component.border = BorderFactory.createCompoundBorder(
                                BorderFactory.createLineBorder(borderColor, 1, true),
                                EmptyBorder(padding.top, padding.left, padding.bottom, padding.right)
                            )
                        }
                    } else if (component.foreground.rgb and 0xFFFFFF in setOf(0x202D3B, 0xE0E8F2)) {
                        component.foreground = INK
                    }
                }
                is JTabbedPane -> installThemedTabbedPaneUI(component)
                is JScrollPane -> {
                    component.background = BG
                    component.viewport.background = BG
                    component.border = EmptyBorder(0, 0, 0, 0)
                }
                is JScrollBar -> {
                    component.setUI(object : BasicScrollBarUI() {
                        override fun configureScrollBarColors() {
                            thumbColor = ThemePalette.button
                            thumbDarkShadowColor = ThemePalette.line
                            thumbHighlightColor = ThemePalette.hover
                            thumbLightShadowColor = ThemePalette.hover
                            trackColor = BG
                            trackHighlightColor = BG
                        }
                    })
                    component.background = BG
                    component.foreground = ThemePalette.button
                    component.isOpaque = true
                }
                is JSplitPane -> {
                    component.setUI(object : BasicSplitPaneUI() {
                        override fun createDefaultDivider(): BasicSplitPaneDivider =
                            object : BasicSplitPaneDivider(this) {
                                init {
                                    background = ThemePalette.line
                                    border = null
                                }
                            }
                    })
                    component.background = BG
                }
                is JList<*> -> {
                    component.background = ThemePalette.input
                    component.foreground = INK
                    component.selectionBackground = ThemePalette.selection
                    component.selectionForeground = ThemePalette.selectionText
                }
                is JPopupMenu -> {
                    component.background = ThemePalette.input
                    component.foreground = INK
                }
            }
            if (component is Container) component.components.forEach(::recolor)
        }
        val root = componentRoot ?: (window as? RootPaneContainer)?.contentPane
        if (root != null) recolor(root)
        window.background = BG
        if (window is JFrame) window.iconImage = createAppIcon()
        window.repaint()
    }

    private fun label(s: String): String = Data.tr(s, chinese)

    private fun fieldLabel(k: String): String {
        val key = k.lowercase().replace(".", "").trim()
        val english = if (key == "xp" && current == "Machines") "Construction XP" else mapOf(
            "name" to "Name", "level" to "Unlock level", "max price" to "Max price",
            "time" to "Production time", "source" to "Source location", "source location" to "Source location",
            "xp" to "Experience", "exp" to "Experience", "exp." to "Experience", "needs" to "Ingredients",
            "per boat crate" to "Per boat crate", "duration" to "Duration", "growth time" to "Fruit growth time",
            "type" to "Type", "size" to "Size", "plantprice" to "Plant price", "product" to "Product",
            "main lure" to "Main bait", "other lure" to "Alternative bait", "circle size" to "Circle size",
            "circle number" to "Circle number", "spot" to "Fishing spot", "weight class" to "Weight class",
            "speed" to "Speed", "machine price" to "Price", "unlock order" to "Unlock order",
            "plant price" to "Plant price", "shelter price" to "Shelter Price", "animal price" to "Animal Price", "reputation" to "Reputation",
            "voucher cost" to "Voucher cost", "shelter" to "Shelter", "feed" to "Feed",
            "construction xp" to "Construction XP", "order" to "Order", "location" to "Location",
            "price" to "Price", "quantity" to "Quantity", "fruit growth time" to "Fruit growth time"
        )[key] ?: k.replaceFirstChar { it.uppercase() }
        return Data.tr(english, chinese)
    }

    private fun pageTitle() = label(current)

    private fun setCategories() {
        updatingFilters = true
        val opts = when (current) {
            "Goods" -> listOf("All categories", "Crop", "Bush", "Tree", "Animal product", "Product")
            "Trees & Bushes" -> listOf("All types", "Tree", "Bush")
            "Fishes" -> listOf("All spots", "Any") + Data.fishes.map { it["spot"] }.flatMap { spotValues(it) }.filter { it.startsWith("Spot ", true) }.distinct().sortedBy { numeric(it) }
            "Pets" -> listOf("All shelters") + Data.pets.map { it["shelter"] }
                .filter { it.isNotBlank() && !it.equals("N/A", true) }.distinct().sortedBy { Data.key(it) }
            "Animals" -> emptyList()
            "Shelters" -> listOf("All types") + Data.shelters.flatMap { it.types }.distinct()
            "Sanctuary" -> emptyList()
            else -> emptyList()
        }
        val old = category.selectedItem?.toString()
        category.removeAllItems()
        opts.forEach { category.addItem(it) }
        category.selectedItem = if (old in opts) old else opts.firstOrNull()
        category.isVisible = opts.isNotEmpty()
        updatingFilters = false
    }

    private fun setLocationOptions() {
        updatingFilters = true
        val locations = when (current) {
            "Machines" -> Data.machines.flatMap { locationValues(it["location"]) }
            "Animals" -> Data.animals.flatMap { locationValues(it["location"]) }
            else -> emptyList()
        }.distinct().sortedBy { Data.key(it) }
        val options = if (locations.isEmpty()) emptyList() else listOf("All locations") + locations
        val old = locationFilter.selectedItem?.toString()
        locationFilter.removeAllItems()
        options.forEach { locationFilter.addItem(it) }
        locationFilter.selectedItem = if (old in options) old else options.firstOrNull()
        locationFilter.isVisible = options.isNotEmpty()
        updatingFilters = false
    }

    private fun locationValues(value: String): List<String> =
        value.split(Patterns.locationDelimiters)
            .map(String::trim)
            .filter { it.isNotBlank() && !it.equals("N/A", true) }

    private fun spotValues(s: String): List<String> {
        val v = s.trim()
        if (v.isBlank()) return emptyList()
        return v.split('/').mapNotNull { part ->
            val spot = part.trim()
            when {
                spot.equals("Any", true) -> "Any"
                else -> Patterns.fishingSpot.find(spot)?.groupValues?.get(1)?.let { "Spot $it" }
            }
        }.distinct()
    }

    private fun sortFieldsForPage(): List<Pair<String, String>> = when (current) {
        "Goods" -> listOf("level" to "Unlock level", "name" to "Name", "max price" to "Max price", "time" to "Production time", "source" to "Source location", "xp" to "Experience")
        "Machines" -> listOf("level" to "Unlock level", "name" to "Name", "machine price" to "Price", "size" to "Size", "quantity" to "Quantity", "time" to "Production time", "xp" to "Construction XP")
        "Pets" -> listOf("level" to "Unlock level", "name" to "Name", "voucher cost" to "Voucher cost", "shelter" to "Shelter", "feed" to "Feed")
        "Animals" -> listOf("level" to "Unlock level", "name" to "Name", "duration" to "Duration")
        "Fishes" -> listOf(
            "name" to "Name",
            "spot" to "Fishing spot",
            "weight class" to "Weight",
            "speed" to "Speed",
            "circle size" to "Circle size",
            "main lure" to "Main bait",
            "exp." to "Experience"
        )
        "Trees & Bushes" -> listOf("level" to "Unlock level", "name" to "Name", "type" to "Type", "plantprice" to "Plant price", "growth time" to "Fruit growth time")
        "Sanctuary" -> listOf("unlock order" to "Unlock order", "name" to "Name")
        "Town" -> listOf("reputation" to "Reputation", "price" to "Price", "name" to "Name")
        "Shelters" -> listOf("level" to "Unlock level", "name" to "Name", "type" to "Type")
        "Non-goods" -> listOf("order" to "Order", "name" to "Name")
        else -> listOf("name" to "Name")
    }

    private fun render() {
        brandSub.text = Data.tr("Encyclopedia", chinese)
        search.putClientProperty("JTextField.placeholderText", Data.tr("Search name, source, ingredients", chinese))
        search.isVisible = current != "Tools"
        setCategories()
        setLocationOptions()
        
        navButtons.forEach { (n, b) ->
            b.putClientProperty("active", n == current)
            b.foreground = if (n == current) ACCENT else INK
            b.text = "${navIcons.getValue(n)}    ${label(n)}"
            b.repaint()
        }
        
        sortFields = sortFieldsForPage()
        if (sortFields.none { it.first == sortKey }) {
            sortKey = sortFields.firstOrNull()?.first ?: "name"
            sortDescending = false
        }
        
        sortBar.removeAll()
        if (current != "Tools") {
            sortFields.forEach { (key, en) ->
                val title = if (chinese) fieldLabel(key) else en
                val arrow = if (sortKey == key) (if (sortDescending) "  ↓" else "  ↑") else ""
                
                val b = JButton(title + arrow)
                b.font = Font("Dialog", if (sortKey == key) Font.BOLD else Font.PLAIN, 13)
                b.foreground = if (sortKey == key) ACCENT else MUTED
                b.isContentAreaFilled = false
                b.isFocusPainted = false
                b.border = BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 2, 0, if (sortKey == key) ACCENT else LINE),
                    EmptyBorder(7, 12, 7, 12)
                )
                b.addActionListener {
                    if (sortKey == key) sortDescending = !sortDescending else {
                        sortKey = key
                        sortDescending = false
                    }
                    render()
                }
                sortBar.add(b)
            }
        }
        
        body.removeAll()
        val pageRows = if (current == "Tools") emptyList() else rowsForPage()
        if (current == "Tools") body.add(toolsPanel(), BorderLayout.CENTER) else body.add(iconGrid(pageRows, current), BorderLayout.CENTER)
        
        val countText = if (current == "Tools") "6 ${Data.tr("tools", chinese)}" else "${pageRows.size} ${Data.tr("records", chinese)}"
        status.text = "${pageTitle()}   •   $countText"
        
        sortBar.revalidate()
        sortBar.repaint()
        body.revalidate()
        body.repaint()
        if (current == "Tools") applyThemeToWindow(this, body)
    }

    private val treeBushRows: List<Row> by lazy {
        Data.crops.filter { it["type"].equals("tree", true) || it["type"].equals("bush", true) }.map { crop ->
            Row(mapOf("name" to crop["source"].substringBefore(" (").trim(), "level" to crop["level"], "type" to crop["type"], "plantprice" to crop["plantprice"], "product" to crop["name"], "growth time" to crop["time"]))
        }
    }

    private val shelterRows: List<Row> by lazy {
        Data.shelters.map { shelter ->
            Row(mapOf(
                "name" to shelter.name,
                "level" to shelter.unlockLevel.takeIf { it != Int.MAX_VALUE }?.toString().orEmpty(),
                "type" to shelter.types.joinToString(" / "),
                "shelter price" to shelter.prices.joinToString(", ")
            ))
        } + Row(mapOf("name" to "Field", "level" to "0", "type" to "Field"))
    }

    private val machineRows: List<Row> by lazy {
        Data.machines.groupBy { Data.machineBase(it["name"]) }.map { (machineName, variants) ->
            val keys = variants.flatMap { it.values.keys }.distinct()
            val summary = keys.mapNotNull { key ->
                val values = variants.map { it[key].trim() }.filter(String::isNotBlank).distinct()
                values.takeIf { it.isNotEmpty() }?.let { key to it.joinToString(", ") }
            }.toMap()
            val maxPrice = variants.maxOfOrNull { numeric(it["max price"]) } ?: 0.0
            Row(summary + mapOf("name" to machineName, "_sort max price" to maxPrice.toString()))
        }
    }

    private fun rowsForPage(): List<Row> = when (current) {
        "Goods" -> Data.goods
        "Machines" -> machineRows
        "Pets" -> Data.pets
        "Animals" -> Data.animals
        "Fishes" -> Data.fishes
        "Trees & Bushes" -> treeBushRows
        "Sanctuary" -> Data.sanctuary.mapIndexed { i, r -> Row(r.values + mapOf("unlock order" to (r["unlock order"].ifBlank { (i + 1).toString() }))) }
        "Town" -> Data.buildings
        "Shelters" -> shelterRows
        "Non-goods" -> Data.others.mapIndexed { index, row -> Row(row.values + ("order" to (index + 1).toString())) }
        else -> Data.others
    }

    private fun name(r: Row) = listOf("name", "animal name", "product name", "fish").firstNotNullOfOrNull { r[it].takeIf { s -> s.isNotBlank() } } ?: "Unknown"

    // Shared crop lookup used by both item and detail image resolution.
    private fun isCropName(n: String) = Data.cropByName.containsKey(Data.key(n))
    private fun itemImageKind(name: String) = if (isCropName(name)) "crops" else "goods"
    private fun matchingMachineName(name: String): String? =
        Data.machines.firstOrNull { Data.key(Data.machineBase(it["name"])) == Data.key(name) }
            ?.let { Data.machineBase(it["name"]) }

    private fun kindFor(name: String, type: String) = when (type) {
        "Machines" -> "machine"
        "Goods" -> if (isCropName(name)) "crops" else "goods"
        "Pets" -> "pets"
        "Animals" -> "animals"
        "Fishes" -> "fish"
        "Trees & Bushes" -> "crops"
        "Sanctuary" -> "sanctuary"
        "Shelters" -> when {
            Data.key(name) == "field" -> "crops"
            matchingMachineName(name) != null -> "machine"
            else -> "shelter"
        }
        "Town" -> "town"
        "Others", "Non-goods" -> "non_goods"
        else -> "non_goods"
    }

    private fun categoryMatch(r: Row, n: String): Boolean {
        if (current == "Machines" || current == "Animals") {
            val selectedLocation = locationFilter.selectedItem?.toString()
            if (selectedLocation != null && selectedLocation != "All locations" &&
                locationValues(r["location"]).none { it.equals(selectedLocation, true) }) return false
        }
        val c = category.selectedItem?.toString() ?: return true
        if (c.startsWith("All ")) return true
        
        if (current == "Goods") {
            val crop = Data.cropByName[Data.key(n)]
            val animal = Data.key(n) in Data.animalGoodNames
            return when (c) {
                "Crop" -> crop != null && crop["type"].equals("Crop", true)
                "Bush" -> crop?.get("type")?.equals("bush", true) == true
                "Tree" -> crop?.get("type")?.equals("tree", true) == true
                "Animal product" -> animal
                "Product" -> crop == null && !animal
                else -> true
            }
        }
        if (current == "Pets") return r["shelter"].equals(c, true)
        if (current == "Trees & Bushes") return r["type"].equals(c, true)
        if (current == "Shelters") return r["type"].split(" / ").contains(c)
        if (current == "Fishes") {
            val selected = category.selectedItem?.toString() ?: return true
            val spots = spotValues(r["spot"])
            return if (selected == "Any") spots.contains("Any") else spots.contains(selected) || spots.contains("Any")
        }
        return true
    }

    private fun queryCategoryMatch(n: String, q: String): Boolean {
        val crop = Data.cropByName[Data.key(n)]
        val animal = Data.key(n) in Data.animalGoodNames
        return when {
            q.contains("crop") || q.contains(Data.tr("Crop", true).lowercase()) -> crop != null && crop["type"].equals("Crop", true)
            q.contains("bush") || q.contains(Data.tr("Bush", true).lowercase()) -> crop?.get("type")?.equals("bush", true) == true
            q.contains("tree") || q.contains(Data.tr("Tree", true).lowercase()) -> crop?.get("type")?.equals("tree", true) == true
            q.contains("animal product") || q.contains(Data.tr("Animal product", true).lowercase()) -> animal
            else -> false
        }
    }

    private fun iconGrid(source: List<Row>, type: String): JComponent {
        val q = search.text.trim().lowercase()
        val filtered = source.filter { r ->
            val n = name(r)
            (q.isBlank() || r.values.values.any { it.lowercase().contains(q) } || Data.tr(n, true).lowercase().contains(q) || queryCategoryMatch(n, q)) && categoryMatch(r, n)
        }
        
        val ordered = filtered.sortedWith(Comparator { a, b ->
            val cmp = when (sortKey) {
                "name", "fish" -> name(a).compareTo(name(b), true)
                "machine price" -> numeric(a["_sort max price"]).compareTo(numeric(b["_sort max price"]))
                "source", "source location" -> a[sortKey].compareTo(b[sortKey], true)
                "time", "duration", "growth time" -> timeValue(a[sortKey]).compareTo(timeValue(b[sortKey]))
                "type", "main lure" -> a[sortKey].compareTo(b[sortKey], true)
                "spot" -> spotOrder(a["spot"]).compareTo(spotOrder(b["spot"]))
                "weight class" -> fishWeightOrder(a["weight class"]).compareTo(fishWeightOrder(b["weight class"]))
                "speed" -> fishSpeedOrder(a["speed"]).compareTo(fishSpeedOrder(b["speed"]))
                "circle size" -> fishCircleSizeOrder(a["circle size"]).compareTo(fishCircleSizeOrder(b["circle size"]))
                "plantprice", "voucher cost" -> numeric(a[sortKey]).compareTo(numeric(b[sortKey]))
                "size" -> areaValue(a["size"]).compareTo(areaValue(b["size"]))
                "shelter", "feed" -> a[sortKey].compareTo(b[sortKey], true)
                "order" -> numeric(a["order"]).compareTo(numeric(b["order"]))
                "unlock order" -> numeric(a["unlock order"]).compareTo(numeric(b["unlock order"]))
                else -> numeric(a[sortKey]).compareTo(numeric(b[sortKey]))
            }
            if (sortDescending) -cmp else cmp
        })
        
        val grid = object : JPanel(WrapLayout(FlowLayout.LEFT, 14, 14)), Scrollable {
            init {
                background = BG
                border = EmptyBorder(6, 6, 16, 6)
            }
            override fun getPreferredScrollableViewportSize() = preferredSize
            override fun getScrollableUnitIncrement(visibleRect: Rectangle, orientation: Int, direction: Int) = 42
            override fun getScrollableBlockIncrement(visibleRect: Rectangle, orientation: Int, direction: Int) = 160
            override fun getScrollableTracksViewportWidth() = true
            override fun getScrollableTracksViewportHeight() = false
        }
        
        ordered.forEach { r ->
            val n = name(r)
            val tile = FluentTile(BorderLayout(2, 4))
            tile.background = WHITE
            tile.border = EmptyBorder(7, 7, 7, 7)
            tile.isFocusable = true
            tile.accessibleContext.accessibleName = Data.tr(n, chinese)
            tile.preferredSize = Dimension(178, 202)
            tile.minimumSize = Dimension(178, 202)
            tile.maximumSize = Dimension(178, 202)
            
            val image = Images.icon(n, kindFor(n, type), 116)
            val holder = JPanel(GridBagLayout())
            holder.background = WHITE
            holder.add(image)
            tile.add(holder, BorderLayout.CENTER)
            
            val caption = JPanel()
            caption.background = WHITE
            caption.layout = BoxLayout(caption, BoxLayout.Y_AXIS)
            val title = JLabel(Data.tr(n, chinese), SwingConstants.CENTER)
            title.font = Font("Dialog", Font.BOLD, 15)
            title.foreground = INK
            title.alignmentX = Component.CENTER_ALIGNMENT
            title.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            caption.add(title)
            
            tile.add(caption, BorderLayout.SOUTH)
            
            tile.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            fun openEntry() {
                when {
                    type == "Shelters" && Data.key(n) == "field" -> showFieldCrops()
                    type == "Shelters" -> showNamed(n, type)
                    else -> showDetail(n, r, type)
                }
            }
            enableKeyboardActivation(tile, Data.tr(n, chinese), ::openEntry)
            val click = object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    openEntry()
                }
                override fun mouseEntered(e: MouseEvent) {
                    tile.background = ThemePalette.hover
                    tile.repaint()
                }
                override fun mouseExited(e: MouseEvent) {
                    tile.background = WHITE
                    tile.repaint()
                }
            }
            fun attach(c: Component) {
                c.addMouseListener(click)
                if (c is Container) c.components.forEach { attach(it) }
            }
            attach(tile)
            grid.add(tile)
        }
        
        if (ordered.isEmpty()) {
            val empty = JPanel(GridBagLayout())
            empty.background = BG
            empty.add(JLabel(Data.tr("No matching records", chinese)))
            return empty
        }
        
        val scroll = JScrollPane(grid, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER)
        scroll.border = null
        scroll.viewport.background = BG
        scroll.verticalScrollBar.unitIncrement = 42
        scroll.verticalScrollBar.blockIncrement = 160
        bindPageNavigation(scroll)
        return scroll
    }

    private fun formatSpot(s: String): String {
        val locations = spotValues(s).map { spot ->
            if (spot == "Any") Data.tr("Any location", chinese)
            else Data.tr("Fishing spot {0}", chinese).replace("{0}", spot.substringAfter("Spot ").toIntOrNull()?.toString().orEmpty())
        }
        return "<html>${locations.joinToString("<br>") { escapeHtml(it) }}</html>"
    }

    private fun escapeHtml(value: String): String = Patterns.htmlBreaks.replace(value) {
        when (it.value) {
            "&" -> "&amp;"
            "<" -> "&lt;"
            else -> "&gt;"
        }
    }

    private fun localizedTime(value: String): String {
        if (!chinese) return value
        if (value.equals("Instant", true)) return Data.tr("Instant", true)
        return Patterns.duration.replace(value) { m ->
            val unit = m.groupValues[2].lowercase()
            m.groupValues[1] + when {
                unit.startsWith("d") -> Data.tr("days", true)
                unit.startsWith("h") -> Data.tr("hours", true)
                unit.startsWith("s") -> Data.tr("seconds", true)
                else -> Data.tr("minutes", true)
            }
        }
    }

    private fun localizedMasteryText(value: String): String {
        if (!chinese || value.isBlank()) return value
        val m = Patterns.masteryDuration.matchEntire(value.trim())
        return if (m != null) Data.tr("achieved after", true) + " " + localizedTime(m.groupValues[1]) else localizedTime(value)
    }

    private fun displayValue(key: String, value: String): String {
        if (key.equals("spot", true)) return formatSpot(value)
        if (!chinese) return value
        return when (key.lowercase()) {
            "time", "growth time", "duration" -> localizedTime(value)
            "type" -> when (value.lowercase()) {
                "tree" -> Data.tr("tree", true)
                "bush" -> Data.tr("bush", true)
                "crop" -> Data.tr("crop", true)
                else -> value.split(" / ").joinToString(" / ") { Data.tr(it, true) }
            }
            "circle size" -> {
                val size = value.substringBeforeLast(" (")
                val suffix = value.takeIf { size != value }?.substringAfterLast(" (")?.let { " ($it" }.orEmpty()
                Data.tr(size, true) + suffix
            }
            "weight class", "speed" -> Data.tr(value, true)
            "circle number" -> value
            else -> Data.tr(value, true)
        }
    }

    private fun fishWeightOrder(value: String): Int = when (value.lowercase()) {
        "light" -> 0
        "medium" -> 1
        "heavy" -> 2
        "very heavy" -> 3
        else -> Int.MAX_VALUE
    }

    private fun fishSpeedOrder(value: String): Int = when (value.lowercase()) {
        "full circle" -> 0
        "slow" -> 1
        "fast" -> 2
        "very fast" -> 3
        else -> Int.MAX_VALUE
    }

    private fun fishCircleSizeOrder(value: String): Int = when (value.lowercase()) {
        "small" -> 0
        "medium" -> 1
        "large" -> 2
        "event" -> 3
        else -> Int.MAX_VALUE
    }

    private fun spotOrder(s: String): Double {
        val spots = spotValues(s)
        return if ("Any" in spots) 0.0 else spots.minOfOrNull { numeric(it) } ?: 0.0
    }

    private fun areaValue(s: String): Double {
        val m = Patterns.area.find(s)
        return if (m != null) (m.groupValues[1].toDoubleOrNull() ?: 0.0) * (m.groupValues[2].toDoubleOrNull() ?: 0.0) else numeric(s)
    }

    private fun numeric(s: String) = Patterns.number.find(s.replace(",", ""))?.value?.toDoubleOrNull() ?: 0.0

    private fun timeValue(s: String): Double {
        var found = false
        val total = Patterns.duration.findAll(s).sumOf { m ->
            found = true
            val n = m.groupValues[1].toDoubleOrNull() ?: 0.0
            when (m.groupValues[2].lowercase().first()) {
                'd' -> n * 86400
                'h' -> n * 3600
                'm' -> n * 60
                else -> n
            }
        }
        return if (found) total else numeric(s)
    }

    private fun detailMetricIcon(type: String, key: String, value: String): String? {
        if (value.isBlank() || value.equals("N/A", true) || value == "—") return null
        val field = key.lowercase()
        val icon = when {
            field == "shelter price" && type == "Shelters" -> "Coins"
            field == "level" && type in setOf("Goods", "Machines", "Animals", "Pets", "Shelters", "Trees & Bushes") -> "Experience"
            field in setOf("xp", "exp", "exp.") && type in setOf("Goods", "Machines", "Fishes") -> "Experience"
            field in setOf("max price", "animal price", "shelter price", "price", "plantprice", "plant price") &&
                type in setOf("Goods", "Machines", "Animals", "Pets", "Shelters", "Trees & Bushes", "Town") -> "Coins"
            field in setOf("time", "duration", "growth time") &&
                type in setOf("Goods", "Machines", "Animals", "Trees & Bushes") -> "Clock"
            field == "reputation" && type == "Town" -> "Reputation"
            else -> null
        }
        return icon
    }

    private fun showDetail(n: String, r: Row, type: String) {
        val d = JDialog(this, Data.tr(n, chinese), false)
        d.isUndecorated = false
        d.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
        d.contentPane.background = BG
        d.layout = BorderLayout()
        val kind = kindFor(n, type)
        
        val top = JPanel(BorderLayout(14, 0))
        top.background = NAV
        top.border = EmptyBorder(12, 16, 12, 10)
        top.add(Images.icon(n, kind, 100), BorderLayout.WEST)
        
        val heading = JPanel()
        heading.background = NAV
        heading.layout = BoxLayout(heading, BoxLayout.Y_AXIS)
        val h = JLabel(Data.tr(n, chinese))
        h.font = Font("Dialog", Font.BOLD, 24)
        h.foreground = INK
        heading.add(h)
        val tl = JLabel(label(type))
        tl.foreground = ACCENT
        tl.font = Font("Dialog", Font.BOLD, 11)
        heading.add(tl)
        top.add(heading, BorderLayout.CENTER)
        val dragHandler = object : MouseAdapter() {
            private var pressPoint: Point? = null
            override fun mousePressed(e: MouseEvent) { pressPoint = e.locationOnScreen }
            override fun mouseDragged(e: MouseEvent) {
                val start = pressPoint ?: return
                val now = e.locationOnScreen
                d.setLocation(d.x + now.x - start.x, d.y + now.y - start.y)
                pressPoint = now
            }
        }
        top.addMouseListener(dragHandler)
        top.addMouseMotionListener(dragHandler)
        d.add(top, BorderLayout.NORTH)

        val left = object : JPanel(), Scrollable {
            override fun getPreferredScrollableViewportSize() = preferredSize
            override fun getScrollableUnitIncrement(r: Rectangle, o: Int, d: Int) = 30
            override fun getScrollableBlockIncrement(r: Rectangle, o: Int, d: Int) = 140
            override fun getScrollableTracksViewportWidth() = true
            override fun getScrollableTracksViewportHeight() = false
        }
        left.background = BG
        left.layout = BoxLayout(left, BoxLayout.Y_AXIS)
        left.border = EmptyBorder(10, 12, 10, 8)
        
        val fields = when (type) {
            "Animals" -> listOf("level", "duration", "shelter price", "animal price")
                .map { key -> key to (r.values[key]?.takeIf(String::isNotBlank) ?: "—") }
            "Shelters" -> listOf("level", "type", "shelter price")
                .map { key -> key to (r.values[key]?.takeIf(String::isNotBlank) ?: "—") }
            "Non-goods", "Others" -> emptyList()
            else -> r.values.filter {
                it.value.isNotBlank() &&
                !(type == "Machines" && it.key == "_sort max price") &&
                !(type == "Fishes" && it.key == "circle number") &&
                    it.key !in setOf("name", "animal name", "product name", "product", "fish") &&
                    (it.key != "unlock order" || type == "Sanctuary") &&
                    (type != "Pets" || it.key !in setOf("voucher cost", "shelter", "feed"))
            }.map { it.key to it.value }
        }
        val info = JPanel()
        info.background = WHITE
        info.layout = BoxLayout(info, BoxLayout.Y_AXIS)
        info.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(10, 12, 10, 12))
        
        var productTimeLabel: JLabel? = null
        fields.forEach { (k, v) ->
            val row = JPanel(BorderLayout(10, 0))
            row.background = WHITE
            row.border = EmptyBorder(4, 0, 4, 0)
            val labelText = if (type == "Machines" && k == "xp") Data.tr("Construction XP", chinese) else fieldLabel(k)
            val l = JLabel(labelText)
            l.foreground = MUTED
            l.font = Font("Dialog", Font.PLAIN, 16)
            l.preferredSize = Dimension(118, 26)
            l.minimumSize = Dimension(105, 24)
            val shownValue = when {
                type == "Goods" && k == "source" -> Data.cropByName[Data.key(n)]?.get("source")?.ifBlank { v } ?: v
                type == "Fishes" && k == "circle size" && r["circle number"].isNotBlank() -> "$v (${r["circle number"]})"
                else -> v
            }
            val value = JLabel(displayValue(k, shownValue))
            if (k == "time") productTimeLabel = value
            val isEventCircle = type == "Fishes" && k == "circle size" && v.substringBefore(" (").equals("Event", true)
            value.foreground = if (isEventCircle) {
                if (darkMode) Color(255, 190, 96) else Color(174, 83, 0)
            } else INK
            value.font = Font("Dialog", Font.BOLD, 16)
            if (isEventCircle) value.font = Font("Dialog", Font.BOLD, 17)
            row.add(l, BorderLayout.WEST)
            val valuePanel = JPanel(FlowLayout(FlowLayout.LEFT, 5, 0))
            valuePanel.background = WHITE
            valuePanel.add(value)
            detailMetricIcon(type, k, v)?.let { iconName ->
                valuePanel.add(Images.icon(iconName, "non_goods", 20))
            }
            row.add(valuePanel, BorderLayout.CENTER)
            row.alignmentX = Component.LEFT_ALIGNMENT
            val rowHeight = if (k == "spot") maxOf(34, value.preferredSize.height + 8) else 34
            row.maximumSize = Dimension(Int.MAX_VALUE, rowHeight)
            info.add(row)
        }
        
        if (fields.isNotEmpty()) left.add(section(Data.tr("DETAILS", chinese), info))
        
        val sourceName = when (type) {
            "Goods", "Crops" -> r["source"]
            else -> ""
        }
        if (sourceName.isNotBlank()) {
            val machine = Data.machines.firstOrNull { sourceName.contains(Data.machineBase(it["name"]), true) }
            val animal = if (type == "Goods") Data.animals.firstOrNull { sourceName.contains(it["animal name"], true) } else null
            val cropRecord = if (type == "Goods") Data.cropByName[Data.key(n)] else if (type == "Crops") r else null
            val plantTarget = cropRecord?.takeIf { it["type"].equals("tree", true) || it["type"].equals("bush", true) }?.let {
                if (type == "Goods") sourceName.trim() else it["source"].substringBefore(" (").trim()
            }?.takeIf { it.isNotBlank() }
            val sourcePanel = JPanel()
            sourcePanel.background = WHITE
            sourcePanel.layout = BoxLayout(sourcePanel, BoxLayout.Y_AXIS)
            sourcePanel.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(8, 10, 8, 10))
            
            val flow = JPanel(FlowLayout(FlowLayout.LEFT, 7, 4))
            flow.background = WHITE
            val target = machine?.let { Data.machineBase(it["name"]) } ?: animal?.get("animal name") ?: plantTarget
            
            if (sourceName.equals("Field", true)) {
                val fieldIcon = Images.icon("Field", "crops", 34)
                fieldIcon.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                fieldIcon.toolTipText = Data.tr("Field", chinese)
                val openField = {
                    d.dispose()
                    showFieldCrops()
                }
                fieldIcon.addMouseListener(object : MouseAdapter() {
                    override fun mouseClicked(e: MouseEvent) { openField() }
                })
                flow.add(fieldIcon)
                val jump = JButton(Data.tr("Field", chinese))
                jump.horizontalAlignment = SwingConstants.LEFT
                jump.isFocusPainted = false
                jump.isBorderPainted = false
                jump.isContentAreaFilled = false
                jump.foreground = ACCENT
                jump.addActionListener { openField() }
                flow.add(jump)
                flow.add(JLabel("→"))
                flow.add(JLabel(Data.tr(n, chinese)))
            } else if (target != null) {
                val targetType = when {
                    machine != null -> "Machines"
                    animal != null -> "Animals"
                    else -> "Trees & Bushes"
                }
                val targetKind = when (targetType) { "Machines" -> "machine"; "Animals" -> "animals"; else -> "crops" }
                flow.add(Images.icon(target, targetKind, 34))
                val jump = JButton(Data.tr(target, chinese))
                jump.horizontalAlignment = SwingConstants.LEFT
                jump.isFocusPainted = false
                jump.isBorderPainted = false
                jump.isContentAreaFilled = false
                jump.foreground = ACCENT
                jump.addActionListener {
                    d.dispose()
                    if (targetType == "Machines") showMachine(target) else showNamed(target, targetType)
                }
                flow.add(jump)
                flow.add(JLabel("→"))
                flow.add(JLabel(Data.tr(n, chinese)))
            } else {
                flow.add(JLabel(Data.tr(sourceName, chinese)))
            }
            sourcePanel.add(flow)
            left.add(Box.createVerticalStrut(10))
            left.add(section(Data.tr("PRODUCTION SOURCE / LOCATION", chinese), sourcePanel))
            if (type == "Goods" && machine != null) {
                val masteryToggle = JCheckBox(Data.tr("mastery", chinese))
                masteryToggle.isOpaque = false
                masteryToggle.font = Font("Dialog", Font.BOLD, 18)
                masteryToggle.foreground = INK
                masteryToggle.iconTextGap = 9
                masteryToggle.border = EmptyBorder(5, 2, 5, 2)
                masteryToggle.addActionListener {
                    val original = r["time"]
                    productTimeLabel?.text = if (masteryToggle.isSelected) masteryAdjustedTime(original) else displayValue("time", original)
                }
                val masteryPanel = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
                masteryPanel.background = BG
                masteryPanel.add(masteryToggle)
                masteryPanel.maximumSize = Dimension(Int.MAX_VALUE, 42)
                left.add(section("", masteryPanel))
            }
        }
        
        if (type == "Animals" && r["product name"].isNotBlank()) {
            left.add(Box.createVerticalStrut(10))
            left.add(linkSection(Data.tr("ANIMAL PRODUCT", chinese), listOf(r["product name"] to ""), "Goods"))
        }
        if ((type == "Animals" || type == "Pets") && r["shelter"].isNotBlank()) {
            left.add(Box.createVerticalStrut(10))
            left.add(linkSection(Data.tr("Shelter", chinese), listOf(r["shelter"] to ""), "Shelters"))
        }
        if (type == "Pets") {
            val vouchers = parseVoucherCost(r["voucher cost"])
            if (vouchers.isNotEmpty()) {
                left.add(Box.createVerticalStrut(10))
                left.add(linkSection(Data.tr("VOUCHER COST", chinese), vouchers, "Others"))
            }
            val feed = parseItemAmounts(r["feed"])
            if (feed.isNotEmpty()) {
                left.add(Box.createVerticalStrut(10))
                left.add(linkSection(Data.tr("FEED", chinese), feed, "Goods"))
            }
        }

        val right = object : JPanel(), Scrollable {
            override fun getPreferredScrollableViewportSize() = preferredSize
            override fun getScrollableUnitIncrement(r: Rectangle, o: Int, d: Int) = 30
            override fun getScrollableBlockIncrement(r: Rectangle, o: Int, d: Int) = 140
            override fun getScrollableTracksViewportWidth() = true
            override fun getScrollableTracksViewportHeight() = false
        }
        right.background = BG
        right.layout = BoxLayout(right, BoxLayout.Y_AXIS)
        right.border = EmptyBorder(10, 8, 10, 12)
        
        if (type == "Goods") {
            val producingAnimals = Data.animalsForProduct(n)
            val ing = Data.ingredients(n)
            val out = Data.outputs(n)
            if (producingAnimals.isNotEmpty()) {
                right.add(linkSection(
                    Data.tr("PRODUCED BY ANIMALS", chinese),
                    producingAnimals.map { it to "" },
                    "Animals"
                ))
            }
            if (ing.isNotEmpty()) right.add(linkSection(
                Data.tr("RAW MATERIALS", chinese),
                ing.map { (ingredient, quantity) -> ingredient to "× $quantity" },
                "Goods",
                emphasizeQuantity = true
            ))
            if (out.isNotEmpty()) right.add(linkSection(Data.tr("USED IN / PRODUCTS", chinese), out.map { it to "" }, "Goods"))
        }
        if (type == "Shelters") {
            val shelter = Data.shelters.firstOrNull { Data.key(it.name) == Data.key(n) }
            if (shelter?.animalNames?.isNotEmpty() == true) {
                right.add(linkSection(Data.tr("Animals", chinese), shelter.animalNames.map { it to "" }, "Animals"))
            }
            if (shelter?.petNames?.isNotEmpty() == true) {
                right.add(linkSection(Data.tr("Pets", chinese), shelter.petNames.map { it to "" }, "Pets"))
            }
        }
        if (type == "Non-goods" || type == "Others") {
            val outputs = Data.outputs(n)
            if (outputs.isNotEmpty()) right.add(linkSection(Data.tr("USED IN / PRODUCTS", chinese), outputs.map { it to "" }, "Goods"))
            val petsUsingVoucher = Data.pets.filter { pet ->
                parseVoucherCost(pet["voucher cost"]).any { Data.key(it.first) == Data.key(n) }
            }
            if (petsUsingVoucher.isNotEmpty()) {
                right.add(linkSection(Data.tr("PETS USING THIS VOUCHER", chinese), petsUsingVoucher.map { it["name"] to "" }, "Pets"))
            }
            val buildingsUsingMaterial = Data.buildingSupplies.filter { supply ->
                supply.materials.any { Data.key(it.name) == Data.key(n) }
            }
            if (buildingsUsingMaterial.isNotEmpty()) {
                right.add(linkSection(
                    Data.tr("BUILDINGS USING THIS MATERIAL", chinese),
                    buildingsUsingMaterial.map { it.name to "" },
                    "Building Supplies"
                ))
            }
        }
        if (type == "Machines" || type == "Town") {
            val supply = Data.buildingSupplies.firstOrNull { Data.key(it.name) == Data.key(n) }
            if (supply != null) {
                right.add(linkSection(
                    Data.tr("UPGRADE MATERIALS", chinese),
                    supply.materials.map { it.name to it.quantity.takeIf(String::isNotBlank)?.let { count -> "× $count" }.orEmpty() },
                    "Others"
                ))
            }
        }
        if (type == "Machines") {
            val products = Data.goods.filter { it["source"].contains(n, true) }.map { name(it) }.distinct()
            if (products.isNotEmpty()) right.add(linkSection(Data.tr("PRODUCTS MADE HERE", chinese), products.map { it to "" }, "Goods"))
            val mastery = Data.mastery.firstOrNull { Data.key(it["building"]) == Data.key(n) }
            val table = JPanel(GridLayout(4, 2, 8, 5))
            table.background = WHITE
            table.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(9, 12, 9, 12))
            val entries = listOf(
                "★" to (mastery?.get("★") ?: ""),
                "★★" to (mastery?.get("★★") ?: ""),
                "★★★" to (mastery?.get("★★★") ?: ""),
                Data.tr("full mastery", chinese) to localizedMasteryText(mastery?.get("total hours") ?: "")
            )
            entries.forEach { (labelText, valueText) ->
                val label = JLabel(labelText)
                label.foreground = MUTED
                val value = JLabel(valueText)
                value.foreground = INK
                value.font = Font("Dialog", Font.BOLD, 14)
                table.add(label)
                table.add(value)
            }
            left.add(Box.createVerticalStrut(10))
            left.add(section(Data.tr("mastery time", chinese), table))
        }
        if (type == "Trees & Bushes" && r["product"].isNotBlank()) {
            right.add(linkSection(Data.tr("HARVEST", chinese), listOf(r["product"] to ""), "Goods"))
        }
        if (type == "Fishes") {
            val baits = listOf(r["main lure"], r["other lure"]).filter { it.isNotBlank() }.distinct()
            val spot = r["spot"].ifBlank { "Any" }
            val baitSection = if (baits.isNotEmpty()) {
                linkSection(Data.tr("BAIT", chinese), baits.map { it to "" }, "Goods")
            } else {
                JPanel().apply {
                    background = BG
                    add(JLabel(Data.tr("No bait data", chinese)))
                }
            }
            left.add(Box.createVerticalStrut(10))
            left.add(baitSection)
            
            val spotCard = JPanel(BorderLayout(8, 8))
            spotCard.background = WHITE
            spotCard.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(12, 12, 12, 12))
            spotCard.alignmentX = Component.LEFT_ALIGNMENT
            val title = JLabel(Data.tr("FISHING SPOT MAP", chinese))
            title.font = Font("Dialog", Font.BOLD, 17)
            title.foreground = MUTED
            spotCard.add(title, BorderLayout.NORTH)
            val spotImage = Images.photo("fishing_spots", "fish", 760, 520)
            spotCard.add(spotImage, BorderLayout.CENTER)
            val spotText = JLabel(formatSpot(spot))
            spotText.foreground = INK
            spotText.font = Font("Dialog", Font.BOLD, 16)
            spotCard.add(spotText, BorderLayout.SOUTH)
            right.add(spotCard)
        }
        fun detailScroll(component: JComponent): JScrollPane = JScrollPane(component).apply {
            border = null
            viewport.background = BG
            verticalScrollBar.unitIncrement = 30
            horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
            bindPageNavigation(this)
        }
        if (type == "Non-goods" || type == "Others") {
            d.add(detailScroll(right), BorderLayout.CENTER)
        } else if (right.componentCount == 0) {
            d.add(detailScroll(left), BorderLayout.CENTER)
        } else {
            val split = JSplitPane(JSplitPane.HORIZONTAL_SPLIT, detailScroll(left), detailScroll(right))
            split.resizeWeight = if (type == "Fishes") 0.27 else 0.50
            split.border = null
            split.dividerSize = 5
            split.background = BG
            split.setUI(object : BasicSplitPaneUI() {
                override fun createDefaultDivider(): BasicSplitPaneDivider =
                    object : BasicSplitPaneDivider(this) {
                        init {
                            background = ThemePalette.line
                            border = null
                        }
                    }
            })
            d.add(split, BorderLayout.CENTER)
        }
        
        val bottom = JPanel(FlowLayout(FlowLayout.RIGHT))
        bottom.background = BG
        val close = JButton(Data.tr("Close", chinese))
        close.putClientProperty("theme.primary", true)
        close.putClientProperty("theme.calculatorButton", true)
        close.font = Font("Dialog", Font.BOLD, 18)
        close.background = ThemePalette.primaryButton
        close.foreground = Color.WHITE
        close.isOpaque = true
        close.isContentAreaFilled = true
        close.isFocusPainted = false
        close.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(if (darkMode) Color(73, 128, 180) else Color(0, 65, 132), 1, true),
            EmptyBorder(10, 20, 10, 20)
        )
        close.addActionListener { d.dispose() }
        bottom.add(close)
        d.add(bottom, BorderLayout.SOUTH)
        
        d.rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "goBack")
        d.rootPane.actionMap.put("goBack", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) { d.dispose() }
        })
        
        val backListener = AWTEventListener { event ->
            if (event is MouseEvent && event.id == MouseEvent.MOUSE_PRESSED) {
                if (event.button == 4 || event.button == 5) {
                    val src = event.component
                    if (src === d || SwingUtilities.isDescendingFrom(src, d.rootPane)) {
                        d.dispose()
                        event.consume()
                    }
                } else if (event.button == MouseEvent.BUTTON1) {
                    val pt = event.locationOnScreen
                    val dialogBounds = d.bounds
                    val ownerBounds = this.bounds
                    if (!dialogBounds.contains(pt) && ownerBounds.contains(pt)) {
                        d.dispose()
                    }
                }
            }
        }
        val listenerRegistration = runCatching { Toolkit.getDefaultToolkit().addAWTEventListener(backListener, AWTEvent.MOUSE_EVENT_MASK) }
        if (listenerRegistration.isFailure) System.err.println(listenerRegistration.exceptionOrNull()?.message)
        d.addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent) {
                val listenerRemoval = runCatching { Toolkit.getDefaultToolkit().removeAWTEventListener(backListener) }
                if (listenerRemoval.isFailure) System.err.println(listenerRemoval.exceptionOrNull()?.message)
            }
        })
        
        d.minimumSize = Dimension(760, 560)
        d.setSize(1080, 760)
        d.setLocationRelativeTo(this)
        applyThemeToWindow(d)
        d.isVisible = true
    }

    private fun section(title: String, component: JComponent): JComponent {
        val p = JPanel()
        p.background = BG
        p.layout = BoxLayout(p, BoxLayout.Y_AXIS)
        val l = JLabel(title)
        l.font = Font("Dialog", Font.BOLD, 13)
        l.foreground = MUTED
        l.border = EmptyBorder(0, 2, 6, 0)
        p.add(l)
        component.alignmentX = Component.LEFT_ALIGNMENT
        p.add(component)
        p.maximumSize = Dimension(Int.MAX_VALUE, component.preferredSize.height + 25)
        return p
    }

    private fun linkSection(
        title: String,
        items: List<Pair<String, String>>,
        type: String,
        emphasizeQuantity: Boolean = false
    ): JComponent {
        val outer = JPanel()
        outer.background = BG
        outer.layout = BoxLayout(outer, BoxLayout.Y_AXIS)
        val heading = JLabel(title)
        heading.font = Font("Dialog", Font.BOLD, 14)
        heading.foreground = MUTED
        heading.border = EmptyBorder(0, 2, 6, 0)
        outer.add(heading)
        
        val panel = JPanel()
        panel.background = WHITE
        panel.layout = BoxLayout(panel, BoxLayout.Y_AXIS)
        panel.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(5, 7, 5, 7))
        
        items.forEach { (item, desc) ->
            val row = JPanel(GridBagLayout())
            row.background = WHITE
            row.border = EmptyBorder(3, 2, 3, 2)
            row.alignmentX = Component.LEFT_ALIGNMENT
            
            val iconKind = when (type) {
                "Machines" -> "machine"
                "Pets" -> "pets"
                "Animals" -> "animals"
                "Shelters" -> if (matchingMachineName(item) != null) "machine" else "shelter"
                "Building Supplies" -> buildingImageKind(item)
                "Others" -> "non_goods"
                else -> itemImageKind(item)
            }
            val icon = Images.icon(item, iconKind, 38)
            icon.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            icon.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    when (type) {
                        "Machines" -> showMachine(item)
                        "Building Supplies" -> showBuildingSupplies(item)
                        else -> showNamed(item, type)
                    }
                }
            })
            
            val c = GridBagConstraints()
            c.gridx = 0
            c.gridy = 0
            c.insets = Insets(0, 0, 0, 7)
            c.anchor = GridBagConstraints.WEST
            c.weightx = 0.0
            row.add(icon, c)
            
            val b = JButton(Data.tr(item, chinese))
            b.horizontalAlignment = SwingConstants.LEFT
            b.isFocusPainted = false
            b.isBorderPainted = false
            b.isContentAreaFilled = false
            b.foreground = ACCENT
            b.font = Font("Dialog", Font.BOLD, 13)
            b.addActionListener {
                when (type) {
                    "Machines" -> showMachine(item)
                    "Building Supplies" -> showBuildingSupplies(item)
                    else -> showNamed(item, type)
                }
            }
            
            c.gridx = 1
            c.weightx = 1.0
            c.fill = GridBagConstraints.HORIZONTAL
            c.insets = Insets(0, 0, 0, 4)
            row.add(b, c)
            
            if (desc.isNotBlank()) {
                val x = JLabel(desc)
                x.foreground = if (emphasizeQuantity) ACCENT else MUTED
                x.font = Font("Dialog", Font.BOLD, if (emphasizeQuantity) 16 else 12)
                x.horizontalAlignment = SwingConstants.RIGHT
                x.preferredSize = Dimension(if (emphasizeQuantity) 76 else 58, 28)
                x.minimumSize = Dimension(if (emphasizeQuantity) 68 else 48, 24)
                c.gridx = 2
                c.weightx = 0.0
                c.fill = GridBagConstraints.NONE
                c.insets = Insets(0, 0, 0, 0)
                row.add(x, c)
            }
            panel.add(row)
        }
        outer.add(panel)
        outer.maximumSize = Dimension(Int.MAX_VALUE, panel.preferredSize.height + 28)
        return outer
    }

    private fun showNamed(n: String, type: String) {
        if (type == "Shelters") {
            matchingMachineName(n)?.let {
                showMachine(it)
                return
            }
        }
        val r = when (type) {
            "Animals" -> Data.animals.firstOrNull { Data.key(it["animal name"]) == Data.key(n) }
            "Fishes" -> Data.fishes.firstOrNull { Data.key(it["fish"]) == Data.key(n) }
            "Trees & Bushes" -> treeBushRows.firstOrNull { Data.key(it["name"]) == Data.key(n) }
            "Pets" -> Data.pets.firstOrNull { Data.key(it["name"]) == Data.key(n) }
            "Shelters" -> Data.shelters.firstOrNull { Data.key(it.name) == Data.key(n) }?.let { shelter ->
                Row(mapOf(
                    "name" to shelter.name,
                    "level" to shelter.unlockLevel.takeIf { it != Int.MAX_VALUE }?.toString().orEmpty(),
                    "type" to shelter.types.joinToString(" / "),
                    "shelter price" to shelter.prices.joinToString(", ")
                ))
            }
            "Sanctuary" -> Data.sanctuary.firstOrNull { Data.key(it["name"]) == Data.key(n) }
            "Others", "Non-goods" -> Data.others.firstOrNull { Data.key(it["name"]) == Data.key(n) }
            "Crops" -> Data.crops.firstOrNull { Data.key(it["name"]) == Data.key(n) }
            else -> Data.goods.firstOrNull { Data.key(it["name"]) == Data.key(n) } ?: Data.crops.firstOrNull { Data.key(it["name"]) == Data.key(n) }
        } ?: Row(mapOf("name" to n))
        showDetail(n, r, type)
    }

    private fun showFieldCrops() {
        current = "Goods"
        search.text = ""
        sortKey = "level"
        sortDescending = false
        render()
        category.selectedItem = "Crop"
        render()
    }

    private fun parseItemAmounts(value: String): List<Pair<String, String>> =
        value.split('/').mapNotNull { part ->
            Patterns.itemAmount.matchEntire(part)?.let {
                it.groupValues[2].takeIf(String::isNotBlank)?.let { item ->
                    item to it.groupValues[1]
                }
            }
        }

    private fun parseVoucherCost(value: String): List<Pair<String, String>> = parseItemAmounts(value)

    private fun buildingImageKind(building: String): String =
        if (Data.buildings.any { Data.key(it["name"]) == Data.key(building) }) "town" else "non_goods"

    private fun showBuildingSupplies(building: String) {
        current = "Tools"
        selectedToolTab = 2
        selectedSupplyBuilding = building
        search.text = ""
        render()
    }

    private fun masteryAdjustedTime(original: String): String {
        val seconds = timeValue(original)
        if (seconds < 60.0) return original
        val reducedMinutes = kotlin.math.floor(seconds * 0.85 / 60.0).toLong().coerceAtLeast(1L)
        return formatDuration(reducedMinutes * 60.0)
    }

    private fun showMachine(n: String) {
        val r = machineRows.firstOrNull { Data.key(it["name"]) == Data.key(n) } ?: Row(mapOf("name" to n))
        showDetail(n, r, "Machines")
    }

    private fun toolField(s: String): String = Data.tr(s, chinese)

    private fun levelPlots(level: Int): Int {
        val l = level.coerceAtLeast(1)
        return when {
            l == 1 -> 6
            l <= 49 -> 6 + ((l - 1) / 2) * 3
            l <= 99 -> 78 + ((l - 49) / 2) * 2
            l <= 157 -> 128 + ((l - 99) / 2)
            else -> 157 + ((l - 157) / 2)
        }
    }

    // Storage capacity grows in steps of 25 through 1000, then steps of 50.
    private fun validCapacity(c: Int): Boolean = c >= 50 && (if (c <= 1000) (c - 50) % 25 == 0 else (c - 1000) % 50 == 0)

    // Materials required per material type for the next capacity tier.
    private fun capacityMaterialPerUpgrade(from: Int): Int = if (from < 1000) ((from - 50) / 25) + 1 else 39 + ((from - 1000) / 50)

    private fun xpForLevel(level: Int): Long = when {
        level < 50 -> 0L
        level <= 500 -> 157000L + 11000L * (level - 50)
        else -> 5107000L + 20000L * (level - 500)
    }

    private fun landCalculator(): JPanel {
        val panel = JPanel().apply {
            background = BG
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = EmptyBorder(10, 12, 10, 12)
        }

        fun card(): JPanel = JPanel().apply {
            background = WHITE
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE),
                EmptyBorder(8, 12, 8, 12)
            )
            alignmentX = Component.LEFT_ALIGNMENT
        }

        fun label(text: String): JLabel = JLabel(text).apply {
            font = Font("Dialog", Font.PLAIN, 17)
            foreground = INK
            preferredSize = Dimension(190, 34)
            minimumSize = Dimension(190, 34)
            maximumSize = Dimension(190, 34)
            horizontalAlignment = SwingConstants.LEFT
        }

        fun input(text: String): JTextField = JTextField(text).apply {
            font = Font("Dialog", Font.PLAIN, 18)
            horizontalAlignment = JTextField.LEFT
            preferredSize = Dimension(132, 36)
            minimumSize = Dimension(132, 36)
            maximumSize = Dimension(132, 36)
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE), EmptyBorder(3, 9, 3, 9)
            )
        }

        fun addRow(target: JPanel, caption: String, component: JComponent) {
            val row = JPanel(FlowLayout(FlowLayout.LEFT, 8, 2)).apply {
                background = WHITE
                alignmentX = Component.LEFT_ALIGNMENT
                add(label(caption))
                add(component)
            }
            target.add(row)
        }

        val levelCard = card()
        val level = input("1")
        val levelPlotsValue = JLabel(levelPlots(1).toString()).apply {
            font = Font("Dialog", Font.BOLD, 20)
            foreground = ACCENT
            preferredSize = Dimension(132, 34)
            minimumSize = Dimension(132, 34)
            horizontalAlignment = SwingConstants.LEFT
        }
        addRow(levelCard, Data.tr("Plots by level", chinese), level)
        addRow(levelCard, Data.tr("Available plots", chinese), levelPlotsValue)
        levelCard.maximumSize = Dimension(Int.MAX_VALUE, 98)

        val harvestCard = card()
        val plots = input("6")
        val cropRows = Data.crops.filter { it["type"].equals("Crop", true) }
            .map { it["name"] }.filter { it.isNotBlank() }.distinct()
        val crop = JComboBox(cropRows.toTypedArray()).apply {
            font = Font("Dialog", Font.PLAIN, 17)
            preferredSize = Dimension(250, 36)
            minimumSize = Dimension(250, 36)
            maximumSize = Dimension(250, 36)
        }
        val target = input("100")
        addRow(harvestCard, Data.tr("Planting plots", chinese), plots)
        addRow(harvestCard, Data.tr("Crop", chinese), crop)
        addRow(harvestCard, Data.tr("Target harvest", chinese), target)
        harvestCard.maximumSize = Dimension(Int.MAX_VALUE, 136)

        val result = JPanel().apply {
            background = ThemePalette.result
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE), EmptyBorder(8, 12, 8, 12)
            )
            alignmentX = Component.LEFT_ALIGNMENT
        }

        fun readNumber(field: JTextField, fallback: Int, min: Int, max: Int): Int =
            field.text.trim().toIntOrNull()?.coerceIn(min, max) ?: fallback

        fun recalculate() {
            val plotCount = readNumber(plots, 6, 1, 999)
            val selectedName = crop.selectedItem?.toString().orEmpty()
            val row = Data.goods.firstOrNull { Data.key(name(it)) == Data.key(selectedName) }
            val cropRow = Data.crops.firstOrNull { Data.key(it["name"]) == Data.key(selectedName) }
            val seconds = timeValue(row?.get("time")?.takeIf { it.isNotBlank() } ?: cropRow?.get("time").orEmpty())
            val targetCount = readNumber(target, 100, 1, 1_000_000)
            val cycles = kotlin.math.ceil(targetCount / (plotCount * 2.0)).toLong()
            val totalSeconds = seconds * cycles
            val values = if (chinese) listOf(
                "${Data.tr("Crop", true)}：${Data.tr(selectedName, true)}",
                "${Data.tr("Growth time", true)}：${formatDuration(seconds)}",
                "${Data.tr("Harvest cycles", true)}：$cycles",
                "${Data.tr("Total time", true)}：${formatDuration(totalSeconds)}",
                "${Data.tr("Yield per cycle", true)}：${plotCount * 2}",
                Data.tr("Assumption: harvest immediately and replant immediately.", true)
            ) else listOf(
                "Crop: $selectedName",
                "Growth time: ${formatDuration(seconds)}",
                "Harvest cycles: $cycles",
                "Total time: ${formatDuration(totalSeconds)}",
                "Yield per cycle: ${plotCount * 2}",
                "Assumption: harvest immediately and replant immediately."
            )
            result.removeAll()
            values.forEachIndexed { index, value ->
                result.add(JLabel(value).apply {
                    font = Font("Dialog", if (index == 3) Font.BOLD else Font.PLAIN, 18)
                    foreground = if (index == 3) ACCENT else INK
                    alignmentX = Component.LEFT_ALIGNMENT
                    border = EmptyBorder(2, 0, 2, 0)
                })
            }
            result.maximumSize = Dimension(Int.MAX_VALUE, result.preferredSize.height + 16)
            result.revalidate()
            result.repaint()
            panel.revalidate()
        }

        fun attachNumericUpdate(field: JTextField, onUpdate: () -> Unit) {
            field.addActionListener { onUpdate() }
            field.addFocusListener(object : FocusAdapter() {
                override fun focusLost(e: FocusEvent) { onUpdate() }
            })
        }

        level.addActionListener {
            levelPlotsValue.text = levelPlots(readNumber(level, 1, 1, 999)).toString()
        }
        level.addFocusListener(object : FocusAdapter() {
            override fun focusLost(e: FocusEvent) {
                levelPlotsValue.text = levelPlots(readNumber(level, 1, 1, 999)).toString()
            }
        })
        attachNumericUpdate(plots, ::recalculate)
        attachNumericUpdate(target, ::recalculate)
        crop.addActionListener { recalculate() }

        val calculate = JButton(Data.tr("Calculate", chinese)).apply {
            font = Font("Dialog", Font.BOLD, 16)
            preferredSize = Dimension(112, 40)
            isFocusPainted = false
        }
        calculate.addActionListener { recalculate() }
        val actionRow = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            background = BG
            alignmentX = Component.LEFT_ALIGNMENT
            add(calculate)
        }

        panel.add(levelCard)
        panel.add(Box.createVerticalStrut(6))
        panel.add(harvestCard)
        panel.add(Box.createVerticalStrut(6))
        panel.add(result)
        panel.add(Box.createVerticalStrut(6))
        panel.add(actionRow)
        recalculate()
        styleCalculator(panel)
        return panel
    }

    private fun warehouseCalculator(): JPanel {
        val p = JPanel(BorderLayout(14, 14))
        p.background = BG
        p.border = EmptyBorder(16, 16, 16, 16)
        
        val form = JPanel(GridBagLayout())
        form.background = WHITE
        form.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(14, 16, 14, 16))
        
        val a = JTextField("1000")
        val b = JTextField("2000")
        val daily = JTextField("89")
        
        fun row(y: Int, l: String, c: JComponent) {
            val g = GridBagConstraints()
            g.gridy = y
            g.gridx = 0
            g.anchor = GridBagConstraints.WEST
            g.insets = Insets(5, 5, 5, 12)
            form.add(JLabel(l), g)
            g.gridx = 1
            g.weightx = 1.0
            g.fill = GridBagConstraints.HORIZONTAL
            form.add(c, g)
        }
        row(0, toolField("Current capacity"), a)
        row(1, toolField("Target capacity"), b)
        row(2, toolField("Daily materials"), daily)
        
        val out = JTextArea()
        out.isEditable = false
        out.lineWrap = true
        out.wrapStyleWord = true
        out.background = ThemePalette.result
        out.font = Font("Dialog", Font.PLAIN, 15)
        out.border = EmptyBorder(10, 10, 10, 10)
        
        fun calc() {
            val s = a.text.toIntOrNull()
            val t = b.text.toIntOrNull()
            val d = daily.text.toIntOrNull()
            
            if (s == null || t == null || d == null || d <= 0 || !validCapacity(s) || !validCapacity(t) || s >= t) {
                out.text = if (chinese) Data.tr("Invalid capacity: start at 50; use 25-step capacities through 1000, then 50-step capacities. Target must be greater.", true) else "Invalid capacity. Start at 50; use 25-step capacities through 1000, then 50-step capacities. Target must be greater."
                return
            }
            
            var cap: Int = s
            val target: Int = t
            var mats = 0L
            var ratio = 0.0
            while (cap < target) {
                val each = capacityMaterialPerUpgrade(cap)
                mats += each * 3
                ratio += (each * 3).toDouble() / cap.toDouble()
                cap = if (cap < 1000) cap + 25 else cap + 50
            }
            val days = kotlin.math.ceil(mats.toDouble() / d).toLong()
            out.text = if (chinese) {
                listOf(
                    Data.tr("Upgrade: {0} → {1}", true).replace("{0}", s.toString()).replace("{1}", t.toString()),
                    Data.tr("Total materials: {0}", true).replace("{0}", mats.toString()),
                    Data.tr("Cumulative material/capacity ratio: {0}%", true).replace("{0}", "%.1f".format(ratio * 100)),
                    Data.tr("Daily materials: {0}", true).replace("{0}", d.toString()),
                    Data.tr("Days: {0}", true).replace("{0}", days.toString())
                ).joinToString("\n")
            } else {
                "Upgrade: $s → $t\nTotal materials: $mats\nCumulative material/capacity ratio: ${"%.1f".format(ratio * 100)}%\nDaily materials: $d\nDays: $days"
            }
        }
        
        val btn = JButton(Data.tr("Calculate", chinese))
        btn.addActionListener { calc() }
        val south = JPanel(FlowLayout(FlowLayout.LEFT))
        south.background = BG
        south.add(btn)
        
        p.add(form, BorderLayout.NORTH)
        p.add(JScrollPane(out), BorderLayout.CENTER)
        p.add(south, BorderLayout.SOUTH)
        calc()
        styleCalculator(p)
        return p
    }

    private fun machineSlotCalculator(): JPanel {
        val p = JPanel(BorderLayout(14, 14))
        p.background = BG
        p.border = EmptyBorder(16, 16, 16, 16)
        
        val form = JPanel(GridBagLayout())
        form.background = WHITE
        form.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(14, 16, 14, 16))
        
        val machines = (Data.machines.map { Data.machineBase(name(it)) } + listOf("Lobster Pool", "Duck Salon", "Net Maker", "Lure Workbench"))
            .filter { it.isNotBlank() }.distinctBy { Data.key(it) }.sortedBy { Data.key(it) }
        val cb = JComboBox(machines.toTypedArray()).apply {
            font = Font("Dialog", Font.PLAIN, 17)
        }
        val cur = JSpinner(SpinnerNumberModel(2, 1, 9, 1))
        val target = JSpinner(SpinnerNumberModel(9, 1, 9, 1))
        
        fun row(y: Int, l: String, c: JComponent) {
            val g = GridBagConstraints()
            g.gridy = y
            g.gridx = 0
            g.anchor = GridBagConstraints.WEST
            g.insets = Insets(5, 5, 5, 12)
            form.add(JLabel(l), g)
            g.gridx = 1
            g.weightx = 1.0
            g.fill = GridBagConstraints.HORIZONTAL
            form.add(c, g)
        }
        row(0, toolField("Machine"), cb)
        row(1, toolField("Current slots"), cur)
        row(2, toolField("Target slots"), target)
        
        val out = JTextArea()
        out.isEditable = false
        out.background = ThemePalette.result
        out.font = Font("Dialog", Font.PLAIN, 15)
        out.border = EmptyBorder(10, 10, 10, 10)
        
        val normal = listOf(6, 9, 12, 15, 18, 21, 24)
        val special = listOf(10, 20, 45, 90, 130, 260, 415)
        val lobster = listOf(45000, 52500, 63800, 79800, 102000)
        val duck = listOf(51000, 59000, 72000, 90000, 115000)
        
        fun calc() {
            val m = cb.selectedItem?.toString().orEmpty()
            val mKey = Data.key(m)
            val c = (cur.value as Number).toInt()
            val t = (target.value as Number).toInt()
            if (t <= c) {
                out.text = Data.tr("Target slots must be greater than current slots.", chinese)
                return
            }
            var dia = 0
            var coins = 0L
            val costs = if (mKey == "net_maker" || mKey == "lure_workbench") special else normal
            val coinCosts = when (mKey) {
                "lobster_pool" -> lobster
                "duck_salon" -> duck
                else -> emptyList()
            }
            val base = if (mKey == "lobster_pool" || mKey == "duck_salon") 1 else 2
            var slot = c + 1
            while (slot <= t) {
                val idx = slot - base - 1
                if (coinCosts.isNotEmpty()) {
                    if (idx in coinCosts.indices) coins += coinCosts[idx]
                } else if (idx in costs.indices) {
                    dia += costs[idx]
                }
                slot++
            }
            out.text = if (chinese) {
                listOf(
                    Data.tr("Machine: {0}", true).replace("{0}", Data.tr(m, true)),
                    Data.tr("Slots: {0} → {1}", true).replace("{0}", c.toString()).replace("{1}", t.toString()),
                    Data.tr("Diamonds: {0}", true).replace("{0}", dia.toString()),
                    Data.tr("Coins: {0}", true).replace("{0}", coins.toString())
                ).joinToString("\n")
            } else {
                "Machine: $m\nSlots: $c → $t\nDiamonds: $dia\nCoins: $coins"
            }
        }
        
        val btn = JButton(Data.tr("Calculate", chinese))
        btn.addActionListener { calc() }
        val south = JPanel(FlowLayout(FlowLayout.LEFT))
        south.background = BG
        south.add(btn)
        
        p.add(form, BorderLayout.NORTH)
        p.add(JScrollPane(out), BorderLayout.CENTER)
        p.add(south, BorderLayout.SOUTH)
        styleCalculator(p)
        return p
    }

    private fun experienceCalculator(): JPanel {
        val p = JPanel(BorderLayout(10, 10))
        p.background = BG
        p.border = EmptyBorder(12, 14, 12, 14)
        
        val form = JPanel(GridBagLayout())
        form.background = WHITE
        form.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(12, 14, 12, 14))
        
        val start = JSpinner(SpinnerNumberModel(50, 1, 999, 1))
        val target = JSpinner(SpinnerNumberModel(60, 2, 999, 1))
        
        fun addRow(y: Int, text: String, c: JComponent) {
            val g = GridBagConstraints()
            g.gridy = y
            g.gridx = 0
            g.anchor = GridBagConstraints.WEST
            g.insets = Insets(7, 7, 7, 14)
            form.add(JLabel(text), g)
            g.gridx = 1
            g.fill = GridBagConstraints.HORIZONTAL
            g.weightx = 1.0
            form.add(c, g)
        }
        addRow(0, toolField("Start level"), start)
        addRow(1, toolField("End level"), target)
        
        val summary = JTextArea(2, 30)
        summary.isEditable = false
        summary.lineWrap = true
        summary.wrapStyleWord = true
        summary.background = ThemePalette.result
        summary.font = Font("Dialog", Font.BOLD, 17)
        summary.border = EmptyBorder(8, 12, 8, 12)
        
        val calculate = JButton(Data.tr("Calculate XP", chinese))
        
        val header = JPanel(BorderLayout(10, 8))
        header.background = BG
        val topRow = JPanel(BorderLayout(10, 0))
        topRow.background = BG
        topRow.add(form, BorderLayout.CENTER)
        val action = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0))
        action.background = BG
        action.add(calculate)
        topRow.add(action, BorderLayout.EAST)
        
        val summaryCard = JPanel(BorderLayout())
        summaryCard.background = WHITE
        summaryCard.border = BorderFactory.createLineBorder(LINE)
        summaryCard.add(summary, BorderLayout.CENTER)
        
        header.add(topRow, BorderLayout.NORTH)
        header.add(summaryCard, BorderLayout.SOUTH)
        
        val road = JPanel()
        road.background = BG
        road.layout = BoxLayout(road, BoxLayout.Y_AXIS)
        val scroll = JScrollPane(road)
        scroll.border = BorderFactory.createLineBorder(LINE)
        scroll.viewport.background = BG
        scroll.verticalScrollBar.unitIncrement = 30
        
        fun buildRoad() {
            road.removeAll()
            val grouped = Data.goods.filter { numeric(it["level"]) > 0 }.groupBy { numeric(it["level"]).toInt() }.toSortedMap()
            grouped.forEach { (lv, items) ->
                val card = JPanel(BorderLayout(0, 8))
                card.background = WHITE
                card.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(10, 12, 10, 12))
                card.alignmentX = Component.LEFT_ALIGNMENT
                val title = JLabel(if (chinese) Data.tr("Level {0} · Unlocks", true).replace("{0}", lv.toString()) else "Level $lv · Unlocks")
                title.font = Font("Dialog", Font.BOLD, 17)
                title.foreground = INK
                card.add(title, BorderLayout.NORTH)
                
                val products = JPanel(FlowLayout(FlowLayout.LEFT, 12, 7))
                products.background = WHITE
                items.sortedBy { name(it) }.forEach { item ->
                    val n = name(item)
                    val tile = JPanel(BorderLayout(6, 0))
                    tile.background = ThemePalette.tile
                    tile.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(5, 7, 5, 7))
                    tile.add(Images.icon(n, itemImageKind(n), 42), BorderLayout.WEST)
                    val jump = JLabel(Data.tr(n, chinese))
                    jump.font = Font("Dialog", Font.BOLD, 15)
                    jump.foreground = ACCENT
                    jump.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    jump.addMouseListener(object : MouseAdapter() {
                        override fun mouseClicked(e: MouseEvent) { showNamed(n, "Goods") }
                    })
                    tile.add(jump, BorderLayout.CENTER)
                    enableKeyboardActivation(tile, Data.tr(n, chinese)) { showNamed(n, "Goods") }
                    products.add(tile)
                }
                card.add(products, BorderLayout.CENTER)
                card.maximumSize = Dimension(Int.MAX_VALUE, card.preferredSize.height + 4)
                road.add(card)
                road.add(Box.createVerticalStrut(8))
            }
            road.revalidate()
            road.repaint()
        }
        
        fun calc() {
            val s = (start.value as Number).toInt()
            val t = (target.value as Number).toInt()
            if (t <= s) {
                summary.text = Data.tr("Target level must be greater than start level.", chinese)
                return
            }
            // XP for level L means the XP earned by progressing from L to L+1.
            var total = 0L
            for (level in s until t) total += xpForLevel(level)
            summary.text = if (chinese) {
                Data.tr("{0} → {1}: {2} XP required", true).replace("{0}", s.toString()).replace("{1}", t.toString()).replace("{2}", total.toString()) +
                    "\n" + Data.tr("From level {0} to {1}: {2} XP", true).replace("{0}", t.toString()).replace("{1}", (t + 1).toString()).replace("{2}", xpForLevel(t).toString())
            } else {
                "$s → $t: $total XP required\nFrom level $t to ${t + 1}: ${xpForLevel(t)} XP"
            }
        }
        
        calculate.addActionListener { calc() }
        start.addChangeListener { calc() }
        target.addChangeListener { calc() }
        
        p.add(header, BorderLayout.NORTH)
        p.add(scroll, BorderLayout.CENTER)
        buildRoad()
        calc()
        styleCalculator(p)
        return p
    }

    private data class QueueEntry(val item: Row, val qty: Int)

    private fun timePlanner(): JPanel {
        val p = JPanel(BorderLayout(10, 10))
        p.background = BG
        p.border = EmptyBorder(12, 14, 12, 14)
        
        val controls = JPanel()
        controls.background = WHITE
        controls.layout = BoxLayout(controls, BoxLayout.Y_AXIS)
        controls.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(8, 10, 8, 10))
        
        val goods = Data.goods.sortedBy { name(it) }
        val cb = JComboBox(goods.toTypedArray())
        cb.renderer = object : DefaultListCellRenderer() {
            override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean): Component {
                val c = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus) as JLabel
                if (value is Row) c.text = Data.tr(name(value), chinese)
                c.font = Font("Dialog", Font.PLAIN, 17)
                return c
            }
        }
        cb.preferredSize = Dimension(460, 50)
        cb.minimumSize = Dimension(280, 48)
        cb.maximumSize = Dimension(900, 50)
        
        val qty = JSpinner(SpinnerNumberModel(1, 1, 999, 1))
        val speed = JSpinner(SpinnerNumberModel(0, 0, 100, 1))
        val add = JButton(Data.tr("＋ Add to queue", chinese))
        
        val previewBox = JPanel(FlowLayout(FlowLayout.LEFT, 5, 0))
        previewBox.background = WHITE
        
        fun updatePreview() {
            previewBox.removeAll()
            val item = cb.selectedItem as? Row
            if (item != null) {
                val n = name(item)
                previewBox.add(Images.icon(n, itemImageKind(n), 42))
                val text = JLabel(Data.tr(n, chinese))
                text.font = Font("Dialog", Font.BOLD, 15)
                text.foreground = INK
                previewBox.add(text)
            }
            previewBox.revalidate()
            previewBox.repaint()
        }
        cb.addActionListener { updatePreview() }
        updatePreview()
        
        val chooseRow = JPanel(BorderLayout(10, 0))
        chooseRow.background = WHITE
        chooseRow.border = EmptyBorder(2, 2, 7, 2)
        val chooseLabel = JLabel(Data.tr("Choose item", chinese))
        chooseLabel.font = Font("Dialog", Font.BOLD, 16)
        chooseLabel.preferredSize = Dimension(100, 42)
        chooseRow.add(chooseLabel, BorderLayout.WEST)
        chooseRow.add(cb, BorderLayout.CENTER)
        chooseRow.add(previewBox, BorderLayout.EAST)
        
        val optionRow = JPanel(GridBagLayout())
        optionRow.background = WHITE
        optionRow.border = EmptyBorder(5, 2, 2, 2)
        
        val qtyLabel = JLabel(Data.tr("Quantity", chinese))
        qtyLabel.font = Font("Dialog", Font.BOLD, 16)
        val speedLabel = JLabel(Data.tr("Time reduction", chinese))
        speedLabel.font = Font("Dialog", Font.BOLD, 16)
        
        fun put(c: Component, x: Int, weight: Double = 0.0, fill: Int = GridBagConstraints.NONE) {
            val g = GridBagConstraints()
            g.gridx = x
            g.gridy = 0
            g.weightx = weight
            g.fill = fill
            g.anchor = GridBagConstraints.WEST
            g.insets = Insets(3, 5, 3, 10)
            optionRow.add(c, g)
        }
        put(qtyLabel, 0)
        put(qty, 1)
        put(speedLabel, 2)
        put(speed, 3)
        put(JLabel("%"), 4)
        put(add, 5)
        
        controls.add(chooseRow)
        controls.add(optionRow)
        
        val queue = mutableListOf<QueueEntry>()
        val list = JPanel()
        list.background = BG
        list.layout = BoxLayout(list, BoxLayout.Y_AXIS)
        
        val result = JTextArea()
        result.isEditable = false
        result.lineWrap = true
        result.wrapStyleWord = true
        result.background = WHITE
        result.font = Font("Dialog", Font.PLAIN, 17)
        result.border = EmptyBorder(12, 14, 12, 14)
        
        fun renderQueue() {
            list.removeAll()
            queue.forEachIndexed { i, e ->
                val n = name(e.item)
                val row = JPanel(BorderLayout(12, 4))
                row.background = WHITE
                row.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(9, 12, 9, 12))
                row.minimumSize = Dimension(400, 82)
                row.preferredSize = Dimension(700, 82)
                row.add(Images.icon(n, itemImageKind(n), 54), BorderLayout.WEST)
                
                val info = JPanel()
                info.background = WHITE
                info.layout = BoxLayout(info, BoxLayout.Y_AXIS)
                val title = JLabel("${Data.tr(n, chinese)} × ${e.qty}")
                title.font = Font("Dialog", Font.BOLD, 17)
                info.add(title)
                val source = JLabel(if (chinese) "${Data.tr("Produced at:", true)} ${Data.tr(e.item["source"], true)}" else "Produced at: ${e.item["source"]}")
                source.font = Font("Dialog", Font.PLAIN, 14)
                source.foreground = MUTED
                info.add(source)
                row.add(info, BorderLayout.CENTER)
                
                val del = JButton(Data.tr("Remove", chinese))
                del.putClientProperty("theme.primary", true)
                del.putClientProperty("theme.calculatorButton", true)
                del.font = Font("Dialog", Font.BOLD, 16)
                del.isContentAreaFilled = true
                del.isOpaque = true
                del.isFocusPainted = false
                del.addActionListener {
                    queue.removeAt(i)
                    renderQueue()
                }
                row.add(del, BorderLayout.EAST)
                applyThemeToWindow(this, row)
                list.add(row)
                list.add(Box.createVerticalStrut(7))
            }
            list.revalidate()
            list.repaint()
        }
        
        add.addActionListener {
            val selected = cb.selectedItem as? Row
            if (selected != null) {
                queue.add(QueueEntry(selected, (qty.value as Number).toInt()))
                renderQueue()
            }
        }
        
        val calculate = JButton(Data.tr("Calculate production timeline", chinese))
        calculate.addActionListener {
            val reduction = (speed.value as Number).toDouble().coerceIn(0.0, 100.0)
            val groups = queue.groupBy { it.item["source"].ifBlank { Data.tr("Unknown source", chinese) } }
            val reports = mutableListOf<String>()
            
            groups.forEach { (source, entries) ->
                var elapsed = 0.0
                val events = mutableListOf<String>()
                entries.forEach { entry ->
                    val duration = timeValue(entry.item["time"]) * (1.0 - reduction / 100.0)
                    for (index in 1..entry.qty) {
                        elapsed += duration
                        events.add("${formatDuration(elapsed)}  →  ${Data.tr(name(entry.item), chinese)} ($index/${entry.qty})")
                    }
                }
                reports.add("${Data.tr("Production location", chinese)}：${Data.tr(source, chinese)}\n${Data.tr("Total time", chinese)}：${formatDuration(elapsed)}\n${events.joinToString("\n")}")
            }
            result.text = if (reports.isEmpty()) {
                Data.tr("Choose goods and add them to the queue first.", chinese)
            } else {
                reports.joinToString("\n\n────────────────────\n\n")
            }
            result.caretPosition = 0
        }
        
        val queueScroll = JScrollPane(list)
        bindPageNavigation(queueScroll)
        queueScroll.border = null
        queueScroll.viewport.background = BG
        queueScroll.verticalScrollBar.unitIncrement = 28
        
        val resultScroll = JScrollPane(result)
        bindPageNavigation(resultScroll)
        resultScroll.border = null
        resultScroll.verticalScrollBar.unitIncrement = 28
        
        val center = JSplitPane(JSplitPane.VERTICAL_SPLIT, queueScroll, resultScroll)
        center.resizeWeight = .58
        center.border = null
        center.dividerSize = 8
        
        val bottom = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0))
        bottom.background = BG
        bottom.add(calculate)
        
        p.add(controls, BorderLayout.NORTH)
        p.add(center, BorderLayout.CENTER)
        p.add(bottom, BorderLayout.SOUTH)
        styleCalculator(p)
        return p
    }

    private fun formatDuration(seconds: Double): String {
        var s = seconds.toLong().coerceAtLeast(0)
        val d = s / 86400
        s %= 86400
        val h = s / 3600
        s %= 3600
        val m = s / 60
        return if (chinese) {
            buildString {
                if (d > 0) append("$d${Data.tr("days", true)} ")
                if (h > 0 || d > 0) append("$h${Data.tr("hours", true)} ")
                append("$m${Data.tr("minutes", true)}")
            }
        } else {
            buildString {
                if (d > 0) append("${d}d ")
                if (h > 0 || d > 0) append("${h}h ")
                append("${m}m")
            }
        }
    }

    // Handle spinners separately so their arrow buttons keep their native dimensions,
    // preventing the editor from being squeezed.
    private fun styleCalculator(root: JComponent) {
        fun stylePrimaryButton(btn: JButton) {
            btn.putClientProperty("theme.primary", true)
            btn.putClientProperty("theme.calculatorButton", true)
            btn.font = Font("Dialog", Font.BOLD, 18)
            btn.foreground = Color(255, 255, 255)
            btn.background = ThemePalette.primaryButton
            btn.isOpaque = true
            btn.isContentAreaFilled = true
            btn.isFocusPainted = false
            btn.border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(if (darkMode) Color(73, 128, 180) else Color(0, 65, 132), 1, true),
                EmptyBorder(10, 20, 10, 20)
            )
            btn.preferredSize = Dimension(btn.preferredSize.width.coerceAtLeast(128), btn.preferredSize.height.coerceAtLeast(50))
        }

        fun styleSecondaryButton(btn: JButton) {
            btn.putClientProperty("theme.primary", false)
            btn.putClientProperty("theme.calculatorButton", true)
            btn.font = Font("Dialog", Font.BOLD, 15)
            btn.foreground = INK
            btn.background = ThemePalette.button
            btn.isOpaque = true
            btn.isContentAreaFilled = true
            btn.isFocusPainted = false
            btn.preferredSize = Dimension(btn.preferredSize.width.coerceAtLeast(88), btn.preferredSize.height.coerceAtLeast(40))
        }
        
        fun apply(c: Component) {
            when (c) {
                is JScrollPane -> bindPageNavigation(c)
                is JSpinner -> {
                    c.font = Font("Dialog", Font.PLAIN, 19)
                    c.preferredSize = Dimension(c.preferredSize.width.coerceAtLeast(170), 52)
                    c.minimumSize = Dimension(150, 48)
                    (c.editor as? JSpinner.DefaultEditor)?.let { ed ->
                        ed.textField.font = Font("Dialog", Font.PLAIN, 19)
                        ed.textField.horizontalAlignment = JTextField.CENTER
                        ed.textField.border = EmptyBorder(0, 6, 0, 6)
                        ed.textField.minimumSize = Dimension(56, 32)
                        ed.textField.preferredSize = Dimension(72, 32)
                    }
                    return // Keep the spinner arrow buttons native.
                }
                is JButton -> if (c.getClientProperty("theme.primary") == false) {
                    styleSecondaryButton(c)
                } else {
                    stylePrimaryButton(c)
                }
                is JComboBox<*> -> {
                    c.font = Font("Dialog", Font.PLAIN, 19)
                    c.background = ThemePalette.input
                    c.foreground = INK
                    c.isOpaque = true
                    c.putClientProperty("theme.calculatorControl", true)
                    c.preferredSize = Dimension(c.preferredSize.width.coerceAtLeast(260), 52)
                    c.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ThemePalette.controlBorder, 1, true), EmptyBorder(5, 9, 5, 9))
                    c.renderer = object : DefaultListCellRenderer() {
                        override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean): Component {
                            val display = when (value) {
                                is Row -> Data.tr(name(value), chinese)
                                null -> ""
                                else -> Data.tr(value.toString(), chinese)
                            }
                            return super.getListCellRendererComponent(list, display, index, isSelected, cellHasFocus).also {
                                it.background = if (isSelected) ThemePalette.selection else ThemePalette.input
                                it.foreground = if (isSelected) ThemePalette.selectionText else INK
                            }
                        }
                    }
                }
                is JTextField -> {
                    c.font = Font("Dialog", Font.PLAIN, 19)
                    c.preferredSize = Dimension(c.preferredSize.width.coerceAtLeast(180), 50)
                    c.background = ThemePalette.input
                    c.foreground = INK
                    c.caretColor = INK
                    c.putClientProperty("theme.calculatorControl", true)
                    c.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ThemePalette.controlBorder, 1, true), EmptyBorder(6, 9, 6, 9))
                }
                is JTextArea -> c.font = Font("Dialog", Font.PLAIN, 19)
                is JLabel -> if (c.font.size < 16) c.font = Font("Dialog", Font.PLAIN, 17)
                is JTabbedPane -> c.font = Font("Dialog", Font.BOLD, 17)
            }
            if (c is Container) c.components.forEach { apply(it) }
        }
        apply(root)
    }

    private fun buildingSuppliesPanel(): JComponent {
        val root = JPanel(BorderLayout(12, 0))
        root.background = BG
        root.border = EmptyBorder(14, 14, 14, 14)

        val list = JPanel()
        list.background = BG
        list.layout = BoxLayout(list, BoxLayout.Y_AXIS)
        val listScroll = JScrollPane(list)
        bindPageNavigation(listScroll)
        listScroll.border = BorderFactory.createEmptyBorder()
        listScroll.viewport.background = BG
        listScroll.verticalScrollBar.unitIncrement = 36
        listScroll.preferredSize = Dimension(270, 0)

        val detail = JPanel(BorderLayout(0, 10))
        detail.background = BG
        val detailScroll = JScrollPane(detail)
        bindPageNavigation(detailScroll)
        detailScroll.border = BorderFactory.createEmptyBorder()
        detailScroll.viewport.background = BG
        detailScroll.verticalScrollBar.unitIncrement = 36

        val supplies = Data.buildingSupplies
        val selected = supplies.firstOrNull { Data.key(it.name) == Data.key(selectedSupplyBuilding) }
            ?: supplies.firstOrNull()
        selectedSupplyBuilding = selected?.name.orEmpty()

        fun renderDetails(supply: BuildingSupply?) {
            detail.removeAll()
            if (supply == null) {
                val empty = JLabel(Data.tr("No building supply data found.", chinese), SwingConstants.CENTER)
                empty.foreground = MUTED
                detail.add(empty, BorderLayout.CENTER)
            } else {
                val header = JPanel(FlowLayout(FlowLayout.LEFT, 12, 4))
                header.background = BG
                header.add(Images.icon(supply.name, buildingImageKind(supply.name), 70))
                val title = JLabel(Data.tr(supply.name, chinese))
                title.font = Font("Dialog", Font.BOLD, 24)
                title.foreground = INK
                header.add(title)
                detail.add(header, BorderLayout.NORTH)

                val content = JPanel(BorderLayout(0, 8))
                content.background = BG
                val heading = JLabel(Data.tr("Required materials", chinese))
                heading.font = Font("Dialog", Font.BOLD, 15)
                heading.foreground = MUTED
                content.add(heading, BorderLayout.NORTH)

                val cards = JPanel(WrapLayout(FlowLayout.LEFT, 12, 12))
                cards.background = BG
                supply.materials.forEach { material ->
                    val card = FluentTile(BorderLayout(0, 4))
                    card.background = WHITE
                    card.border = EmptyBorder(9, 9, 9, 9)
                    card.preferredSize = Dimension(156, 166)
                    val icon = Images.icon(material.name, "non_goods", 92)
                    val labels = JPanel()
                    labels.background = WHITE
                    labels.layout = BoxLayout(labels, BoxLayout.Y_AXIS)
                    val nameLabel = JLabel(Data.tr(material.name, chinese), SwingConstants.CENTER)
                    nameLabel.foreground = ACCENT
                    nameLabel.font = Font("Dialog", Font.BOLD, 14)
                    nameLabel.alignmentX = Component.CENTER_ALIGNMENT
                    labels.add(nameLabel)
                    if (material.quantity.isNotBlank()) {
                        val quantity = JLabel("× ${material.quantity}", SwingConstants.CENTER)
                        quantity.foreground = MUTED
                        quantity.alignmentX = Component.CENTER_ALIGNMENT
                        labels.add(quantity)
                    }
                    card.add(icon, BorderLayout.CENTER)
                    card.add(labels, BorderLayout.SOUTH)
                    card.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    enableKeyboardActivation(card, Data.tr(material.name, chinese)) {
                        showNamed(material.name, "Others")
                    }
                    val openMaterial = object : MouseAdapter() {
                        override fun mouseClicked(e: MouseEvent) { showNamed(material.name, "Others") }
                    }
                    fun attach(component: Component) {
                        component.addMouseListener(openMaterial)
                        if (component is Container) component.components.forEach(::attach)
                    }
                    attach(card)
                    cards.add(card)
                }
                content.add(cards, BorderLayout.CENTER)
                detail.add(content, BorderLayout.CENTER)
            }
            detail.revalidate()
            detail.repaint()
        }

        fun refreshList() {
            list.removeAll()
            if (supplies.isEmpty()) {
                val empty = JLabel(Data.tr("No building supply data found.", chinese))
                empty.foreground = MUTED
                empty.border = EmptyBorder(10, 8, 10, 8)
                list.add(empty)
            }
            supplies.forEach { supply ->
                val isSelected = Data.key(supply.name) == Data.key(selectedSupplyBuilding)
                val row = JPanel(BorderLayout(6, 0))
                row.background = if (isSelected) ThemePalette.selection else BG
                row.border = BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(if (isSelected) ACCENT else LINE),
                    EmptyBorder(5, 6, 5, 6)
                )
                row.maximumSize = Dimension(Int.MAX_VALUE, 52)
                val icon = Images.icon(supply.name, buildingImageKind(supply.name), 38)
                val button = JButton(Data.tr(supply.name, chinese))
                button.horizontalAlignment = SwingConstants.LEFT
                button.isFocusPainted = false
                button.isBorderPainted = false
                button.isContentAreaFilled = false
                button.foreground = if (isSelected) ACCENT else INK
                button.font = Font("Dialog", if (isSelected) Font.BOLD else Font.PLAIN, 14)
                row.add(icon, BorderLayout.WEST)
                row.add(button, BorderLayout.CENTER)
                val select = {
                    selectedSupplyBuilding = supply.name
                    refreshList()
                    renderDetails(supply)
                }
                button.addActionListener { select() }
                icon.addMouseListener(object : MouseAdapter() {
                    override fun mouseClicked(e: MouseEvent) { select() }
                })
                row.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                row.addMouseListener(object : MouseAdapter() {
                    override fun mouseClicked(e: MouseEvent) { select() }
                })
                list.add(row)
                list.add(Box.createVerticalStrut(5))
            }
            list.revalidate()
            list.repaint()
        }

        refreshList()
        renderDetails(selected)
        root.add(listScroll, BorderLayout.WEST)
        root.add(detailScroll, BorderLayout.CENTER)
        return root
    }

    private fun toolsPanel(): JComponent {
        val tabs = JTabbedPane()
        tabs.addTab(Data.tr("Land calculator", chinese), landCalculator())
        tabs.addTab(Data.tr("Warehouse upgrade days", chinese), warehouseCalculator())
        tabs.addTab(
            Data.tr("Building material uses", chinese),
            buildingSuppliesPanel()
        )
        tabs.addTab(Data.tr("Machine slot calculator", chinese), machineSlotCalculator())
        tabs.addTab(Data.tr("Experience level", chinese), experienceCalculator())
        tabs.addTab(Data.tr("Time calculator", chinese), timePlanner())
        installThemedTabbedPaneUI(tabs)
        if (selectedToolTab in 0 until tabs.tabCount) tabs.selectedIndex = selectedToolTab
        tabs.addChangeListener { selectedToolTab = tabs.selectedIndex }
        return tabs
    }
}

fun main() {
    System.setProperty("awt.useSystemAAFontSettings", "on")
    System.setProperty("swing.aatext", "true")
    SwingUtilities.invokeLater {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
        } catch (_: Exception) {
        }
        val base = Font("Dialog", Font.PLAIN, 18)
        listOf(
            "Label.font", "Button.font", "ComboBox.font", "TextField.font", 
            "TextArea.font", "Spinner.font", "TabbedPane.font", "List.font", 
            "CheckBox.font", "RadioButton.font", "OptionPane.messageFont"
        ).forEach { UIManager.put(it, base) }
        App().isVisible = true
    }
}
