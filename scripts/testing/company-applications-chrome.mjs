// Run only against the loopback application demo with the local synthetic login files.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { randomUUID } from "node:crypto";
import { createRequire } from "node:module";
const { chromium } = createRequire(import.meta.url)(
  process.env.PLAYWRIGHT_CORE || "playwright-core",
);
const base = "http://127.0.0.1:15131";
const browser = await chromium.launch({
  executablePath: process.env.CHROME_PATH,
});
const button = (p, name) => p.getByRole("button", { name, exact: true });
const title = "Estuary mapping internship " + randomUUID().slice(0, 8);
async function signIn(role) {
  const [email, password] = readFileSync(
    join(process.env.APPLICATION_ACCOUNTS, role + ".txt"),
    "utf8",
  )
    .trim()
    .split(/\r?\n/);
  const page = await browser.newPage();
  await page.goto(base + "/login");
  await page.locator("[name=email]").fill(email);
  await page.locator("[name=password]").fill(password);
  await button(page, "Sign in").click();
  await page.waitForURL("**/dashboard");
  return { page, email };
}
async function token(p) {
  return (await p.context().cookies(base)).find((c) => c.name === "XSRF-TOKEN")
    .value;
}
try {
  const [company, student, second, foreign, moderator] = await Promise.all(
    ["company", "student", "second-student", "other-company", "moderator"].map(
      signIn,
    ),
  );
  const pub = company.page;
  await pub.goto(base + "/company");
  await button(pub, "+ Post an opportunity").click();
  await pub.getByLabel("Title", { exact: true }).fill(title);
  await pub.getByLabel("Category", { exact: true }).selectOption("INTERNSHIP");
  await pub
    .getByLabel("Description", { exact: true })
    .fill("A synthetic field research placement.");
  await pub.getByLabel("Learning objectives").fill("Survey a tidal estuary.");
  await pub
    .getByLabel(/Application deadline/)
    .fill(new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10));
  const created = pub.waitForResponse(
    (r) =>
      r.url().endsWith("/api/company/listings") &&
      r.request().method() === "POST",
  );
  await button(pub, "Save draft").click();
  const listing = await (await created).json();
  const row = pub
    .getByRole("region", { name: "My opportunities" })
    .getByRole("listitem")
    .filter({ hasText: title });
  const submit = pub.waitForResponse((r) => r.url().endsWith("/SUBMIT"));
  await button(row, "Submit listing").click();
  const status = await (await submit).json();
  if (status === "IN_REVIEW") {
    const mod = moderator.page;
    await mod.goto(base + "/moderation");
    await button(mod, "Review " + title).click();
    await button(mod, "Approve listing").click();
    await button(mod, "Confirm decision").click();
    await mod
      .getByText("Listing decision recorded. Status: PUBLISHED.", {
        exact: true,
      })
      .waitFor();
  } else assert.equal(status, "PUBLISHED");
  console.log("Published", title, listing);
  for (const [person, accept] of [
    [student, true],
    [second, false],
  ]) {
    const p = person.page;
    await p.goto(base + "/student/profile");
    await p.getByLabel("Study area").selectOption("SCIENCE");
    await p.getByLabel("Study level").selectOption("GRADUATE");
    await button(p, "Save profile").click();
    await p.getByText("Profile saved.", { exact: true }).waitFor();
    await p.goto(base + "/listings");
    const card = p.getByRole("article", { name: title, exact: true });
    await button(card, "View details").click();
    await button(card, "Apply").click();
    const preview = card.getByRole("region", { name: "Application preview" });
    await preview.getByRole("checkbox", { name: "Study area" }).check();
    assert.match(await preview.innerText(), /SCIENCE/);
    assert.ok(!(await preview.innerText()).includes("GRADUATE"));
    const applied = p.waitForResponse(
      (r) =>
        r.url().endsWith("/listings/" + listing + "/applications") &&
        r.request().method() === "POST",
    );
    await button(preview, "Submit application").click();
    const id = await (await applied).json();
    await p.reload();
    await button(card, "View details").click();
    await card.getByRole("link", { name: "View receipt" }).click();
    const receipt = p.getByRole("article", { name: title, exact: true });
    await receipt.getByText("Receipt " + id, { exact: true }).waitFor();
    const retry = await p.request.post(
      base + "/api/listings/" + listing + "/applications",
      {
        headers: { "X-XSRF-TOKEN": await token(p) },
        data: { studyArea: "SCIENCE" },
      },
    );
    assert.equal(await retry.json(), id);
    await pub.goto(base + "/company");
    await button(row, "Applicants").click();
    await button(pub, "Review application " + id).click();
    const selected = pub.getByRole("region", { name: "Selected application" });
    await selected.getByText("SCIENCE", { exact: true }).waitFor();
    const scope = base + "/api/company/listings/" + listing + "/applicants";
    const privateRead = () =>
      pub.request.get(scope + "/" + id).then((r) => r.json());
    const pre = await privateRead();
    assert.equal(pre.studyLevel, undefined);
    assert.equal(pre.studentEmail, undefined);
    assert.equal(pre.companyEmail, undefined);
    assert.ok(!(await selected.innerText()).includes(person.email));
    assert.ok((await selected.innerText()).includes(company.email));
    await button(selected, "Request contact").click();
    await selected.getByText("Contact: REQUESTED", { exact: true }).waitFor();
    await p.reload();
    await receipt.getByText("Contact: REQUESTED", { exact: true }).waitFor();
    assert.ok((await receipt.innerText()).includes(person.email));
    assert.ok(!(await receipt.innerText()).includes(company.email));
    await button(
      receipt,
      accept ? "Accept contact" : "Decline contact",
    ).click();
    const decision = accept ? "ACCEPTED" : "DECLINED";
    await receipt.getByText("Contact: " + decision, { exact: true }).waitFor();
    await pub.reload();
    await selected.getByText("Contact: " + decision, { exact: true }).waitFor();
    const after = await privateRead();
    assert.equal(after.studentEmail, accept ? person.email : undefined);
    assert.equal(after.companyEmail, accept ? company.email : undefined);
    assert.equal((await receipt.innerText()).includes(company.email), accept);
    assert.equal((await selected.innerText()).includes(person.email), accept);
    assert.ok(!(await selected.innerText()).includes("GRADUATE"));
    const other = foreign.page;
    assert.equal((await other.request.get(scope)).status(), 404);
    assert.equal((await other.request.get(scope + "/" + id)).status(), 404);
    const denied = other.waitForResponse((r) => r.url() === scope);
    await other.goto(pub.url());
    assert.equal((await denied).status(), 404);
    await other.getByRole("alert").first().waitFor();
    assert.ok(!(await other.locator("main").innerText()).includes(id));
    assert.equal(
      (
        await other.request.post(scope + "/" + id + "/request-contact", {
          headers: { "X-XSRF-TOKEN": await token(other) },
          data: { email: foreign.email },
        })
      ).status(),
      404,
    );
    console.log(
      "PASS preview, receipt, retry, selection, privacy, foreign URL and API denial:",
      decision,
      id,
    );
  }
  const mail = "http://127.0.0.1:18325/api/v1";
  const inbox = await (await fetch(mail + "/messages")).json();
  const notices = inbox.messages.filter(
    (m) => m.Subject === "Colegio Connect application update",
  );
  assert.ok(notices.length >= 6);
  for (const notice of notices) {
    assert.equal(notice.To.length, 1);
    const message = await (await fetch(mail + "/message/" + notice.ID)).json();
    assert.equal(
      message.Text.trim(),
      "Sign in to Colegio Connect to view your application updates.",
    );
  }
  console.log("PASS generic single-recipient SMTP notices");
} finally {
  await browser.close();
}
