import SwiftUI

/// Real iOS 26 Liquid Glass helpers with clean iOS 16–25 fallbacks.
/// Every iOS 26 API (`glassEffect`, `GlassEffectContainer`, `glassEffectID`, `.glass` / `.glassProminent`)
/// is strictly gated behind `if #available(iOS 26.0, *)`.

struct SoundlyGlassContainer<Content: View>: View {
    let spacing: CGFloat?
    @ViewBuilder let content: () -> Content

    init(spacing: CGFloat? = nil, @ViewBuilder content: @escaping () -> Content) {
        self.spacing = spacing
        self.content = content
    }

    var body: some View {
        if #available(iOS 26.0, *) {
            if let spacing {
                GlassEffectContainer(spacing: spacing) {
                    content()
                }
            } else {
                GlassEffectContainer {
                    content()
                }
            }
        } else {
            content()
        }
    }
}

extension View {
    @ViewBuilder
    func soundlyGlass<S: Shape>(in shape: S, interactive: Bool = false) -> some View {
        if #available(iOS 26.0, *) {
            if interactive {
                self.glassEffect(.regular.interactive(), in: shape)
            } else {
                self.glassEffect(.regular, in: shape)
            }
        } else {
            self
                .background(.ultraThinMaterial, in: shape)
                .overlay(shape.stroke(Color.white.opacity(0.10), lineWidth: 0.75).allowsHitTesting(false))
        }
    }

    @ViewBuilder
    func soundlyTintedGlass<S: Shape>(tint: Color, in shape: S, interactive: Bool = false) -> some View {
        if #available(iOS 26.0, *) {
            if interactive {
                self.glassEffect(.regular.tint(tint).interactive(), in: shape)
            } else {
                self.glassEffect(.regular.tint(tint), in: shape)
            }
        } else {
            self
                .background(.ultraThinMaterial, in: shape)
                .background(tint, in: shape)
                .overlay(shape.stroke(Color.white.opacity(0.12), lineWidth: 0.75).allowsHitTesting(false))
        }
    }

    @ViewBuilder
    func soundlyGlassID<ID: Hashable & Sendable>(_ id: ID, in namespace: Namespace.ID) -> some View {
        if #available(iOS 26.0, *) {
            self.glassEffectID(id, in: namespace)
        } else {
            self
        }
    }

    @ViewBuilder
    func soundlyGlassButton(prominent: Bool = false) -> some View {
        if #available(iOS 26.0, *) {
            if prominent {
                self.buttonStyle(.glassProminent)
            } else {
                self.buttonStyle(.glass)
            }
        } else {
            self.buttonStyle(ScalePressStyle())
        }
    }

    /// On iOS 26+, sheets are Liquid Glass by default; only set an opaque background on iOS < 26.
    @ViewBuilder
    func soundlySheetBackground(_ color: Color) -> some View {
        if #available(iOS 26.0, *) {
            self
        } else if #available(iOS 16.4, *) {
            self.presentationBackground(color)
        } else {
            self.background(color.ignoresSafeArea())
        }
    }
}
