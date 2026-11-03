# IUST Student Portal — Phase 0 Map

Status: **in progress** (authenticated mapping pending human sign-in)
Target: `https://studentservice.iust.ac.in/`
Observation date: 2026-11-03
Evidence: direct HTTP observations with a desktop browser User-Agent, plus Chrome DevTools inspection.
No credentials, cookies, tokens, or personal data are recorded in this file.

Legend: **Observed** = seen directly in a response or browser. **Guessed** = hypothesis to verify.

---

## 1. Stack

| Item | Finding | Confidence |
|---|---|---|
| Application | ASP.NET **WebForms** pages served through MVC-style routes | Observed |
| Framework markers | `__VIEWSTATE`, `__VIEWSTATEGENERATOR`, `__EVENTVALIDATION`, `__doPostBack`, `WebForm_OnSubmit`, `Sys.WebForms.PageRequestManager`, `ScriptResource`/`WebResource` bundles | Observed |
| Routing style | Extensionless routes (`.aspx` 301-redirects to the extensionless form) | Observed |
| Login route | `GET /Account/login` (also `/Account/Login`; case-insensitive route) | Observed |
| Anti-forgery | `__RequestVerificationToken` hidden input + `__AntiXsrfToken` cookie; ASP.NET Core-style antiforgery is present alongside WebForms | Observed |
| Character encoding | `Content-Type: text/html; charset=utf-8` | Observed |
| Server header | Empty (`server:` present with no value) | Observed |
| `X-Powered-By` | Empty | Observed |
| `X-AspNet-Version` | Empty | Observed |
| HSTS | `Strict-Transport-Security: max-age=31536000; includeSubDomains; preload` | Observed |
| CSP | `upgrade-insecure-requests` only (very permissive otherwise) | Observed |
| Other headers | `X-Frame-Options: SAMEORIGIN`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `X-XSS-Protection: 1; mode=block`, `Permissions-Policy: geolocation=(self), microphone=(), camera=()` | Observed |
| TLS | Let's Encrypt RSA-2048 leaf, chain `leaf -> YR2 -> Root YR -> ISRG Root X1`, valid, complete. No certificate exception needed in the app. | Observed |
| HTTP | HTTP/2 | Observed |
| Redirects | `/` → 302 `/Account/login`; `/Services/Dashboard` → 302 `https://studentservice.iust.ac.in/Account/Login?ReturnUrl=%2FServices%2FDashboard`; `*.aspx` → 301 extensionless | Observed |

Notes:
- A desktop browser User-Agent is required. Requests with curl's default UA got `403 - Forbidden` from the IIS front end. This is a WAF/UA gate, not an app authorization decision.
- The portal mixes WebForms controls with MVC account plumbing. Treat every page as a WebForms page until proven otherwise.

## 2. Login flow

**Observed**

- `GET /Account/login` returns 200 with a WebForms `<form method="post" action="./login" id="ctl01">`.
- The form includes:
  - `__EVENTTARGET`, `__EVENTARGUMENT`
  - `__VIEWSTATE`
  - `__VIEWSTATEGENERATOR`
  - `__EVENTVALIDATION`
  - `ctl00$MainContent$RegistrationNumber` (text, maxlength 30)
  - `ctl00$MainContent$Password` (password, `autocomplete="off"`)
  - `ctl00$MainContent$Capcha` (text; note the portal's spelling, "Capcha")
  - `ctl00$MainContent$RememberMe` (checkbox; only posted when checked)
  - `ctl00$MainContent$ctl07` = `Log in` (submit)
  - `ctl00$MainContent$ctl08` = `Reset` (submit)
  - `__RequestVerificationToken` (hidden input inside the form)
  - `g-recaptcha-response` (hidden input, populated by Google reCAPTCHA v3)
- Invisible **Google reCAPTCHA v3** is loaded from `https://www.google.com/recaptcha/api.js?render=<site-key>` and executes on page load with action `submit`. The hidden response field is filled asynchronously by `grecaptcha.execute`.
- The form also contains an invisible `<span id="payload">` with a server-generated value that is **not** a form field and is not referenced by any inline script in the login page. Purpose unknown; possibly an anti-bot canary. **Guessed.**
- The page contains ASP.NET `RequiredFieldValidator`s for registration number, password, and captcha. Error text is in `data-val-errormessage`; the validation summary is `MainContent_ValidationSummary1`.
- The login page also links to `Register` and `Forgot`.

**Failure states** — not yet observed. Must be captured by a controlled human login attempt:
- wrong captcha
- wrong credentials
- locked/disabled account
- reCAPTCHA rejection (if enforced)
- portal unavailable

**Success signal** — not yet observed. Expected: redirect away from `/Account/login` (to `ReturnUrl` or `/Services/Dashboard`) plus an auth cookie. Must verify the exact cookie name; no `.ASPXAUTH` was set by the anonymous page.

## 3. Captcha mechanics

**Observed**

- Image element: `<img id="MainContent_Image1" src="../capcha.aspx" align="absmiddle" />` → resolves to `https://studentservice.iust.ac.in/capcha.aspx`.
- `GET /capcha.aspx` returns **301** to `/capcha?t=<epoch-seconds>`; following it returns **200** `Content-Type: Image/jpeg; charset=utf-8`.
- Image is **95 × 30 px**, baseline JPEG, roughly 2.5 KB, with noise/distortion typical of a classic ASP.NET captcha handler.
- The `t` query parameter is a cache-buster only; the server ignores its value.
- The image is served only with a valid session cookie and a desktop UA. Without a prior login-page GET (or without the session) it returns `403 - Forbidden`.
- Two consecutive GETs with the same cookie jar returned **different** image bytes.
- It is a plain image captcha, **not** reCAPTCHA/hCaptcha/Turnstile as the primary challenge. However, reCAPTCHA v3 is also present on the login page.

**Open questions**
- Is the captcha text stored in `Session` (expected) and bound to `ASP.NET_SessionId`? (Almost certainly, but not directly observable.)
- Is the captcha single-use? Does fetching a new image invalidate the previous text?
- What is the challenge TTL?
- Does the server validate `g-recaptcha-response`? If yes, native login needs a hybrid web sign-in; if no, the image captcha alone can be forwarded natively.
- Is `RememberMe` a persistent auth cookie or just a longer session?

## 4. Cookies

**Observed on anonymous GET /Account/login**

| Cookie | Flags | Notes |
|---|---|---|
| `ASP.NET_SessionId` | `path=/; secure; HttpOnly; SameSite=Lax` | Session cookie, no expiry. Set twice (duplicate `Set-Cookie`) |
| `__AntiXsrfToken` | `path=/; secure; HttpOnly; SameSite=Strict` | Session cookie |
| `__RequestVerificationToken` | `path=/; secure; HttpOnly; SameSite=Strict` | Session cookie; value also present as a hidden form field |

**Not yet observed**: auth cookie after login. Do not assume `.ASPXAUTH`; WebForms + MVC hybrids often use `ApplicationCookie` or a custom name. Capture it after sign-in.

## 5. Session lifetime

**Observed**
- Unauthenticated `/Services/Dashboard` → 302 to `/Account/Login?ReturnUrl=%2FServices%2FDashboard`.
- Unauthenticated `/` → 302 to `/Account/login` (no `ReturnUrl`).
- Logout endpoint not found at `/Account/Logout` (404). Must discover the real link after login.

**Open questions**
- Sliding vs absolute timeout.
- Expired-session shape (302 vs 200 login form vs AJAX `pageRedirect`).
- Cheapest authenticated keep-alive URL.
- Whether `RememberMe` extends server-side session lifetime.

## 6. Menu and pages

Not yet mapped. Requires an authenticated session.

## 7. WebForms specifics

- `ScriptManager` is initialized on the login page even though no UpdatePanel is visible: `Sys.WebForms.PageRequestManager._initialize('ctl00$ctl09', 'ctl01', [], [], [], 90, 'ctl00')`.
- `__doPostBack` and `WebForm_DoPostBackWithOptions` are present.
- Dependent dropdowns, UpdatePanel async postbacks, validators, uploads, and confirmation messages are **to be mapped per page**.

## 8. Downloads

Not yet mapped.

## 9. Payments

Not yet mapped.

## 10. Logout

Not yet mapped. `/Account/Logout` returns 404. Look for a navbar/form link after login.

---

## Page table (to fill after authentication)

| Page | URL | Method | Data source (HTML table / XHR / JSON) | Parser plan | Status |
|---|---|---|---|---|---|
| Login | `/Account/login` | GET + POST | HTML form + JPEG captcha | Native form + captcha image | Partially mapped |
| Dashboard | `/Services/Dashboard` | GET | TBD | TBD | Pending auth |
