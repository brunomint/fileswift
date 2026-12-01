package io.github.brunomint.fileswift

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL

/** Coisas de rede usadas pela tela e pelo serviço. */
object Rede {
    /** a mesma porta do FileSwift no computador (main.py) */
    const val PORTA = 5678

    /**
     * IP deste celular na rede local. Prefere o Wi-Fi (wlan*) e, com o roteador do celular
     * ligado, a rede dele (ap*, swlan*); ignora dados móveis (rmnet*) e a interface local.
     */
    fun ipLocal(): String? {
        val candidatos = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { nic -> nic.inetAddresses.toList().filterIsInstance<Inet4Address>().map { nic.name to it } }
                .filter { (_, ip) -> ip.isSiteLocalAddress }
        } catch (e: Exception) {
            emptyList()
        }
        fun peso(nome: String) = when {
            nome.startsWith("wlan") -> 0
            nome.startsWith("ap") || nome.startsWith("swlan") -> 1
            nome.startsWith("eth") -> 2
            nome.startsWith("rmnet") || nome.startsWith("ccmni") -> 9
            else -> 5
        }
        return candidatos.minByOrNull { peso(it.first) }?.second?.hostAddress
    }

    fun endereco(): String? = ipLocal()?.let { "http://$it:$PORTA" }

    const val LOCAL = "http://127.0.0.1:$PORTA"

    /** o que a tela mostra embaixo do QR code (vem do /api/stats, que não pede login) */
    data class Estatisticas(val conectados: Int, val acessosHoje: Int, val tempoAtivo: String)

    /**
     * Pergunta ao servidor como ele está. null = não respondeu (desligado ou ainda ligando).
     * Bloqueia: chame fora da thread da tela.
     */
    fun estatisticas(): Estatisticas? = try {
        val c = URL("$LOCAL/api/stats").openConnection() as HttpURLConnection
        c.connectTimeout = 1000
        c.readTimeout = 4000
        c.instanceFollowRedirects = false
        val r = if (c.responseCode == 200) {
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            Estatisticas(
                j.optInt("dispositivos_conectados"),
                j.optInt("acessos_hoje"),
                j.optString("tempo_ativo", "00:00:00")
            )
        } else null
        c.disconnect()
        r
    } catch (e: Exception) {
        null
    }
}
