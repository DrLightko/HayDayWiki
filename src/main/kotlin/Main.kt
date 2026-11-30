import java.awt.*
import java.awt.event.*
import java.io.File
import java.lang.ref.SoftReference
import java.nio.file.Files
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import javax.swing.*
import javax.swing.border.EmptyBorder
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import kotlin.math.max

private val BG = Color(244, 248, 252)
private val NAV = Color(239, 246, 253)
private val WHITE = Color.WHITE
private val INK = Color(32, 45, 59)
private val MUTED = Color(103, 119, 136)
private val GREEN = Color(0, 120, 212)
private val LINE = Color(218, 230, 242)
private val ACCENT = Color(0, 92, 180)
private val ACCENT_SOFT = Color(218, 234, 250)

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
            g.color = if (active) ACCENT_SOFT else Color(229, 240, 251)
            g.fillRoundRect(0, 0, width, height, 14, 14)
        }
        g.dispose()
        super.paintComponent(graphics)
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
        g.color = LINE
        g.drawRoundRect(0, 0, width - 1, height - 1, 16, 16)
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
            g.color = Color(230, 242, 254)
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
            g.color = Color(230, 242, 254)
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

object Data {
    private fun dataFile(name: String): File {
        val candidates = listOf(File("data/$name"), File("src/main/resources/data/$name"), File("HayDayWiki/src/main/resources/data/$name"))
        return candidates.firstOrNull { it.exists() } ?: File("src/main/resources/data/$name")
    }

    fun csv(name: String): List<Row> {
        val f = dataFile(name)
        val raw = if (f.exists()) {
            runCatching { f.readText() }.getOrNull()
        } else {
            javaClass.getResourceAsStream("/data/$name")?.bufferedReader()?.use { it.readText() }
        }
        val lines = raw?.lines() ?: return emptyList()
        if (lines.isEmpty()) return emptyList()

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
        val f = dataFile(name)
        if (f.exists()) return runCatching { f.readText() }.getOrNull()
        return javaClass.getResourceAsStream("/data/$name")?.bufferedReader()?.use { it.readText() }
    }

    val zh: Map<String, String> by lazy {
        val s = readResource("translations.json") ?: return@lazy emptyMap()
        val block = s.substringAfter("\"zh\"", "").substringAfter("{", "").substringBeforeLast("}", "")
        Regex("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"").findAll(block).associate { it.groupValues[1] to it.groupValues[2] }
    }

    val goods = csv("hayday_goods.csv")
    val crops = csv("hayday_crops_list.csv")
    val animalGoods = csv("hayday_animal_goods.csv")
    val machines = csv("hayday_machines.csv")
    val animals = csv("hayday_animals.csv")
    val pets = csv("hayday_pets.csv")
    val fish = csv("hayday_fish.csv")
    val trees = csv("hayday_treesnbush.csv")
    val sanctuary = csv("hayday_sanctuary_animals.csv")
    val buildings = csv("hayday_service_buildings.csv")
    val mastery = csv("hayday_masteries.csv")

    fun key(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    // 缓存翻译结果：render 期间会被调用数千次，避免重复跑正则 + map 查找
    private val trCache = ConcurrentHashMap<String, String>()
    fun tr(s: String, cn: Boolean): String = if (!cn) s else trCache.computeIfAbsent(s) { key(it).let { k -> zh[k] ?: it } }

    fun parseNeeds(s: String): List<Pair<String, String>> = 
        Regex("([^()]+)\\(([^)]+)\\)").findAll(s).map { it.groupValues[1].trim() to it.groupValues[2].trim() }.toList()

    private val needsIndex: Map<String, List<Pair<String, String>>> by lazy { 
        goods.associate { it["name"].lowercase() to parseNeeds(it["needs"]) } 
    }

    private val outputIndex: Map<String, List<String>> by lazy {
        val map = linkedMapOf<String, MutableList<String>>()
        goods.forEach { g ->
            parseNeeds(g["needs"]).forEach { (ingredient, _) ->
                map.getOrPut(ingredient.lowercase()) { mutableListOf() }.add(g["name"])
            }
        }
        map.mapValues { it.value.distinct() }
    }

    fun ingredients(n: String): List<Row> = 
        needsIndex[n.lowercase()].orEmpty().map { (item, qty) -> Row(mapOf("product" to n, "ingredient" to item, "quantity" to qty)) }

    fun outputs(n: String): List<String> = 
        outputIndex[n.lowercase()].orEmpty().filter { !it.equals(n, true) }

    fun machineBase(s: String) = s.replace(Regex("\\s*\\(\\d+\\)$"), "").trim()

    // 预建索引：categoryMatch / queryCategoryMatch 中每次查表即可，避免线性扫描整表
    val cropByName: Map<String, Row> by lazy { crops.associateBy { it["name"].lowercase() } }
    val treeProductByName: Map<String, Row> by lazy { trees.associateBy { it["product"].lowercase() } }
    val animalGoodNames: Set<String> by lazy { animalGoods.map { it["name"].lowercase() }.toSet() }
}

object Images {
    private val extensions = setOf("png", "jpg", "jpeg", "gif", "bmp", "webp")
    private val categories = listOf("machine", "goods", "crops", "animals", "pets", "fish", "sanctuary", "town", "non_goods", "fish_spots", "pet_housing", "animal_housing")
    private val roots = categories.map { File("image/$it") }

    private fun norm(s: String) = s.lowercase().replace(Regex("\\.(png|jpg|jpeg|gif|bmp|webp)$"), "").replace(Regex("[^a-z0-9]"), "")

    @Volatile
    private var indexed = false
    private val fileIndex = linkedMapOf<String, MutableList<File>>()

    private val imageMappings: Map<String, String> by lazy { 
        Data.csv("image_map.csv").associate { (it["name"].lowercase() + "|" + it["category"].lowercase()) to it["file"] } 
    }

    private val executor = Executors.newFixedThreadPool(4) { r -> Thread(r, "HayDay-ImageLoader").apply { isDaemon = true } }

    private val iconCache = object : LinkedHashMap<String, ImageIcon>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageIcon>?) = size > 620
    }

    private val pending = ConcurrentHashMap<String, CompletableFuture<ImageIcon?>>()
    private val pageGeneration = AtomicInteger(0)

    fun beginPage() {
        pageGeneration.incrementAndGet()
    }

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
                runCatching {
                    root.walkTopDown().filter { it.isFile && it.extension.lowercase() in extensions }.forEach { f ->
                        fileIndex.getOrPut(norm(f.nameWithoutExtension)) { mutableListOf() }.add(f)
                    }
                }
            }
            indexed = true
        }
    }

    private fun find(name: String, kind: String): File? {
        val k = kind.lowercase().replace(' ', '_')
        val mapped = imageMappings[name.lowercase() + "|" + kind.lowercase()] ?: imageMappings[name.lowercase() + "|"]
        if (!mapped.isNullOrBlank()) {
            listOf(File(mapped), File("image/$k/$mapped"), File("image/$kind/$mapped")).firstOrNull { it.isFile }?.let { return it }
        }
        val target = norm(name)
        val directRoots = roots.filter { it.name.equals(k, true) } + roots.filter { it.name.equals(kind, true) }
        val snake = name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        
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
        candidates.firstOrNull { it.parentFile.name.equals(k, true) || it.parentFile.name.equals(kind, true) }?.let { return it }
        candidates.firstOrNull()?.let { return it }
        
        val aliases = listOf(target, "item$target", "product$target", "${target}icon", "${target}img")
        for (a in aliases) {
            val found = fileIndex[a].orEmpty()
            found.firstOrNull { it.parentFile.name.equals(k, true) || it.parentFile.name.equals(kind, true) }?.let { return it }
            found.firstOrNull()?.let { return it }
        }
        return fileIndex.entries.firstOrNull { (key, _) ->
            key.removePrefix("item").removePrefix("product").removeSuffix("icon").removeSuffix("img").replace(Regex("[0-9]+$"), "") == target
        }?.value?.firstOrNull()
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
        if (icon != null) synchronized(iconCache) { iconCache[key] = icon }
        return icon
    }

    fun photo(name: String, kind: String, width: Int, height: Int): JComponent {
        val view = AsyncPhotoView(width, height)
        val generation = pageGeneration.get()
        val taskKey = "$generation|" + norm(name) + "|" + kind + "|photo|$width|$height"
        val future = pending.computeIfAbsent(taskKey) {
            CompletableFuture.supplyAsync({
                if (generation != pageGeneration.get()) null else {
                    val file = resolve(name, kind)
                    if (file != null) loadPhoto(file, width * 2, height * 2) else null
                }
            }, executor)
        }
        future.whenComplete { ic, _ ->
            pending.remove(taskKey, future)
            SwingUtilities.invokeLater { view.setLoaded(ic?.image) }
        }
        return view
    }

    fun icon(name: String, kind: String, size: Int): JComponent {
        val fallback = if (kind == "machine") "⚙" else if (kind == "fish_spots") "🎣" else "✿"
        val view = AsyncIconView(size, fallback)
        val generation = pageGeneration.get()
        val taskKey = "$generation|" + norm(name) + "|" + kind
        val future = pending.computeIfAbsent(taskKey) {
            CompletableFuture.supplyAsync({
                if (generation != pageGeneration.get()) null else {
                    val file = resolve(name, kind)
                    if (file != null) loadIcon(file, 256) else null
                }
            }, executor)
        }
        future.whenComplete { ic, _ ->
            pending.remove(taskKey, future)
            SwingUtilities.invokeLater { view.setLoaded(ic?.image) }
        }
        return view
    }
}

class App : JFrame("Hay Day Wiki") {
    private var chinese = false
    private var updatingFilters = false
    private var current = "Goods"
    private val search = JTextField()
    private val category = JComboBox<String>()
    private val body = JPanel(BorderLayout())
    private val status = JLabel("Ready")
    private val brandSub = JLabel("百科全书")
    private val navButtons = linkedMapOf<String, FluentNavButton>()
    private var sortKey = "name"
    private var sortDescending = false
    private val nav = listOf("Goods", "Machines", "Pets", "Animals", "Fish", "Trees & Bushes", "Sanctuary", "Town", "Non-goods", "Tools")
    private var sortFields = listOf("name" to "Name")
    private var filterField = ""
    private val sortBar = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
    private val main = JPanel(BorderLayout())
    private val searchDebounce = Timer(180) { render() }

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        minimumSize = Dimension(1080, 720)
        size = Dimension(1500, 960)
        contentPane.background = BG
        
        val root = JPanel(BorderLayout())
        root.background = BG
        contentPane.add(root)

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
        navPanel.layout = GridLayout(nav.size, 1, 0, 3)
        navPanel.border = EmptyBorder(4, 0, 4, 0)
        val glyphs = listOf("▦", "⚙", "♥", "♟", "♧", "❀", "♜", "⌂", "▤", "⌘")
        nav.forEachIndexed { idx, n ->
            val b = FluentNavButton("${glyphs[idx]}    ${label(n)}")
            b.font = Font("Dialog", Font.BOLD, 19)
            b.foreground = INK
            b.margin = Insets(0, 8, 0, 8)
            b.border = EmptyBorder(0, 16, 0, 8)
            b.preferredSize = Dimension(214, 58)
            b.minimumSize = Dimension(214, 54)
            b.maximumSize = Dimension(Int.MAX_VALUE, Int.MAX_VALUE)
            b.alignmentX = Component.LEFT_ALIGNMENT
            b.addActionListener {
                current = n
                sortKey = "name"
                sortDescending = false
                render()
            }
            navButtons[n] = b
            navPanel.add(b)
        }
        val navScroll = JScrollPane(navPanel)
        navScroll.border = null
        navScroll.horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
        navScroll.verticalScrollBarPolicy = ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
        navScroll.verticalScrollBar.unitIncrement = 24
        navScroll.verticalScrollBar.blockIncrement = 96
        navScroll.viewport.background = NAV
        side.add(navScroll, BorderLayout.CENTER)
        
        val lang = JButton("🌐   English / 中文")
        lang.horizontalAlignment = SwingConstants.LEFT
        lang.isFocusPainted = false
        lang.addActionListener {
            chinese = !chinese
            render()
        }
        lang.alignmentX = Component.LEFT_ALIGNMENT
        side.add(lang, BorderLayout.SOUTH)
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
        search.putClientProperty("JTextField.placeholderText", if (chinese) "搜索名称或属性…" else "Search names or properties…")
        search.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(7, 10, 7, 10))
        searchRow.add(search)
        
        category.font = Font("Dialog", Font.PLAIN, 16)
        category.preferredSize = Dimension(165, 40)
        searchRow.add(category)
        top.add(searchRow)
        top.add(Box.createVerticalStrut(10))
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
        render()
    }

    private fun label(s: String): String = if (!chinese) s else mapOf(
        "Goods" to "货物图鉴", "Machines" to "生产机器", "Pets" to "宠物图鉴", "Animals" to "动物图鉴", "Fish" to "鱼类图鉴",
        "Trees & Bushes" to "果树与灌木", "Sanctuary" to "保护动物", "Town" to "小镇图鉴", "Non-goods" to "其他图鉴", "Tools" to "实用工具",
        "Name" to "名称", "Level" to "解锁等级", "Max price" to "最高价格", "Time" to "制作时间", "Source" to "来源地点",
        "XP" to "经验值", "All categories" to "全部类别", "Crop" to "农作物", "Bush" to "灌木", "Tree" to "果树",
        "Animal product" to "畜产品", "Product" to "加工商品"
    )[s] ?: s

    private fun fieldLabel(k: String): String {
        val key = k.lowercase().replace(".", "")
        val en = mapOf(
            "name" to "Name", "level" to "Unlock level", "max price" to "Max price", "time" to "Production time",
            "source" to "Source location", "source location" to "Source location", "xp" to "Experience", "exp" to "Experience",
            "needs" to "Ingredients", "per boat crate" to "Per boat crate", "duration" to "Growth time",
            "growth time" to "Growth time", "type" to "Type", "size" to "Size", "plantprice" to "Plant price",
            "product" to "Product", "main lure" to "Main bait", "other lure" to "Alternative bait", "circle size" to "Circle size",
            "spot" to "Fishing spot", "weight class" to "Weight class", "exp." to "Experience", "unlock order" to "Unlock order",
            "plant price" to "Plant price", "reputation" to "Reputation", "machine count" to "Quantity", "voucher cost" to "Voucher cost",
            "voucher sort" to "Voucher cost", "housing" to "Housing", "housing image" to "Housing image", "price sort" to "Price",
            "price" to "Price", "quantity" to "Quantity", "fruit growth time" to "Fruit growth time"
        )
        val zh = mapOf(
            "name" to "名称", "level" to "解锁等级", "max price" to "最高价格", "time" to "制作时间", "source" to "来源地点",
            "source location" to "来源地点", "xp" to "经验值", "exp" to "经验值", "needs" to "原材料", "per boat crate" to "每船货箱",
            "duration" to "生长时间", "growth time" to "生长时间", "type" to "类型", "size" to "占地", "plantprice" to "种植价格",
            "product" to "产物", "main lure" to "主要鱼饵", "other lure" to "备用鱼饵", "circle size" to "鱼圈大小", "spot" to "钓鱼地点",
            "weight class" to "重量类别", "unlock order" to "解锁顺序", "plant price" to "种植价格", "reputation" to "声望",
            "machine count" to "数量", "voucher cost" to "票券花费", "voucher sort" to "票券花费", "housing" to "居所",
            "housing image" to "居所图片", "price sort" to "价格", "price" to "价格", "quantity" to "数量", "fruit growth time" to "果实生长时间"
        )
        return (if (chinese) zh[key] else en[key]) ?: k.replaceFirstChar { it.uppercase() }
    }

    private fun pageTitle() = label(current)

    private fun setCategories() {
        updatingFilters = true
        val opts = when (current) {
            "Goods" -> listOf("All categories", "Crop", "Bush", "Tree", "Animal product", "Product")
            "Trees & Bushes" -> listOf("All types", "Tree", "Bush")
            "Fish" -> listOf("All spots", "Any") + Data.fish.map { it["spot"] }.flatMap { spotValues(it) }.filter { it.startsWith("Spot ", true) }.distinct().sortedBy { numeric(it) }
            "Animals" -> listOf("All locations") + Data.animals.map { it["source location"] }.filter { it.isNotBlank() }.distinct().sorted()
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

    private fun spotValues(s: String): List<String> {
        val v = s.trim()
        if (v.isBlank()) return emptyList()
        if (v.contains("any", true)) return listOf("Any")
        return Regex("Spot\\s*#?([0-9]+)", RegexOption.IGNORE_CASE).findAll(v).map { "Spot ${it.groupValues[1]}" }.toList()
    }

    private fun sortFieldsForPage(): List<Pair<String, String>> = when (current) {
        "Goods" -> listOf("name" to "Name", "level" to "Unlock level", "max price" to "Max price", "time" to "Production time", "source" to "Source location", "xp" to "Experience")
        "Machines" -> listOf("name" to "Name", "size" to "Footprint", "quantity" to "Quantity", "time" to "Production time", "level" to "Unlock level")
        "Pets" -> listOf("name" to "Name", "level" to "Unlock level", "voucher sort" to "Voucher cost", "housing" to "Housing")
        "Animals" -> listOf("name" to "Name", "level" to "Unlock level", "growth time" to "Growth time", "source location" to "Source location", "price sort" to "Price", "housing" to "Housing")
        "Fish" -> listOf("fish" to "Name", "spot" to "Fishing spot", "main lure" to "Main bait", "exp." to "Experience")
        "Trees & Bushes" -> listOf("name" to "Name", "type" to "Type", "plantprice" to "Plant price", "growth time" to "Fruit growth time")
        "Sanctuary" -> listOf("name" to "Name", "unlock order" to "Unlock order")
        "Town" -> listOf("name" to "Name", "reputation" to "Reputation")
        else -> listOf("name" to "Name", "category" to "Category", "level" to "Unlock level")
    }

    private fun render() {
        Images.beginPage()
        search.putClientProperty("JTextField.placeholderText", if (chinese) "搜索名称或属性…" else "Search names or properties…")
        brandSub.text = if (chinese) "百科全书" else "Encyclopedia"
        setCategories()
        
        navButtons.forEach { (n, b) ->
            b.putClientProperty("active", n == current)
            b.foreground = if (n == current) ACCENT else INK
            val glyph = listOf("🍩", "🏠", "🐱", "🐄", "🐟", "🌳", "🐬", "🏠", "💎", "💼")[listOf("Goods", "Machines", "Pets", "Animals", "Fish", "Trees & Bushes", "Sanctuary", "Town", "Non-goods", "Tools").indexOf(n)]
            b.text = "$glyph    ${label(n)}"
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
                val title = if (chinese) {
                    if (current == "Trees & Bushes" && key == "growth time") "果实生长时间" else fieldLabel(key)
                } else en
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
        
        val countText = if (current == "Tools") "6 ${if (chinese) "项工具" else "tools"}" else "${pageRows.size} ${if (chinese) "条记录" else "records"}"
        status.text = "${pageTitle()}   •   $countText"
        
        sortBar.revalidate()
        sortBar.repaint()
        body.revalidate()
        body.repaint()
    }

    private fun rowsForPage(): List<Row> = when (current) {
        "Goods" -> Data.goods
        "Machines" -> Data.machines.groupBy { Data.machineBase(it["name"]) }.map { (n, g) ->
            Row(g.first().values + mapOf(
                "name" to n,
                "quantity" to (g.firstOrNull { it["quantity"].isNotBlank() }?.get("quantity").orEmpty()),
                "machine count" to g.size.toString(),
                "variants" to g.joinToString(" | ") { it["name"] + " — " + it["level"] + " — " + it["max price"] }
            ))
        }
        "Pets" -> Data.pets
        "Animals" -> Data.animals
        "Fish" -> Data.fish
        "Trees & Bushes" -> Data.trees
        "Sanctuary" -> Data.sanctuary.mapIndexed { i, r -> Row(r.values + mapOf("unlock order" to (r["unlock order"].ifBlank { (i + 1).toString() }))) }
        "Town" -> Data.buildings
        else -> Data.csv("non_goods.csv")
    }

    private fun name(r: Row) = listOf("name", "product", "fish", "fruit", "building", "animal", "pet").firstNotNullOfOrNull { r[it].takeIf { s -> s.isNotBlank() } } ?: "Unknown"

    // 统一 crops 判定，避免 itemImageKind / kindFor 各自重复线性查找
    private fun isCropName(n: String) = Data.cropByName.containsKey(n.lowercase())
    private fun itemImageKind(name: String) = if (isCropName(name)) "crops" else "goods"

    private fun kindFor(name: String, type: String) = when (type) {
        "Machines" -> "machine"
        "Goods" -> if (isCropName(name)) "crops" else "goods"
        "Pets" -> "pets"
        "Animals" -> "animals"
        "Fish" -> "fish"
        "Trees & Bushes" -> "crops"
        "Sanctuary" -> "sanctuary"
        "Town" -> "town"
        else -> "non_goods"
    }

    private fun categoryMatch(r: Row, n: String): Boolean {
        val c = category.selectedItem?.toString() ?: return true
        if (c.startsWith("All ")) return true
        
        if (current == "Goods") {
            val crop = Data.cropByName[n.lowercase()]
            val plant = Data.treeProductByName[n.lowercase()]
            val animal = n.lowercase() in Data.animalGoodNames
            return when (c) {
                "Crop" -> crop != null && crop["type"].equals("Crop", true)
                "Bush" -> plant?.get("type")?.equals("bush", true) == true
                "Tree" -> plant?.get("type")?.equals("tree", true) == true
                "Animal product" -> animal
                "Product" -> crop == null && plant == null && !animal
                else -> true
            }
        }
        if (current == "Trees & Bushes") return r["type"].equals(c, true)
        if (current == "Animals") return r["source location"].equals(c, true)
        if (current == "Fish") {
            val selected = category.selectedItem?.toString() ?: return true
            val spots = spotValues(r["spot"])
            return if (selected == "Any") spots.contains("Any") else spots.contains(selected) || spots.contains("Any")
        }
        return true
    }

    private fun queryCategoryMatch(n: String, q: String): Boolean {
        val crop = Data.cropByName[n.lowercase()]
        val plant = Data.treeProductByName[n.lowercase()]
        val animal = n.lowercase() in Data.animalGoodNames
        return when {
            q.contains("crop") || q.contains("作物") -> crop != null && crop["type"].equals("Crop", true)
            q.contains("bush") || q.contains("灌木") -> plant?.get("type")?.equals("bush", true) == true
            q.contains("tree") || q.contains("果树") -> plant?.get("type")?.equals("tree", true) == true
            q.contains("animal product") || q.contains("畜产品") -> animal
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
                "source", "source location" -> a[sortKey].compareTo(b[sortKey], true)
                "time", "duration", "growth time" -> timeValue(a[sortKey]).compareTo(timeValue(b[sortKey]))
                "type", "main lure" -> a[sortKey].compareTo(b[sortKey], true)
                "spot" -> spotOrder(a["spot"]).compareTo(spotOrder(b["spot"]))
                "plantprice", "price sort", "voucher sort" -> numeric(a[sortKey]).compareTo(numeric(b[sortKey]))
                "size" -> areaValue(a["size"]).compareTo(areaValue(b["size"]))
                "housing" -> a["housing"].compareTo(b["housing"], true)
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
            
            val meta = when (type) {
                "Pets" -> listOf(
                    r["voucher cost"].takeIf { it.isNotBlank() }?.let { "🎟 $it" },
                    r["housing"].takeIf { it.isNotBlank() }?.let { "⌂ ${Data.tr(it, chinese)}" }
                ).filterNotNull()
                "Animals" -> listOf(
                    r["price"].takeIf { it.isNotBlank() }?.let { "$it" },
                    r["housing"].takeIf { it.isNotBlank() }?.let { "⌂ ${Data.tr(it, chinese)}" }
                ).filterNotNull()
                else -> emptyList()
            }
            meta.forEach { txt ->
                val ml = JLabel(txt, SwingConstants.CENTER)
                ml.font = Font("Dialog", Font.PLAIN, 12)
                ml.foreground = MUTED
                ml.alignmentX = Component.CENTER_ALIGNMENT
                caption.add(ml)
            }
            tile.add(caption, BorderLayout.SOUTH)
            
            tile.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            val click = object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) { showDetail(n, r, type) }
                override fun mouseEntered(e: MouseEvent) {
                    tile.background = Color(239, 247, 255)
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
            empty.add(JLabel(if (chinese) "没有匹配结果，请调整搜索条件" else "No matching entries. Try another search."))
            return empty
        }
        
        val scroll = JScrollPane(grid, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER)
        scroll.border = null
        scroll.viewport.background = BG
        scroll.verticalScrollBar.unitIncrement = 42
        scroll.verticalScrollBar.blockIncrement = 160
        return scroll
    }

    private fun formatSpot(s: String): String = if (s.contains("any", true)) "任意地点" else "钓鱼点 ${numeric(s).toInt()}"

    private fun localizedTime(value: String): String {
        if (!chinese) return value
        return Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(days?|d|hours?|hrs?|h|minutes?|mins?|min|m|seconds?|secs?|sec|s)\\b", RegexOption.IGNORE_CASE).replace(value) { m ->
            val unit = m.groupValues[2].lowercase()
            m.groupValues[1] + when {
                unit.startsWith("d") -> "天"
                unit.startsWith("h") -> "小时"
                unit.startsWith("s") -> "秒"
                else -> "分钟"
            }
        }
    }

    private fun displayValue(key: String, value: String): String = if (!chinese) value else when (key.lowercase()) {
        "time", "growth time", "duration" -> localizedTime(value)
        "spot" -> formatSpot(value)
        "type" -> when (value.lowercase()) {
            "tree" -> "果树"
            "bush" -> "灌木"
            "crop" -> "农作物"
            else -> Data.tr(value, true)
        }
        "circle size" -> when (value.lowercase()) {
            "small" -> "小"
            "medium" -> "中"
            "large" -> "大"
            else -> Data.tr(value, true)
        }
        "weight class" -> when (value.lowercase()) {
            "light" -> "轻型"
            "medium" -> "中型"
            "heavy" -> "重型"
            else -> Data.tr(value, true)
        }
        else -> Data.tr(value, true)
    }

    private fun spotOrder(s: String) = if (s.contains("any", true)) 0.0 else numeric(s)

    private fun areaValue(s: String): Double {
        val m = Regex("([0-9.]+)\\s*[x×]\\s*([0-9.]+)", RegexOption.IGNORE_CASE).find(s)
        return if (m != null) (m.groupValues[1].toDoubleOrNull() ?: 0.0) * (m.groupValues[2].toDoubleOrNull() ?: 0.0) else numeric(s)
    }

    private fun numeric(s: String) = Regex("[0-9]+(?:\\.[0-9]+)?").find(s.replace(",", ""))?.value?.toDoubleOrNull() ?: 0.0

    private fun timeValue(s: String): Double {
        val rx = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(days?|d|hours?|hrs?|h|minutes?|mins?|min|m|seconds?|secs?|sec|s)\\b", RegexOption.IGNORE_CASE)
        val matches = rx.findAll(s).toList()
        if (matches.isEmpty()) return numeric(s)
        return matches.sumOf { m ->
            val n = m.groupValues[1].toDoubleOrNull() ?: 0.0
            when (m.groupValues[2].lowercase().first()) {
                'd' -> n * 86400
                'h' -> n * 3600
                'm' -> n * 60
                else -> n
            }
        }
    }

    private fun showDetail(n: String, r: Row, type: String) {
        val d = JDialog(this, Data.tr(n, chinese), true)
        d.defaultCloseOperation = JDialog.DISPOSE_ON_CLOSE
        d.contentPane.background = BG
        d.layout = BorderLayout()
        val kind = kindFor(n, type)
        
        val top = JPanel(BorderLayout(14, 0))
        top.background = WHITE
        top.border = EmptyBorder(12, 16, 12, 16)
        top.add(Images.icon(n, kind, 100), BorderLayout.WEST)
        
        val heading = JPanel()
        heading.background = WHITE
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
        
        val fields = r.values.filter { it.value.isNotBlank() && it.key !in setOf("name", "product", "ingredient", "fruit", "fish", "variants", "unlock order", "housing image", "voucher sort", "price sort", "machine count") }
        val info = JPanel()
        info.background = WHITE
        info.layout = BoxLayout(info, BoxLayout.Y_AXIS)
        info.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(10, 12, 10, 12))
        
        fields.entries.toList().forEach { (k, v) ->
            val row = JPanel(BorderLayout(10, 0))
            row.background = WHITE
            row.border = EmptyBorder(4, 0, 4, 0)
            val l = JLabel(fieldLabel(k))
            l.foreground = MUTED
            l.font = Font("Dialog", Font.PLAIN, 15)
            l.preferredSize = Dimension(118, 26)
            l.minimumSize = Dimension(105, 24)
            val value = JLabel(displayValue(k, v))
            value.foreground = INK
            value.font = Font("Dialog", Font.BOLD, 15)
            row.add(l, BorderLayout.WEST)
            row.add(value, BorderLayout.CENTER)
            row.alignmentX = Component.LEFT_ALIGNMENT
            row.maximumSize = Dimension(Int.MAX_VALUE, 34)
            info.add(row)
        }
        
        if (type == "Sanctuary" && r["unlock order"].isNotBlank()) {
            info.add(JLabel(fieldLabel("unlock order")))
            info.add(JLabel(r["unlock order"]))
        }
        left.add(section(if (chinese) "详细数据" else "DETAILS", info))
        
        val sourceName = when (type) {
            "Goods" -> r["source"]
            "Animals" -> r["source location"]
            else -> ""
        }
        if (sourceName.isNotBlank()) {
            val machine = Data.machines.firstOrNull { sourceName.contains(Data.machineBase(it["name"]), true) }
            val animal = if (type == "Goods") Data.animals.firstOrNull { sourceName.contains(it["name"], true) } else null
            val sourcePanel = JPanel()
            sourcePanel.background = WHITE
            sourcePanel.layout = BoxLayout(sourcePanel, BoxLayout.Y_AXIS)
            sourcePanel.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(8, 10, 8, 10))
            
            val flow = JPanel(FlowLayout(FlowLayout.LEFT, 7, 4))
            flow.background = WHITE
            val target = machine?.let { Data.machineBase(it["name"]) } ?: animal?.get("name")
            
            if (target != null) {
                val targetType = if (machine != null) "Machines" else "Animals"
                val targetKind = if (machine != null) "machine" else "animals"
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
            left.add(section(if (chinese) "制作来源 / 来源地点" else "PRODUCTION SOURCE / LOCATION", sourcePanel))
        }
        
        if (type == "Animals" && r["product"].isNotBlank()) {
            left.add(Box.createVerticalStrut(10))
            left.add(linkSection(if (chinese) "动物产物" else "ANIMAL PRODUCT", listOf(r["product"] to ""), "Goods"))
        }
        
        if ((type == "Pets" || type == "Animals") && r["housing"].isNotBlank()) {
            val housing = JPanel(BorderLayout(8, 6))
            housing.background = WHITE
            housing.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(8, 10, 8, 10))
            val housingTitle = JLabel("${if (chinese) "居所" else "Housing"}: ${Data.tr(r["housing"], chinese)}")
            housingTitle.font = Font("Dialog", Font.BOLD, 15)
            housing.add(housingTitle, BorderLayout.NORTH)
            val housingImage = r["housing image"].ifBlank { r["housing"] }
            if (housingImage.isNotBlank()) {
                housing.add(Images.photo(housingImage, if (type == "Pets") "pet_housing" else "animal_housing", 300, 190), BorderLayout.CENTER)
            }
            left.add(Box.createVerticalStrut(10))
            left.add(section(if (chinese) "居所" else "HOUSING", housing))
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
            val ing = Data.ingredients(n)
            val out = Data.outputs(n)
            if (ing.isNotEmpty()) right.add(linkSection(if (chinese) "原材料" else "RAW MATERIALS", ing.map { it["ingredient"] to "× ${it["quantity"]}" }, "Goods"))
            if (out.isNotEmpty()) right.add(linkSection(if (chinese) "可生产 / 用于制作" else "USED IN / PRODUCTS", out.map { it to "" }, "Goods"))
        }
        if (type == "Machines") {
            val products = Data.goods.filter { it["source"].contains(n, true) }.map { name(it) }.distinct()
            if (products.isNotEmpty()) right.add(linkSection(if (chinese) "可生产商品" else "PRODUCTS MADE HERE", products.map { it to "" }, "Goods"))
        }
        if (type == "Trees & Bushes" && r["product"].isNotBlank()) {
            right.add(linkSection(if (chinese) "收获产物" else "HARVEST", listOf(r["product"] to ""), "Goods"))
        }
        if (type == "Fish") {
            val baits = listOf(r["main lure"], r["other lure"]).filter { it.isNotBlank() }.distinct()
            val spot = r["spot"].ifBlank { "Any" }
            val spotId = if (spot.contains("any", true)) "fishing_spots" else Regex("([0-9]+)").find(spot)?.groupValues?.get(1)?.let { "spot$it" } ?: "fishing_spots"
            val baitSection = if (baits.isNotEmpty()) {
                linkSection(if (chinese) "对应鱼饵" else "BAIT", baits.map { it to "" }, "Goods")
            } else {
                JPanel().apply {
                    background = BG
                    add(JLabel(if (chinese) "未填写鱼饵" else "No bait data"))
                }
            }
            left.add(Box.createVerticalStrut(10))
            left.add(baitSection)
            
            val spotCard = JPanel(BorderLayout(8, 8))
            spotCard.background = WHITE
            spotCard.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(12, 12, 12, 12))
            spotCard.alignmentX = Component.LEFT_ALIGNMENT
            val title = JLabel(if (chinese) "钓鱼地点标记图" else "FISHING SPOT MAP")
            title.font = Font("Dialog", Font.BOLD, 17)
            title.foreground = MUTED
            spotCard.add(title, BorderLayout.NORTH)
            val spotImage = Images.photo(r["spot image"].ifBlank { spotId }, "fish_spots", 760, 520)
            spotCard.add(spotImage, BorderLayout.CENTER)
            val spotText = JLabel(if (chinese) formatSpot(spot) else spot)
            spotText.foreground = INK
            spotText.font = Font("Dialog", Font.BOLD, 16)
            spotCard.add(spotText, BorderLayout.SOUTH)
            right.add(spotCard)
        }
        if (type == "Sanctuary") {
            val order = r["unlock order"]
            if (order.isNotBlank()) {
                val p = JPanel(FlowLayout(FlowLayout.LEFT))
                p.background = WHITE
                p.add(JLabel(if (chinese) "解锁顺序" else "Unlock order"))
                p.add(JLabel(order))
                right.add(p)
            }
        }
        if (right.componentCount == 0) {
            val note = JLabel(if (chinese) "暂无关联原料或产物" else "No linked materials or products")
            note.foreground = MUTED
            right.add(note)
        }

        val split = JSplitPane(JSplitPane.HORIZONTAL_SPLIT, JScrollPane(left), JScrollPane(right))
        split.resizeWeight = 0.47
        split.border = null
        split.dividerSize = 7
        split.background = BG
        listOf(split.leftComponent, split.rightComponent).forEach {
            (it as JScrollPane).apply {
                border = null
                viewport.background = BG
                verticalScrollBar.unitIncrement = 30
                horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
            }
        }
        d.add(split, BorderLayout.CENTER)
        
        val bottom = JPanel(FlowLayout(FlowLayout.RIGHT))
        bottom.background = WHITE
        val close = JButton(if (chinese) "关闭" else "Close")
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
                    val bounds = d.bounds
                    if (!bounds.contains(pt)) {
                        d.dispose()
                    }
                }
            }
        }
        runCatching { Toolkit.getDefaultToolkit().addAWTEventListener(backListener, AWTEvent.MOUSE_EVENT_MASK) }
        d.addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent) {
                runCatching { Toolkit.getDefaultToolkit().removeAWTEventListener(backListener) }
            }
        })
        
        d.minimumSize = Dimension(760, 560)
        d.setSize(1080, 760)
        d.setLocationRelativeTo(this)
        d.isVisible = true
    }

    private fun section(title: String, component: JComponent): JComponent {
        val p = JPanel()
        p.background = BG
        p.layout = BoxLayout(p, BoxLayout.Y_AXIS)
        val l = JLabel(title)
        l.font = Font("Dialog", Font.BOLD, 10)
        l.foreground = MUTED
        l.border = EmptyBorder(0, 2, 6, 0)
        p.add(l)
        component.alignmentX = Component.LEFT_ALIGNMENT
        p.add(component)
        p.maximumSize = Dimension(Int.MAX_VALUE, component.preferredSize.height + 25)
        return p
    }

    private fun linkSection(title: String, items: List<Pair<String, String>>, type: String): JComponent {
        val outer = JPanel()
        outer.background = BG
        outer.layout = BoxLayout(outer, BoxLayout.Y_AXIS)
        val heading = JLabel(title)
        heading.font = Font("Dialog", Font.BOLD, 12)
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
            
            val icon = Images.icon(item, if (type == "Machines") "machine" else itemImageKind(item), 38)
            icon.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            icon.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    if (type == "Machines") showMachine(item) else showNamed(item, type)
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
            b.addActionListener { if (type == "Machines") showMachine(item) else showNamed(item, type) }
            
            c.gridx = 1
            c.weightx = 1.0
            c.fill = GridBagConstraints.HORIZONTAL
            c.insets = Insets(0, 0, 0, 4)
            row.add(b, c)
            
            if (desc.isNotBlank()) {
                val x = JLabel(desc)
                x.foreground = MUTED
                x.font = Font("Dialog", Font.BOLD, 12)
                x.horizontalAlignment = SwingConstants.RIGHT
                x.preferredSize = Dimension(58, 24)
                x.minimumSize = Dimension(48, 20)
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
        val r = when (type) {
            "Animals" -> Data.animals.firstOrNull { it["name"].equals(n, true) }
            "Fish" -> Data.fish.firstOrNull { it["fish"].equals(n, true) }
            "Trees & Bushes" -> Data.trees.firstOrNull { it["name"].equals(n, true) }
            "Pets" -> Data.pets.firstOrNull { it["name"].equals(n, true) }
            "Sanctuary" -> Data.sanctuary.firstOrNull { it["name"].equals(n, true) }
            else -> Data.goods.firstOrNull { it["name"].equals(n, true) } ?: Data.crops.firstOrNull { it["name"].equals(n, true) }
        } ?: Row(mapOf("name" to n))
        showDetail(n, r, type)
    }

    private fun showMachine(n: String) {
        val r = Data.machines.firstOrNull { Data.machineBase(it["name"]).equals(n, true) } ?: Row(mapOf("name" to n))
        showDetail(n, r, "Machines")
    }

    private fun toolField(s: String) = mapOf(
        "Current level" to "当前等级", "Target level" to "目标等级", "Crop" to "作物", "Planting plots" to "种植土地数量", "Target harvest" to "目标收获数量",
        "Current capacity" to "当前容量", "Target capacity" to "目标容量", "Daily materials" to "每日可获取建材", "Machine" to "机器", "Current slots" to "当前槽位", "Target slots" to "目标槽位",
        "Start level" to "起始等级", "End level" to "目标等级", "Item" to "商品", "Quantity" to "数量", "Speed reduction %" to "时间缩短百分比"
    )[s] ?: s

    private fun toolResult(s: String) = s.replace("Harvests required:", "所需收获次数：").replace("Total time:", "总耗时：").replace("Days:", "所需天数：").replace("Materials:", "建材总数：").replace("Share:", "占容量：").replace("Diamonds:", "钻石：").replace("Coins:", "金币：").replace("XP required:", "所需经验值：").replace("Plots:", "土地数量：").replace("min", "分钟")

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

    // 仓库容量：50 起，1000 之前每 25 一档，1000 之后每 50 一档
    private fun validCapacity(c: Int): Boolean = c >= 50 && (if (c <= 1000) (c - 50) % 25 == 0 else (c - 1000) % 50 == 0)

    // 从 from 容量升到下一档时每种建材需要的数量（3 种建材，总数 = 返回值 × 3）
    private fun capacityMaterialPerUpgrade(from: Int): Int = if (from < 1000) ((from - 50) / 25) + 1 else 39 + ((from - 1000) / 50)

    private fun xpForLevel(level: Int): Long = when {
        level < 50 -> 0L
        level <= 500 -> 157000L + 11000L * (level - 50)
        else -> 5107000L + 20000L * (level - 500)
    }

    private fun landCalculator(): JPanel {
        val p = JPanel(BorderLayout(14, 14))
        p.background = BG
        p.border = EmptyBorder(16, 16, 16, 16)
        
        val form = JPanel(GridBagLayout())
        form.background = WHITE
        form.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(14, 16, 14, 16))
        
        val level = JSpinner(SpinnerNumberModel(1, 1, 999, 1))
        val plots = JSpinner(SpinnerNumberModel(levelPlots(1), 1, 999, 1))
        val cropRows = Data.crops.filter { it["type"].equals("Crop", true) }.map { it["name"] }.filter { it.isNotBlank() }.distinct()
        val crop = JComboBox(cropRows.toTypedArray())
        val target = JSpinner(SpinnerNumberModel(100, 1, 1000000, 1))
        
        fun addRow(y: Int, label: String, c: JComponent) {
            val gc = GridBagConstraints()
            gc.gridy = y
            gc.gridx = 0
            gc.anchor = GridBagConstraints.WEST
            gc.insets = Insets(5, 5, 5, 12)
            form.add(JLabel(label), gc)
            gc.gridx = 1
            gc.fill = GridBagConstraints.HORIZONTAL
            gc.weightx = 1.0
            form.add(c, gc)
        }
        
        addRow(0, toolField("Current level"), level)
        addRow(1, "土地数量 / Plots", plots)
        addRow(2, toolField("Crop"), crop)
        addRow(3, toolField("Target harvest"), target)
        
        val out = JTextArea()
        out.isEditable = false
        out.lineWrap = true
        out.wrapStyleWord = true
        out.background = Color(248, 251, 254)
        out.font = Font("Dialog", Font.PLAIN, 15)
        out.border = EmptyBorder(10, 10, 10, 10)
        
        fun recalc() {
            val l = (level.value as Number).toInt()
            val n = levelPlots(l)
            plots.value = n
            val row = Data.goods.firstOrNull { name(it).equals(crop.selectedItem?.toString(), true) }
            val cropRow = Data.crops.firstOrNull { it["name"].equals(crop.selectedItem?.toString(), true) }
            val t = timeValue(row?.get("time")?.takeIf { it.isNotBlank() } ?: cropRow?.get("time") ?: "0 min")
            val targetN = (target.value as Number).toLong()
            val harvests = kotlin.math.ceil(targetN / (n * 2.0)).toLong()
            val total = t * harvests
            out.text = if (chinese) {
                "等级 $l：$n 块土地\n作物：${Data.tr(crop.selectedItem?.toString() ?: "", true)}\n单次成熟时间：${formatDuration(t)}\n需要收获：$harvests 次\n总耗时：${formatDuration(total)}\n每块地每次收获 2 个，共可获得：${harvests * n * 2} 个\n\n计算假设：成熟立即收获并立即重新种植。"
            } else {
                "Level $l: $n plots\nCrop: ${crop.selectedItem}\nGrowth time: ${formatDuration(t)}\nHarvest cycles: $harvests\nTotal time: ${formatDuration(total)}\nYield per cycle: ${n * 2}\n\nAssumption: harvest immediately and replant immediately."
            }
        }
        
        level.addChangeListener { recalc() }
        crop.addActionListener { recalc() }
        target.addChangeListener { recalc() }
        
        val b = JButton(if (chinese) "计算" else "Calculate")
        b.addActionListener { recalc() }
        val south = JPanel(FlowLayout(FlowLayout.LEFT))
        south.background = BG
        south.add(b)
        
        p.add(form, BorderLayout.NORTH)
        p.add(JScrollPane(out), BorderLayout.CENTER)
        p.add(south, BorderLayout.SOUTH)
        recalc()
        return p
    }

    private fun warehouseCalculator(): JPanel {
        val p = JPanel(BorderLayout(14, 14))
        p.background = BG
        p.border = EmptyBorder(16, 16, 16, 16)
        
        val form = JPanel(GridBagLayout())
        form.background = WHITE
        form.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(14, 16, 14, 16))
        
        val a = JTextField("50")
        val b = JTextField("1000")
        val daily = JTextField("10")
        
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
        out.background = Color(248, 251, 254)
        out.font = Font("Dialog", Font.PLAIN, 15)
        out.border = EmptyBorder(10, 10, 10, 10)
        
        fun calc() {
            val s = a.text.toIntOrNull()
            val t = b.text.toIntOrNull()
            val d = daily.text.toIntOrNull()
            
            if (s == null || t == null || d == null || d <= 0 || !validCapacity(s) || !validCapacity(t) || s >= t) {
                out.text = if (chinese) "请输入有效容量：50 起，1000 前每 25 一档，1000 后每 50 一档，且目标必须大于起始。" else "Invalid capacity. Start at 50; use 25-step capacities through 1000, then 50-step capacities. Target must be greater."
                return
            }
            
            var cap = s!!
            val target = t!!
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
                "升级：$s → $t\n建材总数：$mats\n累计建材/当前容量比例：${"%.1f".format(ratio * 100)}%\n每日获取：$d\n预计需要：$days 天"
            } else {
                "Upgrade: $s → $t\nTotal materials: $mats\nCumulative material/capacity ratio: ${"%.1f".format(ratio * 100)}%\nDaily materials: $d\nDays: $days"
            }
        }
        
        val btn = JButton(if (chinese) "计算" else "Calculate")
        btn.addActionListener { calc() }
        val south = JPanel(FlowLayout(FlowLayout.LEFT))
        south.background = BG
        south.add(btn)
        
        p.add(form, BorderLayout.NORTH)
        p.add(JScrollPane(out), BorderLayout.CENTER)
        p.add(south, BorderLayout.SOUTH)
        calc()
        return p
    }

    private fun machineSlotCalculator(): JPanel {
        val p = JPanel(BorderLayout(14, 14))
        p.background = BG
        p.border = EmptyBorder(16, 16, 16, 16)
        
        val form = JPanel(GridBagLayout())
        form.background = WHITE
        form.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(14, 16, 14, 16))
        
        val machines = Data.machines.map { name(it) }.distinct().sorted().toMutableList()
        machines.add("Lobster Pool")
        machines.add("Duck Salon")
        machines.add("Net Maker")
        machines.add("Lure Workbench")
        val cb = JComboBox(machines.distinct().toTypedArray())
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
        out.background = Color(248, 251, 254)
        out.font = Font("Dialog", Font.PLAIN, 15)
        out.border = EmptyBorder(10, 10, 10, 10)
        
        val normal = listOf(6, 9, 12, 15, 18, 21, 24)
        val special = listOf(10, 20, 45, 90, 130, 260, 415)
        val lobster = listOf(45000, 52500, 63800, 79800, 102000)
        val duck = listOf(51000, 59000, 72000, 90000, 115000)
        
        fun calc() {
            val m = cb.selectedItem.toString()
            var c = (cur.value as Number).toInt()
            val t = (target.value as Number).toInt()
            if (t <= c) {
                out.text = if (chinese) "目标槽位必须大于当前槽位。" else "Target slots must be greater than current slots."
                return
            }
            var dia = 0
            var coins = 0L
            val costs = if (m == "Net Maker" || m == "Lure Workbench") special else normal
            val coinCosts = if (m == "Lobster Pool") lobster else if (m == "Duck Salon") duck else emptyList()
            val base = if (m == "Lobster Pool" || m == "Duck Salon") 1 else 2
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
                "机器：${Data.tr(m, true)}\n当前：$c 格 → 目标：$t 格\n钻石：$dia\n金币：$coins"
            } else {
                "Machine: $m\nSlots: $c → $t\nDiamonds: $dia\nCoins: $coins"
            }
        }
        
        val btn = JButton(if (chinese) "计算" else "Calculate")
        btn.addActionListener { calc() }
        val south = JPanel(FlowLayout(FlowLayout.LEFT))
        south.background = BG
        south.add(btn)
        
        p.add(form, BorderLayout.NORTH)
        p.add(JScrollPane(out), BorderLayout.CENTER)
        p.add(south, BorderLayout.SOUTH)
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
        summary.background = Color(247, 251, 255)
        summary.font = Font("Dialog", Font.BOLD, 17)
        summary.border = EmptyBorder(8, 12, 8, 12)
        
        val calculate = JButton(if (chinese) "计算经验" else "Calculate XP")
        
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
                val title = JLabel(if (chinese) "等级 $lv · 解锁商品" else "Level $lv · Unlocks")
                title.font = Font("Dialog", Font.BOLD, 17)
                title.foreground = INK
                card.add(title, BorderLayout.NORTH)
                
                val products = JPanel(FlowLayout(FlowLayout.LEFT, 12, 7))
                products.background = WHITE
                items.sortedBy { name(it) }.forEach { item ->
                    val n = name(item)
                    val tile = JPanel(BorderLayout(6, 0))
                    tile.background = Color(247, 250, 254)
                    tile.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), EmptyBorder(5, 7, 5, 7))
                    tile.add(Images.icon(n, "goods", 42), BorderLayout.WEST)
                    val jump = JLabel(Data.tr(n, chinese))
                    jump.font = Font("Dialog", Font.BOLD, 15)
                    jump.foreground = ACCENT
                    jump.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    jump.addMouseListener(object : MouseAdapter() {
                        override fun mouseClicked(e: MouseEvent) { showNamed(n, "Goods") }
                    })
                    tile.add(jump, BorderLayout.CENTER)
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
                summary.text = if (chinese) "目标等级必须高于起始等级。" else "Target level must be greater than start level."
                return
            }
            // XP for level L means the XP earned by progressing from L to L+1.
            var total = 0L
            for (level in s until t) total += xpForLevel(level)
            summary.text = if (chinese) {
                "$s 级 → $t 级：需要 $total 经验\n从 $t 级升到 ${t + 1} 级：${xpForLevel(t)} 经验"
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
        val add = JButton(if (chinese) "＋ 加入队列" else "＋ Add to queue")
        
        val previewBox = JPanel(FlowLayout(FlowLayout.LEFT, 5, 0))
        previewBox.background = WHITE
        
        fun updatePreview() {
            previewBox.removeAll()
            val item = cb.selectedItem as? Row
            if (item != null) {
                val n = name(item)
                previewBox.add(Images.icon(n, "goods", 42))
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
        val chooseLabel = JLabel(if (chinese) "选择商品" else "Choose item")
        chooseLabel.font = Font("Dialog", Font.BOLD, 16)
        chooseLabel.preferredSize = Dimension(100, 42)
        chooseRow.add(chooseLabel, BorderLayout.WEST)
        chooseRow.add(cb, BorderLayout.CENTER)
        chooseRow.add(previewBox, BorderLayout.EAST)
        
        val optionRow = JPanel(GridBagLayout())
        optionRow.background = WHITE
        optionRow.border = EmptyBorder(5, 2, 2, 2)
        
        val qtyLabel = JLabel(if (chinese) "数量" else "Quantity")
        qtyLabel.font = Font("Dialog", Font.BOLD, 16)
        val speedLabel = JLabel(if (chinese) "时间减少" else "Time reduction")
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
                row.add(Images.icon(n, "goods", 54), BorderLayout.WEST)
                
                val info = JPanel()
                info.background = WHITE
                info.layout = BoxLayout(info, BoxLayout.Y_AXIS)
                val title = JLabel("${Data.tr(n, chinese)} × ${e.qty}")
                title.font = Font("Dialog", Font.BOLD, 17)
                info.add(title)
                val source = JLabel(if (chinese) "生产来源：${Data.tr(e.item["source"], true)}" else "Produced at: ${e.item["source"]}")
                source.font = Font("Dialog", Font.PLAIN, 14)
                source.foreground = MUTED
                info.add(source)
                row.add(info, BorderLayout.CENTER)
                
                val del = JButton(if (chinese) "移除" else "Remove")
                del.addActionListener {
                    queue.removeAt(i)
                    renderQueue()
                }
                row.add(del, BorderLayout.EAST)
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
        
        val calculate = JButton(if (chinese) "计算生产时间表" else "Calculate production timeline")
        calculate.addActionListener {
            val reduction = (speed.value as Number).toDouble().coerceIn(0.0, 100.0)
            val groups = queue.groupBy { it.item["source"].ifBlank { if (chinese) "未知来源" else "Unknown source" } }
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
                reports.add("${if (chinese) "生产地点" else "Production location"}：${Data.tr(source, chinese)}\n${if (chinese) "总耗时" else "Total time"}：${formatDuration(elapsed)}\n${events.joinToString("\n")}")
            }
            result.text = if (reports.isEmpty()) {
                if (chinese) "请先选择商品并加入队列。" else "Choose goods and add them to the queue first."
            } else {
                reports.joinToString("\n\n────────────────────\n\n")
            }
            result.caretPosition = 0
        }
        
        val queueScroll = JScrollPane(list)
        queueScroll.border = null
        queueScroll.viewport.background = BG
        queueScroll.verticalScrollBar.unitIncrement = 28
        
        val resultScroll = JScrollPane(result)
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
                if (d > 0) append("${d}天 ")
                if (h > 0 || d > 0) append("${h}小时 ")
                append("${m}分钟")
            }
        } else {
            buildString {
                if (d > 0) append("${d}d ")
                if (h > 0 || d > 0) append("${h}h ")
                append("${m}m")
            }
        }
    }

    // 注意：JSpinner 单独处理并 return，避免把上下箭头按钮当主按钮刷成 128px 宽，
    // 从而挤压编辑区导致数字不可见。
    private fun styleCalculator(root: JComponent) {
        fun stylePrimaryButton(btn: JButton) {
            btn.font = Font("Dialog", Font.BOLD, 18)
            btn.foreground = Color.WHITE
            btn.background = ACCENT
            btn.isOpaque = true
            btn.isFocusPainted = false
            btn.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Color(0, 65, 132), 1, true), EmptyBorder(10, 20, 10, 20))
            btn.preferredSize = Dimension(btn.preferredSize.width.coerceAtLeast(128), btn.preferredSize.height.coerceAtLeast(50))
        }
        
        fun apply(c: Component) {
            when (c) {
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
                    return // 不再递归：箭头按钮保留原生外观和尺寸
                }
                is JButton -> stylePrimaryButton(c)
                is JComboBox<*> -> {
                    c.font = Font("Dialog", Font.PLAIN, 19)
                    c.background = WHITE
                    c.preferredSize = Dimension(c.preferredSize.width.coerceAtLeast(260), 52)
                    c.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Color(190, 210, 232), 1, true), EmptyBorder(5, 9, 5, 9))
                }
                is JTextField -> {
                    c.font = Font("Dialog", Font.PLAIN, 19)
                    c.preferredSize = Dimension(c.preferredSize.width.coerceAtLeast(180), 50)
                    c.border = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Color(190, 210, 232), 1, true), EmptyBorder(6, 9, 6, 9))
                }
                is JTextArea -> c.font = Font("Dialog", Font.PLAIN, 19)
                is JLabel -> if (c.font.size < 16) c.font = Font("Dialog", Font.PLAIN, 17)
                is JTabbedPane -> c.font = Font("Dialog", Font.BOLD, 17)
            }
            if (c is Container) c.components.forEach { apply(it) }
        }
        apply(root)
    }

    private fun toolsPanel(): JComponent {
        val tabs = JTabbedPane()
        tabs.addTab(if (chinese) "土地" else "Land", landCalculator())
        tabs.addTab(if (chinese) "仓库" else "Storage", warehouseCalculator())
        tabs.addTab(
            if (chinese) "小镇升级" else "Town",
            JPanel(BorderLayout()).apply {
                background = BG
                add(JLabel(if (chinese) "小镇升级计算器暂未实现，保留入口。" else "Town upgrade calculator is not implemented yet."), BorderLayout.NORTH)
            }
        )
        tabs.addTab(if (chinese) "机器槽位" else "Machine slots", machineSlotCalculator())
        tabs.addTab(if (chinese) "经验值" else "Experience", experienceCalculator())
        tabs.addTab(if (chinese) "时间规划" else "Time planner", timePlanner())
        tabs.background = BG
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