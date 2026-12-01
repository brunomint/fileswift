"""Liga o servidor do FileSwift dentro do app Android (chamado pelo ServidorService).

O código do servidor (main.py + templates) fica em <pasta>, extraído dos assets do app.
Os dados do app (config.json com a senha, banco dos textos rápidos, log) ficam em <dados>,
na pasta interna, que sobrevive às atualizações. Os arquivos compartilhados ficam em
<arquivos>: a pasta "FileSwift" do celular (com o acesso liberado) ou uma pasta interna.

O main.py é o mesmo do desktop, sem nenhuma mudança: aqui só se ajustam as pastas e a
porta antes de ligar. Esta função não retorna: o servidor roda até o processo do serviço
ser encerrado (botão Desligar).
"""
import os
import sys
import threading
import time
from datetime import datetime


def iniciar(pasta, dados, arquivos, porta):
    os.environ["FILESWIFT_DATA_DIR"] = dados
    os.chdir(pasta)
    if pasta not in sys.path:
        sys.path.insert(0, pasta)

    import main

    main.MEDIA_FOLDER = arquivos
    main.UPLOAD_FOLDER = os.path.join(arquivos, "uploads")
    main.porta = porta
    # O nome da rede vem de nmcli/iwgetid no Linux, que não existem no Android.
    main.obter_nome_rede_wifi = lambda: "Wi-Fi do celular"
    # Se o Android não deixar abrir o mDNS (fs.local), o servidor liga do mesmo jeito,
    # só sem o nome: o endereço com IP e o QR code continuam funcionando.
    zeroconf_original = main.Zeroconf

    def zeroconf_seguro(*args, **kwargs):
        try:
            return zeroconf_original(*args, **kwargs)
        except Exception as e:
            main.logger.warning(f"⚠️ mDNS indisponível no Android: {e}")
            return None

    main.Zeroconf = zeroconf_seguro

    main.init_app()
    main.servidor_iniciado_em = datetime.now()
    threading.Thread(target=_vigiar_ip, args=(main,), daemon=True, name="ip").start()

    main.logger.info(f"🚀 FileSwift no Android → porta {porta}, arquivos em {arquivos}")
    main.waitress.serve(main.app, host="0.0.0.0", port=porta, threads=8)


def _vigiar_ip(main):
    """Igual ao monitorar_ip_e_registrar() do main.py, mas sem morrer se o mDNS falhar
    (no celular o Wi-Fi cai e volta, e o IP muda bem mais do que num PC)."""
    while True:
        try:
            ip = main.obter_endereco_ip(False)
            if ip != main.ip_atual and ip != "127.0.0.1":
                main.ip_atual = ip
                if main.zeroconf is not None:
                    try:
                        main.registrar_mdns(ip)
                    except Exception as e:
                        main.logger.warning(f"⚠️ mDNS não registrou: {e}")
                main.criar_qrcode_simples()
        except Exception as e:
            main.logger.warning(f"⚠️ vigia do IP: {e}")
        time.sleep(5)
