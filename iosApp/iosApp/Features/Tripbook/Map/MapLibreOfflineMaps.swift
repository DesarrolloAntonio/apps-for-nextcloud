import ComposeApp
import Foundation
@preconcurrency import MapLibre

/// The maps that MapLibre keeps for when there is no connection. They are in its own database, and the map uses them on
/// its own: what is asked for and is there is not asked for again.
///
/// The library only speaks from the main thread, which is also where Kotlin calls from.
final class MapLibreOfflineMaps: NSObject, OfflineMapsBridge {

    private struct NotReady: LocalizedError {
        var errorDescription: String? { "The offline maps could not be read" }
    }

    func download(
        id: String,
        areas: [MapArea],
        onProgress: @escaping (KotlinFloat) -> Void,
        onDone: @escaping (KotlinLong, String?) -> Void
    ) -> () -> Void {
        let task = Task { @MainActor in
            do {
                let bytes = try await keep(areas, as: id) { onProgress(KotlinFloat(float: $0)) }
                onDone(KotlinLong(longLong: Int64(bytes)), nil)
            } catch {
                onDone(KotlinLong(longLong: 0), error.localizedDescription)
            }
        }
        return { task.cancel() }
    }

    func delete(id: String?, onDone: @escaping () -> Void) {
        Task { @MainActor in
            await remove((try? await packs(of: id)) ?? [])
            onDone()
        }
    }

    @MainActor
    private func keep(_ areas: [MapArea], as id: String, onProgress: @escaping (Float) -> Void) async throws -> UInt64 {
        // What an earlier attempt left halfway goes on from there.
        var before = try await packs(of: id)
        // The theme can change once there is no connection.
        let styles = [TripbookMapStyle.light, TripbookMapStyle.dark]
        let total = Float(styles.count * areas.count)
        var tileBytes: UInt64 = 0
        var otherBytes: UInt64 = 0
        for (row, style) in styles.enumerated() {
            var largest: UInt64 = 0
            for (column, area) in areas.enumerated() {
                let index = Float(row * areas.count + column)
                let region = region(of: area, style: style)
                let known = before.firstIndex { isSame($0.region, region) }.map { before.remove(at: $0) }
                let pack = if let known { known } else { try await add(region, as: id) }
                let kept = try await keep(pack) { onProgress((index + $0) / total) }
                // Each part tells all it uses, also what others have brought already: the tiles are the same in the two
                // styles, and the letters and icons the same in all the areas of one.
                if row == 0 { tileBytes += kept.countOfTileBytesCompleted }
                let completed = kept.countOfBytesCompleted
                largest = max(largest, completed - min(completed, kept.countOfTileBytesCompleted))
            }
            otherBytes += largest
        }
        // After the new ones are here: what both have is not downloaded twice.
        await remove(before)
        return tileBytes + otherBytes
    }

    private func region(of area: MapArea, style: URL) -> MLNTilePyramidOfflineRegion {
        let bounds = MLNCoordinateBounds(
            sw: CLLocationCoordinate2D(latitude: area.south, longitude: area.west),
            ne: CLLocationCoordinate2D(latitude: area.north, longitude: area.east)
        )
        return MLNTilePyramidOfflineRegion(
            styleURL: style, bounds: bounds, fromZoomLevel: area.minZoom, toZoomLevel: area.maxZoom
        )
    }

    private func isSame(_ kept: any MLNOfflineRegion, _ region: MLNTilePyramidOfflineRegion) -> Bool {
        guard let kept = kept as? MLNTilePyramidOfflineRegion else { return false }
        // Less than a metre.
        func same(_ a: CLLocationCoordinate2D, _ b: CLLocationCoordinate2D) -> Bool {
            abs(a.latitude - b.latitude) < 1e-6 && abs(a.longitude - b.longitude) < 1e-6
        }
        return kept.styleURL == region.styleURL && kept.minimumZoomLevel == region.minimumZoomLevel
            && kept.maximumZoomLevel == region.maximumZoomLevel
            && same(kept.bounds.sw, region.bounds.sw) && same(kept.bounds.ne, region.bounds.ne)
    }

    @MainActor
    private func keep(_ pack: MLNOfflinePack, onProgress: (Float) -> Void) async throws -> MLNOfflinePackProgress {
        // Listening before it starts, or a pack that is here already would end without anybody hearing it. An error is
        // not the end: the library tries again on its own, also when the connection comes back.
        let updates = NotificationCenter.default
            .notifications(named: .MLNOfflinePackProgressChanged, object: pack)
            .makeAsyncIterator()
        pack.resume()
        while await updates.next() != nil {
            let progress = pack.progress
            if progress.countOfResourcesExpected > 0 {
                onProgress(min(1, Float(progress.countOfResourcesCompleted) / Float(progress.countOfResourcesExpected)))
            }
            if pack.state == .complete { return progress }
            if pack.state == .invalid { throw NotReady() }
        }
        if pack.state != .invalid { pack.suspend() }
        throw CancellationError()
    }

    @MainActor
    private func add(_ region: MLNTilePyramidOfflineRegion, as id: String) async throws -> MLNOfflinePack {
        try await withCheckedThrowingContinuation { continuation in
            MLNOfflineStorage.shared.addPack(for: region, withContext: Data(id.utf8)) { pack, error in
                if let pack {
                    continuation.resume(returning: pack)
                } else {
                    continuation.resume(throwing: error ?? NotReady())
                }
            }
        }
    }

    /// The ones of `id`, or all of them.
    @MainActor
    private func packs(of id: String?) async throws -> [MLNOfflinePack] {
        // Nobody knows which there are until the library has read them from its database: `nil` is not the same as
        // none.
        for _ in 0..<200 {
            if let packs = MLNOfflineStorage.shared.packs {
                return packs.filter { id == nil || String(data: $0.context, encoding: .utf8) == id }
            }
            try await Task.sleep(for: .milliseconds(50))
        }
        throw NotReady()
    }

    @MainActor
    private func remove(_ packs: [MLNOfflinePack]) async {
        for pack in packs {
            await withCheckedContinuation { continuation in
                MLNOfflineStorage.shared.removePack(pack) { error in
                    if let error { debugLog("🗺️ [OfflineMaps] The maps of a trip were not deleted: \(error)") }
                    continuation.resume()
                }
            }
        }
    }
}

/// The maps of OpenFreeMap, which ask for no key. They are the ones that are downloaded too.
enum TripbookMapStyle {
    static let light = URL(string: "https://tiles.openfreemap.org/styles/liberty")!
    static let dark = URL(string: "https://tiles.openfreemap.org/styles/dark")!
}
