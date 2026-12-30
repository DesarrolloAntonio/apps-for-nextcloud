import ComposeApp
import CoreLocation

/*
 * What Kotlin has in the language and Swift does not get: copies that change one field, empty drafts and the types of
 * the numbers that can be missing.
 */

// MARK: - Identifiable

extension PlaceItem: @retroactive Identifiable {}
extension CollectionItem: @retroactive Identifiable {}
extension PlacePhoto: @retroactive Identifiable {}
extension PlaceCategory: @retroactive Identifiable {}
extension PlaceCollection: @retroactive Identifiable {}
extension TripItem: @retroactive Identifiable {}
extension TripStop: @retroactive Identifiable {}
extension TripPhoto: @retroactive Identifiable {}
extension CategoryLook: @retroactive Identifiable { public var id: String { key } }
extension TripDay: @retroactive Identifiable { public var id: String { date ?? "undated" } }

// MARK: - Positions

extension GeoPoint {
    var coordinate: CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: latitude, longitude: longitude) }

    convenience init(_ coordinate: CLLocationCoordinate2D) {
        self.init(latitude: coordinate.latitude, longitude: coordinate.longitude)
    }

    /// Both or nothing: half a position is none.
    static func of(_ latitude: KotlinDouble?, _ longitude: KotlinDouble?) -> GeoPoint? {
        guard let latitude, let longitude else { return nil }
        return GeoPoint(latitude: latitude.doubleValue, longitude: longitude.doubleValue)
    }
}

extension Place {
    var point: GeoPoint? { .of(latitude, longitude) }

    /// The address, if there is one written.
    var whereText: String? { locationText.flatMap { $0.isBlank ? nil : $0 } }
}

extension PlaceItem {
    /// The cover first, whatever its place among the photos.
    var photosToShow: [PlacePhoto] {
        let cover = self.cover
        return [cover].compactMap { $0 } + photos.filter { $0.hasImage && $0.id != cover?.id }
    }
}

// MARK: - Filter

extension PlaceFilter {
    func with(
        status: PlaceStatus?? = nil,
        categories: Set<String>? = nil,
        collectionId: String?? = nil,
        tags: Set<String>? = nil,
        minRating: Int?? = nil,
        maxDriveMinutes: Int?? = nil
    ) -> PlaceFilter {
        PlaceFilter(
            query: query,
            status: status ?? self.status,
            categories: categories ?? self.categories,
            collectionId: collectionId ?? self.collectionId,
            tags: tags ?? self.tags,
            minRating: minRating.map { $0.map { KotlinInt(int: Int32($0)) } } ?? self.minRating,
            maxDriveMinutes: maxDriveMinutes.map { $0.map { KotlinInt(int: Int32($0)) } } ?? self.maxDriveMinutes,
            sort: sort,
            isAscending: isAscending
        )
    }
}

// MARK: - Drafts

extension PlaceDraft {
    static func empty() -> PlaceDraft {
        PlaceDraft(
            id: nil, name: "", description: "", latitude: nil, longitude: nil, locationText: "",
            category: BuiltInCategory.general.key, status: .planned, rating: nil, link: "", sourceUrl: nil, tags: [],
            collectionIds: [], fromStopId: nil
        )
    }

    var point: GeoPoint? { .of(latitude, longitude) }

    func with(
        name: String? = nil,
        description: String? = nil,
        point: GeoPoint?? = nil,
        locationText: String? = nil,
        category: String? = nil,
        status: PlaceStatus? = nil,
        rating: Int?? = nil,
        link: String? = nil
    ) -> PlaceDraft {
        let position = point ?? self.point
        return PlaceDraft(
            id: id,
            name: name ?? self.name,
            description: description ?? description_,
            latitude: position.map { KotlinDouble(double: $0.latitude) },
            longitude: position.map { KotlinDouble(double: $0.longitude) },
            locationText: locationText ?? self.locationText,
            category: category ?? self.category,
            status: status ?? self.status,
            rating: rating.map { $0.map { KotlinInt(int: Int32($0)) } } ?? self.rating,
            link: link ?? self.link,
            sourceUrl: sourceUrl,
            tags: tags,
            collectionIds: collectionIds,
            fromStopId: fromStopId
        )
    }
}

extension TripDetails {
    /// The days its photos and its stops are of.
    var dateRange: ClosedRange<String>? {
        guard let first = firstDate, let last = lastDate, first <= last else { return nil }
        return first...last
    }
}

extension TripDraft {
    static func empty() -> TripDraft { TripDraft(id: nil, name: "", startDate: nil, endDate: nil) }

    convenience init(_ trip: Trip) {
        self.init(id: trip.id, name: trip.name, startDate: trip.startDate, endDate: trip.endDate)
    }
}

extension StopDraft {
    static func empty(tripId: String, date: String? = nil) -> StopDraft {
        StopDraft(id: nil, tripId: tripId, name: "", date: date, placeId: nil, latitude: nil, longitude: nil, note: "")
    }

    convenience init(_ item: TripStop) {
        self.init(
            id: item.stop.id,
            tripId: item.stop.tripId,
            name: item.stop.name ?? "",
            date: item.stop.date,
            placeId: item.place?.id,
            latitude: item.stop.latitude,
            longitude: item.stop.longitude,
            note: item.stop.note ?? ""
        )
    }
}
