package io.github.brunomint.fileswift

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import java.io.File

/**
 * Onde ficam as coisas do FileSwift no celular.
 *
 * - dados(): config.json (senha), banco dos textos rápidos, log e QR code. Pasta interna do
 *   app: ninguém mexe, e sobrevive às atualizações.
 * - arquivos(): os arquivos compartilhados. Com "Acesso a todos os arquivos" liberado, é a
 *   pasta "FileSwift" do celular, que aparece no gerenciador de arquivos e no cabo USB. Sem a
 *   permissão, fica dentro do app (só dá para ver e mandar pela página do FileSwift).
 */
object Pastas {
    const val NOME = "FileSwift"

    fun dados(ctx: Context): File = File(ctx.filesDir, "dados").apply { mkdirs() }

    private fun interna(ctx: Context): File = File(ctx.filesDir, "arquivos")
    fun publica(): File = File(Environment.getExternalStorageDirectory(), NOME)

    fun temAcesso(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ctx.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /** senha já criada? (antes disso, quem abrir a página primeiro escolhe a senha) */
    fun temSenha(ctx: Context): Boolean {
        val config = File(dados(ctx), "config.json")
        return config.exists() && config.readText().contains("\"senha_hash\"")
    }

    /**
     * A pasta dos arquivos compartilhados, pronta para usar. Ao ganhar a permissão, traz para a
     * pasta pública o que tinha sido enviado enquanto os arquivos ficavam dentro do app.
     */
    fun arquivos(ctx: Context): File {
        val interna = interna(ctx)
        if (!temAcesso(ctx)) return interna.apply { mkdirs() }
        val publica = publica()
        File(publica, "uploads").mkdirs()
        if (!publica.isDirectory) return interna.apply { mkdirs() }
        if (interna.exists()) {
            mover(interna, publica)
            anunciar(ctx, publica)
        }
        return publica
    }

    /**
     * Onde os arquivos estão agora, sem mover nada (para o Compartilhar: o servidor pode estar
     * ligado usando essa pasta, e mover os arquivos debaixo dele confundiria a galeria).
     */
    fun arquivosAgora(ctx: Context): File {
        val publica = publica()
        if (temAcesso(ctx) && (publica.isDirectory || publica.mkdirs())) return publica
        return interna(ctx).apply { mkdirs() }
    }

    fun ehPublica(pasta: File): Boolean = pasta.absolutePath == publica().absolutePath

    /**
     * Avisa o Android dos arquivos da pasta: sem isso, gerenciadores de arquivos que leem o
     * índice de mídia (e o PC pelo cabo USB) não mostram o que foi criado direto no disco.
     */
    fun anunciar(ctx: Context, raiz: File) {
        val arquivos = raiz.walkTopDown().filter { it.isFile }.map { it.absolutePath }.toList()
        if (arquivos.isNotEmpty()) MediaScannerConnection.scanFile(ctx, arquivos.toTypedArray(), null, null)
    }

    /** move de dentro do app para a pasta do celular (sem sobrescrever nada que já esteja lá) */
    private fun mover(de: File, para: File) {
        de.listFiles()?.forEach { item ->
            val destino = File(para, item.name)
            if (item.isDirectory) {
                destino.mkdirs()
                mover(item, destino)
                item.delete()
            } else if (!destino.exists()) {
                try {
                    item.copyTo(destino)
                    item.delete()
                } catch (e: Exception) {
                    // fica onde estava; na próxima vez tenta de novo
                }
            }
        }
        de.delete()
    }
}
