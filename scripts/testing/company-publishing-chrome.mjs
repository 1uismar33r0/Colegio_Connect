// Requires the local publishing demo and an ACL-protected directory of synthetic two-line logins.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { createRequire } from "node:module";
import { randomUUID } from "node:crypto";
const { chromium } = createRequire(import.meta.url)(
  process.env.PLAYWRIGHT_CORE || "playwright-core",
);
const base = "http://127.0.0.1:15120";
const browser = await chromium.launch({
  executablePath: process.env.CHROME_PATH,
});
const button = (page, name) => page.getByRole("button", { name, exact: true });
async function login(role) {
  const [email, password] = readFileSync(
    join(process.env.PUBLISHING_ACCOUNTS, role + ".txt"),
    "utf8",
  )
    .trim()
    .split(/\r?\n/);
  return signIn(email, password);
}
async function signIn(email, password) {
  const page = await browser.newPage();
  await page.goto(base + "/login");
  await page.locator("[name=email]").fill(email);
  await page.locator("[name=password]").fill(password);
  await button(page, "Sign in").click();
  await page.waitForURL("**/dashboard");
  return page;
}
try {
  const [student, moderator, other] = await Promise.all(
    ["student", "moderator", "other-company"].map(login),
  );
  const registration = await browser.newPage();
  const token = randomUUID().slice(0, 8);
  const org = "Coastal Labs " + token;
  const email = "research-" + token + "@example.test";
  const password = randomUUID();
  await registration.goto(base + "/register");
  await registration.getByLabel("Account type").selectOption("company");
  await registration.getByLabel(/^Organization name/).fill(org);
  await registration
    .getByLabel(/^Organization description/)
    .fill("Synthetic coastal research lab.");
  await registration.getByLabel(/^Business email/).fill(email);
  await registration.locator("[name=password]").fill(password);
  await registration.locator("[name=confirmPassword]").fill(password);
  await button(registration, "Create account").click();
  await registration.waitForURL("**/verify");
  let code;
  for (let i = 0; i < 30 && !code; i++) {
    const box = "http://127.0.0.1:18225/api/v1";
    const messages = await (await fetch(box + "/messages")).json();
    const mail = messages.messages.find(
      (m) =>
        m.To.some((r) => r.Address === email) &&
        m.Subject.includes("Verification Code"),
    );
    if (mail)
      code = (
        await (await fetch(box + "/message/" + mail.ID)).json()
      ).Text.match(/\b\d{6}\b/)[0];
    else await new Promise((r) => setTimeout(r, 250));
  }
  assert.ok(code);
  await registration.locator("[name=code]").fill(code);
  await button(registration, "Verify email").click();
  await registration.waitForURL("**/login");
  await registration.close();
  const publisher = await signIn(email, password);
  await moderator.goto(base + "/moderation");
  await button(moderator, "Review " + org).click();
  await moderator
    .getByLabel(/Decision reason/)
    .fill("Synthetic engineering company verified.");
  await button(moderator, "Approve company").click();
  await moderator.getByText(org + " approved.", { exact: true }).waitFor();
  console.log("Publisher approved and all independent sessions signed in.");
  const name = "Coastal sensors internship " + randomUUID().slice(0, 8);
  await publisher.goto(base + "/company");
  await button(publisher, "+ Post an opportunity").click();
  await publisher.getByLabel("Title", { exact: true }).fill(name);
  await publisher
    .getByLabel("Category", { exact: true })
    .selectOption("INTERNSHIP");
  await publisher
    .getByLabel("Description", { exact: true })
    .fill("Monitor water-quality sensors in Puerto Rico.");
  await publisher
    .getByLabel("Learning objectives")
    .fill("Calibrate field instruments.");
  const date = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
  await publisher.getByLabel(/Application deadline/).fill(date);
  const created = publisher.waitForResponse(
    (r) =>
      r.request().method() === "POST" &&
      r.url().endsWith("/api/company/listings"),
  );
  await button(publisher, "Save draft").click();
  const response = await created;
  assert.equal(response.status(), 201);
  const id = await response.json();
  const row = publisher.getByRole("listitem").filter({ hasText: name }).first();
  await row.getByText("DRAFT", { exact: true }).waitFor();
  await publisher.reload();
  await row.getByRole("button", { name: "Edit draft" }).click();
  await publisher.reload();
  const objectives = publisher.getByLabel("Learning objectives");
  assert.equal(await objectives.inputValue(), "Calibrate field instruments.");
  await objectives.fill(
    "Calibrate field instruments and analyze coastal data.",
  );
  await button(publisher, "Save draft").click();
  await publisher.getByText("Draft saved.", { exact: true }).waitFor();
  await other.goto(base + "/company");
  await button(other, "+ Post an opportunity").waitFor();
  const csrf = (await other.context().cookies(base)).find(
    (c) => c.name === "XSRF-TOKEN",
  );
  assert.ok(csrf);
  const denied = await other.request.put(base + "/api/company/listings/" + id, {
    headers: { "X-XSRF-TOKEN": csrf.value },
    data: {
      title: "Other edit",
      summary: "Synthetic check",
      category: "INTERNSHIP",
      categoryDetail: "Invalid owner",
      deadline: date + "T23:59:59Z",
      version: 1,
    },
  });
  assert.equal(denied.status(), 404);
  console.log("Draft saved, reloaded, edited. Foreign company denied.");
  await row.getByRole("button", { name: "Submit listing" }).click();
  await row.getByText("IN_REVIEW", { exact: true }).waitFor();
  async function discover() {
    const fetched = student.waitForResponse(
      (r) => r.url().includes("/api/listings/feed") && r.status() === 200,
    );
    await student.goto(base + "/listings");
    return (await fetched)
      .json()
      .then((items) => items.some((item) => item.id === id));
  }
  assert.equal(await discover(), false);
  assert.equal(
    (
      await student.request.get(base + "/api/listings/" + id + "/details")
    ).status(),
    404,
  );
  await moderator.goto(base + "/moderation");
  await button(moderator, "Review " + name).click();
  await button(moderator, "Approve listing").click();
  await button(moderator, "Confirm decision").click();
  await moderator
    .getByText("Listing decision recorded. Status: PUBLISHED.", { exact: true })
    .waitFor();
  assert.equal(await discover(), true);
  const card = student.getByRole("article", { name, exact: true });
  await card.getByRole("button", { name: "View details" }).click();
  const details = card.getByRole("region", { name: "Listing details" });
  await details.getByRole("heading", { name, exact: true }).waitFor();
  assert.match(
    await details.innerText(),
    /Calibrate field instruments and analyze coastal data/,
  );
  await publisher.reload();
  await publisher
    .getByRole("region", { name: "My opportunities" })
    .getByRole("listitem")
    .filter({ hasText: name })
    .getByText("PUBLISHED", { exact: true })
    .waitFor();
  const current = publisher
    .getByRole("region", { name: "My opportunities" })
    .getByRole("listitem")
    .filter({ hasText: name });
  await button(current, "Close listing").click();
  await current.getByText("CLOSED", { exact: true }).waitFor();
  assert.equal(await discover(), false);
  await button(current, "Renew listing").click();
  await current
    .getByLabel("New deadline")
    .fill(new Date(Date.now() + 40 * 86400000).toISOString().slice(0, 10));
  await button(current, "Confirm renewal").click();
  await current.getByText("PUBLISHED", { exact: true }).waitFor();
  assert.equal(await discover(), true);
  console.log(
    "PASS close and renewal; draft, reload, edit, foreign edit denied, review hold, approval, exact discovery detail and dashboard.",
    name,
    id,
  );
} finally {
  await browser.close();
}
