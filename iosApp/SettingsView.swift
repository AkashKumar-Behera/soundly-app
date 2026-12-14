import SwiftUI

struct SettingsView: View {
    @Binding var showRequestButton: Bool

    var body: some View {
        NavigationStack {
            Form {
                Section("Playback & Library") {
                    Toggle("Show Request button", isOn: $showRequestButton)
                }
                Section("About") {
                    LabeledContent("Platform", value: "iOS (KMP + AVPlayer)")
                    LabeledContent("Server", value: "soundly.zemx.in")
                }
            }
            .navigationTitle("Settings")
        }
    }
}
