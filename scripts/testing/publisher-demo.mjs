import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { workflow } from "./acceptance.mjs";

// Run only via the disposable rehearsal. No intercepted network traffic.
export async function publisherDemo(url, login, headers, axePath) {
  const { moderate, companyCall } = workflow(url, headers);
  const [student, company, office, mod] = await Promise.all(
    ["learner", "business", "publisher", "reviewer"].map(login),
  );
  console.log("Chromium", student.context().browser().version());
  const button = (scope, name) =>
    scope.getByRole("button", { name, exact: true });
  const date = (days) =>
    new Date(Date.now() + days * 86400000).toISOString().slice(0, 10);
  const axe = readFileSync(axePath, "utf8");
  const findings = [];
  async function scan(page, label) {
    await page.evaluate(axe);
    const issues = await page.evaluate(async () =>
      (await window.axe.run()).violations.map((v) => [
        v.impact,
        v.id,
        v.nodes.map((n) => n.target),
      ]),
    );
    console.log("axe", label, JSON.stringify(issues));
    for (const v of issues)
      if (["critical", "serious"].includes(v[0])) findings.push([label, ...v]);
  }
  let callId;
  for (const page of [company, office]) {
    const external = page === company;
    const area = external ? "company" : "institution";
    const types = ["CAPSTONE", "JOB", "INTERNSHIP", "COOP"];
    if (!external) types.push("RESEARCH_POSITION", "RESEARCH_PARTICIPATION");
    await page.goto(
      url + (external ? "/company" : "/institution/opportunities"),
    );
    const section = page.getByRole("region", { name: "My opportunities" });
    for (const [i, type] of types.entries()) {
      const title = external && i === 0 ? "Sponsor call" : area + " " + type;
      await button(section, "+ Post an opportunity").click();
      const form = section.locator("form.auth-form");
      await form.locator("[name=title]").fill(title);
      await form.getByLabel("Category", { exact: true }).selectOption(type);
      await form.locator("[name=summary]").fill("Synthetic placement");
      await form.locator("[name=detail]").fill("Original scope");
      await form.locator("[name=deadline]").fill(date(10));
      if (!i) await scan(page, area + " draft");
      const created = page.waitForResponse(
        (r) =>
          r.request().method() === "POST" &&
          new URL(r.url()).pathname === "/api/" + area + "/listings",
      );
      await button(form, "Save draft").click();
      const response = await created;
      assert.equal(response.status(), 201);
      const id = await response.json();
      const row = section
        .getByRole("listitem")
        .filter({ has: page.getByText(title, { exact: true }) });
      await button(row, "Edit draft").click();
      const detail = form.locator("[name=detail]");
      assert.equal(await detail.inputValue(), "Original scope");
      await detail.fill("Updated training scope");
      await button(form, "Save draft").click();
      await form.waitFor({ state: "hidden" });
      const submitted = page.waitForResponse((r) =>
        new URL(r.url()).pathname.endsWith("/" + id + "/SUBMIT"),
      );
      await button(row, "Submit listing").click();
      const state = await (await submitted).json();
      if (external && i < 3) {
        assert.equal(state, "IN_REVIEW");
        assert.equal(
          (
            await student.request.get(url + "/api/listings/" + id + "/details")
          ).status(),
          404,
        );
        assert.equal(await moderate(mod, id, "APPROVE"), "PUBLISHED");
        await page.reload();
      } else assert.equal(state, "PUBLISHED");
      await button(row, "Close listing").click();
      await button(row, "Renew listing").click();
      const lookup = () =>
        student.request.get(url + "/api/listings/" + id + "/details");
      assert.equal((await lookup()).status(), 404);
      await row.locator("input[type=date]").fill(date(15));
      await button(row, "Confirm renewal").click();
      await button(row, "Close listing").waitFor();
      const listing = await (await lookup()).json();
      assert.equal(listing.category, type);
      assert.equal(listing.categoryDetail, "Updated training scope");
      assert.equal(
        listing.sourceLabel,
        external ? "Approved external company" : "Verified UPRM institution",
      );
      if (external && !i) callId = id;
      console.log(
        "PASS draft/edit/submit/" + state + "/close/renew/detail",
        area,
        type,
      );
    }
  }
  await student.goto(url + "/student");
  async function tab(target) {
    await target.waitFor();
    for (let i = 0; i < 100; i++) {
      if (await target.evaluate((el) => document.activeElement === el)) return;
      await student.keyboard.press("Tab");
    }
    throw Error("Tab could not reach " + target);
  }
  const key = (k) => student.keyboard.press(k);
  await tab(student.getByLabel("Keyword", { exact: true }));
  await student.keyboard.type("Sponsor");
  await tab(student.getByLabel("Category", { exact: true }));
  await key("End");
  const category = student.getByLabel("Category", { exact: true });
  assert.equal(await category.inputValue(), "CAPSTONE");
  await tab(student.getByLabel("Publisher", { exact: true }));
  await tab(student.getByLabel("Closes on or before"));
  await tab(button(student, "Apply filters"));
  await key("Enter");
  await student.getByText("Showing 1 opportunity.", { exact: true }).waitFor();
  const card = student.getByRole("article", { name: "Sponsor call" });
  await tab(button(card, "View details"));
  await key("Enter");
  await card.getByText("Updated training scope").waitFor();
  await scan(student, "filtered call detail");
  await key("Space");
  await button(card, "View details").waitFor();
  await tab(button(card, "Report listing"));
  await key("Enter");
  await student.getByRole("dialog").waitFor();
  await scan(student, "report dialog");
  await key("Escape");
  assert.ok(
    await button(card, "Report listing").evaluate(
      (el) => document.activeElement === el,
    ),
  );
  console.log(
    "PASS live keyboard search, detail, report and focus restoration",
  );
  assert.ok(callId);
  await companyCall(student, company, mod, callId);
  await scan(student, "student responses");
  await scan(company, "publisher responses");
  assert.deepEqual(findings, []);
}
