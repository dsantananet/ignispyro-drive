import AVFoundation
import CoreLocation
import MapKit
import SwiftUI

@MainActor
final class NativeNavigation: NSObject, ObservableObject, @preconcurrency CLLocationManagerDelegate {
    @Published private(set) var position: CLLocationCoordinate2D?
    @Published private(set) var running = false
    @Published private(set) var instruction = ""
    @Published private(set) var distanceToStep: Double?
    @Published private(set) var offRoute = false
    @Published private(set) var finished = false
    @Published private(set) var warning: String?
    @Published private(set) var locationAvailable = false
    @Published var sound = true {
        didSet { if !sound { voice.stopSpeaking(at: .immediate) } }
    }
    private let manager = CLLocationManager()
    private let voice = AVSpeechSynthesizer()
    private var segments: [Segment] = []
    private var directions: [Maneuver] = []
    private var length = 0.0
    private var lastProgress = 0.0
    private var lastSpoken: Int?
    private var outliers = 0

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.distanceFilter = 5
        manager.activityType = .automotiveNavigation
    }

    func begin(_ route: MKRoute) {
        stop()
        warning = nil
        finished = false
        let line = route.polyline
        guard line.pointCount > 1 else {
            warning = "Esta rota não tem geometria para navegação."
            return
        }
        let points = line.points()
        length = 0
        for i in 1..<line.pointCount {
            let from = points[i-1]
            let to = points[i]
            let meters = from.distance(to: to)
            guard meters > 0 else { continue }
            segments.append(Segment(start: from, end: to, from: length, meters: meters))
            length += meters
        }
        guard !segments.isEmpty else {
            warning = "Esta rota não tem segmentos válidos."
            return
        }
        // MapKit's instructions describe each step's beginning, not its end.
        var lower = 0.0
        for step in route.steps where !step.instructions.isEmpty && step.polyline.pointCount > 0 {
            let point = step.polyline.points()[0]
            if let placement = match(point, from: max(0, lower - 5), to: length, preferred: lower) {
                lower = max(lower, placement.progress)
                directions.append(Maneuver(at: lower, text: step.instructions))
            }
        }
        instruction = "A aguardar posição GPS"
        running = true
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .authorizedWhenInUse, .authorizedAlways: manager.startUpdatingLocation()
        case .restricted, .denied: deny()
        @unknown default: deny()
        }
    }

    func stop() {
        manager.stopUpdatingLocation()
        voice.stopSpeaking(at: .immediate)
        running = false
        finished = false
        offRoute = false
        warning = nil
        locationAvailable = false
        position = nil
        instruction = ""
        distanceToStep = nil
        segments.removeAll()
        directions.removeAll()
        lastProgress = 0
        lastSpoken = nil
        outliers = 0
    }

    func pauseInBackground() {
        guard running else { return }
        stop()
        warning = "Navegação interrompida ao sair da app. Volta a iniciá-la quando for seguro."
    }

    private func deny() {
        stop()
        warning = "Ativa a localização do IgnisPyro Drive nas Definições do iPhone para navegar."
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        guard running else { return }
        switch manager.authorizationStatus {
        case .authorizedAlways, .authorizedWhenInUse: manager.startUpdatingLocation()
        case .denied, .restricted: deny()
        case .notDetermined: break
        @unknown default: deny()
        }
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        guard running else { return }
        locationAvailable = false
        instruction = "GPS indisponível. Confirma a tua posição."
        distanceToStep = nil
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard running, let reading = locations.last, abs(reading.timestamp.timeIntervalSinceNow) < 15 else { return }
        guard reading.horizontalAccuracy > 0, reading.horizontalAccuracy <= 70 else {
            locationAvailable = false
            instruction = "A aguardar uma posição GPS mais precisa"
            distanceToStep = nil
            return
        }
        position = reading.coordinate
        let point = MKMapPoint(reading.coordinate)
        // Prefer recent-route geometry to avoid snapping to another leg at a crossing.
        let wasAvailable = locationAvailable
        locationAvailable = true
        let candidate = match(point, from: wasAvailable ? max(0, lastProgress - 120) : 0,
                              to: wasAvailable ? min(length, lastProgress + 1200) : length,
                              preferred: lastProgress)
        let limit = max(55, reading.horizontalAccuracy * 1.4)
        guard let candidate, candidate.offset <= limit else {
            outliers += 1
            if outliers >= 3 {
                offRoute = true
                instruction = "Fora da rota. Para em segurança antes de recalcular."
                distanceToStep = nil
            }
            return
        }
        offRoute = false
        outliers = 0
        lastProgress = max(lastProgress, candidate.progress)
        if length - lastProgress < 30,
           let last = segments.last, last.end.distance(to: point) < max(35, reading.horizontalAccuracy) {
            stop()
            finished = true
            instruction = "Chegaste ao destino."
            say(instruction)
            return
        }
        let next = directions.firstIndex { $0.at > lastProgress + 15 }
        guard let next else {
            instruction = "Segue até ao destino."
            distanceToStep = max(0, length - lastProgress)
            return
        }
        instruction = directions[next].text
        let remaining = max(0, directions[next].at - lastProgress)
        distanceToStep = remaining
        if remaining <= 220, lastSpoken != next {
            lastSpoken = next
            say(instruction)
        }
    }

    private func say(_ text: String) {
        guard sound else { return }
        voice.stopSpeaking(at: .immediate)
        let message = AVSpeechUtterance(string: text)
        message.voice = AVSpeechSynthesisVoice(language: "pt-PT")
        voice.speak(message)
    }

    private func match(_ p: MKMapPoint, from: Double, to: Double, preferred: Double) -> Match? {
        var selected: Match?
        var best = Double.infinity
        for segment in segments where segment.from + segment.meters >= from && segment.from <= to {
            let x = segment.end.x - segment.start.x
            let y = segment.end.y - segment.start.y
            let scale = x*x + y*y
            guard scale > 0 else { continue }
            let t = min(1, max(0, ((p.x - segment.start.x)*x + (p.y - segment.start.y)*y) / scale))
            let nearest = MKMapPoint(x: segment.start.x + t*x, y: segment.start.y + t*y)
            let progress = segment.from + segment.meters*t
            guard progress >= from - 5 && progress <= to + 5 else { continue }
            let offset = nearest.distance(to: p)
            let score = offset + min(abs(preferred-progress) / 200, 15)
            if score < best {
                selected = Match(progress: progress, offset: offset)
                best = score
            }
        }
        return selected
    }

    private struct Segment { let start: MKMapPoint; let end: MKMapPoint; let from: Double; let meters: Double }
    private struct Match { let progress: Double; let offset: Double }
    private struct Maneuver { let at: Double; let text: String }
}
