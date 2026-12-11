# DSA Performance Analyzer

Compares six manually implemented sorting algorithms and two search methods on a 100,001-record retail
dataset (sort/search key: `Quantity`). Java backend plus a web dashboard.

## Requirements (Windows 11)
* **JDK 17 or newer** (a JDK, not only a JRE). Check with `javac -version`.
  If you need one: install *Eclipse Temurin JDK 21* from adoptium.net and tick "Add to PATH".
* A current browser (Edge, Chrome or Firefox).
* Internet is optional: it is used only to load Chart.js. See "Charts offline".
* No Maven, no Spring Boot, no Node.js.

## Start the dashboard
1. Extract the ZIP.
2. Open the `dsa-performance-analyzer` folder, click the address bar, type `cmd`, press Enter.
3. Run:
```
build.bat
web.bat
```
The browser opens at **http://localhost:8080/**. Keep the black window open; Ctrl+C stops the server.
(In PowerShell or the VS Code terminal type `.\build.bat` and `.\web.bat`.)

`web.bat` starts the backend (`com.dsa.analyzer.web.WebServer`), which also serves the frontend.
Do not open `frontend\index.html` by double-clicking: it needs the server.
Port busy? `web.bat --port 8090`.

## Tests
```
build.bat
test.bat        (60 algorithm self-tests)
test-web.bat    (53 web/API tests on generated data in a temporary folder)
```

## Command-line benchmark (unchanged)
`run.bat` (options: `run.bat --help`). Its results in `output\` also appear in the dashboard.

## Charts offline
Chart.js 4.4.1 is loaded from cdnjs. Run `get-chartjs.bat` once, with internet, to keep a local copy.
Without Chart.js the bar charts are drawn in plain HTML and the growth chart is replaced by its table.

## Features
* Dashboard: dataset facts, fastest and slowest sort, run status, all sorts on one logarithmic scale.
* Dataset: validation, statistics, 15-record preview, safe CSV upload, switch back to the original.
* Sorting: run one or all six, progress, cancel, verified sorted CSV per algorithm.
* Performance: log or linear chart, separate linear charts per complexity group, tables, growth, observations.
* Searching: Binary Search and BST with match counts, records, timings, tree height; sorted data browser.
* Reports: download six CSVs (or ZIP), `timing_results.csv`, `benchmark_report.txt`, `benchmark_results.json`.
* Algorithm guide.

## How it behaves
* The server listens on 127.0.0.1 only (this computer).
* Original dataset results go to `output\`. Uploads are copied to `uploads\` (line endings normalised) and
  their results go to `output\uploads\<id>\`.
* Running one algorithm keeps the earlier results of the others; each keeps its own "measured at" time.
  For a fair comparison use **Run all six**.

## Limitations
* One benchmark at a time; searching pauses during it.
* Cancel stops Bubble, Selection and Insertion Sort. Merge, Quick and Heap Sort finish (milliseconds).
* Progress percentage is an estimate and exists only for the three O(n^2) sorts.
* Uploads: UTF-8 CSV, up to 100 MB, with a whole-number `Quantity` column. O(n^2) sorts on very large
  files can take hours.
* After a server restart the original dataset is active again. Old uploads stay in `uploads\` until you delete them.
* Timings vary between runs and computers. The BST is not self-balancing.
* `run.bat` on a CSV with Windows (CRLF) line endings reports a file-size verification failure
  (existing behaviour); the dashboard's upload avoids this.

## Layout
```
data/                      original dataset
src/main/java/com/dsa/analyzer/
  model, io, sorting, search, benchmark, cli, util     existing backend
  web/                     WebServer, AnalyzerService, ResultsStore, JsonReader
src/test/java/com/dsa/analyzer/   SelfTests, WebTests
frontend/                  index.html, css/, js/, assets/
sample_run/                example output from an earlier Linux run
```

## API
`GET /api/status, /api/dataset, /api/results, /api/files, /api/sorted?from=&limit=,
/api/search/binary?key=, /api/search/bst?key=, /api/download/<file>`
`POST /api/sort?algorithm=all|bubble|..., /api/cancel, /api/dataset/upload?name=, /api/dataset/reset`
(POSTs need the header `X-DSA: 1`).

## VS Code
Open the folder with the *Extension Pack for Java*. To start the dashboard, use the terminal: `.\web.bat`.
