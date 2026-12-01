package io.github.brunomint.fileswift

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.util.Log
import androidx.core.app.NotificationCompat
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File

/**
 * O servidor do FileSwift, num processo só dele (":servidor"), com notificação fixa.
 * Ligar: extrai main.py e os templates (se for a primeira vez ou o app foi atualizado) e roda
 * o Python. Desligar: encerra o processo inteiro (o waitress não tem um "parar" simples).
 */
class ServidorService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var ligado = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACAO_PARAR) {
            parar()
            return START_NOT_STICKY
        }
        mostrarNotificacao(getString(R.string.ligando))
        if (!ligado) {
            ligado = true
            segurarAcordado()
            Thread({ rodarServidor() }, "servidor").start()
            Thread({ esperarNoAr() }, "aviso").start()
        }
        return START_NOT_STICKY
    }

    private fun rodarServidor() {
        try {
            val pasta = extrairServidor()
            val dados = Pastas.dados(this)
            val arquivos = Pastas.arquivos(this)
            if (!Python.isStarted()) Python.start(AndroidPlatform(this))
            Python.getInstance().getModule("fileswift_android").callAttr(
                "iniciar", pasta.absolutePath, dados.absolutePath, arquivos.absolutePath, Rede.PORTA
            )
        } catch (e: Throwable) {
            Log.e(TAG, "o servidor parou", e)
            mostrarNotificacao("Erro ao ligar: ${e.message?.take(80)}")
        }
    }

    /** quando o servidor responder, troca "Ligando…" pelo endereço */
    private fun esperarNoAr() {
        repeat(240) {
            if (Rede.estatisticas() != null) {
                mostrarNotificacao(Rede.endereco() ?: getString(R.string.sem_wifi))
                return
            }
            Thread.sleep(500)
        }
    }

    /** copia assets/servidor para a pasta interna, só quando a MARCA mudou (app atualizado) */
    private fun extrairServidor(): File {
        val destino = File(filesDir, "servidor")
        val versao = assets.open("servidor/MARCA").bufferedReader().use { it.readText().trim() }
        val marca = File(destino, "MARCA")
        if (marca.exists() && marca.readText().trim() == versao) return destino
        mostrarNotificacao(getString(R.string.preparando))
        destino.deleteRecursively()
        copiarAssets("servidor", destino)
        return destino
    }

    private fun copiarAssets(caminho: String, destino: File) {
        val filhos = assets.list(caminho) ?: emptyArray()
        if (filhos.isEmpty()) {
            destino.parentFile?.mkdirs()
            assets.open(caminho).use { entrada -> destino.outputStream().use { entrada.copyTo(it) } }
            return
        }
        destino.mkdirs()
        filhos.forEach { copiarAssets("$caminho/$it", File(destino, it)) }
    }

    /**
     * Tela apagada não pode derrubar o servidor: segura a CPU e o Wi-Fi acordados. O
     * MulticastLock deixa o celular ouvir as perguntas do mDNS (o nome fs.local).
     */
    private fun segurarAcordado() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fileswift:servidor").apply { acquire() }
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val modo = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        wifiLock = wm.createWifiLock(modo, "fileswift:wifi").apply { acquire() }
        multicastLock = wm.createMulticastLock("fileswift:mdns").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun parar() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wifiLock?.let { if (it.isHeld) it.release() }
        multicastLock?.let { if (it.isHeld) it.release() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        Process.killProcess(Process.myPid())
    }

    private fun mostrarNotificacao(texto: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CANAL, getString(R.string.canal), NotificationManager.IMPORTANCE_LOW)
            )
        }
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val desligar = PendingIntent.getService(
            this, 1, Intent(this, ServidorService::class.java).setAction(ACAO_PARAR), PendingIntent.FLAG_IMMUTABLE
        )
        val n: Notification = NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(getString(R.string.ligado))
            .setContentText(texto)
            .setContentIntent(abrir)
            .addAction(0, getString(R.string.desligar), desligar)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_NOTIFICACAO, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID_NOTIFICACAO, n)
        }
    }

    companion object {
        const val ACAO_PARAR = "io.github.brunomint.fileswift.PARAR"
        private const val CANAL = "servidor"
        private const val ID_NOTIFICACAO = 1
        private const val TAG = "FileSwift"
    }
}
