# IGNISPYRO Drive

O **IGNISPYRO Drive** é um planeador de viagens instalável no navegador. Mostra ruas OpenStreetMap em Portugal e Espanha, com vista inicial da Península Ibérica. O modo híbrido inclui fotografia aérea da DGT (Portugal continental), PNOA (Espanha) e iRIG Madeira. Nos Açores mantém-se o mapa de ruas. O destino pode ser aberto no Waze, Google Maps ou Apple Maps, onde são calculados o itinerário e as instruções de condução. Esta versão ainda não calcula percursos internamente, não tem trânsito em direto e não requer conta.

**[Abrir o IGNISPYRO Drive](https://ignispyro-drive.dsantananet.chatgpt.site/)**

## Instalação

- **Android:** no Chrome, toca em ⋮ → **Instalar aplicação** ou **Adicionar ao ecrã principal**.
- **iPhone:** no Safari, toca em **Partilhar → Adicionar ao ecrã principal** e ativa **Abrir como app web**, se a opção aparecer.
- **PC:** abre o endereço no navegador. O Chrome e o Edge podem instalar a app a partir do menu.

É a mesma aplicação web nos três sistemas, não um APK, um instalador Windows nem uma app da App Store. Se já estiver instalada, usa o mesmo ícone e endereço. O ícone do lançador pode demorar a atualizar.

## Mapa e privacidade

- O mapa usa OpenStreetMap/OpenMapTiles via OpenFreeMap e, no modo híbrido, ortofotos RGB 2025 da [Direção-Geral do Território (DGT)](https://www.dgterritorio.gov.pt/novo-catalogo-de-ortofotos-de-portugal-continental-no-centro-de-dados-da-dgt), CC BY 4.0, sem alteração da imagem. O modo compatível sem WebGL usa o mapa OSM em modo ruas e, em modo híbrido, a fotografia aérea com a A23 e nomes de localidades. Fontes adicionais: [IGN Espanha, PNOA Máxima Actualidad](https://pnoa.ign.es/pnoa-imagen/visualizadores-y-servicios-web), CC BY 4.0; [DROTe/iRIG Madeira, Ortofotomapas RAM 2023](https://snig.dgterritorio.gov.pt/rndg/srv/api/records/08c3bd64-ccd2-4bde-a8b2-b915bff64dd9). A seleção de localidades usa [GeoNames cities15000](https://download.geonames.org/export/dump/readme.txt), edição descarregada em 21/12/2026, CC BY 4.0, recorte PT/ES e coordenadas arredondadas.
- A A23 de referência provém da [Rede Rodoviária Nacional das Infraestruturas de Portugal](https://dados.gov.pt/pt/datasets/rede-rodoviaria-nacional/), edição 15/04/2026, CC BY 4.0. O recorte foi reprojetado para EPSG:4326 e filtrado na Beira Baixa. Não é uma rota, um sinal de trânsito livre nem uma indicação de condução.
- A aplicação marca no mapa as coordenadas, os destinos de exemplo e localidades do catálogo selecionadas de forma inequívoca. Outros destinos escritos podem ser abertos numa app externa sem aparecerem marcados no mapa.
- O IGNISPYRO Drive não guarda localizações precisas nem percursos. O navegador só pede GPS quando escolhes **Usar GPS**. Os fornecedores do mapa recebem pedidos de mosaicos da área visualizada; ao abrir outra app, a app escolhida recebe o destino e, quando aplicável, a partida. O Waze usa a posição atual.
- As licenças de MapLibre e Leaflet estão incluídas em `dist/vendor/`. Os termos dos fornecedores de cartografia continuam a aplicar-se. O logótipo IGNISPYRO identifica a marca; não é abrangido pelas licenças dos dados cartográficos.

## Desenvolvimento

`dist/` é o frontend estático e não depende do QNAP. Executa `node qa.mjs` para verificar os destinos, as ligações e a configuração do mapa. O GitHub aloja o código público. O endereço acima é o da aplicação publicada; mantém-se como a ligação principal para preservar a instalação existente.

Uma futura versão com itinerários e trânsito próprios precisará de um serviço autorizado fora do frontend, com a chave e os limites de utilização no servidor. Nenhuma chave de fornecedor, ocorrência restrita, dado institucional ou base SGIF/VOST faz parte deste repositório.


## Aplicações nativas

- [Android](android/README.md): aplicação independente em Java com MapLibre Native, sem WebView. A instalação de teste usa o APK produzido nos Actions e um dispositivo autorizado.
- [iOS](ios/README.md): aplicação independente em SwiftUI e MapKit, sem WebView. A compilação de simulador não instala a app no iPhone; é necessária assinatura Apple para o aparelho ou TestFlight.

O workflow manual **Native apps validation** compila as duas versões. Os ficheiros na pasta `dist/` continuam a servir apenas a versão web.

### Cobertura de mapa

O seletor no canto do mapa alterna Ruas OSM e Híbrido na Península Ibérica. O híbrido usa ortofotos DGT, IGN e DROTe/iRIG e o mosaico EOxCloudless 2016 onde não houver ortofoto (EOX IT Services GmbH, dados Copernicus Sentinel 2016 modificados, CC BY 4.0). Nos Açores, a imagem tem menor detalhe.

A camada **Rede rodoviária IP** mostra 4 077 troços da Rede Rodoviária Nacional das Infraestruturas de Portugal (ficheiro de 15/04/2026, CC BY 4.0). Geometrias simplificadas para visualização, não para cálculo de rotas nem para representar o estado do trânsito.
Na versão publicada, os locais podem ser marcados; o itinerário interno permanece em desenvolvimento.

A camada Estradas oficiais PT/ES inclui 1 303 troços da rede estatal espanhola (HERMES, Ministerio de Transportes y Movilidad Sostenible, [licença de dados abertos](https://nap.transportes.gob.es/licencia-datos)). OSM complementa a rede com estradas locais e autonómicas. As duas camadas oficiais são cartográficas; não constituem um grafo de rotas.
