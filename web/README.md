# Web trial

All nine games in a browser, and play against the Android app over the internet by code. An experiment, and not part of the Android build or CI.

Try it at https://nathanbland.github.io/pass-and-play/. That page is the `gh-pages` branch, which holds only the built files and is updated by hand. Leave the previous version's script and `.wasm` there when updating, since a browser may still have the old page for ten minutes.

```sh
./gradlew -p web wasmJsBrowserDistribution
python3 -m http.server 8123 --bind 127.0.0.1 --directory web/build/dist/wasmJs/productionExecutable
```

Then open http://localhost:8123.

It compiles the Android app's own source files with Compose Multiplatform. They need no changes for it:

- `build.gradle.kts` turns the app's string and icon XML into an `R` object, and leaves out the files tied to Android.
- `kotlin/shims` stands in for the few Android and Java names the shared files use.
- `kotlin/web` has the page itself, saving in the browser, and the connection screen.
- `resources/connect.mjs` is the browser's half of `Internet.kt` and `PeerJs.kt`. If those change, change it too.

A finished version should move the shared files into a common module instead of using the shims.
