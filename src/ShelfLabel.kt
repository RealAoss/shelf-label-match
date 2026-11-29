import java.awt.BorderLayout
import java.awt.FlowLayout
import java.math.BigDecimal
import java.nio.charset.CharacterCodingException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import javax.swing.*
import javax.swing.table.DefaultTableModel

data class Product(val name: String, val price: BigDecimal)
data class Scan(val barcode: String, val shelf: BigDecimal, val product: Product?) {
    val status: String get() = when {
        product == null -> "Unknown barcode"
        product.price.compareTo(shelf) == 0 -> "Match"
        else -> "Price mismatch"
    }
    fun fields() = listOf(barcode, product?.name.orEmpty(), shelf.toPlainString(),
        product?.price?.toPlainString().orEmpty(), status)
}

fun amount(raw: String): BigDecimal {
    val text = raw.trim()
    require(text.matches(Regex("[0-9]+([.][0-9]{1,2})?"))) { "Enter a nonnegative price such as 12.50." }
    return text.toBigDecimal().setScale(2)
}

// One product per line. Quoted fields may contain commas and escaped double quotes.
fun csvRow(line: String): List<String> {
    val row = mutableListOf<String>()
    var pos = 0
    while (true) {
        val field = StringBuilder()
        if (pos < line.length && line[pos] == '"') {
            pos++
            while (true) {
                require(pos < line.length) { "Unclosed quoted field" }
                val c = line[pos++]
                if (c != '"') field.append(c)
                else if (pos < line.length && line[pos] == '"') { field.append('"'); pos++ }
                else break
            }
        } else {
            while (pos < line.length && line[pos] != ',') {
                require(line[pos] != '"') { "Unexpected quote" }
                field.append(line[pos++])
            }
        }
        row.add(field.toString())
        if (pos == line.length) return row
        require(line[pos++] == ',') { "Expected comma" }
    }
}

fun catalog(path: Path): Map<String, Product> {
    val products = mutableMapOf<String, Product>()
    try {
        Files.newBufferedReader(path).use { reader ->
            require(reader.readLine()?.removePrefix("\uFEFF") == "barcode,name,price") { "Expected barcode,name,price header" }
            reader.lineSequence().forEachIndexed { index, line ->
                if (line.isBlank()) return@forEachIndexed
                try {
                    val cols = csvRow(line)
                    require(cols.size == 3 && cols[0].isNotBlank() && cols[1].isNotBlank()) { "Expected barcode, name and price" }
                    val key = cols[0].trim()
                    require(key !in products) { "Duplicate barcode" }
                    products[key] = Product(cols[1], amount(cols[2]))
                } catch (e: IllegalArgumentException) { throw IllegalArgumentException("Line ${index + 2}: ${e.message}") }
            }
        }
    } catch (e: CharacterCodingException) {
        // Covers MalformedInputException from ANSI/Windows-1252 files saved by Excel.
        throw IllegalArgumentException("Save the CSV as UTF-8 (in Excel: Save As > CSV UTF-8).")
    }
    require(products.isNotEmpty()) { "Catalog is empty" }
    return products
}

fun exportIssues(path: Path, scans: List<Scan>) {
    val lines = mutableListOf("barcode,name,shelf_price,register_price,status")
    scans.filter { it.status != "Match" }.forEach { scan ->
        lines += scan.fields().joinToString(",") { value ->
            val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
            "\"" + safe.replace("\"", "\"\"") + "\""
        }
    }
    Files.write(path, lines, StandardOpenOption.CREATE_NEW)
}

fun main() = SwingUtilities.invokeLater {
    val window = JFrame("ShelfLabel Match")
    val picker = JFileChooser()
    val scanLog = mutableListOf<Scan>()
    var products = emptyMap<String, Product>()
    val barcode = JTextField(16)
    val price = JTextField(7)
    val status = JLabel("Open a register price catalog to start.")
    val model = object : DefaultTableModel(arrayOf("Barcode", "Product", "Shelf", "Register", "Result"), 0) {
        override fun isCellEditable(row: Int, column: Int) = false
    }
    fun action(block: () -> Unit) {
        try { block() } catch (e: Exception) { JOptionPane.showMessageDialog(window, e.message, "Check input", JOptionPane.ERROR_MESSAGE) }
    }
    val check = JButton("Check label").apply {
        addActionListener { action {
            require(products.isNotEmpty()) { "Open a catalog first." }
            val key = barcode.text.trim()
            require(key.isNotEmpty()) { "Scan or type a barcode." }
            val scan = Scan(key, amount(price.text), products[key])
            scanLog.add(scan); model.addRow(scan.fields().toTypedArray())
            status.text = "${scan.status}   |   ${scanLog.size} checked"
            barcode.text = ""; price.text = ""; barcode.requestFocusInWindow()
        } }
    }
    barcode.addActionListener { price.requestFocusInWindow() }
    price.addActionListener { check.doClick() }
    val controls = JPanel(FlowLayout(FlowLayout.LEFT))
    controls.add(JButton("Open catalog").apply { addActionListener { action {
        if (picker.showOpenDialog(window) == JFileChooser.APPROVE_OPTION) {
            val loaded = catalog(picker.selectedFile.toPath())
            if (scanLog.isEmpty() || JOptionPane.showConfirmDialog(window, "Start a new audit and clear the current rows?", "New audit", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                products = loaded; scanLog.clear(); model.rowCount = 0
                status.text = "${products.size} products loaded"; barcode.requestFocusInWindow()
            }
        }
    } } })
    listOf(JLabel("Barcode"), barcode, JLabel("Shelf price"), price, check).forEach { controls.add(it) }
    controls.add(JButton("Export issues").apply { addActionListener { action {
        require(scanLog.isNotEmpty()) { "Check a label first." }
        if (picker.showSaveDialog(window) == JFileChooser.APPROVE_OPTION) {
            exportIssues(picker.selectedFile.toPath(), scanLog); status.text = "Issues saved."
        }
    } } })
    window.add(controls, BorderLayout.NORTH)
    window.add(JScrollPane(JTable(model)), BorderLayout.CENTER)
    window.add(status, BorderLayout.SOUTH)
    window.defaultCloseOperation = JFrame.EXIT_ON_CLOSE
    window.pack(); window.setLocationRelativeTo(null); window.isVisible = true
}
