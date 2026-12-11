package com.xshin.deepseekchat

/**
 * Jembatan JNI ke llama.cpp (library native "deepseekchat").
 *
 * Semua pemanggilan yang berat (load model, generate) harus dipanggil dari
 * thread background (misalnya Dispatchers.Default), karena sifatnya blocking.
 * Callback generate dipanggil dari thread yang sama dengan pemanggil.
 */
object LlamaBridge {

    init {
        System.loadLibrary("deepseekchat")
    }

    interface GenerationCallback {
        fun onToken(piece: String)
        fun onDone()
        fun onError(message: String)
    }

    external fun nativeInit()

    external fun nativeLoadModel(path: String, nCtx: Int, nThreads: Int): Boolean

    external fun nativeUnload()

    external fun nativeIsLoaded(): Boolean

    external fun nativeModelInfo(): String

    external fun nativeGenerate(
        roles: Array<String>,
        contents: Array<String>,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        topK: Int,
        callback: GenerationCallback
    ): Int

    external fun nativeStop()
}
