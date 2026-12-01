# 🚀 FileSwift

🇺🇸 [English](README.en.md)

FileSwift é um servidor de arquivos para a sua rede local: acesse, organize e compartilhe fotos, vídeos e documentos pelo navegador, de qualquer dispositivo conectado ao mesmo Wi-Fi — sem depender de nuvem, sem instalar app nenhum no celular. Vem também com **Textos Rápidos**, um bloco de notas com suporte a anexar PDFs (etiquetas dos Correios, notas fiscais, etc.), pensado pra quem cola confirmações de pedido o dia inteiro.

## ✨ Funcionalidades

- 📁 **Galeria de arquivos** — navegação por pastas, com miniaturas de imagens e vídeos, separados de documentos
- 📤 **Upload por clique ou arrastar-e-soltar**, múltiplos arquivos de uma vez
- 📝 **Textos Rápidos** — notas com destaque automático de e-mail/CPF/CEP/valores em R$, com anexo de PDFs (várias por texto)
- 🔄 **Atualização automática** — a galeria e as listas de textos se atualizam sozinhas quando outro dispositivo envia ou apaga algo, sem precisar recarregar a página
- 📱 **QR Code + mDNS** (`fs.local` por padrão, nome configurável por instância) — acesso rápido de qualquer celular na rede, sem digitar IP
- 🔍 **Busca global** entre pastas e arquivos
- 📋 Copiar, mover, apagar (individual ou em lote), criar pastas
- 🔒 **Acesso por senha** — protegido por padrão; ninguém na rede acessa sem a senha que você define na primeira execução
- ⚙️ **Configurações** — troque o nome mDNS a qualquer momento (útil se você roda o FileSwift em mais de um PC na mesma rede)
- 📲 Interface adaptada pra celular (menu lateral, drag-and-drop tocável)

## 🔒 Segurança

O FileSwift pede uma senha única (tipo senha de Wi-Fi, não é login por usuário) antes de liberar qualquer acesso — isso é obrigatório, não dá pra pular. Na primeira vez que abrir, você vai cair direto numa tela pra definir essa senha.

Pontos importantes sobre o modelo de segurança atual:
- Pensado pra uso doméstico, numa rede Wi-Fi que você já confia — não há HTTPS (o cookie de sessão trafega sem criptografia dentro da sua rede local).
- Sessão dura 30 dias por dispositivo (prioriza não pedir senha toda hora).
- 5 tentativas erradas de senha bloqueiam temporariamente o IP por alguns minutos.
- **Esqueceu a senha?** Apague o arquivo `config.json` da pasta de dados (veja "Onde ficam os dados" abaixo) e reinicie — o app volta a pedir pra definir uma senha nova.
- Tem proteção contra CSRF em todos os formulários, mas não é recomendado expor esse servidor diretamente pra internet (fora da sua rede local).

## 📦 Instalação

Escolha o método pro seu sistema:

### Linux — qualquer distribuição (Ubuntu, Fedora, Arch, etc.)
```bash
git clone https://github.com/brunomint/fileswift.git
cd fileswift
./install.sh
```
Cria um atalho no menu de aplicativos e um comando `fileswift` no terminal. Pra desinstalar: `./uninstall.sh` (mantém seus dados — use `--purge` pra apagar tudo).

### Debian / Ubuntu / Linux Mint / Zorin OS
Baixe o `.deb` mais recente (ou gere o seu: `./build-deb.sh`) e instale com:
```bash
sudo apt install ./fileswift_<versão>_all.deb
```
O `apt` resolve as dependências de sistema sozinho (Python, venv, tkinter).

### Windows
Instalador gerado automaticamente via GitHub Actions a cada release — veja a aba [Actions](../../actions/workflows/build-windows.yml) do repositório pra baixar o `.exe` mais recente (procure pelo artefato `FileSwiftSetup-*`). Instalação por usuário, sem precisar de administrador.

### macOS
Ainda não suportado.

### Rodando direto do código-fonte (dev)
```bash
python3 -m venv venv
source venv/bin/activate
pip install -r requirements.txt
python3 main.py --console
```

## 🐳 Instalação com Docker

O FileSwift também pode ser executado utilizando Docker, facilitando a instalação e o isolamento das dependências.

### Pré-requisitos

* Docker
* Docker Compose (v2 ou superior)

### Executando

A imagem pronta (PC e Raspberry Pi 4/5, 64 bits) fica em `ghcr.io/brunomint/fileswift`. Com o [`docker-compose.yml`](docker-compose.yml) numa pasta:

```bash
docker compose up -d
```

Ou direto, sem o compose:

```bash
docker run -d --name fileswift --network host --restart unless-stopped \
  -e FILESWIFT_DATA_DIR=/data -v ./data:/data \
  ghcr.io/brunomint/fileswift:latest
```

Quem clonou o repositório e quer rodar o próprio código usa `docker compose up -d --build`.

Após a inicialização, o FileSwift estará disponível em:

```text
http://localhost:5678
```

### Persistência dos dados

Todos os dados do FileSwift são armazenados no diretório `data/`, montado automaticamente como volume pelo `docker-compose.yml`.

Isso inclui:

* `config.json`
* `fileswift.db`
* Uploads de arquivos
* Anexos dos Textos Rápidos
* Demais dados persistentes da aplicação

Dessa forma, atualizar ou recriar o container **não remove seus arquivos nem suas configurações**.

### Atualizando

```bash
docker compose pull
docker compose up -d
```

O Docker baixa a versão mais recente e reinicia o container, preservando todos os dados armazenados no diretório `data/`. (Rodando o próprio código: `docker compose up -d --build`.)

### Parando a aplicação

```bash
docker compose down
```

### CasaOS

No painel do CasaOS: **App Store → "+" (Custom Install) → Import** e cole o conteúdo de [`casaos/docker-compose.yml`](casaos/docker-compose.yml). Os dados ficam em `/DATA/AppData/fileswift`.

### Portainer (e Umbrel)

No Portainer: **Stacks → Add stack**, dê o nome `fileswift` e cole no editor:

```yaml
services:
  fileswift:
    image: ghcr.io/brunomint/fileswift:latest
    network_mode: host
    environment:
      FILESWIFT_DATA_DIR: /data
    volumes:
      - fileswift-data:/data
    restart: unless-stopped
volumes:
  fileswift-data:
```

No Umbrel, instale o Portainer pela loja de apps e siga o mesmo caminho (dica do pessoal do fórum Diolinux).

Em todos os casos o FileSwift usa a rede do próprio servidor (`network_mode: host`), para o `fs.local` e o QR Code funcionarem: abra `http://<ip-do-servidor>:5678`. A porta 5678 precisa estar livre.

## 📱 No Android

O FileSwift também roda direto no celular, sem computador: o app liga o mesmo servidor dentro do Android e mostra o endereço e o QR Code para os outros aparelhos do Wi-Fi entrarem.

- Os arquivos ficam na pasta `FileSwift` do celular (ao liberar "Acesso a todos os arquivos"), visível no gerenciador de arquivos e pelo cabo USB.
- O servidor continua ligado com a tela apagada, com uma notificação fixa para desligar.
- **Compartilhar → FileSwift:** de qualquer app (gerenciador de arquivos, galeria, WhatsApp), os arquivos vão direto para a pasta; texto ou link vira um Texto Rápido.
- Ao ligar pela primeira vez, toque em **Criar a senha** no próprio celular.

**[⬇️ Baixar o APK](https://github.com/brunomint/fileswift/releases/download/android-v1.1.0/FileSwift-1.1.0.apk)** (Android 7 ou mais novo). Na instalação, o Android pede para permitir apps de fora da Play Store. O código e como compilar estão em [`android/`](android/LEIA-ME.md).

## 🌐 Como acessar

Depois de iniciado, o servidor fica disponível em:
- **Nesta máquina:** `http://localhost:5678`
- **De outros dispositivos na mesma rede:** `http://<IP-da-máquina>:5678` ou `http://fs.local:5678`
- **Pelo celular:** escaneie o QR Code exibido na página inicial

Rodando o FileSwift em mais de uma máquina na mesma rede? Cada uma precisa de um nome próprio (mDNS não permite duas máquinas anunciando `fs.local` ao mesmo tempo — a segunda simplesmente não registra). Troque em **Configurações** na barra lateral da galeria.

## 🗂 Onde ficam os seus dados

Nada é gravado dentro da pasta de instalação. Tudo fica numa pasta própria, separada por dispositivo:

| Instalação | Pasta de dados |
|---|---|
| `install.sh` / `.deb` (Linux) | `~/.local/share/fileswift/` |
| Windows | `%LOCALAPPDATA%\FileSwift\` |
| Rodando do código-fonte | a própria pasta do projeto |

Lá dentro: `fileswift.db` (textos rápidos), `static/download/` (seus arquivos), `textos_anexos/` (PDFs anexados), `config.json` (senha e configuração — nunca é versionado no Git) e `fileswift.log` (log rotativo, até 4 arquivos de 1 MB — útil pra mandar pra quem for te ajudar com um problema).

## 📋 Formatos suportados

**Imagens:** PNG, JPG, JPEG, GIF, WebP, HEIC/HEVC
**Vídeos:** MP4, WebM, OGG, MOV, HEIF
**Anexos de Textos Rápidos:** PDF
**Demais arquivos:** qualquer tipo é aceito no upload e listado como documento (sem restrição de extensão)

## 🆘 Problemas comuns

**Esqueci a senha** — apague `config.json` na pasta de dados (veja tabela acima) e reinicie o app.

**"Porta 5678 em uso"** — outra instância do FileSwift já está rodando (nesta máquina ou em segundo plano); feche-a antes de abrir de novo.

**Python sem `venv`/`tkinter` (Ubuntu 23.04+ / Debian recente)** — o `install.sh` detecta isso e mostra o comando certo pra instalar (`sudo apt install python3-venv python3-tk`); com o `.deb`, isso já é resolvido automaticamente pelo `apt`.

## 🧑‍💻 Para desenvolvedores

Quer contribuir? Veja o [CONTRIBUTING.md](CONTRIBUTING.md) (setup, convenções,
o que esperar de review) e o [CHANGELOG.md](CHANGELOG.md) (histórico de
mudanças).

- `main.py` — servidor Flask (toda a lógica de rotas, banco SQLite, autenticação)
- `gui_launcher.py` — janela tkinter opcional (o app funciona igual sem ela, abrindo direto no navegador)
- `gui_logica.py` — lógica da janela sem dependência de widget (checagem de porta, leitura de estatísticas, encerramento do servidor), testável sem construir a GUI
- `templates/` — HTML (Jinja2), um arquivo por tela
- `tests/`: suíte de testes (pytest)
- `install.sh`, `build-deb.sh`, `fileswift.spec` + `.github/workflows/build-windows.yml` — empacotamento por plataforma

### Rodando os testes

Com Docker, sem instalar nada na máquina:

```bash
docker compose run --rm test
```

O serviço `test` fica num profile separado, então não sobe junto no `docker compose up`. O código é montado como volume para que editar um teste não exija rebuild. O `/data` do container é `tmpfs`, existe só na memória e é descartado no fim, então nenhum teste alcança dados reais.

Direto na máquina, num virtualenv:

```bash
pip install -r requirements.txt -r requirements.dev.txt
pytest
```

Um detalhe importante do [tests/conftest.py](tests/conftest.py): importar o `main.py` sozinho não faz mais nada — pastas, `config.json`, banco e Zeroconf só são criados por `main.init_app()`, chamada explicitamente. O `conftest.py` aponta `FILESWIFT_DATA_DIR` para uma pasta temporária **antes** do import, e chama `init_app()` logo em seguida. Se você escrever um teste novo que importe o `main` por fora desse caminho (sem passar por `conftest.py`), ele vai mexer nos dados reais de quem está rodando.

No CI, o workflow [Testes](.github/workflows/testes.yml) roda a suíte em todo push e pull request, em três combinações: Linux e Windows no Python 3.11, mais o piso 3.8 que o `install.sh` aceita. O build do instalador Windows depende desse workflow: se a suíte quebrar, nenhum instalador é publicado.

## 🙋 Quem usa o FileSwift?

Usa o FileSwift em casa, na escola, numa clínica, no escritório ou na igreja? Eu adoraria saber! Conte em poucas palavras onde e pra quê, na conversa [**Mostre como você usa**](https://github.com/brunomint/fileswift/discussions/categories/show-and-tell). Não precisa ser nada elaborado: "uso pra passar as fotos do celular pro PC" já ajuda muito a entender pra onde levar o projeto.

O FileSwift não coleta nenhum dado de uso — essa é a única forma de eu saber que ele está sendo útil.

## 📄 Licença

MIT — veja o arquivo [LICENSE](LICENSE).

## ☕ Apoie o projeto

Se o FileSwift foi útil pra você, considere apoiar em [ko-fi.com/brunofragosodealmeida](https://ko-fi.com/brunofragosodealmeida).
