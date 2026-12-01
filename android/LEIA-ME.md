# FileSwift para Android

O mesmo servidor do FileSwift (`main.py`, sem nenhuma mudança) rodando dentro do celular,
com o Python do [Chaquopy](https://chaquo.com/chaquopy/). Os outros aparelhos do Wi-Fi
entram pelo endereço ou pelo QR code que aparece na tela do app.

## Como funciona

- **Tela (`MainActivity.kt`)**: Ligar/Desligar, endereço + QR code, os números da janela do
  computador (aparelhos conectados, acessos hoje, tempo ligado, lidos do `/api/stats`) e a
  pasta dos arquivos. Enquanto não houver senha, avisa para criá-la por este celular.
- **Servidor (`ServidorService.kt`)**: roda num processo só dele (`:servidor`), com
  notificação fixa, CPU/Wi-Fi acordados e `MulticastLock` para o mDNS (`fs.local`).
  Desligar encerra o processo.
- **Compartilhar (`ReceberActivity.kt`, `Receber.kt`)**: o FileSwift aparece no menu
  Compartilhar do Android. Arquivos (um ou vários) vão para a pasta do FileSwift, sem
  sobrescrever (`foto (2).jpg`); texto ou link vira um Texto Rápido, gravado direto no
  `fileswift.db`. Funciona com o servidor desligado (oferece "Ligar agora").
- **Ponte (`python/fileswift_android.py`)**: aponta as pastas e a porta e liga o waitress.
- **Código do servidor**: não é copiado para cá. Na hora de compilar, a tarefa
  `copiarServidor` leva `main.py`, `templates/` e `static/logo.png` da raiz para os assets;
  o app extrai na primeira vez (e depois de cada atualização).

## Onde ficam as coisas no celular

| O quê | Onde |
|---|---|
| Arquivos compartilhados | pasta `FileSwift` do celular (com "Acesso a todos os arquivos"), ou dentro do app sem essa permissão. Ao liberar, o que já estava dentro do app vai para a pasta. |
| Senha, banco dos textos, log | pasta interna do app (`files/dados`) |

## Compilar

Precisa de Java 17, Android SDK e **Python 3.10** no PC (o pip do Chaquopy roda nele).

```bash
cd android
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew assembleRelease   # celular (arm64)
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew assembleDebug -Pemulador   # + x86_64
```

APK em `app/build/outputs/apk/release/app-release.apk`.

**Assinatura:** as versões publicadas são assinadas com a chave do FileSwift
(`keystore.properties`, fora do git; SHA-256 `6F:47:FF:FF:…:B7:75:94`). Toda atualização
precisa sair com essa mesma chave, ou o Android recusa instalar por cima. Sem o
`keystore.properties`, o APK sai com a chave de debug do PC (bom só para testar).

**Nova versão:** suba `versao` e `numeroVersao` em `app/build.gradle.kts` (a versão do
Android é separada do `VERSION` do desktop), compile, anexe o APK numa Release
`android-vX.Y.Z` no GitHub e troque o link do APK nos dois READMEs.

As dependências estão em `requirements-android.txt`: as mesmas da raiz, menos o Pillow
(11.0.0, a versão que o Chaquopy tem compilada) e o zeroconf (0.39.4, a última em Python puro).
