# IUST Student Portal — Endpoint and Selector Map

Status: **discovery complete for the implemented modules; a few live flows remain
unverified**.
Target: `https://studentservice.iust.ac.in/`
Observation date: 2026-11-03, re-checked page by page on 2026-11-23
Evidence: direct HTTP observations with a desktop browser user agent, authenticated
read-only probes, browser DevTools inspection, and sanitized fixtures.
No credentials, cookies, tokens, captcha images, or personal data are recorded here.

Legend: **Observed** = seen directly in a response or browser. **Validated** = exercised by
PortalKit against the live portal. **Unverified** = implemented from observed markup but not
proven live.

---

## 1. Stack and routing

| Item | Finding | Confidence |
|---|---|---|
| Application | ASP.NET **WebForms** behind MVC-style routes | Observed |
| Framework markers | `__VIEWSTATE`, `__VIEWSTATEGENERATOR`, `__EVENTVALIDATION`, `__doPostBack`, `Sys.WebForms.PageRequestManager` | Observed |
| Routing | Extensionless routes; `.aspx` requests 301-redirect to the extensionless form | Observed |
| Login route | `GET /Account/Login` (case-insensitive; `/Account/login` also works) | Observed |
| Root | `/` → 302 `/Account/Login` | Observed |
| Auth redirect | `/Services/Dashboard` → 302 `/Account/Login?ReturnUrl=%2FServices%2FDashboard` | Observed |
| Anti-forgery | `__RequestVerificationToken` hidden input plus anti-XSRF cookie(s) | Observed |
| HSTS / TLS | HSTS enabled; valid Let’s Encrypt chain; no certificate exception needed | Observed |
| Encoding | UTF-8 HTML | Observed |
| CSP | `upgrade-insecure-requests` only; not otherwise restrictive | Observed |
| HTTP | HTTP/2 | Observed |

### User-agent gate

The IIS front end rejects unknown user agents before the application sees the request.
Requests with curl’s default UA received `403 - Forbidden`. Portico uses one desktop Chrome
identifier for both native HTTP and the fallback WKWebView:

```text
Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36
(KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36
```

The fallback web view also requests desktop content mode. A default WKWebView UA produced
the same `403 - Forbidden` page during validation.

---

## 2. Login

### Request

`GET /Account/Login` returns a WebForms form with `action="./login"` and `id="ctl01"`.

Observed fields:

| Field | Notes |
|---|---|
| `__EVENTTARGET`, `__EVENTARGUMENT` | Standard WebForms |
| `__VIEWSTATE`, `__VIEWSTATEGENERATOR`, `__EVENTVALIDATION` | Standard WebForms |
| `ctl00$MainContent$RegistrationNumber` | text, maxlength 30 |
| `ctl00$MainContent$Password` | password, `autocomplete="off"` |
| `ctl00$MainContent$Capcha` | text; portal spelling is “Capcha” |
| `ctl00$MainContent$RememberMe` | checkbox; only sent when checked |
| `ctl00$MainContent$ctl07` | “Log in” submit |
| `ctl00$MainContent$ctl08` | “Reset” submit |
| `__RequestVerificationToken` | hidden antiforgery input |
| `g-recaptcha-response` | hidden field filled by Google reCAPTCHA v3 |
| `#payload` | server-generated invisible span, not a form field; purpose unknown |

The page loads invisible Google reCAPTCHA v3 using a site key and executes it on page load
with action `submit`. The form also has a normal image captcha.

### Result handling

- Successful sign-in should redirect away from `/Account/Login` and set auth cookies.
- A response that still contains the login form is classified as a failed sign-in. Portico
  inspects validation messages for locked/disabled, captcha, explicit reCAPTCHA/robot text,
  and generic credential errors. A form with no explicit message is reported as browser
  verification when the reCAPTCHA field is present, rather than blaming the image code.
- A 5xx while still on login is surfaced as portal busy.
- A 401/403 after a login POST is treated as invalid credentials.
- The native POST sends browser-like `Origin`/`Referer` headers, and the image request uses
  the login page as referrer.
- **Native password login is unverified** because it is unknown whether the server enforces
  `g-recaptcha-response`.

### SPA/anti-bot note

The invisible reCAPTCHA v3 is the main compatibility risk for a native login. Portico does
not attempt to solve, spoof, or bypass it. The official web fallback is the guaranteed
sign-in path.

---

## 3. Captcha

### Endpoint

- Login image: `<img id="MainContent_Image1" src="../capcha.aspx">`
- Resolved URL: `https://studentservice.iust.ac.in/capcha.aspx`
- `GET /capcha.aspx` returns **301** to `/capcha?t=<epoch-seconds>`
- Following the redirect returns **200** `Content-Type: image/jpeg; charset=utf-8`
- Image size observed: **95 × 30 px**, baseline JPEG, about 2.5 KB
- The `t` query value is a cache-buster; the server ignores the value.
- The image requires the login-page session cookie and a desktop UA; without a prior page
  GET it can return 403.

Two consecutive fetches with the same cookie jar returned different image bytes. The code
is treated as single-use by Portico: a failed attempt always fetches a new page and image.

### Module captchas

Awards, Results, and Courses for Exam use their own WebForms captcha pages. The page has an
image, a captcha text input (`...Capcha`), a submit control, and the usual viewstate.
Portico forwards the image untouched and posts the human-entered code with the captured
page state. No image processing is performed.

Captcha text is entered through a custom ASCII keypad field. The device keyboard language,
autocorrection, hardware shortcuts, and repeated-input behavior cannot alter the code;
paste and physical keyboard input still work. The field never stores the code.

### Open questions

- Captcha TTL and whether fetching a new image invalidates the previous text.
- Whether `g-recaptcha-response` is enforced for login.
- Whether `RememberMe` changes cookie persistence or only server session lifetime.

---

## 4. Cookies and session

### Anonymous cookies observed

| Cookie | Flags / notes |
|---|---|
| `ASP.NET_SessionId` | `path=/; secure; HttpOnly; SameSite=Lax`; session, no expiry; occasionally set twice |
| `__AntiXsrfToken` | `path=/; secure; HttpOnly; SameSite=Strict`; session |
| `__RequestVerificationToken` | `path=/; secure; HttpOnly; SameSite=Strict`; session; value also in hidden form |

### Authenticated cookies observed

After a human sign-in, Portico observed `.ASPXAUTH` and `.AspNet.ApplicationCookie` plus
infrastructure cookies. Values are intentionally not recorded. The two auth cookies may
reflect the hybrid WebForms/MVC plumbing; Portico relies on `CookieJar.hasAuthCookie` and
actual endpoint access, not a single hard-coded cookie name.

### Restore and expiry

- Restore probe: `GET /Services/AccountDetails`.
- An anonymous request redirects to `/Account/Login?ReturnUrl=...`.
- `ResponseClassifier` also detects HTTP-200 login pages, AJAX `pageRedirect` responses,
  and 401/403 login bodies as expired sessions.
- On expiry, Portico clears in-memory session data, shows one calm “Session ended” message,
  and returns to sign-in. It never retries a write.

### Logout

`/Account/Logout` was not a valid route (404). The authenticated Dashboard contains a
“Log off” anchor using `__doPostBack(...)`. Portico extracts that event target, posts it with
the page state, and always wipes the local Keychain session even if the portal is gone.

---

## 5. Authenticated page map

| Page | Route | Native state | Parser / behavior |
|---|---|---|---|
| Dashboard | `/Services/Dashboard` | Partial | Service menu, logout postback; Home uses AccountDetails + catalog |
| Account / profile | `/Services/AccountDetails` | **Validated** | Profile fields + balance; restore probe |
| Navigation menu | every authenticated page | **Validated** | Menu groups, captions, and real service links |
| Registration details | `/Services/RegistrationDetails` | **Validated** | Session select, course table, labels |
| Monthly attendance | `/Services/Atnd_ViewMonthlyAttendance` | **Validated** | Session/course/month controls, per-course summary postbacks |
| Daily attendance | `/Services/Atnd_ViewDailyAttendance?Session=…&CrsId=…&Section=…&ForTheMonth=…` | **Validated** | Per-date grid reached from the monthly response |
| Results | `/Services/Results` | **Validated challenge + parser** | Captcha page, semester accordion, SGPA + courses |
| Awards | `/Services/Awards` | **Unverified live** | Semester select, captcha page; one live challenge got HTTP 301 |
| Courses for Exam | `/Services/CoursesForExam` | **Unverified live** | Session select, captcha page, generic tables |
| Pending dues | `/Services/AccountDetails` | **Validated** | Balance field; fee screen |
| Fee receipts | `/Services/PaymentReceipt` | **Validated** | Receipt table + print postbacks |
| Security deposit | `/Services/StudentBankAccountDetails` | Native page | Generic native page |
| Semester registration | `/Services/RegistrationForm` | Native form | Generic native form, confirmed submission |
| Re-registration | `/Services/ReRegistration` | Native form | Generic native form, confirmed submission |
| Lecture plan | `/Services/ls-view-lecture-plan` | Native page | Generic native page |
| Acknowledge lectures | `/Services/ls-acknowledge-lecture-plan` | Native form | Generic native form, confirmed submission |
| Re-evaluation | `/Services/ReEvaluationNew` | Native form | Generic native form, confirmed submission |
| Transport / hostel / library / vehicle forms | `/Services/...` | Native form | Generic native form, confirmed submission |
| Cancel Bus, Cancel Hostel | `/Services/...CancelForm` | **Official page only** | Destructive; extra warning, never submitted |
| Feedback | `/Services/StudentFeedbackForm` | Native form | Generic native form, confirmed submission |
| Grievances | `/Services/GrievanceCompose`, `/Services/GrievanceRedressal` | Native form / native page | Compose is a form; inbox is read-only |
| NSS / research / aid / ABC / corrections / PAN / examination | `/Services/...` | Native page or form | Generic native page |
| Change password | `/Account/ManagePassword` | Native form | Sensitive form; explicit confirmation first |

The full native catalog lives in
`PortalKit/Sources/PortalKit/Models/ServiceItem.swift` (`ServiceCatalog`), grouped into
Registration, Examination, Facilities, Payment, Feedback, Grievances, Student, and Account.

---

## 6. Module details

### 6.1 Account / profile

`GET /Services/AccountDetails` contains profile values in input elements:

| Data | Selector |
|---|---|
| Name | `#cphMain_txtName` |
| Registration number | `#cphMain_txtRegistrationNo` |
| Parentage | `#cphMain_txtParentage` |
| Programme | `#cphMain_txtPrgCode` |
| Semester | `#cphMain_txtSemester` |
| Balance | `#cphMain_txtBalance` |

Roll number, batch, and parentage are also read from the RegistrationDetails page when
available. The profile screen uses these values. Native contact links are generated from
the parsed fields.

### 6.2 Registration details

`GET /Services/RegistrationDetails` exposes:

- `select#cphMain_dlSession` — session selector.
- `#cphMain_lbRegistrationNo`, `#cphMain_lbName`, `#cphMain_lblParentage`,
  `#cphMain_lblProgramme`, `#cphMain_lblCrsBatch`, `#cphMain_lblRollNo`.
- `#cphMain_grdCoursesList` — registered course table.

Portico posts back the selected session (`PostBack` with the session select as
`__EVENTTARGET`) and parses the refreshed course table. The parser tolerates column-name
variations.

### 6.3 Monthly attendance

`GET /Services/Atnd_ViewMonthlyAttendance` exposes:

- `select#cphMain_dlSession` — session/term.
- `select#cphMain_dlCourses` — course.
- `table#cphMain_dlMonth` with checkbox fields — month filters.
- `#cphMain_txtShortagePercentage` — required percentage (usually 75).
- `#cphMain_hfSession`, `#cphMain_hfSection` — hidden session/section hints.
- A submit control whose id contains `btnGetDetails`.

Portico:
1. Reads sessions, selected session, courses, and required percentage.
2. Switches sessions if asked.
3. For each course, sends a WebForms postback selecting the course, checking all month
   boxes, and submitting “Get Details”.
4. Parses `#cphMain_grdStudentList` headers and values:
   - `TOTALCLASSESHELD`, `TOTALCLASSESATTENDED`, `PERCENTAGE`, `STATUS`,
   - monthly columns (`JAN`…`DEC`).

Course pages with no summary table are retained as a zero-class row (“No classes
recorded”) so the course does not disappear. The UI also computes a “can miss / must
attend” projection from the required percentage; this is a local calculation, not a portal
prediction.

### 6.4 Daily attendance

The monthly page is the way in. Each month filter is its own WebForms field
(`ctl00$cphMain$dlMonth$ctlNN$chkMonth`) with a `<label for>` caption such as “November”.
When exactly one month is selected, the portal's response links to the daily grid for that
course and month:

```
/Services/Atnd_ViewDailyAttendance?Session=…&CrsId=…&Section=…&ForTheMonth=…
```

The four parameters are encrypted by the portal, so the link must be taken from the
portal's own response; it cannot be constructed locally.

The daily page answers with `table#cphMain_grdList`:

| Column | Meaning |
|---|---|
| `SNo` | Row number |
| `RollNo` | The student's roll number |
| one column per date | The value the portal recorded for that date (for example `9`, `10`) |
| `Total` | The month's total |

The page also carries `cphMain_hfSession`, `cphMain_hfCrsId`, `cphMain_hfSection`, and
`cphMain_hfForTheMonth`, plus a `Back` submit control.

Portico repeats the monthly request with exactly one month checked, follows the daily
link from that response, and parses the grid into a date list with the portal's own
total. The older “Daily Attendance” menu link that returned `/ErrorPage?type=error`
(“Server Busy”) is a different route and is not used.

### 6.5 Navigation menu

Every authenticated page carries the portal's navigation menu. Portico reads it and
matches it against the service catalog, so the app uses the portal's real links,
including their query strings (`RegistrationForm?NotId=39&Session=AUTUMN-2021`).

Observed menu structure:

| Group | Captions |
|---|---|
| Registration | Semester Registration, Re-Registration, Registered Courses, Attendance, Lecture Plan (View Lecture Plan, Acknowledge Lectures, E-Content) |
| Examination | Awards, Results, Re-Evaluation Form |
| Facilities | Transport (Apply New, Consent Form, Route Change, Download Fee Receipt, Cancel Bus), Hostel (Apply New, Consent Form, Download Fee Receipt, Cancel Hostel), Library Membership (Library Membership Form, Reprint Membership Form) |
| Payment | Pending Dues, Receipts, Security Deposit |
| Feedback | FeedBack, Grievances (Compose Grievance, Grievance Redressal) |
| Account | Change Password, Log off (not a service) |

The last menu is labelled with the student's registration number. Portico replaces that
label with “Account” so a personal identifier is never shown as a group name.

### 6.6 Generic native pages

Any portal page can be rendered natively:

- `PortalPageParser` reads the heading, portal messages, labelled values, grids, and the
  page's own controls (`select`, checkbox, radio, text, textarea, password, file).
- Labels come from `<label for>`, from the cell or column before the control, or from the
  control's own id (`ctl00$cphMain$txtName` → “Name”).
- `LivePortalClient.submitPortalPage` posts the page back with the same hidden state a
  browser would send, so a read-only filter and a confirmed form submission both work.
- A page with a file input is not submitted by the app; it points at the official page.


### 6.7 Results

`GET /Services/Results` returns a captcha form. After a human code is submitted, the result
page contains semester accordion tables:

- Summary rows include programme, batch, session, notification number, declaration date,
  SGPA, percentage, and semester number.
- Course rows are `tr.accordion-toggle`; course detail tables are under
  `div.accordian-body table`.
- Live course rows have seven cells: S.No, Course Id, Course Code, Course Name, Credits,
  Grade, Marks. Some older pages omit the Course Id cell and use six cells.
- Course fields: id/code, title, credits, grade, marks, and grade components. Portico maps
  columns by header name and shifts for the legacy six-cell shape, so credits are never
  read from the course-name column.
- A live authenticated page parsed as 4 semesters, 35 courses, and 81 total credits; the
  calculated CGPA uses those real credits and grade points.

The portal publishes **SGPA only**. Portico calculates a credit-weighted CGPA from course
credits and the standard 10-point letter scale, and labels it “Calculated CGPA” in the UI.
The official portal remains authoritative.

### 6.8 Awards

`GET /Services/Awards` exposes:

- `select#cphMain_ddlsemester` — semester.
- `#cphMain_txtName`, `#cphMain_txtParentage`, `#cphMain_txtPrgCode` — prefilled profile.
- A submit button whose id contains `btnget`.
- A postback that leads to a captcha form (captcha input id contains `Capcha`).

Portico selects the semester, posts the prefilled values and submit control, then forwards
the resulting captcha image. The response tables are parsed generically.

**Live status:** one challenge request returned an HTTP 301 during probing. The native flow
is implemented from the observed captcha-form markup, but should be re-tested with a fresh
authenticated session. The official page is available as fallback.

### 6.9 Courses for Exam

`GET /Services/CoursesForExam` exposes `select#cphMain_ddlSession`. Portico posts the chosen
session, then forwards the captcha form for the resulting page. The response is parsed as
generic portal tables. **Live status is unverified**, same caveat as Awards.

### 6.10 Fees and receipts

Balance:

- `#cphMain_txtBalance` on `/Services/AccountDetails`.

Receipts:

- `/Services/PaymentReceipt` contains `#cphMain_grdPayment`.
- Columns include receipt number, type of fee, amount, dated, status, and a per-row
  “Print” submit input whose name contains `print`.
- Portico posts that input with the page state and parses the printed receipt’s label/value
  table (receipt number, registration, name, parentage, batch, programme, contact, dated,
  deposited amount/date, transaction number, bank reference, payment mode/status, account
  number).

Only read-only receipt rendering is implemented. Portico does not initiate payments or
submit fee forms.

---

## 6.11 Request limiting (important)

The portal blocks a client that reads too quickly. Every route then answers:

```
302 → /Blocked.aspx?until=2026-11-23T14:36:37.3105124Z
```

The block is not per page: while it stands, the whole portal (including a normal
browser on the same connection) is unavailable until the printed moment. It was
observed after roughly fifty reads inside a minute.

Portico therefore:

- paces portal requests at least 1.2 s apart, and never more than 24 in a rolling
  minute, whatever the app is asked to do;
- recognises `/Blocked.aspx`, reads the `until` timestamp, and stops asking until
  it passes, instead of retrying into a longer block;
- reports it calmly ("The portal is limiting requests right now… Nothing was
  submitted.");
- keeps the courses it already read when a monthly sweep is cut short;
- caches a month's daily grid, so re-opening a month costs no requests.

## 6.12 What a portal page carries besides data

Reading every service page showed that most of a page's markup is machinery, not
student data. The parser must drop:

| Markup | Example | Why it is dropped |
|---|---|---|
| Hidden WebForms state | `__VIEWSTATE`, `__EVENTVALIDATION`, `__EVENTTARGET`, `__LASTFOCUS` | State for the postback, never a field to show or edit |
| Hidden page fields | `ctl00$cphMain$hfSession`, `hfId`, `hfAttributeName` | Same |
| Antiforgery token | `__RequestVerificationToken` | A token, not student data |
| Opaque server span | `<span id="payload">` | Not a form field; purpose unknown |
| Validators | `span[data-val]`, `RequiredFieldValidator`, `ValidationSummary` | Markers and error text, shown only when visible |
| Update panels | `div#cphMain_upPnlDetails`, `UpdateProgress` | Layout containers |
| Captions | `<label for=…>`, ids ending in `Label` | Captions for controls already rendered |
| Shared chrome | everything outside `div.body-content` | Navigation and footer |

What must be kept, and was previously missed:

- **Prose**: instructions written as `p` / `li` (Student Aid Fund, fee notes).
- **Links**: content-area anchors, including PDF downloads and the tile menu on
  `/Services/Examination`.
- **Grid columns and rows**: a control inside a grid is labelled by its column
  *and* its row, so four "New Particular" boxes stay distinguishable.
- **Row buttons**: one Print per receipt is labelled with its receipt number.
- **Checkbox-unlocked fields**: the portal's `enableTextBox(chk, txt)` wiring
  locks a row's input until its checkbox is ticked; the native form mirrors it.
- **Form captchas**: `/Services/GrievanceCompose` asks for an image code
  (`ctl00$cphMain$txtcaptcha`, image `capcha.aspx`). Both `/capcha.aspx` and
  `/Services/capcha.aspx` serve the image.

## 6.13 Services that are not enabled for every student

`/Services/RS_ResearchDefault` (and `.aspx`) redirects to `/Services/Dashboard`
for a taught-course student. Portico treats a redirect to a different service as
"not available for your account" rather than showing the home page under the
service's own name.

## 7. WebForms mechanics

Observed patterns used by the implementation:

- Every state-changing page is a `<form>` with `__VIEWSTATE` and usually
  `__EVENTVALIDATION`.
- `__doPostBack(target, argument)` sets `__EVENTTARGET`/`__EVENTARGUMENT`; selects and
  buttons may post their own names/values.
- Some pages use UpdatePanel partial responses with pipe-delimited `AjaxDelta` payloads.
- Validation is ASP.NET client/server validation; Portico avoids bypassing it and instead
  posts the captured page state.
- Some pages contain duplicate or layout tables; parsers use direct rows/headers and keep
  the richest result set.

`PageState.extract` and `PostBack.body` are shared by login, registration, attendance,
fees, and captcha flows.

---

## 8. Fallback and write-form policy

Portico renders every service natively. A form is filled in the app and posted with the
portal's own hidden state, but only after an explicit confirmation that lists the values
that will be sent. The fallback browser is used for:

1. The portal sign-in page, when a native sign-in is not possible.
2. The destructive services, Cancel Bus and Cancel Hostel, which open the official page
   with an extra warning and are never submitted by Portico.

The fallback:

1. Uses the official portal page and the native session cookies.
2. Imports cookies only; it never injects JavaScript or triggers a form submission.

**Cancel Bus** deserves special handling: the official page has no portal-side confirmation
dialog, so the next action there is immediately real. Portico never clicks or submits it and
the UI carries a specific warning.

A form that needs a file upload is not submitted by the app; it points at the official page
instead, because the app does not upload files.

---

## 9. Downloads and payments

- Downloads are opened/read only through the official page or explicit external links.
- The fee payment gateway and return path were not mapped and are out of scope for the
  read-only client.
- The app does not upload files. A form with a file input is completed on the official
  page.

---

## 10. Remaining unknowns

See [`OPEN_QUESTIONS.md`](OPEN_QUESTIONS.md) for the maintained list. The high-impact ones:

- reCAPTCHA v3 enforcement on login;
- captcha TTL/single-use semantics (Portico assumes single-use);
- RememberMe persistence semantics;
- true auth-cookie lifetime and sliding vs absolute session timeout;
- Awards/Courses live captcha flow after a fresh session;
- a meaningful replacement if the portal retires the image captcha.
