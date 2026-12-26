@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.frontier.web

import org.khronos.webgl.Int8Array

/** The browser's database with a store for the game and one for the saves; [onNone] when it refuses, as some do in a private window, or when a page of an older version holds it. */
private fun open(onOpen: (JsAny) -> Unit, onNone: () -> Unit): Unit = js(
    """{
    try {
        const opening = indexedDB.open("frontier", 2);
        opening.onupgradeneeded = () => {
            const db = opening.result;
            for (const name of ["files", "saves"]) if (!db.objectStoreNames.contains(name)) db.createObjectStore(name);
        };
        let isLate = false;
        opening.onerror = () => { if (!isLate) onNone(); };
        opening.onblocked = () => { isLate = true; onNone(); };
        opening.onsuccess = () => {
            if (isLate) { opening.result.close(); return; }
            opening.result.onversionchange = () => opening.result.close();
            onOpen(opening.result);
        };
    } catch (e) { onNone(); }
}"""
)

/** The change is done when [onDone] says yes; any error leaves everything as it was. */
private fun change(db: JsAny, store: String, what: (JsAny) -> Unit, onDone: (Boolean) -> Unit): Unit = js(
    """{
    try {
        const change = db.transaction(store, "readwrite");
        change.oncomplete = () => { db.close(); onDone(true); };
        change.onabort = () => { db.close(); onDone(false); };
        what(change.objectStore(store));
    } catch (e) { db.close(); onDone(false); }
}"""
)

private fun read(db: JsAny, store: String, onDone: (JsArray<JsString>?, JsArray<Int8Array>?) -> Unit): Unit = js(
    """{
    try {
        const look = db.transaction(store, "readonly");
        const names = look.objectStore(store).getAllKeys();
        const contents = look.objectStore(store).getAll();
        look.oncomplete = () => { db.close(); onDone(names.result, contents.result); };
        look.onabort = () => { db.close(); onDone(null, null); };
    } catch (e) { db.close(); onDone(null, null); }
}"""
)

private fun clear(store: JsAny): Unit = js("{ store.clear(); }")
private fun put(store: JsAny, name: String, data: Int8Array): Unit = js("{ store.put(data, name); }")

/** Is the name there, the whole change ends with nothing done. */
private fun addNew(store: JsAny, name: String, data: Int8Array): Unit = js("{ store.add(data, name); }")
private fun remove(store: JsAny, name: String): Unit = js("{ store.delete(name); }")

private fun changeStore(store: String, onDone: (Boolean) -> Unit, what: (JsAny) -> Unit) = open({ change(it, store, what, onDone) }, { onDone(false) })

/** Null when the browser keeps nothing. */
internal fun readKept(store: String, onDone: (Map<String, ByteArray>?) -> Unit) = open({ db ->
    read(db, store) { names, contents ->
        onDone(if (names == null || contents == null) null else (0 until names.length).associate { names[it]!!.toString() to contents[it]!!.toByteArray() })
    }
}, { onDone(null) })

/** The game, in the place of the one that was there. */
internal fun keepGame(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = changeStore("files", onDone) { store ->
    clear(store)
    for ((name, data) in files) put(store, name, data.toInt8Array())
}

internal fun keepSave(name: String, data: ByteArray, onDone: (Boolean) -> Unit) = changeStore("saves", onDone) { addNew(it, name, data.toInt8Array()) }
internal fun deleteSave(name: String, onDone: (Boolean) -> Unit) = changeStore("saves", onDone) { remove(it, name) }
