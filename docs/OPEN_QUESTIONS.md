# Open Questions — IUST Portal

Track unknowns that do not block progress. Each item should be resolved by observation or recorded as a limitation.

## Login

- [ ] Does the server enforce the Google reCAPTCHA v3 token (`g-recaptcha-response`)?
  - If yes: native image-captcha login is not viable on its own; `WebSignInBridge` becomes the primary login path.
  - If no: native image-captcha login can work.
- [ ] What is the exact auth cookie name and lifetime?
- [ ] Is the image captcha bound to `ASP.NET_SessionId`, single-use, and what is its TTL?
- [ ] What are the exact login failure messages and their HTML containers (wrong captcha / wrong credentials / locked)?
- [ ] Does `RememberMe` create a persistent cookie or only extend the server session?
- [ ] What is the `#payload` span for? Is it checked server-side, and is it required in the POST?

## Session

- [ ] Sliding or absolute timeout?
- [ ] Exact expired-session response shape (302, 200 login form, AJAX `pageRedirect`)?
- [ ] Cheapest authenticated keep-alive endpoint?
- [ ] Real logout endpoint and what it clears.

## Navigation / Modules

- [ ] Full service list and the real URL/method for each module.
- [ ] Which pages use UpdatePanels/AutoPostBack, and which expose JSON/PageMethods.
- [ ] Download URL patterns and whether they need the session.
- [ ] Payment gateway and return path.
