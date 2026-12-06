package net.badgersmc.em.infrastructure.website

import com.google.gson.JsonParser
import net.badgersmc.em.websync.WebsiteSyncJson
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.HexFormat
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.logging.Logger
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal const val SALES_PUSH_PATH = "/api/community/sales-ingest"

/** Each attempt resumes at Cloudflare's committed checkpoint, including after a lost response. */
internal class WebsiteSalesPush(
    private val endpoint: URI,
    private val secret: String,
    private val generation: () -> UUID,
    private val pages: WebsiteSalesPages,
    private val send: (HttpRequest) -> String = salesPushTransport(),
) : AutoCloseable {
    private val executor = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "EnthusiaMarket-SalesPush").apply { isDaemon = true }
    }

    init {
        require(endpoint.scheme == "https" && endpoint.host != null && endpoint.rawPath == SALES_PUSH_PATH &&
            endpoint.rawUserInfo == null && endpoint.rawQuery == null && endpoint.rawFragment == null)
        require(secret.length in 32..8192 && secret.none(Char::isISOControl))
    }

    fun start(log: Logger) {
        executor.scheduleWithFixedDelay({
            runCatching { pushOnce() }.onFailure { log.warning("Market sales push unavailable; will retry from the receiver checkpoint") }
        }, 0, 60, TimeUnit.SECONDS)
    }

    fun pushOnce() {
        val expected = generation()
        val discovery = post(mapOf("protocol" to 2, "generation" to expected.toString()), expected)
        val after = cursor(discovery)
        if (generation() != expected) return
        val page = pages.read(after?.toLong() ?: 0, expected) ?: return
        if (generation() != expected) return
        val acknowledgment = post(page + ("after" to after), expected)
        check(cursor(acknowledgment) == page["checkpointCursor"]) { "Unexpected sales checkpoint acknowledgment" }
    }

    private fun post(payload: Map<String, Any?>, expected: UUID): com.google.gson.JsonObject {
        val body = WebsiteSyncJson.bytes(payload)
        require(body.size <= 150_000)
        val time = System.currentTimeMillis().toString()
        val nonce = UUID.randomUUID().toString()
        val request = HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofSeconds(8))
            .header("Content-Type", "application/json")
            .header("X-Enthusia-Timestamp", time)
            .header("X-Enthusia-Nonce", nonce)
            .header("X-Enthusia-Signature", marketSalesSignature(secret, time, nonce, body))
            .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build()
        val response = JsonParser.parseString(send(request)).asJsonObject
        check(response.get("protocol")?.asInt == 2 && response.get("generation")?.asString == expected.toString())
        return response
    }

    private fun cursor(response: com.google.gson.JsonObject): String? {
        val value = requireNotNull(response.get("cursor"))
        if (value.isJsonNull) return null
        require(value.isJsonPrimitive && value.asJsonPrimitive.isString)
        val text = value.asString
        require(text.toLongOrNull()?.takeIf { it >= 0 }?.toString() == text)
        return text
    }

    override fun close() { executor.shutdownNow() }
}

internal fun marketSalesSignature(secret: String, time: String, nonce: String, body: ByteArray): String {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
    mac.update("$time\n$nonce\n$SALES_PUSH_PATH\n".toByteArray(Charsets.UTF_8))
    return HexFormat.of().formatHex(mac.doFinal(body))
}

private fun salesPushTransport(): (HttpRequest) -> String {
    val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
        .followRedirects(HttpClient.Redirect.NEVER).build()
    val body = HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(Charsets.UTF_8), 1024)
    return { request ->
        val response = client.send(request, body)
        check(response.statusCode() == 200) { "Market sales receiver returned HTTP ${response.statusCode()}" }
        check(response.headers().firstValue("content-type").orElse("").startsWith("application/json"))
        response.body()
    }
}
