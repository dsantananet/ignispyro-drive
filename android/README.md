# IGNISPYRO Drive Android · navegação nativa

Aplicação Java + MapLibre Native, sem WebView. [APK 0.3.0 assinado](https://github.com/dsantananet/ignispyro-drive/releases/tag/v0.3.0-beta.1), pré-lançamento para teste em dispositivo real. A versão usa o serviço próprio `https://drive.ignispyro.pt` para calcular rotas TomTom via API e mostrar mosaicos de fluxo/incident tiles nas zonas com observação. Não presumir trânsito livre na ausência de dados.

Compilar com Android SDK 35, JDK 17 e Gradle 8.9, usando:
```sh
gradle :app:assembleRelease :app:lintRelease -PdriveRoutingBase=https://drive.ignispyro.pt
```
A compilação release verifica o endpoint HTTPS; a chave do fornecedor permanece no Worker. Consultar [RELEASE.md](RELEASE.md) para assinatura e distribuição. Não publicar APK debug. A versão atual tem targetSdk 34; preparação separada de API 36/AAB é necessária antes da Google Play.

## Seguir a rota

Depois de planear, toca em Seguir rota e concede localização quando necessário. O seguimento só começa perto da partida, com localização recente e suficientemente precisa; suspende em segundo plano. A aplicação mostra a posição localmente; os pontos da partida e destino da rota são enviados ao serviço. Não existe navegação por voz, recálculo automático ou garantia de orientação em segundo plano. Usar controlos apenas com o veículo parado.

Os mapas alternam OSM e híbrido, com cobertura complementar EOX. O trânsito e incidentes são fornecidos online; não existe um mapa offline com garantia de cobertura. Respeitar sinalização e alertas oficiais.

O pré-lançamento foi compilado e assinado; a verificação de instalação e utilização num dispositivo real ainda está pendente. Se estiver instalada a versão de desenvolvimento com uma assinatura diferente, poderá ser necessária instalação limpa depois de preservar dados. 
