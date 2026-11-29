# ShelfLabel Match

Compare shelf prices with an offline register export using a keyboard-mode USB barcode scanner or manual entry.

## Run

Download the application jar from Releases and open it with Java 17 or later:

    java -jar shelf-label-match.jar

Choose **Open catalog** and select a UTF-8 CSV with the header `barcode,name,price`. The included `example.csv` contains two products. Keep barcode leading zeroes, use one product per line and a decimal point for prices. Blank lines are ignored. If Excel saved the file as ANSI/Windows-1252, the app asks you to save it again as **CSV UTF-8**. Quote names containing commas. Each barcode must be unique.

Scan or type a barcode and press Enter, enter the shelf price, then press Enter again. Try 000123 at 2.50 and at 2.75. The first matches and the second is flagged. Unknown barcodes are also flagged. **Export issues** writes mismatches and unknown items to a new CSV. The session lives in memory until you export or close the app.

## Build

With the Kotlin JVM compiler 2.4.21 and JDK 17:

    kotlinc src/ShelfLabel.kt -include-runtime -d shelf-label-match.jar
    kotlinc -cp shelf-label-match.jar tests/Check.kt -d checks.jar
    java -cp "shelf-label-match.jar:checks.jar" CheckKt

On Windows separate the classpath entries with a semicolon.
