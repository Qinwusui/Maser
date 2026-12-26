package xyz.liusui.maser.n2n.vpn

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Check the extracted image before passing any file to the platform linker. */
internal fun validateArm64Image(file: File) {
    RandomAccessFile(file, "r").use { input ->
        val size = input.length()
        fun read(offset: Long, count: Int): ByteBuffer {
            require(offset >= 0 && offset <= size - count)
            input.seek(offset)
            val bytes = ByteArray(count)
            input.readFully(bytes)
            return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        }
        val elf = read(0,64)
        require(elf.getInt(0) == 0x464c457f && elf.get(4).toInt() == 2 && elf.get(5).toInt() == 1)
        require(elf.getShort(16).toInt() == 3 && elf.getShort(18).toInt() == 183) // ET_DYN, AArch64
        val table = elf.getLong(32)
        val stride = elf.getShort(54).toInt()
        val count = elf.getShort(56).toInt()
        require(stride == 56 && count in 1..1024 && table in 64..(size - stride * count))
        var loadable = false
        repeat(count) { i ->
            val segment = read(table + stride * i, stride)
            if (segment.getInt(0) == 1) {
                val offset = segment.getLong(8)
                val address = segment.getLong(16)
                val length = segment.getLong(32)
                val alignment = segment.getLong(48)
                require(length >= 0 && length <= segment.getLong(40) && offset in 0..(size - length))
                require(alignment >= 16384 && (alignment and (alignment - 1)) == 0L)
                require(offset % alignment == address % alignment)
                loadable = true
            }
        }
        require(loadable)
    }
}
