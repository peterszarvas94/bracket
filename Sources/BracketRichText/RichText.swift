import Bracket
import SwiftUI
import TextEditor
import UIKit

private let namespace = "urn:bracket:rich-text"

public extension Registry {
    func installRichText() {
        element(namespace, "text") { node, context in
            AnyView(Reader(html: context.attribute(node, "value")))
        }
        field(namespace, "editor") { node, value, context in
            let label = context.attribute(node, "label")
            RichField(value: value, title: label.isEmpty ? node["name"] : label,
                      placeholder: context.attribute(node, "placeholder"), compact: node["toolbar"] == "compact")
                .disabled(context.registry.properties(node).disabled)
        }
    }
}

private struct RichField: View {
    @Binding var value: String
    let title: String
    let placeholder: String
    let compact: Bool
    @State private var editing = false

    var body: some View {
        Button { editing = true } label: {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text(title).font(.subheadline.weight(.medium))
                    Spacer()
                    Image(systemName: "square.and.pencil").foregroundStyle(.tint)
                }
                if value.isEmpty {
                    Text(placeholder).foregroundStyle(.secondary)
                } else {
                    Reader(html: value, preview: true).allowsHitTesting(false)
                }
            }
            .padding()
            .background(Color(uiColor: .secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
        }
        .buttonStyle(.plain)
        .fullScreenCover(isPresented: $editing) {
            Editor(html: value, title: title, placeholder: placeholder, compact: compact) { value = $0 }
        }
    }
}

private struct Editor: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var context = RichTextContext()
    @State private var draft: NSAttributedString
    private let original: NSAttributedString
    let title: String
    let placeholder: String
    let compact: Bool
    let save: (String) -> Void

    init(html: String, title: String, placeholder: String, compact: Bool, save: @escaping (String) -> Void) {
        let text = RichTextSerializer.attributedString(html: html)
        original = text
        _draft = State(initialValue: text)
        self.title = title
        self.placeholder = placeholder
        self.compact = compact
        self.save = save
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                RichTextEditor(text: $draft, context: context, placeholder: placeholder, toolbar: [])
                    .markdownShortcuts(false)
                    .padding()
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel", systemImage: "xmark") { dismiss() }
                        .labelStyle(.iconOnly)
                }
                ToolbarItemGroup(placement: .topBarTrailing) {
                    Button("Undo", systemImage: "arrow.uturn.backward", action: context.undo)
                        .disabled(!context.canUndo)
                    Button("Redo", systemImage: "arrow.uturn.forward", action: context.redo)
                        .disabled(!context.canRedo)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done", systemImage: "checkmark") {
                        if !draft.isEqual(to: original) {
                            save(draft.length == 0 ? "" : RichTextSerializer.html(from: draft))
                        }
                        dismiss()
                    }
                    .labelStyle(.iconOnly)
                }
            }
            .safeAreaInset(edge: .bottom, spacing: 0) {
                FormatBar(context: context, compact: compact)
            }
            .onAppear { context.focus() }
        }
    }
}

// Adapted from Steven Zhang's TextEditor toolbar (MIT).
private struct FormatBar: View {
    @ObservedObject var context: RichTextContext
    let compact: Bool

    var body: some View {
        ViewThatFits(in: .horizontal) {
            tools
            ScrollView(.horizontal, showsIndicators: false) { tools }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 4)
        .background(.bar)
    }

    private var tools: some View {
        HStack(spacing: 0) {
            if !compact {
                Menu {
                    Button("Paragraph") { context.setBlockStyle(.paragraph) }
                    Button("Heading") { context.setBlockStyle(.heading2) }
                    Button("Subheading") { context.setBlockStyle(.heading3) }
                } label: {
                    Image(systemName: "textformat").frame(width: 44, height: 44)
                }
                .accessibilityLabel("Paragraph style")
            }
            tool("Bold", "bold", context.isActive(.bold)) { context.toggle(.bold) }
            tool("Italic", "italic", context.isActive(.italic)) { context.toggle(.italic) }
            if !compact {
                tool("Underline", "underline", context.isActive(.underline)) { context.toggle(.underline) }
                tool("Strikethrough", "strikethrough", context.isActive(.strikethrough)) { context.toggle(.strikethrough) }
                tool("Bullets", "list.bullet", context.blockStyle == .bulletList) { context.toggleBlockStyle(.bulletList) }
                tool("Numbered list", "list.number", context.blockStyle == .numberedList) { context.toggleBlockStyle(.numberedList) }
            }
            tool("Link", "link", context.link != nil) { context.presentLinkEditor() }
        }
    }

    private func tool(_ title: String, _ symbol: String, _ active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: symbol).frame(width: 44, height: 44)
                .background(active ? Color.accentColor.opacity(0.16) : .clear, in: Circle())
        }
        .accessibilityLabel(title)
        .accessibilityAddTraits(active ? .isSelected : [])
    }
}

private struct Reader: UIViewRepresentable {
    let html: String
    var preview = false

    func makeUIView(context: Context) -> UITextView {
        let view = UITextView()
        view.isEditable = false
        view.isScrollEnabled = false
        view.textContainerInset = .zero
        view.textContainer.lineFragmentPadding = 0
        view.backgroundColor = .clear
        view.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        return view
    }

    func updateUIView(_ view: UITextView, context: Context) {
        view.isSelectable = !preview && context.environment.isEnabled
        view.textContainer.maximumNumberOfLines = preview ? 6 : 0
        view.textContainer.lineBreakMode = preview ? .byTruncatingTail : .byWordWrapping
        view.attributedText = displayText()
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView: UITextView, context: Context) -> CGSize? {
        guard let width = proposal.width, width.isFinite else { return nil }
        if html.isEmpty { return CGSize(width: width, height: 0) }
        return uiView.sizeThatFits(CGSize(width: width, height: .greatestFiniteMagnitude))
    }

    // TextEditor 2 draws markers outside text storage. Add them to the read-only
    // copy so a standard selectable UITextView can also handle links.
    private func displayText() -> NSAttributedString {
        let source = RichTextSerializer.attributedString(html: html)
        let text = source.string as NSString
        let output = NSMutableAttributedString()
        var index = 0
        var ordinal = 0
        while index < text.length {
            let range = text.paragraphRange(for: NSRange(location: index, length: 0))
            let key = NSAttributedString.Key("TextEditor.BlockStyle")
            let block = source.attribute(key, at: index, effectiveRange: nil) as? String
            ordinal = block == BlockStyle.numberedList.rawValue ? ordinal + 1 : 0
            if ordinal > 0 || block == BlockStyle.bulletList.rawValue {
                let marker = ordinal > 0 ? "\(ordinal). " : "• "
                output.append(NSAttributedString(string: marker, attributes: [
                    .font: UIFont.preferredFont(forTextStyle: .body), .foregroundColor: UIColor.label
                ]))
            }
            output.append(source.attributedSubstring(from: range))
            index = NSMaxRange(range)
        }
        return output
    }
}
