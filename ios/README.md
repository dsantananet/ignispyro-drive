# IgnisPyro Drive · iOS nativo

Aplicação SwiftUI + MapKit, sem WebView, para iOS 17 ou superior. A marca original aparece no cabeçalho, acompanhada por uma seta verde; o ícone de instalação usa a seta com fogo. Inclui mapa de ruas e satélite híbrido, atalhos para Portugal e Espanha (continente/península e ilhas), pesquisa por texto ou coordenadas e cálculo de percurso rodoviário com distância, duração estimada e prévia das instruções.

O mapa e os itinerários desta versão vêm da Apple, não de OSM nem dos rasters DGT/PNOA. O mapa não apresenta trânsito em direto do IGNISPYRO, cortes nem filtragem de incidentes de incêndio, e não há navegação voz a voz no próprio cliente. A opção «Navegar» abre a rota no serviço escolhido para continuar a condução; o Waze abre apenas o destino e usa a posição do próprio Waze como partida. Não há servidor QNAP, chaves na app, conta obrigatória ou recolha de histórico pelo IGNISPYRO. Pesquisa e itinerários exigem ligação à Internet; os locais enviados ao escolher um prestador ficam sujeitos às regras desse prestador.

## Compilar e testar num Mac

1. Instalar Xcode 16 ou superior com a plataforma iOS e XcodeGen (por exemplo, `brew install xcodegen`).
2. Nesta pasta, correr `xcodegen generate` e abrir `IgnisPyroDrive.xcodeproj`.
3. Escolher um simulador iOS 17+ e executar com **⌘R**. Para apenas verificar a compilação, correr:
   ```sh
   xcodebuild -project IgnisPyroDrive.xcodeproj -scheme IgnisPyroDrive \
     -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
   ```
4. Para instalar num iPhone: ligar ao Mac, confiar no computador, ativar Modo de Programador se for pedido, e selecionar o aparelho no Xcode. Em **Signing & Capabilities**, ativar assinatura automática e escolher a equipa Apple autorizada. Se o identificador `pt.ignispyro.drive` estiver reservado por outra equipa, escolher o identificador autorizado antes de executar **⌘R**. Para distribuir via TestFlight, assinar a compilação com a equipa do Apple Developer Program e configurar o identificador na App Store Connect. O OPPO é Android e não instala este projeto.

Teste de aceitação sugerido: Lisboa → Madrid, Castelo Branco → Cáceres, alternar Ruas/Híbrido, verificar mapa e percurso, abrir as três opções de navegação e confirmar o erro com coordenadas fora dos limites. Testar também sem rede. Para um conjunto transfronteiriço, rever a primeira correspondência da Apple quando o nome do lugar for ambíguo.

Este pacote contém código-fonte, não um IPA assinado. A compilação/simulador e instalação física requerem Xcode e não foram executados no ambiente Linux.
