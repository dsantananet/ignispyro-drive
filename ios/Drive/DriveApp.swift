import SwiftUI
import MapKit
import CoreLocation

@main
struct DriveApp: App {
    var body: some Scene { WindowGroup { DriveView() } }
}

private struct MapCenter {
    static let iberia = MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 40.1, longitude: -5.3),
        span: MKCoordinateSpan(latitudeDelta: 19, longitudeDelta: 20))
    static let portugal = MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 39.7, longitude: -8.0),
        span: MKCoordinateSpan(latitudeDelta: 6, longitudeDelta: 6))
    static let espanha = MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 40.4, longitude: -3.7),
        span: MKCoordinateSpan(latitudeDelta: 12, longitudeDelta: 14))
}

struct DriveView: View {
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var navigation = NativeNavigation()
    @State private var showReport = false
    @State private var reportType = "Estrada cortada"
    @State private var camera: MapCameraPosition = .region(MapCenter.iberia)
    @State private var hybrid = false
    @State private var editing = false
    @State private var originQuery = ""
    @State private var destinationQuery = ""
    @State private var origin: MKMapItem?
    @State private var destination: MKMapItem?
    @State private var route: MKRoute?
    @State private var work: Task<Void, Never>?
    @State private var busy = false
    @State private var error: String?
    @State private var showSteps = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                HStack(spacing: 8) {
                    Image("IgnisPyroLogo").resizable().scaledToFit()
                        .frame(maxWidth: 130, maxHeight: 40)
                        .accessibilityLabel("IGNISPYRO")
                    Image(systemName: "location.north.fill").foregroundStyle(Color(red: 0.04, green: 0.55, blue: 0.33))
                        .accessibilityHidden(true)
                    Text("DRIVE").font(.headline)
                    Spacer()
                    Button { editing = true } label: { Label("Rota", systemImage: "point.topleft.down.to.point.bottomright.curvepath") }
                        .buttonStyle(.borderedProminent)
                }
                .padding(.horizontal).padding(.vertical, 9)
                .foregroundStyle(Color(red: 0.04, green: 0.12, blue: 0.20))
                .tint(Color(red: 0.04, green: 0.40, blue: 0.27))
                .background(Color.white)
                Map(position: $camera) {
                    if let origin { Marker("Partida", coordinate: origin.placemark.coordinate).tint(.green) }
                    if let destination { Marker("Destino", coordinate: destination.placemark.coordinate).tint(.orange) }
                    if let route { MapPolyline(route.polyline).stroke(.blue, lineWidth: 6) }
                    if let point = navigation.position {
                        Annotation("A tua posição", coordinate: point) {
                            Image(systemName: "location.circle.fill").font(.title2)
                                .foregroundStyle(.white, .blue)
                        }
                    }
                }
                .mapStyle(hybrid ? .hybrid(elevation: .flat) : .standard(elevation: .flat))
                .mapControls { MapCompass(); MapScaleView() }
                .safeAreaInset(edge: .top, spacing: 0) {
                    HStack {
                        Menu {
                            Button("Península Ibérica") { camera = .region(MapCenter.iberia) }
                            Button("Portugal continental") { camera = .region(MapCenter.portugal) }
                            Button("Espanha peninsular") { camera = .region(MapCenter.espanha) }
                            Button("Açores") { focus(38.45, -28.35, 3.5) }
                            Button("Madeira") { focus(32.75, -16.98, 1.2) }
                            Button("Baleares") { focus(39.55, 2.90, 2.7) }
                            Button("Canárias") { focus(28.35, -15.75, 4.5) }
                            Button("Ceuta") { focus(35.89, -5.32, 0.16) }
                            Button("Melilha") { focus(35.29, -2.94, 0.16) }
                        } label: { Label("Área", systemImage: "map") }
                        Spacer()
                        Button { hybrid.toggle() } label: {
                            Label(hybrid ? "Ruas" : "Híbrido", systemImage: "square.2.layers.3d")
                        }
                    }
                    .buttonStyle(.bordered).padding(8)
                }
                if navigation.running {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(navigation.instruction).font(.headline)
                        if let distance = navigation.distanceToStep {
                            Text("\(Int(distance.rounded())) m").font(.subheadline)
                        }
                        HStack {
                            Button(navigation.sound ? "Silenciar" : "Ativar voz") { navigation.sound.toggle() }
                            Spacer()
                            Button("Terminar") { navigation.stop() }.buttonStyle(.bordered)
                        }
                    }.frame(maxWidth: .infinity, alignment: .leading).padding(12)
                } else if let route {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(destination?.name ?? "Destino").font(.headline)
                        Text("\((route.distance / 1000).formatted(.number.precision(.fractionLength(1)))) km · \(max(1, Int((route.expectedTravelTime / 60).rounded()))) min estimados")
                            .font(.subheadline)
                        if let warning = navigation.warning { Text(warning).font(.footnote).foregroundStyle(.red) }
                        if navigation.finished { Text(navigation.instruction).font(.headline) }
                        HStack {
                            Button("Instruções") { showSteps = true }.buttonStyle(.bordered)
                            Button("Navegar aqui") {
                                navigation.begin(route)
                            }.buttonStyle(.borderedProminent)
                            Spacer()
                        }
                        Button("Preparar relato") { showReport = true }.font(.footnote)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading).padding(12)
                }
                Text("Mapa e rotas: Apple Maps · Sem camada independente de trânsito em direto")
                    .font(.caption2).foregroundStyle(.secondary).padding(6)
            }
            .sheet(isPresented: $editing, onDismiss: { work?.cancel() }) { planner }
            .sheet(isPresented: $showSteps) { instructions }
            .sheet(isPresented: $showReport) { report }
            .onChange(of: navigation.position.map { "\($0.latitude),\($0.longitude)" }) { _, value in
                guard navigation.running, value != nil, let point = navigation.position else { return }
                focus(point.latitude, point.longitude, 0.016)
            }
            .onChange(of: scenePhase) { _, phase in
                if phase == .background { navigation.pauseInBackground() }
            }
        }
    }

    private var planner: some View {
        NavigationStack {
            Form {
                Section("Locais") {
                    TextField("Partida: morada ou localidade", text: $originQuery)
                    TextField("Destino: morada ou localidade", text: $destinationQuery)
                    Text("Inclui o país para desambiguar. Também podes usar coordenadas: 38.7223, -9.1393.")
                        .font(.footnote).foregroundStyle(.secondary)
                }
                if let error { Text(error).foregroundStyle(.red) }
                Button {
                    let start = originQuery.trimmingCharacters(in: .whitespacesAndNewlines)
                    let end = destinationQuery.trimmingCharacters(in: .whitespacesAndNewlines)
                    error = nil
                    busy = true
                    work = Task { await calculate(start: start, end: end) }
                } label: {
                    if busy { ProgressView() } else { Text("Calcular rota de carro") }
                }
                .disabled(busy || originQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
                          destinationQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                Section {
                    Text("A orientação GPS requer a app aberta. Confirma cortes com as fontes oficiais. Não é necessário criar conta.")
                    Text("As pesquisas e o cálculo de itinerários recorrem aos serviços de mapas da Apple. Ao iniciares a orientação, a app usa o GPS do iPhone para acompanhar a rota.")
                }.font(.footnote)
            }
            .navigationTitle("Planear rota")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Fechar") { editing = false } } }
        }
    }

    private var instructions: some View {
        NavigationStack {
            List {
                if let route {
                    let steps = route.steps.filter { !$0.instructions.isEmpty }
                    ForEach(Array(steps.enumerated()), id: \.offset) { entry in
                        VStack(alignment: .leading) {
                            Text(entry.element.instructions)
                            Text(entry.element.distance.formatted(.number.precision(.fractionLength(0))) + " m")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
            }
            .navigationTitle("Prévia das instruções")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Fechar") { showSteps = false } } }
        }
    }

    private func focus(_ latitude: Double, _ longitude: Double, _ degrees: Double) {
        camera = .region(MKCoordinateRegion(center: .init(latitude: latitude, longitude: longitude),
                                          span: .init(latitudeDelta: degrees, longitudeDelta: degrees)))
    }

    @MainActor private func calculate(start: String, end: String) async {
        defer { busy = false }
        do {
            let from = try await search(start)
            try Task.checkCancellation()
            let to = try await search(end)
            try Task.checkCancellation()
            let request = MKDirections.Request()
            request.source = from
            request.destination = to
            request.transportType = .automobile
            let result = try await MKDirections(request: request).calculate()
            try Task.checkCancellation()
            guard let first = result.routes.first else { throw DriveError.noRoute }
            origin = from
            destination = to
            navigation.stop()
            route = first
            let rect = first.polyline.boundingMapRect
            let padding = max(max(rect.width, rect.height) * 0.20, 1_000)
            camera = .rect(rect.insetBy(dx: -padding, dy: -padding))
            editing = false
        } catch {
            if !Task.isCancelled {
                self.error = (error as? DriveError)?.message ?? "Não foi possível calcular a rota. Confirma a ligação e tenta novamente."
            }
        }
    }

    @MainActor private func search(_ query: String) async throws -> MKMapItem {
        let values = query.split(separator: ",").compactMap { Double($0.trimmingCharacters(in: .whitespaces)) }
        if query.split(separator: ",").count == 2, values.count == 2 {
            let coordinate = CLLocationCoordinate2D(latitude: values[0], longitude: values[1])
            guard CLLocationCoordinate2DIsValid(coordinate) else { throw DriveError.coordinate }
            let item = MKMapItem(placemark: MKPlacemark(coordinate: coordinate))
            item.name = query
            return item
        }
        let request = MKLocalSearch.Request()
        request.naturalLanguageQuery = query
        request.region = MapCenter.iberia
        let result = try await MKLocalSearch(request: request).start()
        guard let item = result.mapItems.first else { throw DriveError.place(query) }
        return item
    }

    private var report: some View {
        NavigationStack {
            Form {
                Picker("Ocorrência", selection: $reportType) {
                    ForEach(["Estrada cortada", "Acidente", "Trânsito lento", "Perigo na via"], id: \.self) { Text($0) }
                }
                Text("Esta versão só prepara um relato para partilhares manualmente. Não envia alertas ao IGNISPYRO e não acrescenta a tua localização.")
                    .font(.footnote)
                ShareLink(item: "IgnisPyro Drive · Relato por confirmar: \(reportType)") {
                    Label("Partilhar texto", systemImage: "square.and.arrow.up")
                }
            }
            .navigationTitle("Relato local")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Fechar") { showReport = false } } }
        }
    }
}

private enum DriveError: Error {
    case noRoute, coordinate, place(String)
    var message: String {
        switch self {
        case .noRoute: return "O serviço não encontrou uma rota rodoviária entre estes locais."
        case .coordinate: return "As coordenadas indicadas não são válidas."
        case .place(let value): return "Não encontrei «\(value)». Experimenta uma morada mais completa ou coordenadas."
        }
    }
}
