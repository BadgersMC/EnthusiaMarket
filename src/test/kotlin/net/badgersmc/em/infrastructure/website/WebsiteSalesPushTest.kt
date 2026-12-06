package net.badgersmc.em.infrastructure.website

import com.google.gson.JsonParser
import net.badgersmc.em.domain.shop.WebsitePublicSale
import net.badgersmc.em.domain.shop.WebsitePublicSalePage
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.URI
import java.net.http.HttpRequest
import java.nio.ByteBuffer
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Flow
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class WebsiteSalesPushTest {
    private val secret = "outbound-test-secret-for-market-sales-v2"
    private val generation = UUID.fromString("4a200000-0000-4000-8000-000000000001")
    private val uri = URI.create("https://market.example$SALES_PUSH_PATH")

    @Test
    fun `a lost acknowledgment resumes from the receiver cursor on the next attempt`() {
        var committed: String? = null
        val reads = mutableListOf<Long>()
        val published = mutableListOf<Long>()
        val sale = WebsitePublicSale(1, "stall12", "", "diamond", 2, 30, Instant.now().toEpochMilli(), UUID.randomUUID())
        val pages = WebsiteSalesPages({ generation }, { after ->
            reads.add(after)
            WebsitePublicSalePage(if (after == 0L) listOf(sale) else emptyList(), null, 1)
        }, { null })
        WebsiteSalesPush(uri, secret, { generation }, pages) { request ->
            val bytes = body(request)
            val payload = JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject
            assertEquals(SALES_PUSH_PATH, request.uri().path)
            val time = request.headers().firstValue("X-Enthusia-Timestamp").orElseThrow()
            val nonce = request.headers().firstValue("X-Enthusia-Nonce").orElseThrow()
            assertEquals(marketSalesSignature(secret, time, nonce, bytes),
                request.headers().firstValue("X-Enthusia-Signature").orElseThrow())
            assertEquals(generation.toString(), payload["generation"].asString)
            if (payload.has("after")) {
                if (committed == null) {
                    assertEquals(true, payload["after"].isJsonNull)
                    published.add(payload["items"].asJsonArray.size().toLong())
                    committed = "1"
                    throw IOException("Response lost after commit")
                }
                assertEquals("1", payload["after"].asString)
                assertEquals(0, payload["items"].asJsonArray.size())
            } else {
                assertEquals(2, payload.entrySet().size)
            }
            """{"protocol":2,"generation":"$generation","cursor":${committed?.let { "\"$it\"" } ?: "null"}}"""
        }.use {
            assertFailsWith<IOException> { it.pushOnce() }
            it.pushOnce()
        }
        assertEquals(listOf(0L, 1L), reads)
        assertEquals(listOf(1L), published)
    }

    @Test
    fun `wrong generation prevents any archive read or sale transmission`() {
        var requests = 0
        val pages = WebsiteSalesPages({ generation }, { error("Archive must not be read") }, { null })
        WebsiteSalesPush(uri, secret, { generation }, pages) {
            requests++
            """{"protocol":2,"generation":"${UUID.randomUUID()}","cursor":null}"""
        }.use { assertFailsWith<IllegalStateException> { it.pushOnce() } }
        assertEquals(1, requests)
    }

    @Test
    fun `producer generation changes before transmission are rejected`() {
        var current = generation
        val pages = WebsiteSalesPages({ current }, {
            current = UUID.randomUUID()
            WebsitePublicSalePage(emptyList(), null, 0)
        }, { null })
        assertNull(pages.read(0, generation))
    }

    private fun body(request: HttpRequest): ByteArray {
        val future = CompletableFuture<ByteArray>()
        val data = java.io.ByteArrayOutputStream()
        request.bodyPublisher().orElseThrow().subscribe(object : Flow.Subscriber<ByteBuffer> {
            override fun onSubscribe(subscription: Flow.Subscription) = subscription.request(Long.MAX_VALUE)
            override fun onNext(item: ByteBuffer) { data.write(ByteArray(item.remaining()).also { item.get(it) }) }
            override fun onError(throwable: Throwable) { future.completeExceptionally(throwable) }
            override fun onComplete() { future.complete(data.toByteArray()) }
        })
        return future.join()
    }
}
