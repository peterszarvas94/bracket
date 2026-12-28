import SwiftUI
import Bracket
import BracketRuntime
import BracketDatastar

let origin = URL(string: ProcessInfo.processInfo.environment["BRACKET_ORIGIN"] ?? "http://localhost:8792")!

final class StopRedirects: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

@MainActor private final class Account: ObservableObject {
    @Published var runtime: Runtime?
    @Published var busy = false
    @Published var message = ""
    @Published var denied = false
    @Published var email = "admin1@bandcash.local"
    @Published var code = ""
    @Published var verifying = false
    private let configuration = URLSessionConfiguration.default
    private var cookies: HTTPCookieStorage { configuration.httpCookieStorage! }

    init() { openGroups() }

    func openGroups() {
        message = ""
        denied = false
        let registry = Registry()
        let plugin = Datastar()
        registry.installEditors(plugin)
        registry.installFiles { [weak self] in self?.writeHeaders ?? [:] }
        runtime = Runtime(
            origin: origin.appending(path: "groups"), registry: registry, plugin: plugin, configuration: configuration,
            headers: { [weak self] _, method in method == "GET" ? [:] : self?.writeHeaders ?? [:] }
        ) { [weak self] response, redirect in
            guard let self else { return }
            if response.statusCode == 401 || redirect?.path == "/login" {
                forget()
            } else if response.statusCode == 403 || redirect?.path == "/groups" {
                runtime?.close()
                runtime = nil
                denied = true
            }
        }
    }

    private var writeHeaders: [String: String] {
        guard let csrf = cookies.cookies(for: origin)?.first(where: { $0.name == "_csrf" }) else { return [:] }
        return ["Origin": origin.absoluteString, "X-CSRF-Token": csrf.value]
    }

    private func forget() {
        runtime?.close()
        runtime = nil
        message = ""
        denied = false
        for cookie in cookies.cookies(for: origin) ?? [] where cookie.name == "session" {
            cookies.deleteCookie(cookie)
        }
    }

    func resetForm() {
        message = ""
        code = ""
        verifying = false
    }

    enum Action { case sendCode, verify, signOut }

    func perform(_ action: Action) async {
        guard !busy else { return }
        busy = true
        defer { busy = false }
        message = ""
        runtime?.close()
        runtime = nil
        let client = URLSession(configuration: configuration, delegate: StopRedirects(), delegateQueue: nil)
        defer { client.finishTasksAndInvalidate() }
        do {
            if action == .sendCode {
                _ = try await client.data(from: origin.appending(path: "login"))
            }
            let path = action == .sendCode ? "login" : action == .verify ? "verify" : "session"
            var request = URLRequest(url: origin.appending(path: path))
            request.httpMethod = action == .signOut ? "DELETE" : "POST"
            request.allHTTPHeaderFields = writeHeaders
            if action != .signOut {
                let input = action == .sendCode ? ["email": ["value": email]] : ["code": ["value": code]]
                request.setValue("application/json", forHTTPHeaderField: "Content-Type")
                request.httpBody = try JSONSerialization.data(withJSONObject: [
                    "inputs": input, "purpose": "login", "email": email, "returnTo": "/groups"
                ])
            }
            let (_, response) = try await client.data(for: request)
            guard let http = response as? HTTPURLResponse, http.statusCode == 303,
                  let target = http.value(forHTTPHeaderField: "Location")
            else { throw URLError(.badServerResponse) }
            switch action {
            case .sendCode where target.hasPrefix("/verify?"): verifying = true
            case .verify where target == "/groups":
                resetForm()
                email = ""
                openGroups()
            case .signOut where target == "/login": forget()
            default: throw URLError(.badServerResponse)
            }
        } catch {
            switch action {
            case .sendCode: message = "Couldn’t request a code."
            case .verify: message = "Couldn’t verify the code."
            case .signOut:
                forget()
                message = "Signed out here. Server sign-out unconfirmed."
            }
        }
    }
}

@main struct Sessions: App {
    @StateObject private var account = Account()

    var body: some Scene {
        WindowGroup {
            Group {
                if let runtime = account.runtime {
                    VStack {
                        HStack {
                            Text("Bandcash").font(.title.bold())
                            Spacer()
                            Button("Sign out") { Task { await account.perform(.signOut) } }
                        }
                        .padding(.horizontal)
                        RemoteScreen(runtime)
                            .contentMargins(.horizontal, 16, for: .scrollContent)
                            .id(ObjectIdentifier(runtime))
                    }
                    .bandcashPage()
                } else {
                    signIn
                }
            }
            .tint(BandcashTheme.accent)
        }
    }

    private var signIn: some View {
        NavigationStack {
            VStack(spacing: 16) {
                if account.busy {
                    ProgressView()
                } else {
                    if !account.message.isEmpty { Text(account.message) }
                    if account.denied {
                        Text("Access denied.")
                        Button("Bands") { account.openGroups() }
                    } else if account.verifying {
                        Text(account.email)
                        SecureField("Email code", text: $account.code)
                            .textContentType(.oneTimeCode).keyboardType(.numberPad)
                        Button("Sign in") { Task { await account.perform(.verify) } }
                            .bandcashPrimaryButton().disabled(account.code.count != 6)
                        Button("Start over") { account.resetForm() }
                    } else {
                        TextField("Email", text: $account.email)
                            .textContentType(.emailAddress).keyboardType(.emailAddress)
                            .textInputAutocapitalization(.never).autocorrectionDisabled()
                        Button("Send code") { Task { await account.perform(.sendCode) } }
                            .bandcashPrimaryButton().disabled(account.email.isEmpty)
                    }
                }
            }
            .padding()
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .bandcashPage()
            .textFieldStyle(.roundedBorder)
            .navigationTitle("Bandcash")
            .toolbar {
                if account.denied {
                    Button("Sign out") { Task { await account.perform(.signOut) } }
                }
            }
        }
    }
}
