// Run against the isolated local #16 demo only. No real email or production URLs.
import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";

const { chromium } = createRequire(import.meta.url)(
  process.env.PLAYWRIGHT_CORE || "playwright-core",
);
const site = "http://127.0.0.1:15116";
const mailbox = "http://127.0.0.1:18125";
const [moderatorEmail, moderatorPassword] = readFileSync(
  process.env.MODERATOR_FILE,
  "utf8",
)
  .replace(/^\uFEFF/, "")
  .trim()
  .split(/\r?\n/);
const password = randomBytes(18).toString("hex");
const run = randomBytes(4).toString("hex");
const browser = await chromium.launch({
  executablePath: process.env.CHROME_PATH,
});
async function login(page, email, secret) {
  await page.goto(site + "/login");
  await page.locator("[name=email]").fill(email);
  await page.locator("[name=password]").fill(secret);
  await page.getByRole("button", { name: "Sign in" }).click();
  await page.waitForURL("**/dashboard");
}
async function message(email, subject) {
  for (let i = 0; i < 30; i++) {
    const inbox = await (await fetch(mailbox + "/api/v1/messages")).json();
    const entry = inbox.messages.find(
      (m) =>
        m.Subject.includes(subject) && m.To.some((t) => t.Address === email),
    );
    if (entry)
      return (
        await (await fetch(mailbox + "/api/v1/message/" + entry.ID)).json()
      ).Text;
    await new Promise((resolve) => setTimeout(resolve, 250));
  }
  throw Error("Expected synthetic message was not delivered");
}
try {
  const moderator = await browser.newPage();
  await login(moderator, moderatorEmail, moderatorPassword);
  for (const approve of [true, false]) {
    const company = await browser.newPage();
    const name = (approve ? "Engineering " : "Design ") + run;
    const email = (approve ? "engineering" : "design") + run + "@example.test";
    const reason = approve
      ? "Business application verified."
      : "Organization details need clarification.";
    async function register() {
      await company.goto(site + "/register");
      await company.getByLabel("Account type").selectOption("company");
      await company.getByLabel(/^Organization name/).fill(name);
      await company
        .getByLabel(/^Organization description/)
        .fill("Synthetic engineering placement program");
      await company.getByLabel(/^Business email/).fill(email);
      await company.locator("[name=password]").fill(password);
      await company.locator("[name=confirmPassword]").fill(password);
      await company.getByRole("button", { name: "Create account" }).click();
    }
    await register();
    await company.waitForURL("**/verify");
    await register();
    await company.getByRole("alert").waitFor();
    await company
      .getByText("Already registered?", { exact: false })
      .first()
      .waitFor();
    await moderator.goto(site + "/moderation");
    await moderator
      .getByRole("heading", { name: "Items requiring review" })
      .waitFor();
    assert.equal(
      await moderator
        .getByRole("button", { name: "Review " + name, exact: true })
        .count(),
      0,
    );
    await company
      .getByRole("link", { name: "enter your verification code" })
      .click();
    // The registration form also has an email field during the route transition.
    await company.locator("[name=code]").waitFor();
    await company.locator("[name=email]").fill(email);
    const code = (await message(email, "Verification Code")).match(
      /\b\d{6}\b/,
    )[0];
    await company.locator("[name=code]").fill(code);
    await company.getByRole("button", { name: "Verify email" }).click();
    await company.waitForURL("**/login");
    await login(company, email, password);
    await company
      .getByRole("link", { name: "Company", exact: true })
      .first()
      .click();
    await company
      .getByText("Pending approval", { exact: true })
      .first()
      .waitFor();
    await moderator.goto(site + "/moderation");
    const review = moderator.getByRole("button", {
      name: "Review " + name,
      exact: true,
    });
    await review.waitFor();
    assert.equal(await review.count(), 1);
    await review.click();
    await moderator
      .getByText("Synthetic engineering placement program", { exact: true })
      .waitFor();
    assert.equal(
      await moderator
        .getByRole("button", { name: "Reject company" })
        .isDisabled(),
      true,
    );
    await moderator.getByLabel(/Decision reason/).fill(reason);
    await moderator
      .getByRole("button", {
        name: approve ? "Approve company" : "Reject company",
      })
      .click();
    await moderator
      .getByText(name + (approve ? " approved." : " rejected."), {
        exact: true,
      })
      .waitFor();
    await company.reload();
    await company
      .getByText(approve ? "Approved" : "Not approved", { exact: true })
      .first()
      .waitFor();
    await company
      .getByText("Decision reason: " + reason, { exact: true })
      .waitFor();
    const post = company.getByRole("button", { name: /Post an opportunity/ });
    assert.equal(await post.isEnabled(), approve);
    if (approve) {
      await post.click();
      await company.getByRole("heading", { name: "New opportunity" }).waitFor();
    }
    const decision = await message(email, "company decision");
    assert.ok(decision.includes(name) && decision.includes(reason));
    await moderator.goto(site + "/moderation/audit");
    await moderator
      .getByText(approve ? "Organization approved" : "Organization rejected", {
        exact: true,
      })
      .first()
      .waitFor();
    console.log(
      "PASS registration, duplicate, verification, pending dashboard, " +
        (approve ? "approval" : "rejection") +
        ", decision email, audit and company dashboard",
    );
    await company.close();
  }
} finally {
  await browser.close();
}
