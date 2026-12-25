package keiyoushi.utils

import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

class InflaterTest {
    private fun compress(
        data: ByteArray,
        nowrap: Boolean,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, nowrap)
        DeflaterOutputStream(output, deflater).use { it.write(data) }
        deflater.end()
        return output.toByteArray()
    }

    @Test
    fun `inflates zlib byte arrays`() {
        val data = ByteArray(1024) { (it % 17).toByte() }
        assertArrayEquals(data, compress(data, nowrap = false).inflate())
        assertArrayEquals(data, compress(data, nowrap = false).inflate(nowrap = false))
    }

    @Test
    fun `inflates raw deflate byte arrays`() {
        val data = "raw deflate payload".toByteArray()
        assertArrayEquals(data, compress(data, nowrap = true).inflate(nowrap = true))
    }

    @Test
    fun `inflates sources with both formats`() {
        val data = "source payload".toByteArray()
        val zlib = Buffer().write(compress(data, nowrap = false)).inflate().readByteArray()
        assertArrayEquals(data, zlib)

        val raw = Buffer().write(compress(data, nowrap = true)).inflate(nowrap = true).readByteArray()
        assertArrayEquals(data, raw)
    }

    @Test
    fun `inflates empty payloads`() {
        assertEquals(0, compress(ByteArray(0), nowrap = false).inflate().size)
        assertEquals(0, compress(ByteArray(0), nowrap = true).inflate(nowrap = true).size)
        assertEquals(
            0,
            Buffer()
                .write(compress(ByteArray(0), nowrap = false))
                .inflate()
                .readByteArray()
                .size,
        )
    }
}
