import SwiftUI
import ClaudeCodeCore

@main
struct ClaudeCodeApp: App {
    @StateObject private var viewModel = MultiSessionViewModel()
    @StateObject private var settings = SettingsManager.shared

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(viewModel)
                .environmentObject(settings)
                .preferredColorScheme(.dark)
        }
    }
}
