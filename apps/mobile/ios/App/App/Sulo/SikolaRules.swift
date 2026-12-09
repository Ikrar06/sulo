import Foundation

// SIKOLA's pure rules on iOS, the same as the Android app's (session/Sikola.kt, SikolaRequest.kt,
// SikolaPage.kt) and tested with the same cases (ios/SuloTests, `pnpm ios:test`). Foundation only:
// no UIKit, no network here.

enum Sikola {
    static let origin = "https://sikola-v2.unhas.ac.id"
    static let host = "sikola-v2.unhas.ac.id"
    static let loginURL = "\(origin)/login/index.php"
    static let sessionCookie = "MoodleSession"

    /** A SIKOLA page that is not part of the login flow (/login/...). */
    static func isSignedInPage(_ url: URL?) -> Bool {
        guard let url, url.scheme == "https", url.host == host else { return false }
        let path = url.path.isEmpty ? "/" : url.path
        return !(path == "/login" || path.hasPrefix("/login/"))
    }
}

enum SikolaText {
    private static let sesskeyShape = try! NSRegularExpression(pattern: "^[A-Za-z0-9]{8,32}$")
    private static let input = try! NSRegularExpression(pattern: #"<input[^>]*name=["']sesskey["'][^>]*value=["']([^"']+)["']|<input[^>]*value=["']([^"']+)["'][^>]*name=["']sesskey["']"#, options: [.caseInsensitive])
    private static let link = try! NSRegularExpression(pattern: #"[?&]sesskey=([A-Za-z0-9]{8,32})"#)

    private static func group(_ m: NSTextCheckingResult, _ i: Int, in s: String) -> String? {
        let r = m.range(at: i)
        guard r.location != NSNotFound, let range = Range(r, in: s) else { return nil }
        return String(s[range])
    }

    private static func matches(_ re: NSRegularExpression, _ s: String) -> Bool {
        re.firstMatch(in: s, range: NSRange(s.startIndex..., in: s)) != nil
    }

    /** The sesskey on a signed-in page, found the way the extension's content script finds it. */
    static func sesskey(_ html: String) -> String? {
        for m in input.matches(in: html, range: NSRange(html.startIndex..., in: html)) {
            let v = group(m, 1, in: html).flatMap { $0.isEmpty ? nil : $0 } ?? group(m, 2, in: html) ?? ""
            if matches(sesskeyShape, v) { return v }
        }
        if let m = link.firstMatch(in: html, range: NSRange(html.startIndex..., in: html)) { return group(m, 1, in: html) }
        return nil
    }

    /** What a response said about the session cookie (never its value outside this process). */
    enum SessionCookie: Equatable {
        case absent, same, cleared
        case replaced(String)
    }

    /** One cookie from a response, already parsed (HTTPCookie on iOS). */
    struct SetCookie {
        let name: String
        let value: String
        let expires: Date?
    }

    /** The session cookie among a response's cookies, against the value the request sent. */
    static func sessionCookie(_ cookies: [SetCookie], sent: String, name: String = Sikola.sessionCookie, now: Date = Date()) -> SessionCookie {
        guard let c = cookies.last(where: { $0.name == name }) else { return .absent }
        if c.value.isEmpty || c.value == "deleted" || (c.expires.map { $0 <= now } ?? false) { return .cleared }
        return c.value == sent ? .same : .replaced(c.value)
    }
}

enum SikolaRequest {
    /** The only functions a batch may carry (core client.ts; Android SikolaRequest.ALLOWED). */
    static let allowed: Set<String> = [
        "core_session_time_remaining",
        "core_calendar_get_action_events_by_timesort",
        "core_courseformat_get_state",
        "message_popup_get_popup_notifications",
        "core_course_get_enrolled_courses_by_timeline_classification",
    ]
    private static let loginCodes: Set<String> = ["servicerequireslogin", "requireloginerror"]

    /** nosessionupdate: false only for a sync the user started, or the keeper's ping. */
    static func batchURL(sesskey: String, functions: [String], userInitiated: Bool) -> String {
        let info = functions.joined(separator: ",")
        let tail = userInitiated ? "" : "&nosessionupdate=true"
        return "\(Sikola.origin)/lib/ajax/service.php?sesskey=\(sesskey)&info=\(info)\(tail)"
    }

    /** What JavaScript puts where the calendar form's sesskey goes (core NATIVE_SESSKEY); replaced here only. */
    static let sesskeyMarker = "SESSKEYNATIVE"

    /**
     * A write body (owner decision 9 Dec 2026; core moodle/write-calls.ts writeOfBody, shared
     * write-vectors.json; Android SikolaRequest.allowedWrite): one call, exactly core's keys, an
     * allowed write with valid arguments, the calendar form's sesskey only as the marker.
     */
    static func allowedWrite(_ body: String) -> String? {
        guard let data = body.data(using: .utf8), let array = (try? JSONSerialization.jsonObject(with: data)) as? [Any], array.count == 1,
              let item = array[0] as? [String: Any], Set(item.keys) == ["index", "methodname", "args"],
              let index = int(item["index"]), index == 0,
              let name = item["methodname"] as? String, let args = item["args"] as? [String: Any] else { return nil }
        let keys = Set(args.keys)
        let ok: Bool
        switch name {
        case "core_message_mark_notification_read":
            ok = keys == ["notificationid", "timeread"] && (int(args["notificationid"]) ?? 0) > 0 && (int(args["timeread"]) ?? -1) >= 0
        case "core_completion_update_activity_completion_status_manually":
            ok = keys == ["cmid", "completed"] && (int(args["cmid"]) ?? 0) > 0 && bool(args["completed"]) != nil
        case "core_calendar_submit_create_update_form":
            ok = keys == ["formdata"] && calendarForm(args["formdata"])
        case "core_calendar_delete_calendar_events":
            if keys == ["events"], let events = args["events"] as? [Any], events.count == 1, let e = events[0] as? [String: Any] {
                ok = Set(e.keys) == ["eventid", "repeat"] && (int(e["eventid"]) ?? 0) > 0 && bool(e["repeat"]) == false
            } else { ok = false }
        default:
            ok = false
        }
        return ok ? name : nil
    }

    /** The calendar form with the real sesskey in place of the marker; the body is checked by allowedWrite first. */
    static func withSesskey(_ body: String, sesskey: String) -> String {
        guard let data = body.data(using: .utf8), var array = (try? JSONSerialization.jsonObject(with: data)) as? [[String: Any]], array.count == 1,
              array[0]["methodname"] as? String == "core_calendar_submit_create_update_form",
              var args = array[0]["args"] as? [String: Any], let form = args["formdata"] as? String else { return body }
        let encoded = sesskey.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? sesskey
        args["formdata"] = form.components(separatedBy: "&").map { $0 == "sesskey=\(sesskeyMarker)" ? "sesskey=\(encoded)" : $0 }.joined(separator: "&")
        array[0]["args"] = args
        guard let out = try? JSONSerialization.data(withJSONObject: array), let text = String(data: out, encoding: .utf8) else { return body }
        return text
    }

    /** A JSON integer (never a boolean, which JSONSerialization also hands over as a number). */
    private static func int(_ v: Any?) -> Int64? {
        guard let n = v as? NSNumber, CFGetTypeID(n) != CFBooleanGetTypeID(), n.doubleValue == n.doubleValue.rounded() else { return nil }
        return n.int64Value
    }

    private static func bool(_ v: Any?) -> Bool? {
        guard let n = v as? NSNumber, CFGetTypeID(n) == CFBooleanGetTypeID() else { return nil }
        return n.boolValue
    }

    private static func calendarForm(_ v: Any?) -> Bool {
        guard let raw = v as? String, raw.count <= 4000 else { return false }
        let pairs: [(String, String)] = raw.components(separatedBy: "&").filter { !$0.isEmpty }.map { p in
            let parts = p.split(separator: "=", maxSplits: 1, omittingEmptySubsequences: false).map(String.init)
            let decode = { (s: String) in s.replacingOccurrences(of: "+", with: " ").removingPercentEncoding ?? s }
            return (decode(parts[0]), parts.count > 1 ? decode(parts[1]) : "")
        }
        func all(_ k: String) -> [String] { pairs.filter { $0.0 == k }.map { $0.1 } }
        return all("eventtype").first == "user" && all("id").first == "0" && all("courseid").isEmpty && all("groupid").isEmpty && all("categoryid").isEmpty && all("sesskey") == [sesskeyMarker]
    }

    /** The function names of a batch body, or nil when it is not a valid, allowlisted batch. */
    static func allowedFunctions(_ body: String) -> [String]? {
        guard let data = body.data(using: .utf8), let array = (try? JSONSerialization.jsonObject(with: data)) as? [[String: Any]], !array.isEmpty else { return nil }
        var out: [String] = []
        for item in array {
            guard let name = item["methodname"] as? String, allowed.contains(name) else { return nil }
            out.append(name)
        }
        return out
    }

    /** The error codes that speak for the whole session: top-level, or core_session_time_remaining's own. */
    static func sessionCodes(_ body: String, functions: [String]) -> [String] {
        let text = body.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let data = text.data(using: .utf8), let json = try? JSONSerialization.jsonObject(with: data) else { return [] }
        if text.hasPrefix("{"), let o = json as? [String: Any] {
            return (o["errorcode"] as? String).flatMap { $0.isEmpty ? nil : [$0] } ?? []
        }
        if text.hasPrefix("["), let a = json as? [Any], let at = functions.firstIndex(of: "core_session_time_remaining"), at < a.count, let item = a[at] as? [String: Any] {
            guard (item["error"] as? Bool) == true, let ex = item["exception"] as? [String: Any], let code = ex["errorcode"] as? String, !code.isEmpty else { return [] }
            return [code]
        }
        return []
    }

    static func loginRequired(_ body: String, functions: [String]) -> Bool {
        sessionCodes(body, functions: functions).contains { loginCodes.contains($0) }
    }

    static func invalidSesskey(_ body: String, functions: [String]) -> Bool {
        sessionCodes(body, functions: functions).contains("invalidsesskey")
    }

    /** core_session_time_remaining answered without an error: SIKOLA knows this session. */
    static func sessionAnswered(_ body: String, functions: [String]) -> Bool {
        let text = body.trimmingCharacters(in: .whitespacesAndNewlines)
        guard text.hasPrefix("["), let at = functions.firstIndex(of: "core_session_time_remaining"), let data = text.data(using: .utf8),
              let a = (try? JSONSerialization.jsonObject(with: data)) as? [Any], at < a.count, let item = a[at] as? [String: Any] else { return false }
        return item["data"] != nil && (item["error"] as? Bool) != true
    }
}

enum SikolaPage {
    static let attendancePath = "/mod/attendance/view.php"
    /** An assignment's student view ("Lihat nilai", 1.1.0): its id and nothing else. */
    static let assignPath = "/mod/assign/view.php"
    /** One course's own grade report ("Lihat nilai", 1.1.0): its id and nothing else (never a userid). */
    static let courseReportPath = "/grade/report/user/index.php"
    private static let attendanceKeys: Set<String> = ["id", "mode", "view"]
    private static let assignKeys: Set<String> = ["id"]
    private static let number = try! NSRegularExpression(pattern: "^[0-9]{1,10}$")

    /** The full URL for an allowlisted page path ("/mod/attendance/view.php?id=1&mode=1"), or nil. */
    static func allowedURL(_ path: String) -> String? {
        if path.count > 200 || path.contains("#") || path.contains("%") || path.contains("\\") { return nil }
        let parts = path.components(separatedBy: "?")
        guard parts.count == 2 else { return nil }
        let allowed: Set<String>
        switch parts[0] {
        case attendancePath: allowed = attendanceKeys
        case assignPath, courseReportPath: allowed = assignKeys
        default: return nil
        }
        let pairs = parts[1].components(separatedBy: "&").map { $0.components(separatedBy: "=") }
        guard pairs.allSatisfy({ $0.count == 2 }) else { return nil }
        let keys = pairs.map { $0[0] }
        guard Set(keys).count == keys.count, Set(keys).isSubset(of: allowed), keys.contains("id") else { return nil }
        guard pairs.allSatisfy({ number.firstMatch(in: $0[1], range: NSRange($0[1].startIndex..., in: $0[1])) != nil }) else { return nil }
        return "\(Sikola.origin)\(path)"
    }

    private static let remove: [NSRegularExpression] = [
        #"<head\b[\s\S]*?</head>"#,
        #"<script\b[\s\S]*?</script>"#,
        #"<style\b[\s\S]*?</style>"#,
        #"<noscript\b[\s\S]*?</noscript>"#,
        #"<template\b[\s\S]*?</template>"#,
        #"<form\b[\s\S]*?</form>"#,
        #"<(input|textarea|select|button)\b[^>]*>"#,
    ].map { try! NSRegularExpression(pattern: $0, options: [.caseInsensitive]) } + [try! NSRegularExpression(pattern: #"<!--[\s\S]*?-->"#)]

    /** "sesskey" then = or : in any spelling Moodle uses: plain, quoted, or HTML-escaped. */
    private static let sesskey = try! NSRegularExpression(
        pattern: #"(sesskey(?:["']|&quot;|&#0*34;|&#x0*22;|&#0*39;|&#x0*27;|&apos;)?\s*(?:[=:]|&#0*61;|&#x0*3d;|&#0*58;|&#x0*3a;|&equals;|&colon;|%3d|%3a)\s*(?:["']|&quot;|&#0*34;|&#x0*22;|&#0*39;|&#x0*27;|&apos;)?)[A-Za-z0-9]+"#,
        options: [.caseInsensitive])

    private static func replace(_ re: NSRegularExpression, in s: String, with template: String) -> String {
        re.stringByReplacingMatches(in: s, range: NSRange(s.startIndex..., in: s), withTemplate: template)
    }

    /**
     * What JavaScript may see of a page: no head, scripts, styles, forms or inputs, and no sesskey.
     * Three layers, as on Android: the elements are removed; every known sesskey is removed wherever
     * it appears, plainly or as HTML character references; any "sesskey=..." left is blanked.
     */
    static func forJS(_ html: String, secrets: [String] = []) -> String {
        let keys = Set((secrets + [SikolaText.sesskey(html)].compactMap { $0 }).filter { $0.count >= 8 })
        var out = html
        for re in remove { out = replace(re, in: out, with: "") }
        for key in keys {
            out = out.replacingOccurrences(of: key, with: "removed")
            out = out.replacingOccurrences(of: key.unicodeScalars.map { "&#\($0.value);" }.joined(), with: "removed")
            let hex = key.unicodeScalars.map { "&#x0*\(String($0.value, radix: 16));" }.joined()
            if let re = try? NSRegularExpression(pattern: hex, options: [.caseInsensitive]) { out = replace(re, in: out, with: "removed") }
        }
        return replace(sesskey, in: out, with: "$1removed")
    }
}

/**
 The one SIKOLA address the attendance scanner may open (1.2.0): what a lecturer's QR code holds,
 `/mod/attendance/attendance.php?qrpass=<code>&sessid=<number>` (`qrpass` is absent for a session
 without a password). Anything else is refused before anything opens, and the address is rebuilt
 from its checked parts, never passed through as scanned. The same plain text rules as
 packages/core/src/sikola/attendance-link.ts and Android's AttendanceLink.kt, run on the same
 vectors (attendance-link-vectors.json). The code is a secret for the seconds it lives: never
 stored, never logged.
 */
enum AttendanceLink {
    static let page = "\(Sikola.origin)/mod/attendance/attendance.php"
    static let linkMax = 400
    static let passMax = 100
    private static let kept = Set("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~!$'()*+,;:@/?%=".unicodeScalars)

    private static func isSession(_ s: String) -> Bool {
        let digits = Array(s.unicodeScalars)
        guard (1...10).contains(digits.count), digits[0].value >= 0x31, digits[0].value <= 0x39 else { return false }
        return digits.allSatisfy { $0.value >= 0x30 && $0.value <= 0x39 }
    }

    /** The code with everything outside the kept set written as UTF-8 percent bytes; nil for a control character. */
    private static func encodePass(_ pass: String) -> String? {
        var out = ""
        for scalar in pass.unicodeScalars {
            if scalar.value < 0x20 || scalar.value == 0x7f { return nil }
            if kept.contains(scalar) {
                out.unicodeScalars.append(scalar)
            } else {
                for byte in String(scalar).utf8 { out += String(format: "%%%02X", byte) }
            }
        }
        return out
    }

    /** The address to open for what a QR code held, or nil. */
    static func urlFor(_ scanned: String) -> String? {
        let text = scanned.trimmingCharacters(in: .whitespacesAndNewlines)
        guard text.unicodeScalars.count <= linkMax, text.hasPrefix("\(page)?") else { return nil }
        let query = String(text.dropFirst(page.count + 1))
        if query.contains("#") { return nil }
        var sessid: String?
        var qrpass: String?
        for pair in query.split(separator: "&", omittingEmptySubsequences: false) {
            guard let eq = pair.firstIndex(of: "=") else { return nil }
            let key = pair[..<eq]
            let value = String(pair[pair.index(after: eq)...])
            if key == "sessid", sessid == nil, isSession(value) {
                sessid = value
            } else if key == "qrpass", qrpass == nil, value.unicodeScalars.count <= passMax {
                qrpass = value
            } else {
                return nil
            }
        }
        guard let id = sessid else { return nil }
        guard let pass = qrpass, !pass.isEmpty else { return "\(page)?sessid=\(id)" }
        guard let encoded = encodePass(pass) else { return nil }
        return "\(page)?qrpass=\(encoded)&sessid=\(id)"
    }
}

/**
 Where SIKOLA's attendance pages may go inside the scanner's page screen, and what Sulo learns
 from where it went (Android's AttendanceVisit.kt). Sulo never reads the page: it only watches
 the address.
 */
enum AttendanceVisit {
    static let viewPage = "/mod/attendance/view.php"
    private static let scanPage = "/mod/attendance/attendance.php"

    private static func onSikola(_ url: String?) -> URLComponents? {
        guard let url, let c = URLComponents(string: url), c.scheme == "https", c.host == Sikola.host, c.port == nil || c.port == 443, c.user == nil, c.password == nil else { return nil }
        return c
    }

    /** Whether the screen may go to this address: the attendance activity's student pages and nothing else. */
    static func mayOpen(_ url: String?) -> Bool {
        guard let path = onSikola(url)?.path else { return false }
        return path == scanPage || path == viewPage
    }

    /** SIKOLA sent the student to sign in: the session Sulo holds has ended. */
    static func isLogin(_ url: String?) -> Bool {
        guard let path = onSikola(url)?.path else { return false }
        return path == "/login" || path.hasPrefix("/login/")
    }

    private static func isNumber(_ s: String) -> Bool {
        let d = Array(s.unicodeScalars)
        return (1...10).contains(d.count) && d[0].value >= 0x31 && d[0].value <= 0x39 && d.allSatisfy { $0.value >= 0x30 && $0.value <= 0x39 }
    }

    /** The activity id of the attendance page the visit landed on (`view.php?id=<number>`), or nil. */
    static func landedOn(_ url: String?) -> String? {
        guard let c = onSikola(url), c.path == viewPage else { return nil }
        guard let id = c.percentEncodedQuery?.split(separator: "&").first(where: { $0.hasPrefix("id=") })?.dropFirst(3) else { return nil }
        return isNumber(String(id)) ? String(id) : nil
    }

    /** What one direct request for a scanned code ended in (owner decision, 9 Dec 2026; Android AttendanceVisit.Direct). */
    enum Direct: Equatable {
        /** SIKOLA sent the student on to the activity's page. */
        case landed(String)
        /** SIKOLA wants a sign-in: the session ended. */
        case login
        /** Anything else: SIKOLA's own page shows it. */
        case showPage
    }

    /** Reads only the status and the address of SIKOLA's answer to the scanned code, never the page. */
    static func direct(status: Int, location: String?) -> Direct {
        guard (300...399).contains(status), let location,
              let base = URL(string: Sikola.origin + "/"),
              let to = URL(string: location.trimmingCharacters(in: .whitespaces), relativeTo: base)?.absoluteString else { return .showPage }
        if isLogin(to) { return .login }
        return landedOn(to).map(Direct.landed) ?? .showPage
    }

    /** The attendance page of one activity, for typing a code by hand; nil for anything but a number. */
    static func viewURL(_ cmid: String?) -> String? {
        guard let cmid, isNumber(cmid) else { return nil }
        return "\(Sikola.origin)\(viewPage)?id=\(cmid)"
    }
}

/// "Kumpulkan dari Sulo" (owner decision 9 Dec 2026; Android SikolaSubmit): the three requests of one
/// submission as pure rules, tested against the shared packages/core/src/write/submit-vectors.json (core's
/// checkSubmitStep and submissionPageForJs). The form page by its cmid; an upload with exactly the file
/// picker's fields; a save with exactly the form's fields. The sesskey arrives only as the marker and is
/// put in here; the page goes to JavaScript as its form and file manager only, every sesskey the marker.
enum SikolaSubmit {
    static let assignPath = "/mod/assign/view.php"
    static let uploadPath = "/repository/repository_ajax.php?action=upload"
    static let maxBytes = 50 * 1024 * 1024
    private static let uploadKeys = ["title", "author", "license", "itemid", "repo_id", "p", "page", "env", "sesskey", "client_id", "maxbytes", "areamaxbytes", "ctx_id", "savepath"]
    private static let saveKeys = ["lastmodified", "id", "action", "sesskey", "_qf__mod_assign_submission_form", "mform_isexpanded_id_submissionheader", "files_filemanager", "submitbutton"]
    private static let fileName = try! NSRegularExpression(pattern: #"^[^\\/:*?"<>|\u0000-\u001f]{1,200}$"#)
    private static let formStart = try! NSRegularExpression(pattern: #"<form\b[^>]*\bclass="[^"]*\bmform\b[^"]*"[^>]*>"#, options: [.caseInsensitive])
    private static let managerInit = "M.form_filemanager.init"
    private static let managerInitMax = 20_000

    private static func positive(_ s: String?) -> Int64? {
        guard let s, (1...12).contains(s.count), s.allSatisfy({ $0.isASCII && $0.isNumber }), let n = Int64(s), n > 0 else { return nil }
        return n
    }

    private static func whole(_ re: NSRegularExpression, _ s: String) -> Bool {
        re.firstMatch(in: s, range: NSRange(location: 0, length: (s as NSString).length)) != nil
    }

    /** The student's own submission form for one assignment. */
    static func formURL(cmid: Int64) -> String? {
        (1...999_999_999_999).contains(cmid) ? "\(Sikola.origin)\(assignPath)?id=\(cmid)&action=editsubmission" : nil
    }

    /** Whether an upload is exactly what core builds (checkSubmitStep). `name` must also be the title. */
    static func uploadAllowed(_ fields: [(String, String)], name: String, size: Int) -> Bool {
        guard fields.map({ $0.0 }) == uploadKeys else { return false }
        let f = Dictionary(fields, uniquingKeysWith: { a, _ in a })
        guard f["sesskey"] == SikolaRequest.sesskeyMarker, f["env"] == "filemanager", f["savepath"] == "/", f["title"] == name else { return false }
        guard positive(f["itemid"]) != nil, positive(f["repo_id"]) != nil, positive(f["ctx_id"]) != nil else { return false }
        return whole(fileName, name) && size >= 1 && size <= maxBytes
    }

    /** The upload's fields with the real sesskey; checked by uploadAllowed first. */
    static func uploadWithSesskey(_ fields: [(String, String)], sesskey: String) -> [(String, String)] {
        fields.map { $0.0 == "sesskey" && $0.1 == SikolaRequest.sesskeyMarker ? ($0.0, sesskey) : $0 }
    }

    private static func pairs(_ body: String) -> [(String, String)] {
        body.components(separatedBy: "&").filter { !$0.isEmpty }.map { p in
            let parts = p.split(separator: "=", maxSplits: 1, omittingEmptySubsequences: false).map(String.init)
            let decode = { (s: String) in s.replacingOccurrences(of: "+", with: " ").removingPercentEncoding ?? s }
            return (decode(parts[0]), parts.count > 1 ? decode(parts[1]) : "")
        }
    }

    /** A save body exactly as core builds it (checkSubmitStep): the assignment's cmid, or nil. */
    static func saveAllowed(_ body: String) -> Int64? {
        guard body.count <= 4000 else { return nil }
        let p = pairs(body)
        guard p.map({ $0.0 }) == saveKeys else { return nil }
        let f = Dictionary(p, uniquingKeysWith: { a, _ in a })
        guard let id = positive(f["id"]), f["id"] == String(id) else { return nil }
        let ok = f["action"] == "savesubmission" && f["sesskey"] == SikolaRequest.sesskeyMarker &&
            f["_qf__mod_assign_submission_form"] == "1" && positive(f["files_filemanager"]) != nil
        return ok ? id : nil
    }

    /** The save body with the real sesskey; checked by saveAllowed first. */
    static func saveWithSesskey(_ body: String, sesskey: String) -> String {
        let encoded = sesskey.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? sesskey
        return body.components(separatedBy: "&").map { $0 == "sesskey=\(SikolaRequest.sesskeyMarker)" ? "sesskey=\(encoded)" : $0 }.joined(separator: "&")
    }

    /**
     * What JavaScript may see of the submission page: the form and the file manager's init call, every
     * secret replaced by the marker; "" without the form. The same text as core's submissionPageForJs
     * (positions counted in UTF-16, as JavaScript counts them).
     */
    static func formForJS(_ html: String, secrets: [String]) -> String {
        let text = html as NSString
        guard let start = formStart.firstMatch(in: html, range: NSRange(location: 0, length: text.length))?.range.location else { return "" }
        let end = text.range(of: "</form>", range: NSRange(location: start, length: text.length - start)).location
        guard end != NSNotFound else { return "" }
        let form = text.substring(with: NSRange(location: start, length: end - start)) + "</form>"
        let at = text.range(of: managerInit).location
        var initCall = ""
        if at != NSNotFound {
            let close = text.range(of: "});", range: NSRange(location: at, length: text.length - at)).location
            if close != NSNotFound && close - at <= managerInitMax { initCall = text.substring(with: NSRange(location: at, length: close + 3 - at)) }
        }
        var out = "<html><body>\n\(form)\n\(initCall.isEmpty ? "" : "<script>\(initCall)</script>\n")</body></html>"
        for secret in secrets where (secret as NSString).length >= 8 { out = out.replacingOccurrences(of: secret, with: SikolaRequest.sesskeyMarker) }
        return out
    }
}
