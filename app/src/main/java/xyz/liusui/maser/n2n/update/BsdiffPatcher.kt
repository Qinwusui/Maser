package xyz.liusui.maser.n2n.update

import androidx.annotation.Keep
import java.io.File

@Keep object BsdiffPatcher {
    init { System.loadLibrary("maser_bspatch") }
    @Keep private external fun applyNative(base: String, delta: String, output: String): Boolean
    fun apply(base: File, delta: File, output: File) {
        check(!output.exists())
        check(applyNative(base.absolutePath, delta.absolutePath, output.absolutePath)) { "BSDIFF40 decode failed" }
    }
}
