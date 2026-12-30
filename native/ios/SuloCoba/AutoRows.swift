import Shared
import SwiftUI

/// The page behind "Kunci dan privasi".
struct AutoSettings: View {
    let calls: YouCalls

    var body: some View {
        let texts = AutoTexts.shared
        let auto = calls.model.auto
        let rows = auto.state.rows.filter(\.isShown)
        VStack(spacing: 0) {
            ForEach(rows, id: \.account) { row in
                if row.account != rows.first?.account { Rectangle().fill(Palette.muted.opacity(0.18)).frame(height: 1).padding(.leading, 55) }
                Toggle(isOn: Binding(get: { row.on }, set: { auto.turn(row.account, $0) })) {
                    HStack(spacing: 13) {
                        AccountTile(account: row.account)
                        VStack(alignment: .leading, spacing: 0) {
                            Text(row.account.title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                            Text(row.line).font(Face.caption).foregroundStyle(Palette.muted).lineLimit(1).truncationMode(.middle)
                        }
                    }
                }
                .toggleStyle(SuloSwitch())
                .padding(.vertical, 8)
                .frame(minHeight: 66)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 4)
        .background(Palette.card, in: .rect(cornerRadius: 22))
        YouWords(text: texts.pageLine(phone: .here)).padding(.top, 14)
        if rows.contains(where: { $0.stands != .off }) { RedLine(text: texts.ERASE_ALL) { calls.ask(.erasePasswords) } }
        AutoNotice(auto: auto)
    }
}

/// The switch on one account's own page.
struct AutoLines: View {
    let account: Account
    let calls: YouCalls

    var body: some View {
        let texts = AutoTexts.shared
        let auto = calls.model.auto
        let row = auto.state.row(account: account)
        if row.isShown {
            SwitchLine(title: texts.TITLE, line: row.line, on: row.on) { auto.turn(account, $0) }
            if row.canChange { ValueRow(title: texts.CHANGE) { auto.store.open(account: account) } }
            AutoNotice(auto: auto)
        }
    }
}

/// A password that could not be deleted is said, and stays on the list to be tapped once more.
private struct AutoNotice: View {
    let auto: AutoModel

    var body: some View {
        let notice = auto.state.notice
        if !notice.isEmpty {
            Text(notice).font(Face.caption).foregroundStyle(Palette.late).padding(.top, 10)
                .task(id: notice) {
                    UIAccessibility.post(notification: .announcement, argument: notice)
                    try? await Task.sleep(for: .seconds(6))
                    if !Task.isCancelled { auto.store.noticeRead() }
                }
        }
    }
}

/// On "Hari ini": a password was refused and is gone.
struct AutoCard: View {
    let account: Account
    let auto: AutoModel

    var body: some View {
        let texts = AutoTexts.shared
        StatusCard(title: texts.needsPassword(account: account), line: texts.WAS_ERASED, button: texts.FILL_IN, ember: true, action: { auto.store.open(account: account) })
    }
}
