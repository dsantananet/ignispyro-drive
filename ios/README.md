# IgnisPyro Drive · iOS nativo

Aplicação SwiftUI + MapKit, sem WebView, para iOS 17 ou superior. A marca original aparece no cabeçalho, acompanhada por uma seta verde; o ícone de instalação usa a seta com fogo. Inclui mapa de ruas e satélite híbrido, atalhos para Portugal e Espanha (continente/península e ilhas), pesquisa por texto ou coordenadas e cálculo de percurso rodoviário com distância, duração estimada e prévia das instruções.

## Orientação na própria aplicação

1. Planeia um percurso rodoviário com partida e destino.
2. Escolhe **Navegar aqui** e permite localização precisa quando a app estiver em uso.
3. A aplicação centra o mapa na posição GPS e indica a próxima manobra e distância. Por omissão, lê em português a manobra quando fica a menos de 220 m. Não é feita passagem para Apple Maps, Google Maps ou Waze.

Esta primeira orientação é apenas em primeiro plano. Não tem desvio automático, avisos automáticos de trânsito/fogo, CarPlay nem orientação sem rede garantida. Se saíres do percurso, a app pede que pares em segurança: termina a orientação e calcula outra rota com a tua localização atual como partida. Ao sair para segundo plano, a navegação termina e deixa de solicitar localização.

O mapa e os itinerários vêm da Apple, não de OSM nem dos rasters DGT/PNOA. O IGNISPYRO não guarda localização nem histórico; pesquisa e cálculo de percurso requerem internet. Não é preciso criar conta.

## Relatos

O botão **Preparar relato** cria texto partilhável sobre estrada cortada, acidente, trânsito lento ou perigo na via. Não é um relato comunitário recebido pelo IGNISPYRO, não inclui localização e não mostra relatos de outras pessoas. Para ativar uma comunidade real, é necessário um serviço autenticado separado que aceite categoria, localização aproximada expressamente escolhida, minuto e validade, com moderação, deduplicação, revogação/denúncia e indicação inequívoca de relatos não verificados. Não gravar trajetos ou publicar relatórios sem submissão explícita. Os relatos não devem bloquear estradas no roteamento até validação por fonte adequada.

## Compilar e testar num Mac

1. Instalar Xcode 16 ou superior com a plataforma iOS e XcodeGen (por exemplo, `brew install xcodegen`).
2. Nesta pasta, correr `xcodegen generate` e abrir `IgnisPyroDrive.xcodeproj`.
3. Escolher um simulador iOS 17+ e executar com **⌘R**. Para apenas verificar a compilação, correr:
   ```sh
   xcodebuild -project IgnisPyroDrive.xcodeproj -scheme IgnisPyroDrive \
     -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
   ```
4. Para instalar num iPhone: ligar ao Mac, confiar no computador, ativar Modo de Programador se for pedido, e selecionar o aparelho no Xcode. Em **Signing & Capabilities**, ativar assinatura automática e escolher a equipa Apple autorizada. Se o identificador `pt.ignispyro.drive` estiver reservado por outra equipa, escolher o identificador autorizado antes de executar **⌘R**. Para distribuir via TestFlight, assinar a compilação com a equipa do Apple Developer Program e configurar o identificador na App Store Connect. O OPPO é Android e não instala este projeto.

Teste de aceitação sugerido: Lisboa → Madrid, Castelo Branco → Cáceres, alternar Ruas/Híbrido, verificar mapa e percurso, testar a navegação com rotas GPX no simulador e depois num iPhone, incluindo voz, permissões negadas, perda de GPS, saída da rota, chegada e volta do segundo plano. Confirmar também o erro com coordenadas fora dos limites e que o relato não é transmitido sem ação manual. Testar também sem rede. Para um conjunto transfronteiriço, rever a primeira correspondência da Apple quando o nome do lugar for ambíguo.

Este pacote contém código-fonte, não um IPA assinado. A compilação/simulador e instalação física requerem Xcode e não foram executados no ambiente Linux.
