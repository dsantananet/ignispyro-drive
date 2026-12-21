# IGNISPYRO Drive Android · navegação nativa

MapLibre em Java, sem WebView, itinerários internos por OSRM. Toca na partida e no destino para obter traçado, distância, duração estimada e instruções em português. Não é navegação passo a passo por GPS, não lê trânsito em tempo real e não envia a posição por localização do dispositivo. O servidor recebe os dois pontos selecionados para calcular o itinerário.

Compilar com Android SDK 35, JDK 17 e Gradle 8.9: `gradle :app:assembleDebug -PdriveRoutingBase=https://SERVIDOR-APROVADO`. O valor acima é um exemplo de configuração, não um servidor funcional. Sem um endpoint HTTPS configurado, o cliente não envia pedidos e não apresenta rotas fictícias. O servidor deve implementar OSRM Route API e disponibilizar rede de Portugal/Espanha. O mapa DGT usa o host operacional `geo.dgterritorio.gov.pt`; Espanha mantém o IGN. Não distribuído nem instalado.

O fundo regional do modo híbrido é Sentinel-2 cloudless 2016/2017 de EOX (CC BY 4.0), sob as ortofotos nacionais, sem guardar mosaicos offline.

## Seguir a rota
Depois de planear uma rota, toca em **Seguir rota** e autoriza localização precisa durante o uso. O seguimento só começa perto da partida e apenas avança instruções com um sinal GPS recente e suficientemente preciso, perto do percurso. A app mostra a posição no mapa e suspende o seguimento ao sair do primeiro plano; a posição GPS não é enviada ao servidor. Sem voz, sem segundo plano e sem recálculo automático. Os botões devem ser operados com o veículo parado.
