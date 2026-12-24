import SwiftUI

@main
struct SuloCobaApp: App {
    @State private var model = TaskListModel()

    var body: some Scene {
        WindowGroup {
            RootView(model: model)
        }
    }
}
