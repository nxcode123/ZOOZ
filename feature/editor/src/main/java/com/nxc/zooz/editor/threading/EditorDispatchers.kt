package com.nxc.zooz.editor.threading

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

object EditorDispatchers {
    val main: CoroutineDispatcher = Dispatchers.Main
    val io: CoroutineDispatcher = Dispatchers.IO
    val default: CoroutineDispatcher = Dispatchers.Default
    val lexer: CoroutineDispatcher = Dispatchers.Default
    val storage: CoroutineDispatcher = Dispatchers.IO
}
