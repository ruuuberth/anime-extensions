package keiyoushi.utils

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BinaryTest {
    @Test
    fun `reads little-endian ints`() {
        val bytes = byteArrayOf(0x78, 0x56, 0x34, 0x12)
        assertEquals(0x12345678, bytes.readIntLittleEndian(0))
        assertEquals(-1, byteArrayOf(-1, -1, -1, -1).readIntLittleEndian(0))
    }

    @Test
    fun `reads big-endian ints`() {
        val bytes = byteArrayOf(0x12, 0x34, 0x56, 0x78)
        assertEquals(0x12345678, bytes.readIntBigEndian(0))
        assertEquals(-2, byteArrayOf(-1, -1, -1, -2).readIntBigEndian(0))
    }

    @Test
    fun `writes little-endian ints`() {
        val bytes = ByteArray(4)
        bytes.writeIntLittleEndian(0, 0x12345678)
        assertArrayEquals(byteArrayOf(0x78, 0x56, 0x34, 0x12), bytes)

        bytes.writeIntLittleEndian(0, -2)
        assertArrayEquals(byteArrayOf(-2, -1, -1, -1), bytes)
        assertEquals(-2, bytes.readIntLittleEndian(0))
    }

    @Test
    fun `writes big-endian ints`() {
        val bytes = ByteArray(4)
        bytes.writeIntBigEndian(0, 0x12345678)
        assertArrayEquals(byteArrayOf(0x12, 0x34, 0x56, 0x78), bytes)

        bytes.writeIntBigEndian(0, -2)
        assertArrayEquals(byteArrayOf(-1, -1, -1, -2), bytes)
        assertEquals(-2, bytes.readIntBigEndian(0))
    }

    @Test
    fun `reads unsigned shorts in both byte orders`() {
        assertEquals(0x1234, byteArrayOf(0x34, 0x12).readUShortLittleEndian(0))
        assertEquals(0x1234, byteArrayOf(0x12, 0x34).readUShortBigEndian(0))
        assertEquals(0xFFFF, byteArrayOf(-1, -1).readUShortLittleEndian(0))
        assertEquals(0xFFFF, byteArrayOf(-1, -1).readUShortBigEndian(0))
    }

    @Test
    fun `reads unsigned little-endian ints`() {
        assertEquals(0x12345678L, byteArrayOf(0x78, 0x56, 0x34, 0x12).readUIntLittleEndian(0))
        assertEquals(4_294_967_295L, byteArrayOf(-1, -1, -1, -1).readUIntLittleEndian(0))
    }

    @Test
    fun `reads little-endian longs`() {
        val bytes = byteArrayOf(0x08, 0x07, 0x06, 0x05, 0x04, 0x03, 0x02, 0x01)
        assertEquals(0x0102030405060708L, bytes.readLongLittleEndian(0))
        assertEquals(-1L, ByteArray(8) { (-1).toByte() }.readLongLittleEndian(0))
        assertEquals(Long.MIN_VALUE, byteArrayOf(0, 0, 0, 0, 0, 0, 0, -128).readLongLittleEndian(0))
    }

    @Test
    fun `honors offsets and preserves surrounding bytes`() {
        val bytes = byteArrayOf(0x01, 0x78, 0x56, 0x34, 0x12, 0x02)
        assertEquals(0x12345678, bytes.readIntLittleEndian(1))

        bytes.writeIntLittleEndian(1, 0x01020304)
        assertArrayEquals(byteArrayOf(0x01, 0x04, 0x03, 0x02, 0x01, 0x02), bytes)
        assertEquals(0x01020304, bytes.readIntLittleEndian(1))
    }

    @Test
    fun `throws when reads run out of bounds`() {
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(3).readIntLittleEndian(0) }
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(4).readIntLittleEndian(-1) }
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(3).readIntBigEndian(0) }
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(1).readUShortLittleEndian(0) }
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(1).readUShortBigEndian(0) }
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(3).readUIntLittleEndian(0) }
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(7).readLongLittleEndian(0) }
    }

    @Test
    fun `throws when writes run out of bounds`() {
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(3).writeIntLittleEndian(0, 1) }
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(4).writeIntLittleEndian(-1, 1) }
        assertThrows(IndexOutOfBoundsException::class.java) { ByteArray(3).writeIntBigEndian(0, 1) }
    }
}
