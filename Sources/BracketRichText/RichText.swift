import Bracket
import SwiftUI
import TextEditor
import UIKit

private let namespace = "urn:bracket:rich-text"

private extension Bracket.Element {
    func label(_ key: String, _ fallback: String) -> String {
        let value = self["\(key)-label"]
        return value.isEmpty ? fallback : value
    }
}

public extension Registry {
    func installRichText() {
        element(namespace, "text") { node, context in
            AnyView(Reader(html: context.attribute(node, "value")))
        }
        field(namespace, "editor") { node, value, context in
            let label = context.attribute(node, "label")
            RichField(value: value, title: label.isEmpty ? node["name"] : label,
                      placeholder: context.attribute(node, "placeholder"), node: node)
                .disabled(context.registry.properties(node).disabled)
        }
    }
}

private struct RichField: View {
    @Binding var value: String
    let title: String
    let placeholder: String
    let node: Bracket.Element
    @State private var editing = false

    var body: some View {
        Button { editing = true } label: {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text(title).font(.subheadline.weight(.medium))
                    Spacer()
                    Image(systemName: "square.and.pencil").foregroundStyle(.tint)
                        .accessibilityLabel(node.label("edit", "Edit"))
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
            Editor(html: value, title: title, placeholder: placeholder, node: node) { value = $0 }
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
    let node: Bracket.Element
    let save: (String) -> Void

    init(html: String, title: String, placeholder: String, node: Bracket.Element, save: @escaping (String) -> Void) {
        let text = RichTextSerializer.attributedString(html: html)
        original = text
        _draft = State(initialValue: text)
        self.title = title
        self.placeholder = placeholder
        self.node = node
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
                ToolbarItem(placement: .principal) {
                    Text(title).font(.headline).multilineTextAlignment(.center)
                        .lineLimit(2).minimumScaleFactor(0.8)
                }
                ToolbarItem(placement: .cancellationAction) {
                    Button(node.label("cancel", "Cancel"), systemImage: "xmark") { dismiss() }
                        .labelStyle(.iconOnly)
                }
                ToolbarItemGroup(placement: .topBarTrailing) {
                    Button(node.label("undo", "Undo"), systemImage: "arrow.uturn.backward", action: context.undo)
                        .disabled(!context.canUndo)
                    Button(node.label("redo", "Redo"), systemImage: "arrow.uturn.forward", action: context.redo)
                        .disabled(!context.canRedo)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(node.label("done", "Done"), systemImage: "checkmark") {
                        if !draft.isEqual(to: original) {
                            save(draft.length == 0 ? "" : RichTextSerializer.html(from: draft))
                        }
                        dismiss()
                    }
                    .labelStyle(.iconOnly)
                }
            }
            .safeAreaInset(edge: .bottom, spacing: 0) {
                FormatBar(context: context, node: node)
            }
            .onAppear { context.focus() }
        }
    }
}

// Adapted from Steven Zhang's TextEditor toolbar (MIT).
private struct FormatBar: View {
    @ObservedObject var context: RichTextContext
    let node: Bracket.Element
    private var compact: Bool { node["toolbar"] == "compact" }
    @State private var editingLink = false
    @State private var address = ""

    private var linkURL: URL? {
        let text = address.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, let url = URL(string: text) else { return nil }
        guard let scheme = url.scheme else { return URL(string: "https://" + text) }
        return ["https", "http", "mailto", "tel"].contains(scheme.lowercased()) ? url : nil
    }

    var body: some View {
        ViewThatFits(in: .horizontal) {
            tools
            ScrollView(.horizontal, showsIndicators: false) { tools }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 4)
        .background(.bar)
        .alert(node.label("link", "Link"), isPresented: $editingLink) {
            TextField(node.label("address", "Address"), text: $address)
                .keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled()
            Button(node.label("cancel", "Cancel"), role: .cancel) { context.focus() }
            if context.link != nil {
                Button(node.label("remove", "Remove"), role: .destructive) {
                    context.setLink(nil)
                    context.focus()
                }
            }
            Button(node.label("apply", "Apply")) {
                if let linkURL { context.setLink(linkURL) }
                context.focus()
            }
            .disabled(linkURL == nil)
        }
    }

    private var tools: some View {
        HStack(spacing: 0) {
            if !compact {
                Menu {
                    Button(node.label("paragraph", "Paragraph")) { context.setBlockStyle(.paragraph) }
                    Button(node.label("heading", "Heading")) { context.setBlockStyle(.heading2) }
                    Button(node.label("subheading", "Subheading")) { context.setBlockStyle(.heading3) }
                } label: {
                    Image(systemName: "textformat").frame(width: 44, height: 44)
                }
                .accessibilityLabel(node.label("style", "Paragraph style"))
            }
            tool(node.label("bold", "Bold"), "bold", context.isActive(.bold)) { context.toggle(.bold) }
            tool(node.label("italic", "Italic"), "italic", context.isActive(.italic)) { context.toggle(.italic) }
            if !compact {
                tool(node.label("underline", "Underline"), "underline", context.isActive(.underline)) { context.toggle(.underline) }
                tool(node.label("strike", "Strikethrough"), "strikethrough", context.isActive(.strikethrough)) { context.toggle(.strikethrough) }
                tool(node.label("bullets", "Bullets"), "list.bullet", context.blockStyle == .bulletList) { context.toggleBlockStyle(.bulletList) }
                tool(node.label("numbered", "Numbered list"), "list.number", context.blockStyle == .numberedList) { context.toggleBlockStyle(.numberedList) }
            }
            tool(node.label("link", "Link"), "link", context.link != nil) {
                address = context.link?.absoluteString ?? ""
                editingLink = true
            }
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
