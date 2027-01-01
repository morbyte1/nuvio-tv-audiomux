package com.nuvio.tv.audiomux

/**
 * Mensagens amigáveis em pt-BR para estados de carregamento, buffering e falhas HTTP
 * retornadas pelo servidor nuvio-audiomux.
 */
object AudioMuxErrorTranslator {

    const val MSG_OPENING = "Preparando reprodução"
    const val MSG_SEGMENT_WAIT_503 = "Gerando próximo trecho no servidor"
    const val MSG_SESSION_EXPIRED_404 = "Atualizando fontes"
    const val MSG_SOURCE_BLOCKED_410 = "Esta fonte foi bloqueada para este título"
    const val MSG_SERVER_OFFLINE = "Servidor offline na rede."
    const val MSG_SOURCE_FAILED_NEXT = "Tentando a próxima fonte"
    const val MSG_FAILOVER_LIMIT = "Não foi possível reproduzir após tentar várias fontes."
    const val MSG_SKIPPED_SESSION = "Fonte pulada e ocultada nesta sessão"
    const val MSG_SEEK_RECOVERING = "Recarregando trecho após avançar"

    fun translateHttpError(
        statusCode: Int,
        requestUrl: String? = null,
        serverOnline: Boolean? = null
    ): String {
        val url = requestUrl.orEmpty()
        return when (statusCode) {
            503 -> if (url.contains("/proxy/hls/", ignoreCase = true)) {
                MSG_SEGMENT_WAIT_503
            } else {
                MSG_SOURCE_FAILED_NEXT
            }
            404 -> MSG_SESSION_EXPIRED_404
            410 -> MSG_SOURCE_BLOCKED_410
            502 -> if (serverOnline == false) MSG_SERVER_OFFLINE else MSG_SOURCE_FAILED_NEXT
            else -> if (serverOnline == false) MSG_SERVER_OFFLINE else MSG_SOURCE_FAILED_NEXT
        }
    }

    fun translatePlaybackError(
        httpCode: Int?,
        isNetworkConnectError: Boolean,
        isSeekInProgress: Boolean,
        requestUrl: String? = null,
        serverOnline: Boolean? = null,
        hadRecentServerActivity: Boolean = false
    ): String {
        val serverMayBeAlive = serverOnline != false || hadRecentServerActivity
        if (httpCode != null) {
            val isHls = requestUrl.orEmpty().contains("/proxy/hls/", ignoreCase = true)
            if ((httpCode == 502 || httpCode == 504) && isHls && serverMayBeAlive) {
                return if (isSeekInProgress) MSG_SEEK_RECOVERING else MSG_SOURCE_FAILED_NEXT
            }
            return translateHttpError(httpCode, requestUrl, serverOnline)
        }
        if (isSeekInProgress && serverMayBeAlive) {
            return MSG_SEEK_RECOVERING
        }
        if (isNetworkConnectError && serverOnline == false && !hadRecentServerActivity) {
            return MSG_SERVER_OFFLINE
        }
        return MSG_SOURCE_FAILED_NEXT
    }

    fun shouldRefreshStreamsOnHttpError(statusCode: Int, requestUrl: String?): Boolean {
        val url = requestUrl.orEmpty()
        return statusCode == 404 &&
            (url.contains("/proxy/hls/", ignoreCase = true) ||
                url.contains("/proxy/direct/", ignoreCase = true) ||
                url.contains("/proxy/smart/", ignoreCase = true))
    }

    fun shouldFailoverImmediately(statusCode: Int): Boolean {
        return statusCode == 410 || statusCode == 502
    }
}
