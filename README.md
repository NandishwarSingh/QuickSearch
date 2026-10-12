# QuickSearch

Find any file on your Mac by name as you type. Every file and folder name gets split into words and stored in a B-tree, so a search walks three or four nodes instead of checking every name on disk.

Data Structures and Algorithms project by Nandishwar Singh, VIT Vellore.

![QuickSearch showing the B-tree lookup path for "assign"](docs/screenshot-dark.png)

## Getting it on your Mac

```
git clone https://github.com/NandishwarSingh/QuickSearch.git
cd QuickSearch
./build-mac.sh
```

That installs whatever is missing (Xcode command line tools, Homebrew, JDK 21, Node, Rust), runs the engine tests, builds the app and drops `QuickSearch.app` on your Desktop. The first build takes 5 to 10 minutes. The app carries its own trimmed Java runtime, so it runs on Macs without Java.

macOS asks once for access to Documents, Desktop and Downloads the first time it indexes them.

## What's inside

The search engine is plain Java 21 with no libraries. The data structures are all written from scratch in `engine/src/main/java/quicksearch/ds`:

- B-tree (CLRS style, minimum degree 32) for the word index: insert with splits, delete with borrow and merge, ordered prefix scans
- two bounded stacks on a circular array for undo and redo of renames, hides and folder changes
- binary min-heap for merging posting lists and keeping the top results
- sorted int arrays as posting lists, intersected with two pointers
- LRU cache (hash map plus doubly linked list) for repeated queries
- banded edit distance for "did you mean"

Crawling runs on several threads started with lambdas. They push new files onto a blocking queue and one indexer thread files them into the tree under a read-write lock, so searching works while the crawl is still going.

The desktop shell is Tauri (Rust). It starts the engine and passes JSON lines back and forth over stdin and stdout. The interface is React and TypeScript on the Hosanna UI design system, with Motion doing the SVG morphs on the search icon, the theme toggle and the first-run screen.

```
engine/      Java search engine and its tests
app/         Tauri shell (src-tauri) and the React interface (src)
scripts/     build-engine.sh, test-engine.sh, build-runtime.sh
docs/        screenshots
build-mac.sh one-shot build and install for macOS
```

## Numbers

Measured with `quicksearch.Benchmark` on 138,508 real file names (4-core Linux box, warm cache):

- prefix lookup through the B-tree was 11 to 22 times faster than scanning every name, averaged over six prefixes, and 513 times faster for a rare word like "readme"
- both ways always returned the same files
- 74,599 words fit in a tree of height 3; a million keys at t = 32 still only need 4 levels
- two crawler threads took the crawl from 1.24 s to 0.54 s; more threads didn't help on that machine

The B-tree tab in the app runs the same comparison on your own index.

## Tests

```
./scripts/test-engine.sh
```

28 tests. The B-tree ones throw 20,000 random inserts and deletes at it for five different degrees, compare every answer with `TreeMap`, and check all the B-tree invariants along the way. There are also end-to-end tests that crawl a temp folder, rename files on disk, undo, redo and reload the saved index.

To rerun the measurements:

```
java -cp engine/build/classes:engine/build/test-classes quicksearch.Benchmark /usr /opt ~
```

## Working on the UI in a browser

```
cd app
npm install
node dev/bridge.mjs &
npm run dev
```

The bridge starts the engine and stands in for the desktop shell, so the interface runs at http://localhost:5173.

## Keys

- type to search, arrows to move, Return to open, Cmd+Return to show in Finder
- Cmd+Shift+C copy path, Cmd+Shift+R rename, Cmd+Shift+H hide from results
- Cmd+Z and Cmd+Shift+Z undo and redo
- Cmd+K jumps back to the search field, Option+Space brings the window forward from anywhere
