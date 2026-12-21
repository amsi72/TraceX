# Política de Privacidade — TraceX

**Última atualização:** 2026

O **TraceX** (`com.tracex.app`), desenvolvido por **AMSI72**, é um aplicativo gratuito, sem anúncios, sem rastreadores e sem telemetria.

## 1. Coleta de Dados
O TraceX **não coleta, não armazena em servidores externos e não compartilha** dados pessoais, histórico de navegação ou informações do dispositivo com terceiros. Todos os registros de favoritos, dispositivos escaneados e testes de velocidade permanecem exclusivamente no banco de dados local (SQLite/Room) do seu aparelho.

## 2. Permissões Utilizadas
- **Rede e Wi-Fi (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`):** usadas para diagnósticos locais, varredura Wi-Fi (4/5/6/6E/7), scanner LAN, UPnP, Bonjour, Ping, Traceroute, DNS, SpeedTest, SSH, Telnet e FTP.
- **Localização (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`):** exigida pelo sistema Android para ler SSID/BSSID e resultados de varredura Wi-Fi. O app não rastreia nem envia sua localização.
- **Estatísticas de Uso (`PACKAGE_USAGE_STATS`):** usada apenas localmente para exibir o consumo de dados por aplicativo quando autorizado manualmente pelo usuário.
- **VPN Local (`BIND_VPN_SERVICE`):** usada exclusivamente pelo recurso DNS Changer para configurar servidores DNS locais sem encaminhar tráfego para servidores VPN remotos.
- **Instalação de Pacotes (`REQUEST_INSTALL_PACKAGES`):** usada apenas quando o usuário opta por baixar e instalar uma nova versão diretamente do repositório oficial no GitHub.

## 3. Contato
Dúvidas ou sugestões: `amsi72@111072.xyz`  
Repositório oficial: https://github.com/amsi72/TraceX

© 2026 Amsi72. Todos os direitos reservados.
