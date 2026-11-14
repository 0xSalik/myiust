# Open Questions — IUST Portal

Track unknowns that do not block the current read-only client. Resolve by observation, not
guesswork. Never record credentials, cookies, captcha text, or personal data here.

Last updated: 2026-11-03

## Resolved or observed

- [x] Which front-end stack is used?
  - ASP.NET WebForms behind MVC-style routes.
- [x] Is a desktop user agent required?
  - Yes. The IIS front end returns `403 - Forbidden` for unknown/mobile agents. Portico uses
    a desktop Chrome UA for native requests and the web fallback.
- [x] Where is the login captcha?
  - `/capcha.aspx` → 301 → `/capcha?t=<epoch>` → JPEG (95 × 30 observed).
- [x] What are the login form field names?
  - `ctl00$MainContent$RegistrationNumber`, `...$Password`, `...$Capcha`,
    `...$RememberMe`, plus viewstate/validation/antiforgery fields.
- [x] What auth cookies are involved?
  - `.ASPXAUTH` and `.AspNet.ApplicationCookie` were observed after a human sign-in, along
    with infrastructure cookies. Values are never recorded.
- [x] How can a session be restored?
  - `GET /Services/AccountDetails` is the cheapest verified authenticated probe.
- [x] What does an anonymous protected request do?
  - 302 to `/Account/Login?ReturnUrl=...`.
- [x] How is logout performed?
  - The authenticated Dashboard has a “Log off” anchor with a `__doPostBack` event target.
    `/Account/Logout` is not a valid route. Portico always wipes locally even if this fails.
- [x] Is daily attendance available?
  - Yes, through the monthly page. When exactly one month filter is selected, the portal's
    response links to `/Services/Atnd_ViewDailyAttendance?Session=…&CrsId=…&Section=…&ForTheMonth=…`,
    whose grid (`table#cphMain_grdList`) lists one value per date and a monthly total.
    The separate “Daily Attendance” menu link still returns `/ErrorPage?type=error`
    (“Server Busy”) and is not used.
- [x] Can the web fallback load the portal?
  - Yes, with the desktop UA and desktop content mode. Default WKWebView UA produced a 403
    page. The official login page and captcha render in the fallback.
- [x] What does the portal publish for results?
  - Semester SGPA and course grades. It does not publish a CGPA. Portico calculates a
    credit-weighted CGPA and labels it as calculated.
- [x] How are live Results course rows shaped?
  - Seven cells: S.No, Course Id, Course Code, Course Name, Credits, Grade, Marks. The
    parser maps by header name and keeps a six-cell legacy fallback, so credit-bearing
    totals and the calculated CGPA do not silently become zero.
- [x] Is invisible Google reCAPTCHA present on the login page?
  - Yes. The page includes `g-recaptcha-response` and a reCAPTCHA v3 script. Portico
    detects it and reports browser verification separately from a wrong image code. The
    server’s exact enforcement is still tracked below.
- [x] How are attendance courses with no classes represented?
  - The summary table may be absent. Portico retains a zero-class row with “No classes
    recorded” rather than dropping the course.

## Login and session

- [ ] Does the server enforce Google reCAPTCHA v3 (`g-recaptcha-response`) in addition to
  the image captcha?
  - This is the main reason native password login is unverified. The web fallback remains
    the guaranteed path.
- [ ] What is the exact captcha TTL, and does requesting a new image invalidate the previous
  code?
  - Portico conservatively treats every code as single-use.
- [ ] Is the image captcha bound to `ASP.NET_SessionId` only, or also to auth state?
- [ ] What are the exact login failure messages and their HTML containers for:
  - wrong captcha,
  - wrong credentials,
  - locked/disabled account,
  - reCAPTCHA rejection,
  - portal unavailable?
- [ ] What does `RememberMe` actually change: auth-cookie persistence, server session
  lifetime, or both?
- [ ] What is the exact auth-cookie lifetime and is the session sliding or absolute?
- [ ] What is the `#payload` span on the login page? Is it checked server-side?
- [ ] Does the portal rotate/revoke auth cookies on logout, or only clear browser cookies?
- [ ] Is there a cheaper keep-alive endpoint than AccountDetails?
- [ ] What is the exact expired-session shape in every context (full page, AJAX, download)?
  - Portico currently classifies redirects, login-like 200 responses, AJAX `pageRedirect`,
    and 401/403 login bodies.

## Navigation and modules

- [ ] Full canonical service list and the real method/route for each item. The current
  ServiceCatalog is built from observed dashboard links.
- [ ] Which pages use UpdatePanels/AutoPostBack versus full postbacks, and which expose
  JSON/PageMethods?
- [ ] Download URL patterns and whether they require session cookies.
- [ ] Payment gateway and return path (out of scope until a read-only need appears).
- [x] Monthly attendance selectors and flow.
  - Session, course, month boxes, required percentage, and per-course summary table.
- [x] Registration details selectors and session postback.
- [x] Results captcha, semester summary, and course accordion parsing.
- [ ] Awards: why did one live challenge request return HTTP 301? Is the challenge page
  reachable after a fresh session, or is a redirect/extra cookie required?
- [ ] Courses for Exam: same live captcha verification.
- [x] Is there a stable read-only daily attendance endpoint, independent of the broken
  “Daily Attendance” link?
  - The per-course daily grid answers that need. It is reached from the monthly response,
    so it needs a monthly postback with one month filter checked before it can be read.

## Write forms and safety

- [ ] Exact confirmation behavior on the portal for each destructive service, especially
  Cancel Bus. Portico assumes none for Cancel Bus and always adds its own warning.
- [ ] Whether any write form auto-submits on page load. Portico never relies on this; the
  web view is opened only after confirmation and the app itself never submits.
- [ ] Which routes initiate payment or irreversible account changes? These remain web-only
  and are never automated.

## Product decisions that would need revisiting

- [ ] If native login is impossible due to reCAPTCHA enforcement, should the web fallback
  become the only sign-in path rather than a secondary button?
- [ ] If the portal changes its HTML, should parsers degrade to the official page or show
  stale cache with a clear timestamp?
- [ ] If a stable public API appears, replace the HTML scraping layer and reduce the
  fallback surface.
- [ ] If push notifications are added, which read-only endpoints are safe to poll and how
  often?
