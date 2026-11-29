import java.nio.file.Files
fun main() {
    val tmp = Files.createTempDirectory("shelf-check")
    try {
        val path = tmp.resolve("catalog.csv")
        Files.writeString(path, "barcode,name,price\n001,\"Tea, green\",2.50\n")
        val products = catalog(path)
        val scans = listOf(Scan("001", amount("2.5"), products["001"]),
            Scan("001", amount("3"), products["001"]), Scan("002", amount("1"), null))
        check(scans.map { it.status } == listOf("Match", "Price mismatch", "Unknown barcode"))
        val report = tmp.resolve("issues.csv")
        exportIssues(report, scans)
        check(Files.readAllLines(report).drop(1).map(::csvRow) == scans.drop(1).map { it.fields() })
        check(runCatching { exportIssues(report, scans) }.isFailure)
        Files.writeString(path, "barcode,name,price\n001,A,2\n001,B,3\n")
        check(runCatching { catalog(path) }.isFailure)
        Files.writeString(path, "barcode,name,price\n\n001,A,2\n  \n002,B,3\n")
        check(catalog(path).keys == setOf("001", "002"))
        Files.write(path, "barcode,name,price\n001,Caf".toByteArray() + byteArrayOf(0xE9.toByte()) + ",2\n".toByteArray())
        check(runCatching { catalog(path) }.exceptionOrNull()?.message?.contains("UTF-8") == true)
        println("Catalog, scan and report checks passed.")
    } finally { tmp.toFile().deleteRecursively() }
}
