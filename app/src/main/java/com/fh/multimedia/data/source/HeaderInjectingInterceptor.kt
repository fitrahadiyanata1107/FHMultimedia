package com.fh.multimedia.data.source

import okhttp3.Interceptor
import okhttp3.Response
import java.util.concurrent.ConcurrentHashMap

/**
 * Dynamic OkHttp [Interceptor] that injects per-host headers (`User-Agent`, `Referer`, `Origin`,
 * optional Bearer token) so video streams and comic/novel images avoid hotlink blocking.
 */
class HeaderInjectingInterceptor(
    initialRules: Map<String, SourceRequestHeaders> = emptyMap()
) : Interceptor {

    private val hostRules = ConcurrentHashMap<String, SourceRequestHeaders>().apply {
        initialRules.forEach { (hostFragment, headers) ->
            put(hostFragment.lowercase(), headers)
        }
    }

    /** Registers or replaces header rules for any URL whose host contains [hostFragment]. */
    fun registerRule(hostFragment: String, headers: SourceRequestHeaders) {
        hostRules[hostFragment.lowercase()] = headers
    }

    /** Resolves effective header map for a given [host] string. */
    fun resolveHeadersForHost(host: String): Map<String, String> {
        val low = host.lowercase()
        val matched = hostRules.entries.firstOrNull { low.contains(it.key) }?.value
            ?: return emptyMap()
        return matched.toMap()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val headers = resolveHeadersForHost(original.url.host)
        if (headers.isEmpty()) return chain.proceed(original)

        val builder = original.newBuilder()
        headers.forEach { (name, value) ->
            if (original.header(name).isNullOrBlank()) {
                builder.header(name, value)
            }
        }
        return chain.proceed(builder.build())
    }
}
