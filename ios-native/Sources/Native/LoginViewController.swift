import UIKit
import WebKit

/// Bilibili's mobile passport page, embedded full screen. It opens on the
/// phone + SMS-code form and hands the resulting cookies back to the app.
final class LoginViewController: UIViewController, WKNavigationDelegate {
  var onLogin: (() -> Void)?
  var cancellable = true

  private let titleLabel = UILabel()
  private let closeButton = UIButton(type: .system)
  private let webView: WKWebView
  private let progress = UIActivityIndicatorView(style: .medium)
  private let progressLabel = UILabel()
  private var cookieTimer: Timer?
  private var revealWork: DispatchWorkItem?
  private var stopped = false
  private var loaded = false

  override init(nibName nibNameOrNil: String?, bundle nibBundleOrNil: Bundle?) {
    let configuration = WKWebViewConfiguration()
    configuration.websiteDataStore = .nonPersistent()
    configuration.preferences.javaScriptCanOpenWindowsAutomatically = false
    let hideChrome = WKUserScript(
      source: """
      var style = document.createElement('style');
      style.textContent = '.v-nav-bar-wrapper{display:none!important}' +
        '.v-nav-bar__placeholder{height:0!important}' +
        '.login-content{padding-top:8px!important}';
      document.head.appendChild(style);
      """,
      injectionTime: .atDocumentEnd,
      forMainFrameOnly: true
    )
    configuration.userContentController.addUserScript(hideChrome)
    webView = WKWebView(frame: .zero, configuration: configuration)
    super.init(nibName: nibNameOrNil, bundle: nibBundleOrNil)
  }

  required init?(coder: NSCoder) {
    fatalError("init(coder:) has not been implemented")
  }

  override var preferredStatusBarStyle: UIStatusBarStyle {
    return traitCollection.userInterfaceStyle == .dark ? .lightContent : .darkContent
  }

  override func viewDidLoad() {
    super.viewDidLoad()
    view.backgroundColor = NativeTheme.background
    isModalInPresentation = !cancellable

    titleLabel.text = "登录 B 站"
    titleLabel.font = NativeTheme.titleFont(17)
    titleLabel.textColor = NativeTheme.foreground
    titleLabel.textAlignment = .center
    view.addSubview(titleLabel)

    let config = UIImage.SymbolConfiguration(pointSize: 14, weight: .semibold)
    closeButton.setImage(UIImage(systemName: "xmark", withConfiguration: config),
                         for: .normal)
    closeButton.tintColor = NativeTheme.secondary
    closeButton.isHidden = !cancellable
    closeButton.addTarget(self, action: #selector(close), for: .touchUpInside)
    view.addSubview(closeButton)

    let line = UIView()
    line.backgroundColor = NativeTheme.hairline
    view.addSubview(line)

    webView.backgroundColor = NativeTheme.background
    webView.isOpaque = false
    webView.scrollView.backgroundColor = NativeTheme.background
    webView.scrollView.contentInsetAdjustmentBehavior = .never
    webView.navigationDelegate = self
    webView.allowsBackForwardNavigationGestures = false
    webView.customUserAgent =
      "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) " +
      "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 " +
      "Mobile/15E148 Safari/604.1"
    webView.alpha = 0
    view.addSubview(webView)

    progress.color = NativeTheme.secondary
    progressLabel.text = "正在打开登录页…"
    progressLabel.font = NativeTheme.bodyFont(12)
    progressLabel.textColor = NativeTheme.secondary
    view.addSubview(progress)
    view.addSubview(progressLabel)

    for item in [titleLabel, closeButton, line, webView, progress, progressLabel] {
      item.translatesAutoresizingMaskIntoConstraints = false
    }
    NSLayoutConstraint.activate([
      titleLabel.centerXAnchor.constraint(equalTo: view.centerXAnchor),
      titleLabel.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor),
      titleLabel.heightAnchor.constraint(equalToConstant: 56),

      closeButton.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -16),
      closeButton.centerYAnchor.constraint(equalTo: titleLabel.centerYAnchor),
      closeButton.widthAnchor.constraint(equalToConstant: 36),
      closeButton.heightAnchor.constraint(equalToConstant: 36),

      line.leadingAnchor.constraint(equalTo: view.leadingAnchor),
      line.trailingAnchor.constraint(equalTo: view.trailingAnchor),
      line.topAnchor.constraint(equalTo: titleLabel.bottomAnchor),
      line.heightAnchor.constraint(equalToConstant: 0.5),

      webView.leadingAnchor.constraint(equalTo: view.leadingAnchor),
      webView.trailingAnchor.constraint(equalTo: view.trailingAnchor),
      webView.topAnchor.constraint(equalTo: line.bottomAnchor),
      webView.bottomAnchor.constraint(equalTo: view.bottomAnchor),

      progress.centerXAnchor.constraint(equalTo: view.centerXAnchor),
      progress.centerYAnchor.constraint(equalTo: view.centerYAnchor, constant: -12),
      progressLabel.centerXAnchor.constraint(equalTo: view.centerXAnchor),
      progressLabel.topAnchor.constraint(equalTo: progress.bottomAnchor, constant: 10),
    ])
    progress.startAnimating()
    loadLogin()
  }

  override func viewDidAppear(_ animated: Bool) {
    super.viewDidAppear(animated)
    cookieTimer?.invalidate()
    cookieTimer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) {
      [weak self] _ in
      self?.captureCookies()
    }
  }

  override func viewDidDisappear(_ animated: Bool) {
    super.viewDidDisappear(animated)
    stop()
  }

  deinit {
    stop()
  }

  private func stop() {
    stopped = true
    cookieTimer?.invalidate()
    cookieTimer = nil
    revealWork?.cancel()
    revealWork = nil
  }

  private func loadLogin() {
    guard !loaded else { return }
    loaded = true
    guard let url = URL(string:
      "https://passport.bilibili.com/h5-app/passport/login?gourl=" +
      "https%3A%2F%2Fwww.bilibili.com%2F") else { return }
    // Seed buvid3/buvid4 before the passport page loads. Without them its
    // captcha preflight mints a token without a buvid and the first SMS
    // 获取验证码 attempt is rejected until Geetest is solved twice.
    var request = URLRequest(url: URL(string: "https://api.bilibili.com/x/frontend/finger/spi_v2")!)
    request.timeoutInterval = 6
    request.setValue(
      "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) " +
      "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1",
      forHTTPHeaderField: "User-Agent")
    request.setValue("https://passport.bilibili.com/", forHTTPHeaderField: "Referer")
    request.setValue("https://passport.bilibili.com", forHTTPHeaderField: "Origin")
    URLSession.shared.dataTask(with: request) { [weak self] data, _, _ in
      var values: [(String, String)] = []
      if let data = data,
         let raw = try? JSONSerialization.jsonObject(with: data),
         let object = raw as? [String: Any],
         let payload = object["data"] as? [String: Any] {
        let b3 = payload["b_3"] as? String ?? ""
        let b4 = payload["b_4"] as? String ?? ""
        if !b3.isEmpty { values.append(("buvid3", b3)) }
        if !b4.isEmpty { values.append(("buvid4", b4)) }
      }
      DispatchQueue.main.async {
        guard let self = self, !self.stopped else { return }
        self.installBuvidCookies(values) {
          guard !self.stopped else { return }
          self.webView.load(URLRequest(url: url))
        }
      }
    }.resume()
  }

  private func installBuvidCookies(_ values: [(String, String)],
                                   completion: @escaping () -> Void) {
    guard !values.isEmpty else {
      completion()
      return
    }
    let store = webView.configuration.websiteDataStore.httpCookieStore
    let group = DispatchGroup()
    for (name, value) in values {
      let properties: [HTTPCookiePropertyKey: Any] = [
        .name: name,
        .value: value,
        .domain: ".bilibili.com",
        .path: "/",
        .secure: "TRUE",
        .expires: Date().addingTimeInterval(365 * 24 * 3600),
      ]
      guard let cookie = HTTPCookie(properties: properties) else { continue }
      group.enter()
      store.setCookie(cookie) { group.leave() }
    }
    group.notify(queue: .main) {
      completion()
    }
  }

  @objc private func close() {
    stop()
    dismiss(animated: true)
  }

  func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
    guard !stopped else { return }
    captureCookies()
    // Let the captcha preflight finish before the page becomes tappable.
    revealWork?.cancel()
    let work = DispatchWorkItem { [weak self] in
      guard let self = self, !self.stopped else { return }
      self.progress.stopAnimating()
      self.progress.isHidden = true
      self.progressLabel.isHidden = true
      self.webView.alpha = 1
    }
    revealWork = work
    DispatchQueue.main.asyncAfter(deadline: .now() + 0.45, execute: work)
  }

  func webView(_ webView: WKWebView, didFail navigation: WKNavigation!,
               withError error: Error) {
    revealWork?.cancel()
    revealWork = nil
    progress.stopAnimating()
    progressLabel.isHidden = false
    progressLabel.text = "登录页加载失败，请重试"
  }

  func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!,
               withError error: Error) {
    revealWork?.cancel()
    revealWork = nil
    progress.stopAnimating()
    progressLabel.isHidden = false
    progressLabel.text = "登录页加载失败，请检查网络"
  }

  private func captureCookies() {
    guard !stopped else { return }
    webView.configuration.websiteDataStore.httpCookieStore.getAllCookies {
      [weak self] cookies in
      guard let self = self, !self.stopped else { return }
      let relevant = cookies.filter {
        $0.domain.contains("bilibili.com") && !$0.value.isEmpty
      }
      guard relevant.contains(where: { $0.name == "SESSDATA" }) else { return }
      let header = relevant.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
      BiliAPI.shared.importCookieHeader(header)
      DispatchQueue.main.async {
        guard !self.stopped else { return }
        self.stopped = true
        self.cookieTimer?.invalidate()
        self.onLogin?()
        self.dismiss(animated: true)
      }
    }
  }
}
