package os.meka.backend

import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Duration
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** The longest an answer's body may take after the request's own timeout. */
private val BODY_LIMIT: Duration = Duration.ofSeconds(30)

/**
 * [HttpClient.send] with a limit on the whole answer. The JDK's request timeout ends when the headers arrive, so a
 * server that then stops sending its body would hold the caller for ever (the stuck reading of 2026-12-09); here the
 * body has [BODY_LIMIT] more, then the exchange is cancelled and it fails like any other timeout. For answers read
 * whole (a string, or thrown away); a streamed body is the reader's own to limit.
 */
internal fun <T> HttpClient.sendWithin(request: HttpRequest, handler: HttpResponse.BodyHandler<T>, body: Duration = BODY_LIMIT): HttpResponse<T> {
    val limit = request.timeout().orElse(BODY_LIMIT).plus(body)
    val answer = sendAsync(request, handler)
    try {
        return answer.get(limit.toMillis(), TimeUnit.MILLISECONDS)
    } catch (e: TimeoutException) {
        answer.cancel(true)
        throw HttpTimeoutException("the answer didn't finish in ${limit.toSeconds()} s")
    } catch (e: InterruptedException) {
        answer.cancel(true)
        throw e
    } catch (e: ExecutionException) {
        throw e.cause ?: e
    }
}
