# IGNISPYRO Drive · Mobilidade

**[Abrir aplicação web](https://drive.ignispyro.pt/) · [APK Android assinado 0.3.0 (pré-lançamento)](https://github.com/dsantananet/ignispyro-drive/releases/tag/v0.3.0-beta.1)**

Planeia deslocações em Portugal e Espanha, calcula o percurso no próprio IGNISPYRO Drive e consulta as condições do trânsito fornecidas pela TomTom. A aplicação web e API correm na Cloudflare, sem depender de um PC ou NAS. O mapa alterna ruas OpenStreetMap e fotografia aérea híbrida. A orientação GPS é em primeiro plano; não usar os controlos com o veículo em movimento, respeitar sinalização, cortes oficiais e condições reais. Não é um sistema de emergência.

## Plataformas e estado

- **Web:** publicada na Cloudflare. Rotas TomTom em Portugal e Espanha e mosaicos de fluxo verificados em produção. Os estados sem dados e indisponíveis são explicitamente distintos de trânsito livre.
- **Android:** aplicação Java + MapLibre Native, sem WebView; [APK assinado 0.3.0](https://github.com/dsantananet/ignispyro-drive/releases/tag/v0.3.0-beta.1), compilação e lint aprovados. Pré-lançamento: teste num dispositivo real pendente, ainda não está na Google Play. Instruções no [README Android](android/README.md).
- **iOS:** cliente nativo SwiftUI/MapKit em desenvolvimento; compilação anterior para simulador, sem distribuição iPhone, sem certificação do trânsito TomTom.
- **Computador:** usar a web no navegador; pode ser instalada como app web. No iPhone, Safari permite adicionar ao ecrã principal. A instalação web não é o APK.
- **Relatos comunitários:** protótipo separado em `server/community`; ainda não é um serviço em produção. Não há feed de incêndios SGIF/VOST nem garantia de cobertura integral do trânsito.

## Cartografia e privacidade

- Ruas: OpenStreetMap/OpenMapTiles via OpenFreeMap; licenças de MapLibre e Leaflet em `dist/vendor/`.
- Híbrido: DGT ortofotos RGB 2025 (Portugal continental, CC BY 4.0), PNOA/IGN Espanha (CC BY 4.0), DROTe/iRIG Madeira e EOxCloudless (dados Sentinel modificados, CC BY 4.0) como mosaico de cobertura. Açores e zonas sem ortofoto podem ter menor detalhe.
- Redes oficiais: 4 077 troços da [Rede Rodoviária Nacional das Infraestruturas de Portugal](https://dados.gov.pt/pt/datasets/rede-rodoviaria-nacional/) e 1 303 da rede estatal espanhola HERMES ([licença](https://nap.transportes.gob.es/licencia-datos)). Geometrias simplificadas para visualização, não caracterizam trânsito nem constituem o grafo de rotas. As restantes vias do mapa provêm do OSM.
- Localidades: [GeoNames](https://www.geonames.org/export/), CC BY 4.0. Trânsito e cálculo de percursos: TomTom, conforme os termos do fornecedor. Não confundir ausência de informação de fluxo com via livre.
- Ao calcular uma rota, os pontos de partida e destino são enviados ao serviço de cálculo e à TomTom. A localização GPS durante a orientação é processada no dispositivo. Os fornecedores de cartografia acedem aos pedidos de mosaicos da área visualizada. A chave TomTom está exclusivamente no servidor, não no código ou APK. Nenhuma base SGIF/VOST, credencial de assinatura ou dado institucional restrito faz parte do repositório.

## Desenvolvimento e distribuição

O código público encontra-se neste repositório. A branch de publicação da web é `integracao/drive-cloud-ready`; o pré-lançamento Android 0.3.0 foi compilado do commit `f43a2f661d39716d127643d79bd5db8102cc716d`. As alterações em main não fazem automaticamente um deploy web.

```sh
node qa.mjs
node server/cloud/qa.mjs
```

O Worker de produção fica em [server/cloud](server/cloud/README.md), com quotas e limite de pedidos; requer segredo de fornecedor configurado no ambiente. Não utilizar serviços demo para produção. Para Android, consultar `android/RELEASE.md`: a distribuição pública precisa da mesma identidade de assinatura controlada e de versão crescente. O APK GitHub é instalável manualmente; atualizações automáticas da loja dependem da publicação futura na Google Play. Os dados online atualizam independentemente do binário.

Os logótipos IGNISPYRO identificam a marca e não estão abrangidos pelas licenças dos dados. Verificar os termos específicos da cartografia e fornecedores antes de redistribuir.
