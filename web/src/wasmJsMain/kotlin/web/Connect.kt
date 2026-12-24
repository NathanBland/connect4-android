@file:JsModule("./connect.mjs")
@file:OptIn(ExperimentalWasmJsInterop::class)

package web

external interface JsPipe : JsAny {
    fun start(onLine: (String) -> Unit, onEnd: () -> Unit)
    fun send(text: String)
    fun close()
}

external fun newId(): String

external fun listen(code: String, onOpen: (JsPipe) -> Unit, onFail: (String) -> Unit): () -> Unit

external fun dial(code: String, onOpen: (JsPipe) -> Unit, onFail: (String) -> Unit): () -> Unit
