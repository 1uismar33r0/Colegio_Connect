// Only fixed, ordinary responses from the disposable rehearsal. Never save request secrets.
import assert from "node:assert/strict";
import { writeFileSync } from "node:fs";
import { join } from "node:path";

export async function capture(
  url,
  browser,
  student,
  office,
  company,
  moderator,
  loginResponse,
) {
  const dir = process.env.REHEARSAL_RECORDS;
  if (!dir) return;
  assert.match(url, /^http:\/\/127\.0\.0\.1:\d+$/);
  const guest = await browser.newPage();
  const entries = [];
  for (const [role, page, path, expected] of [
    ["anonymous", guest, "/", 200],
    ["anonymous", guest, "/login", 200],
    ["anonymous", guest, "/register", 200],
    ["anonymous", guest, "/api/auth/csrf", 204],
    ["anonymous", guest, "/api/auth/me", 401],
    ["anonymous", guest, "/api/listings/feed", 401],
    ["company", company, "/api/auth/login", 200],
    ["student", student, "/student", 200],
    ["student", student, "/api/auth/me", 200],
    ["student", student, "/api/listings/feed", 200],
    ["student", student, "/api/student/interests", 200],
    ["student", student, "/api/me/saved-listings", 200],
    ["office", office, "/api/institution/overview", 200],
    ["company", company, "/api/company/dashboard", 200],
    ["moderator", moderator, "/api/admin/review-queue", 200],
  ]) {
    const login = path === "/api/auth/login";
    const result = login
      ? loginResponse
      : await page.request.get(url + path, { maxRedirects: 0 });
    assert.equal(result.status(), expected, role + " " + path);
    const mimeType =
      result.headers()["content-type"]?.split(";")[0] || "text/plain";
    const text =
      mimeType === "text/html"
        ? await result.text()
        : expected === 200
          ? "{}"
          : "";
    const headers = result
      .headersArray()
      .filter(({ name }) =>
        /^(cache-control|content-type|content-security-policy|permissions-policy|referrer-policy|strict-transport-security|pragma|expires|server|vary|x-content-type-options|x-frame-options|x-xss-protection|set-cookie|cross-origin-.*)$/i.test(
          name,
        ),
      )
      .map(({ name, value }) => ({
        name,
        value:
          name.toLowerCase() === "set-cookie"
            ? value.replace(/=[^;]*/, "=MASKED")
            : value,
      }));
    if (mimeType === "text/html") {
      assert.match(
        result.headers()["content-security-policy"] ?? "",
        /default-src 'self'/,
      );
      assert.doesNotMatch(text, /@upr\.edu|@example\.test/i);
    }
    const cookies = headers
      .filter((h) => h.name.toLowerCase() === "set-cookie")
      .map((h) => h.value);
    if (path === "/") {
      assert.ok(
        cookies.some((value) =>
          /^XSRF-TOKEN=MASKED;.*SameSite=Lax/i.test(value),
        ),
      );
    }
    if (login) {
      const session = cookies.find((value) => value.startsWith("JSESSIONID="));
      for (const flag of ["Secure", "HttpOnly", "SameSite=Lax"]) {
        assert.ok(
          session?.split(/;\s*/).includes(flag),
          "Session flag " + flag,
        );
      }
    }
    const common = { httpVersion: "HTTP/1.1", cookies: [], headersSize: -1 };
    entries.push({
      startedDateTime: new Date().toISOString(),
      time: 1,
      _role: role,
      request: {
        ...common,
        method: login ? "POST" : "GET",
        url: "http://rehearsal.invalid" + path,
        headers: [{ name: "Host", value: "rehearsal.invalid" }],
        queryString: [],
        bodySize: 0,
      },
      response: {
        ...common,
        status: expected,
        statusText: result.statusText(),
        headers,
        content: { size: Buffer.byteLength(text), mimeType, text },
        redirectURL: "",
        bodySize: Buffer.byteLength(text),
      },
      cache: {},
      timings: { send: 0, wait: 1, receive: 0 },
    });
  }
  await guest.close();
  const har = JSON.stringify({
    log: {
      version: "1.2",
      creator: { name: "Synthetic rehearsal", version: "1" },
      entries,
    },
  });
  assert.doesNotMatch(har, /(JSESSIONID|XSRF-TOKEN)=(?!MASKED)/i);
  writeFileSync(join(dir, "fixture.har"), har, { flag: "wx" });
  console.log("PASS offline fixture", entries.length, "validated responses");
}
