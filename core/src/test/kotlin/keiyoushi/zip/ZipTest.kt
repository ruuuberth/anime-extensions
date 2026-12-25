package keiyoushi.zip

import keiyoushi.utils.readUIntLittleEndian
import okhttp3.Request
import okio.Buffer
import okio.BufferedSource
import okio.buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipTest {
    private fun sampleZip(comment: String? = null): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            if (comment != null) {
                zip.setComment(comment)
            }
            zip.putNextEntry(ZipEntry("folder/hello.txt"))
            zip.write("hello".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("second.bin"))
            zip.write(ByteArray(300) { it.toByte() })
            zip.closeEntry()
        }
        return output.toByteArray()
    }

    private data class EntrySnapshot(
        val name: String,
        val method: Int,
        val compressedSize: Long,
        val localHeaderOffset: Long,
    )

    private fun snapshot(entry: Entry) = EntrySnapshot(
        entry.name,
        entry.method,
        entry.compressedSize,
        entry.localHeaderOffset,
    )

    private fun snapshots(entries: List<Entry>) = entries.map(::snapshot)

    private fun centralDirectory(zip: ByteArray): Pair<Eocd, List<Entry>> {
        val eocd = findEocd(zip)
        val start = eocd.cdOffset.toInt()
        val entries =
            parseCentralDirectory(
                zip.copyOfRange(start, start + eocd.cdSize.toInt()),
            )
        return eocd to entries
    }

    private fun fetchRange(
        bytes: ByteArray,
        range: LongRange,
    ): BufferedSource {
        val start = range.first.toInt()
        val end = minOf(range.last, bytes.size - 1L).toInt()
        return Buffer().write(bytes.copyOfRange(start, end + 1))
    }

    private fun rawDeflate(data: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        DeflaterOutputStream(output, deflater).use { it.write(data) }
        deflater.end()
        return output.toByteArray()
    }

    private fun localHeader(
        method: Int,
        name: String,
        compressedSize: Long,
        extra: ByteArray = ByteArray(0),
    ): ByteArray {
        val nameBytes = name.toByteArray()
        val buffer = ByteBuffer.allocate(30).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0x04034b50)
        buffer.putShort(20.toShort())
        buffer.putShort(0.toShort())
        buffer.putShort(method.toShort())
        buffer.putShort(0.toShort())
        buffer.putShort(0.toShort())
        buffer.putInt(0)
        buffer.putInt(compressedSize.toInt())
        buffer.putInt(compressedSize.toInt())
        buffer.putShort(nameBytes.size.toShort())
        buffer.putShort(extra.size.toShort())
        return buffer.array() + nameBytes + extra
    }

    @Test
    fun `finds EOCD and parses central directory`() {
        val zip = sampleZip()
        val (eocd, entries) = centralDirectory(zip)

        assertEquals(zip.size - 22, eocd.recordOffset)
        assertEquals(listOf("folder/hello.txt", "second.bin"), entries.map { it.name })
        assertEquals(listOf(8, 8), entries.map { it.method })
        assertEquals(parseCentralDirectory(bytesAt(zip, eocd)).size, entries.size)
        entries.forEach { entry ->
            assertEquals(0x04034b50L, zip.readUIntLittleEndian(entry.localHeaderOffset.toInt()))
        }
    }

    private fun bytesAt(
        zip: ByteArray,
        eocd: Eocd,
    ): ByteArray {
        val start = eocd.cdOffset.toInt()
        return zip.copyOfRange(start, start + eocd.cdSize.toInt())
    }

    @Test
    fun `finds EOCD before a comment`() {
        val comment = "archive comment"
        val zip = sampleZip(comment)
        val eocd = findEocd(zip)

        assertEquals(zip.size - 22 - comment.length, eocd.recordOffset)
        assertEquals(0x06054b50L, zip.readUIntLittleEndian(eocd.recordOffset))
    }

    @Test
    fun `rejects missing EOCD`() {
        assertThrows(IllegalStateException::class.java) { findEocd(ByteArray(30)) }
        assertThrows(IllegalStateException::class.java) { findEocd(sampleZip().copyOfRange(0, 21)) }
    }

    @Test
    fun `reads directory from full tail without extra fetch`() {
        val zip = sampleZip()
        val fetched = mutableListOf<LongRange>()

        val directory =
            readZipDirectory(zip, zip.size.toLong()) { range ->
                fetched += range
                fetchRange(zip, range)
            }

        val (eocd, entries) = centralDirectory(zip)
        assertEquals(emptyList<LongRange>(), fetched)
        assertEquals(eocd.cdOffset, directory.cdOffset)
        assertEquals(snapshots(entries), snapshots(directory.entries))
    }

    @Test
    fun `reads directory when central directory is outside the tail`() {
        val zip = sampleZip()
        val tail = zip.copyOfRange(zip.size - 22, zip.size)
        val eocd = findEocd(tail)
        val fetched = mutableListOf<LongRange>()

        val directory =
            readZipDirectory(tail, zip.size.toLong()) { range ->
                fetched += range
                fetchRange(zip, range)
            }

        val expected = centralDirectory(zip).second
        assertEquals(
            listOf(eocd.cdOffset..<(eocd.cdOffset + eocd.cdSize)),
            fetched,
        )
        assertEquals(snapshots(expected), snapshots(directory.entries))
        assertEquals(eocd.cdOffset, directory.cdOffset)
    }

    @Test
    fun `reads directory by total size`() {
        val zip = sampleZip()
        val fetched = mutableListOf<LongRange>()

        val directory =
            readZipDirectory(zip.size.toLong()) { range ->
                fetched += range
                fetchRange(zip, range)
            }

        assertEquals(listOf(0L..<zip.size.toLong()), fetched)
        assertEquals(snapshots(centralDirectory(zip).second), snapshots(directory.entries))
    }

    @Test
    fun `adjusts offsets for a prepended archive`() {
        val zip = sampleZip()
        val prefix = ByteArray(37) { 0x5A }
        val combined = prefix + zip
        val (originalEocd, originalEntries) = centralDirectory(zip)

        val directory =
            readZipDirectory(combined, combined.size.toLong()) { range ->
                fetchRange(combined, range)
            }

        assertEquals(originalEocd.cdOffset + prefix.size, directory.cdOffset)
        assertEquals(
            originalEntries.map { it.localHeaderOffset + prefix.size },
            directory.entries.map { it.localHeaderOffset },
        )
        assertEquals(
            originalEntries.map { it.name },
            directory.entries.map { it.name },
        )
    }

    @Test
    fun `finds ZIP64 EOCD`() {
        val tail = ByteArray(56 + 22)
        val buffer = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0, 0x06064b50)
        buffer.putLong(4, 44L)
        buffer.putLong(40, 1234L)
        buffer.putLong(48, 5678L)
        buffer.putInt(56, 0x06054b50)
        buffer.putInt(68, -1)
        buffer.putInt(72, -1)
        buffer.putShort(76, 0.toShort())

        val eocd = findEocd(tail)

        assertEquals(1234L, eocd.cdSize)
        assertEquals(5678L, eocd.cdOffset)
        assertEquals(0, eocd.recordOffset)
    }

    @Test
    fun `parses ZIP64 central directory entries`() {
        val name = "big.bin".toByteArray()
        val extra = ByteBuffer.allocate(4 + 24).order(ByteOrder.LITTLE_ENDIAN)
        extra.putShort(1.toShort())
        extra.putShort(24.toShort())
        extra.putLong(9999L)
        extra.putLong(1234L)
        extra.putLong(5678L)
        val central = ByteBuffer.allocate(46 + name.size + extra.capacity()).order(ByteOrder.LITTLE_ENDIAN)
        central.putInt(0x02014b50)
        central.putShort(20.toShort())
        central.putShort(20.toShort())
        central.putShort(0.toShort())
        central.putShort(8.toShort())
        central.putShort(0.toShort())
        central.putShort(0.toShort())
        central.putInt(0)
        central.putInt(-1)
        central.putInt(-1)
        central.putShort(name.size.toShort())
        central.putShort(extra.capacity().toShort())
        central.putShort(0.toShort())
        central.putShort(0.toShort())
        central.putShort(0.toShort())
        central.putInt(0)
        central.putInt(-1)
        central.put(name)
        central.put(extra.array())

        val entries = parseCentralDirectory(central.array())

        assertEquals(1, entries.size)
        assertEquals("big.bin", entries[0].name)
        assertEquals(8, entries[0].method)
        assertEquals(1234L, entries[0].compressedSize)
        assertEquals(5678L, entries[0].localHeaderOffset)
    }

    @Test
    fun `reads stored entries with extra headers and decode`() {
        val payload = "stored payload".toByteArray()
        val header = localHeader(0, "stored.txt", payload.size.toLong(), ByteArray(3) { 7 })
        val source = Buffer().write(header + payload)

        val decoded =
            readEntry(
                source,
                payload.size.toLong(),
                method = 0,
                decode = { Buffer().write(it.readByteArray().reversedArray()) },
            ).buffer().readByteArray()

        assertArrayEquals(payload.reversedArray(), decoded)
    }

    @Test
    fun `reads deflated entries`() {
        val payload = ByteArray(400) { (it % 23).toByte() }
        val compressed = rawDeflate(payload)
        val header = localHeader(8, "deflated.bin", compressed.size.toLong())
        val source = Buffer().write(header + compressed)

        val result = readEntry(source, compressed.size.toLong(), method = 8).buffer().readByteArray()

        assertArrayEquals(payload, result)
    }

    @Test
    fun `reads ZIP entry through range fetch`() {
        val zip = sampleZip()
        val expected = ByteArray(300) { it.toByte() }
        val entry = centralDirectory(zip).second.first { it.name == "second.bin" }
        val fetched = mutableListOf<LongRange>()

        val result =
            readZipEntry(
                entry,
                fetch = { range ->
                    fetched += range
                    fetchRange(zip, range)
                },
            ).use { it.buffer().readByteArray() }

        assertArrayEquals(expected, result)
        assertEquals(listOf(entry.dataRange), fetched)
    }

    @Test
    fun `rejects unsupported methods and invalid local headers`() {
        assertThrows(IllegalArgumentException::class.java) {
            readEntry(Buffer(), 0, method = 99)
        }
        assertThrows(IllegalArgumentException::class.java) {
            readEntry(Buffer().write(ByteArray(40)), 0, method = 0)
        }
    }

    @Test
    fun `bounds sources with fixedLength`() {
        val truncated = Buffer().writeUtf8("abcdef").fixedLength(4)
        assertEquals("abcd", truncated.buffer().readUtf8())

        val tooShort = Buffer().writeUtf8("ab").fixedLength(4).buffer()
        assertThrows(EOFException::class.java) { tooShort.readUtf8() }
    }

    @Test
    fun `builds range requests and entry data ranges`() {
        val entry = Entry("file.bin", 8, 100, 1000)
        val expected = 1000L..(1000L + MAX_LOCAL_FILE_HEADER + 100L)

        assertEquals(expected, dataRange(1000L, 100L))
        assertEquals(expected, entry.dataRange)
        assertEquals(512, MAX_LOCAL_FILE_HEADER)
        assertEquals(65558, MAX_EOCD_SEARCH)

        val request =
            Request
                .Builder()
                .url("https://example.test/archive.zip")
                .range(10L..19L)
                .build()
        assertEquals("bytes=10-19", request.header("Range"))
    }
}
