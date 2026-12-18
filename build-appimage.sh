#!/bin/bash

# FileSwift AppImage Builder
# Script para criar o AppImage do FileSwift automaticamente

set -e

echo "🚀 FileSwift AppImage Builder"
echo "=============================="

# Cores para output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Função para log colorido
log() {
    echo -e "${GREEN}[INFO]${NC} $1"
}

warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

# Verificar se estamos no diretório correto
if [[ ! -f "main.py" ]]; then
    error "Execute este script no diretório raiz do FileSwift!"
    exit 1
fi

# Limpar build anterior
log "Limpando builds anteriores..."
rm -rf FileSwift.AppDir FileSwift-*.AppImage

# Criar estrutura de diretórios
log "Criando estrutura de diretórios..."
mkdir -p FileSwift.AppDir/usr/bin
mkdir -p FileSwift.AppDir/usr/share/applications
mkdir -p FileSwift.AppDir/usr/share/icons/hicolor/256x256/apps
mkdir -p FileSwift.AppDir/usr/share/fileswift

# Copiar arquivos do projeto
# IMPORTANTE: não copiar static/download inteiro — é a pasta onde ficam os
# arquivos reais do usuário (fotos, vídeos, PDFs), não faz parte do app.
log "Copiando arquivos do projeto..."
cp -r *.py templates requirements.txt FileSwift.AppDir/usr/share/fileswift/
mkdir -p FileSwift.AppDir/usr/share/fileswift/static
cp static/logo.png FileSwift.AppDir/usr/share/fileswift/static/

# Copiar ícones
log "Configurando ícones..."
cp static/logo.png FileSwift.AppDir/usr/share/icons/hicolor/256x256/apps/fileswift.png
cp static/logo.png FileSwift.AppDir/fileswift.png

# Criar arquivo .desktop
log "Criando arquivo .desktop..."
cat > FileSwift.AppDir/fileswift.desktop << 'EOF'
[Desktop Entry]
Type=Application
Name=FileSwift
Comment=Gerenciador de Arquivos Espacial - Organize seus arquivos com estilo
Exec=fileswift
Icon=fileswift
Categories=Utility;FileManager;
Keywords=files;manager;organizer;gallery;
StartupNotify=true
Terminal=false
MimeType=inode/directory;
EOF

# Criar AppRun
log "Criando script AppRun..."
cat > FileSwift.AppDir/AppRun << 'EOF'
#!/bin/bash

# FileSwift AppImage Launcher
HERE="$(dirname "$(readlink -f "${0}")")"

export APPDIR="$HERE"
export PATH="$HERE/usr/bin:$PATH"
export LD_LIBRARY_PATH="$HERE/usr/lib:$LD_LIBRARY_PATH"
export PYTHONPATH="$HERE/usr/share/fileswift:$PYTHONPATH"

export FILESWIFT_DATA_DIR="$HOME/.local/share/fileswift"
mkdir -p "$FILESWIFT_DATA_DIR"

detect_python() {
    for python_cmd in python3.11 python3.10 python3.9 python3.8 python3; do
        if command -v "$python_cmd" >/dev/null 2>&1; then
            echo "$python_cmd"
            return 0
        fi
    done
    echo "python3"
}

PYTHON_CMD=$(detect_python)

if ! command -v "$PYTHON_CMD" >/dev/null 2>&1; then
    zenity --error --text="Python 3 não encontrado!\n\nPor favor, instale Python 3.8 ou superior." 2>/dev/null || \
    echo "ERRO: Python 3 não encontrado!"
    exit 1
fi

VENV_DIR="$FILESWIFT_DATA_DIR/venv"

check_dependencies() {
    # Usa um venv isolado dentro da pasta de dados em vez de instalar no Python do
    # sistema: evita o bloqueio "externally-managed-environment" do Debian/Ubuntu
    # 23.04+ e funciona mesmo sem pip pré-instalado no sistema.
    if [ ! -x "$VENV_DIR/bin/python3" ]; then
        echo "Preparando ambiente Python (primeira execução)..."
        if ! "$PYTHON_CMD" -m venv "$VENV_DIR" 2>/tmp/fileswift_venv_error.log; then
            zenity --error --text="Não foi possível preparar o ambiente Python.\n\nAbra um terminal e rode:\nsudo apt install python3-venv\n\nDepois abra o FileSwift de novo." 2>/dev/null || {
                echo "ERRO: não foi possível criar o ambiente Python."
                echo "Rode no terminal: sudo apt install python3-venv"
                cat /tmp/fileswift_venv_error.log 2>/dev/null
            }
            exit 1
        fi
    fi

    PYTHON_CMD="$VENV_DIR/bin/python3"

    "$PYTHON_CMD" -c "import flask, werkzeug, zeroconf, qrcode, PIL, requests" 2>/dev/null || {
        echo "Instalando dependências no ambiente isolado..."
        if ! "$PYTHON_CMD" -m pip install -q -r "$HERE/usr/share/fileswift/requirements.txt"; then
            zenity --error --text="Falha ao instalar as dependências do FileSwift.\n\nVerifique sua conexão com a internet e tente novamente." 2>/dev/null || \
            echo "ERRO: falha ao instalar dependências. Verifique sua conexão com a internet."
            exit 1
        fi
    }
}

check_dependencies

cd "$HERE/usr/share/fileswift" || exit 1

find_free_port() {
    local port=5678
    while netstat -ln 2>/dev/null | grep -q ":$port "; do
        port=$((port + 1))
    done
    echo $port
}

PORT=$(find_free_port)

open_browser() {
    sleep 2
    local url="http://127.0.0.1:$PORT"
    
    if command -v xdg-open >/dev/null 2>&1; then
        xdg-open "$url" 2>/dev/null
    elif command -v firefox >/dev/null 2>&1; then
        firefox "$url" 2>/dev/null &
    fi
}

notify-send "FileSwift" "Iniciando gerenciador de arquivos..." 2>/dev/null || true

open_browser &

echo "🚀 FileSwift iniciado na porta $PORT"
echo "🌐 Acesse: http://127.0.0.1:$PORT"

exec "$PYTHON_CMD" main.py --port="$PORT" --host="127.0.0.1" "$@"
EOF

chmod +x FileSwift.AppDir/AppRun

# Verificar se appimagetool está disponível
if ! command -v appimagetool >/dev/null 2>&1; then
    warn "appimagetool não encontrado. Baixando..."
    
    # Baixar appimagetool
    if command -v wget >/dev/null 2>&1; then
        wget -q "https://github.com/AppImage/AppImageKit/releases/download/continuous/appimagetool-x86_64.AppImage" -O appimagetool
    elif command -v curl >/dev/null 2>&1; then
        curl -L -s "https://github.com/AppImage/AppImageKit/releases/download/continuous/appimagetool-x86_64.AppImage" -o appimagetool
    else
        error "wget ou curl necessário para baixar appimagetool!"
        exit 1
    fi
    
    chmod +x appimagetool
    APPIMAGETOOL="./appimagetool"
else
    APPIMAGETOOL="appimagetool"
fi

# Criar AppImage
log "Criando AppImage..."
# Versão vem do arquivo VERSION (semver), igual ao build-deb.sh, para o nome do
# arquivo bater com os demais pacotes do release (antes usava a data do build).
VERSION=$(cat VERSION)
ARCH=x86_64

ARCH=$ARCH $APPIMAGETOOL FileSwift.AppDir "FileSwift-$VERSION-$ARCH.AppImage"

if [[ -f "FileSwift-$VERSION-$ARCH.AppImage" ]]; then
    log "✅ AppImage criado com sucesso!"
    echo ""
    echo -e "${BLUE}📦 Arquivo criado:${NC} FileSwift-$VERSION-$ARCH.AppImage"
    echo -e "${BLUE}📏 Tamanho:${NC} $(du -h "FileSwift-$VERSION-$ARCH.AppImage" | cut -f1)"
    echo ""
    echo -e "${GREEN}🎉 Para usar:${NC}"
    echo "   chmod +x FileSwift-$VERSION-$ARCH.AppImage"
    echo "   ./FileSwift-$VERSION-$ARCH.AppImage"
    echo ""
    echo -e "${GREEN}📤 Para distribuir:${NC}"
    echo "   Envie o arquivo FileSwift-$VERSION-$ARCH.AppImage"
    echo "   Funciona em qualquer distribuição Linux!"
else
    error "Falha ao criar AppImage!"
    exit 1
fi
