import Foundation
import XCTest

/// The task lists of the server, as another device would change them.
///
/// Each test makes a list of its own and takes it away for good at the end: nothing of the account is touched.
final class TasksServer {
    let listName = "qa-tasks-ios-\(Int(Date().timeIntervalSince1970))"
    private let account = E2ETestConfig.accountA
    private lazy var list = URL(string: E2ETestConfig.serverUrl)!
        .appending(path: "remote.php/dav/calendars/\(account.username)/\(listName)/")

    func makeList() throws {
        let body = """
            <?xml version="1.0"?><d:mkcol xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:set><d:prop>\
            <d:resourcetype><d:collection/><c:calendar/></d:resourcetype><d:displayname>\(listName)</d:displayname>\
            <c:supported-calendar-component-set><c:comp name="VTODO"/></c:supported-calendar-component-set>\
            </d:prop></d:set></d:mkcol>
            """
        try expect(send("MKCOL", list, body: body, type: "application/xml"), "make the list")
    }

    func deleteList() throws {
        try expect(send("DELETE", list, headers: ["X-NC-CalDAV-No-Trashbin": "1"]), "delete the list")
    }

    /// - Parameter lines: the ones of the task, besides its name.
    func put(_ uid: String, _ title: String, lines: [String] = []) throws {
        let start = ["BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//qa//EN", "BEGIN:VTODO", "UID:\(uid)"]
        let ics = (start + ["SUMMARY:\(title)"] + lines + ["END:VTODO", "END:VCALENDAR", ""]).joined(separator: "\r\n")
        try expect(send("PUT", list.appending(path: "\(uid).ics"), body: ics, type: "text/calendar"), "put \(title)")
    }

    func delete(_ uid: String) throws {
        try expect(send("DELETE", list.appending(path: "\(uid).ics")), "delete \(uid)")
    }

    /// The files of all the tasks of the list.
    func tasks() throws -> [String] {
        let body = """
            <?xml version="1.0"?><c:calendar-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:prop>\
            <c:calendar-data/></d:prop><c:filter><c:comp-filter name="VCALENDAR"><c:comp-filter name="VTODO"/>\
            </c:comp-filter></c:filter></c:calendar-query>
            """
        let answer = send("REPORT", list, body: body, type: "application/xml", headers: ["Depth": "1"])
        try expect(answer, "read the tasks")
        return answer.text.components(separatedBy: "BEGIN:VCALENDAR").dropFirst().map { "BEGIN:VCALENDAR" + $0 }
    }

    /// Waits until the server has a task with all of `lines`: what is written goes up a moment later.
    func waitForTask(with lines: String..., timeout: TimeInterval = 30) throws {
        let end = Date().addingTimeInterval(timeout)
        var last: [String] = []
        while Date() < end {
            last = try tasks()
            if last.contains(where: { task in lines.allSatisfy(task.contains) }) { return }
            Thread.sleep(forTimeInterval: 1.5)
        }
        XCTFail("The server has no task with \(lines). It has: \(last)")
    }

    // MARK: - Requests

    private typealias Answer = (status: Int, text: String)

    private func expect(_ answer: Answer, _ what: String) throws {
        guard (200..<300).contains(answer.status) else {
            throw NSError(domain: "TasksServer", code: answer.status, userInfo: [
                NSLocalizedDescriptionKey: "Could not \(what): \(answer.status) \(answer.text.prefix(300))"
            ])
        }
    }

    private func send(
        _ method: String, _ url: URL, body: String? = nil, type: String? = nil, headers: [String: String] = [:]
    ) -> Answer {
        var request = URLRequest(url: url, timeoutInterval: 30)
        request.httpMethod = method
        request.httpBody = body.map { Data($0.utf8) }
        let credentials = Data("\(account.username):\(account.appPassword)".utf8).base64EncodedString()
        request.setValue("Basic \(credentials)", forHTTPHeaderField: "Authorization")
        if let type { request.setValue(type, forHTTPHeaderField: "Content-Type") }
        for (name, value) in headers { request.setValue(value, forHTTPHeaderField: name) }
        let isOver = DispatchSemaphore(value: 0)
        var answer: Answer = (0, "")
        URLSession.shared.dataTask(with: request) { data, response, error in
            answer = (
                (response as? HTTPURLResponse)?.statusCode ?? 0,
                data.map { String(decoding: $0, as: UTF8.self) } ?? error?.localizedDescription ?? ""
            )
            isOver.signal()
        }.resume()
        isOver.wait()
        return answer
    }
}
