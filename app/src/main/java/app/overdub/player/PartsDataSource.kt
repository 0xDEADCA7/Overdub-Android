package app.overdub.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import app.overdub.PART

/** Читает поток частями: на просьбу отдать его целиком YouTube отвечает в разы медленнее. */
@UnstableApi
internal class PartsDataSource(private val upstream: HttpDataSource) : DataSource {
    private lateinit var spec: DataSpec

    /** Место в файле и его конец. */
    private var position = 0L
    private var end = 0L
    private var left = 0L

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        position = dataSpec.position
        end = Long.MAX_VALUE
        openPart()
        val size = upstream.responseHeaders["Content-Range"]?.firstOrNull()?.substringAfterLast('/')?.toLongOrNull()
        end = size ?: (position + left)
        if (dataSpec.length != C.LENGTH_UNSET.toLong()) end = minOf(end, dataSpec.position + dataSpec.length)
        return end - position
    }

    private fun openPart() {
        val asked = if (spec.length == C.LENGTH_UNSET.toLong()) Long.MAX_VALUE else spec.position + spec.length - position
        val size = minOf(PART, asked, end - position)
        left = upstream.open(spec.buildUpon().setPosition(position).setLength(size).build())
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (position >= end) return C.RESULT_END_OF_INPUT
        if (left == 0L) {
            upstream.close()
            openPart()
        }
        val count = upstream.read(buffer, offset, minOf(length.toLong(), left).toInt())
        if (count == C.RESULT_END_OF_INPUT) return count
        position += count
        left -= count
        return count
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun addTransferListener(listener: TransferListener) = upstream.addTransferListener(listener)

    override fun close() = upstream.close()

    class Factory(private val upstream: DefaultHttpDataSource.Factory) : DataSource.Factory {
        override fun createDataSource() = PartsDataSource(upstream.createDataSource())
    }
}
