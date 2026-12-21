# IGNISPYRO Drive Android
Aplicação Android nativa (Java, MapLibre Android SDK), sem WebView. Portugal continental e Espanha peninsular; mapa de estradas OpenFreeMap/OpenStreetMap e opção híbrida com ortofotos DGT/IGN. A app abre um destino no Waze ou Google Maps; não calcula itinerários, não tem trânsito em tempo real e não solicita localização.

## Compilar
Abrir esta pasta no Android Studio com Android SDK Platform 35, JDK 17 e Gradle 8.9 (ou usar essa instalação do Gradle e executar `gradle :app:assembleDebug`). Gradle resolve as dependências no Google Maven e no Maven Central. O APK de desenvolvimento fica em `app/build/outputs/apk/debug/app-debug.apk`. Não reutilizar esta assinatura de desenvolvimento para distribuição pública.

## Teste no OPPO
Num PC que já tenha o Android SDK Platform Tools e com autorização de depuração USB no telefone, validar `adb devices`, instalar o APK de desenvolvimento com `adb install -r app/build/outputs/apk/debug/app-debug.apk` e abrir “IGNISPYRO Drive”. Confirmar carregamento, alternância Portugal/Espanha e Estradas/Híbrido; testar um destino com acentos no Waze/Maps. Não desinstalar uma app existente se o Android indicar incompatibilidade de assinatura.
