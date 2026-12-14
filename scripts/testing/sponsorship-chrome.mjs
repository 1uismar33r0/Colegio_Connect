// Run only via sponsorship-chrome.ps1 against disposable fixtures.
import { readFileSync } from "node:fs";
import { execFileSync } from "node:child_process";
import { createRequire } from "node:module";
import { randomBytes } from "node:crypto";
import assert from "node:assert/strict";
const load = createRequire(process.cwd() + "/frontend/package.json");
const { chromium } = load("playwright");
const url = process.env.REHEARSAL_URL;
assert.match(url, /^http:\/\/127\.0\.0\.1:\d+$/);
assert.match(process.env.LOCAL_MAIL_API, /^http:\/\/127\.0\.0\.1:\d+$/);
const label = execFileSync(
  "docker",
  [
    "inspect",
    "--format",
    '{{index .Config.Labels "colegio.test"}}',
    process.env.REHEARSAL_DB,
  ],
  { encoding: "utf8" },
).trim();
assert.equal(label, "sponsorship-rehearsal");
const sql = (input) =>
  execFileSync(
    "docker",
    [
      "exec",
      "-i",
      process.env.REHEARSAL_DB,
      "psql",
      "-XqAt",
      "-v",
      "ON_ERROR_STOP=1",
      "-U",
      "postgres",
    ],
    { input, encoding: "utf8", stdio: ["pipe", "pipe", "pipe"] },
  ).trim();
assert.equal(sql("select count(*) from users"), "0");
const password = randomBytes(24).toString("hex");
sql(`create extension pgcrypto;
insert into users(email,password_hash,account_type,email_verified)
select name||'@upr.edu','{bcrypt}'||crypt('${password}',gen_salt('bf',6)), 'UPRM_MEMBER',true from unnest(array['learner','reviewer','publisher']) name;
insert into role_assignments(user_id,role) select id,case when email='reviewer@upr.edu' then 'MODERATOR' else 'STUDENT' end from users;
insert into users(email,password_hash,account_type,email_verified) values ('business@example.test','{bcrypt}'||crypt('${password}',gen_salt('bf',6)),'EXTERNAL_ORGANIZATION',true);
insert into organizations(name,org_type,approval_status) values ('Fixture company','EXTERNAL_COMPANY','APPROVED');
insert into role_assignments(user_id,role,organization_id) select u.id,'COMPANY',o.id from users u,organizations o where email='business@example.test' and o.org_type='EXTERNAL_COMPANY';
insert into listings(publisher_user_id,organization_id,title,summary,opportunity_type,trust_label,status,posted_at,closes_at)
select u.id,o.id,'Industry vacancy','Local listing','INTERNSHIP','APPROVED_EXTERNAL_COMPANY','PUBLISHED',now(),now()+interval '30 days' from users u,organizations o where email='business@example.test' and o.org_type='EXTERNAL_COMPANY';`);
const spec = load("./openapi/openapi.json");
const running = await (await fetch(url + "/v3/api-docs")).json();
running.servers = spec.servers;
assert.deepEqual(running, spec);
console.log("PASS live OpenAPI", Object.keys(spec.paths).length);
import { capture } from "./passive-records.mjs";
const browser = await chromium.launch();
let companyLogin;
let failures = 0;
browser.on("context", (context) =>
  context.on("page", (page) => {
    page.on("response", (r) => {
      if (r.status() >= 500) failures++;
    });
    page.on("pageerror", () => failures++);
    page.on("console", (msg) => {
      if (msg.type() === "error" && /content security policy/i.test(msg.text()))
        failures++;
    });
  }),
);
async function login(name) {
  const page = await browser.newPage();
  await page.request.get(url + "/api/auth/csrf");
  const r = await page.request.post(url + "/api/auth/login", {
    headers: await headers(page),
    data: {
      email: name === "business" ? "business@example.test" : name + "@upr.edu",
      password,
    },
  });
  assert.equal(r.status(), 200);
  if (name === "business") companyLogin = r;
  await page.request.get(url + "/api/auth/csrf");
  return page;
}
async function headers(page) {
  return {
    "X-XSRF-TOKEN": (await page.context().cookies(url)).find(
      (c) => c.name === "XSRF-TOKEN",
    ).value,
  };
}
import { randomUUID } from "node:crypto";
const base = url;
const button = (p, name) => p.getByRole("button", { name, exact: true });
async function signIn(role, companyName) {
  const email = role + (companyName ? "@example.test" : "@upr.edu"),
    password = randomUUID();
  const page = await browser.newPage();
  await Promise.all([
    page.waitForResponse((r) => r.url().endsWith("/api/auth/me")),
    page.goto(base + "/register"),
  ]);
  if (companyName) {
    await page.getByLabel("Account type").selectOption("company");
    await page.getByLabel(/^Organization name/).fill(companyName);
    await page
      .getByLabel(/^Organization description/)
      .fill("Synthetic engineering placement program");
  }
  for (const [key, value] of Object.entries({
    email,
    password,
    confirmPassword: password,
  }))
    await page.locator("[name=" + key + "]").fill(value);
  await button(page, "Create account").click();
  await page.waitForURL("**/verify", { timeout: 30000 });
  const mail = process.env.LOCAL_MAIL_API + "/api/v1";
  let code;
  for (let i = 0; i < 40 && !code; i++) {
    const list = await (await fetch(mail + "/messages")).json();
    const m = list.messages.find(
      (m) =>
        m.Subject.includes("Verification Code") &&
        m.To.some((to) => to.Address === email),
    );
    if (m)
      code = (await (await fetch(mail + "/message/" + m.ID)).json()).Text.match(
        /\b\d{6}\b/,
      )?.[0];
    if (!code) await page.waitForTimeout(250);
  }
  assert.ok(code);
  await page.locator("[name=code]").fill(code);
  await button(page, "Verify email").click();
  await page.waitForURL("**/login");
  await page.locator("[name=email]").fill(email);
  await page.locator("[name=password]").fill(password);
  await button(page, "Sign in").click();
  await page.waitForURL("**/dashboard");
  if (role.startsWith("student")) {
    await page.goto(base + "/student");
    await page.getByRole("region", { name: "My activity" }).waitFor();
  }
  return { page, email };
}
async function sponsorship() {
  const { page: p } = await signIn("student48");
  p.setDefaultTimeout(15000);
  const link = (page, name) =>
    page.getByRole("link", { name, exact: true }).click();
  await link(p, "Capstone teams");
  const fill = (label, value) =>
    p.getByLabel(label, { exact: true }).fill(value);
  await fill("Public team name", "Water lab");
  await button(p, "Create team").click();
  await p.getByText("Team owner", { exact: true }).waitFor();
  console.log(
    "PASS registration, Mailpit verification, sign in and team creation",
  );
  await p.setViewportSize({ width: 390, height: 844 });
  await button(p, "New project").click();
  await fill("Project title", "Rain monitor");
  await fill("Project description", "Sensor for island streams");
  await fill(
    "Closing date",
    new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10),
  );
  await fill("Support needed", "student48@upr.edu");
  await button(p, "Save draft").click();
  await p.getByRole("alert").waitFor();
  assert.equal(
    await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    true,
  );
  await fill("Support needed", "Equipment and mentorship");
  await button(p, "Save draft").click();
  await button(p, "Edit draft").click();
  await fill("Project title", "River monitor");
  await button(p, "Save draft").click();
  await p.getByText("River monitor", { exact: true }).waitFor();
  const { page: q } = await signIn("studentpeer");
  q.setDefaultTimeout(15000);
  await fill("Student university email", "studentpeer@upr.edu");
  await button(p, "Invite student").click();
  await p.getByText(/Eligible students/).waitFor();
  await fill("Student university email", "studentpeer@upr.edu");
  await button(p, "Withdraw invitation").click();
  await p.getByText(/Any pending invitation/).waitFor();
  await link(q, "Capstone teams");
  await q.getByText(/No teams or invitations/).waitFor();
  await fill("Student university email", "studentpeer@upr.edu");
  await button(p, "Invite student").click();
  await p.getByText(/Eligible students/).waitFor();
  await button(q, "Refresh teams").click();
  console.log("PASS withdrawal and reinvitation");
  await q.getByLabel("Team alias").fill("Analyst");
  assert.equal(await q.getByText("River monitor").count(), 0);
  await button(q, "Join team").click();
  await q.getByText("River monitor").waitFor();
  assert.equal(await button(q, "Edit draft").count(), 0);
  await button(p, "Refresh teams").click();
  await button(p, "Remove Analyst").waitFor();
  console.log(
    "PASS contact rejection, mobile width, edit, invite, join and member read only",
  );
  await button(p, "Submit for review").click();
  await p.getByText("IN REVIEW", { exact: true }).waitFor();
  const scan = async (page, label) => {
    await page.evaluate(
      readFileSync(load.resolve("axe-core/axe.min.js"), "utf8"),
    );
    const violations = await page.evaluate(async () =>
      (await window.axe.run()).violations.map((v) => [
        v.id,
        v.nodes.map((n) => n.target),
      ]),
    );
    assert.deepEqual(violations, [], label);
    console.log("PASS axe", label);
    assert.ok(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
      "horizontal overflow " + label,
    );
  };
  const m = await login("reviewer");
  const learner = await login("learner");
  const { workflow } = await import("./acceptance.mjs");
  const checks = workflow(url, headers);
  await checks.reports(sql, [p, q, learner], m);
  sql(`insert into organizations(name,org_type,approval_status) values ('Fixture department','UPRM_DEPARTMENT','APPROVED');
insert into role_assignments(user_id,role,organization_id) select u.id,'INSTITUTIONAL',o.id from users u,organizations o where email='publisher@upr.edu' and o.org_type='UPRM_DEPARTMENT';
insert into listings(publisher_user_id,organization_id,title,summary,opportunity_type,trust_label,status,posted_at,closes_at)
select u.id,o.id,'Synthetic vacancy '||i,'Local listing','JOB','VERIFIED_UPRM_INSTITUTION','PUBLISHED',now(),now()+interval '30 days'
from users u,organizations o,generate_series(1,1) i where email='publisher@upr.edu' and o.org_type='UPRM_DEPARTMENT';
`);
  const office = await login("publisher");
  office.setDefaultTimeout(15000);
  await office.setViewportSize({ width: 390, height: 844 });
  await office.goto(url + "/institution");
  await link(office, "Office profile");
  await office.getByRole("heading", { name: "Fixture department" }).waitFor();
  await scan(office, "office-profile");
  await link(office, "Open Fixture department");
  const officeId = new URL(office.url()).searchParams.get("organizationId");
  assert.ok(officeId);
  await link(office, "Responses");
  assert.equal(
    new URL(office.url()).searchParams.get("organizationId"),
    officeId,
  );
  await office.getByText("Synthetic vacancy 1", { exact: true }).waitFor();
  console.log("PASS office profile, scoped navigation and responses");
  const c = await login("business");
  c.setDefaultTimeout(15000);
  await c.goto(url + "/company");
  await c.setViewportSize({ width: 390, height: 844 });
  await link(c, "Organization profile");
  await c.getByRole("heading", { name: "Fixture company" }).waitFor();
  await scan(c, "company-profile");
  await link(c, "Sent interest for Fixture company");
  await c.getByText("No requests yet.").waitFor();
  console.log("PASS company profile and scoped sent history");
  await link(c, "Find student projects");
  await c
    .getByRole("heading", { name: "Find your next opportunity" })
    .waitFor();
  assert.equal(
    (
      await (
        await c.request.get(
          url + "/api/listings/feed?sourceLabel=VERIFIED_STUDENT_PROJECT",
        )
      ).json()
    ).length,
    0,
  );

  m.setDefaultTimeout(15000);
  await m.setViewportSize({ width: 390, height: 844 });
  await m.goto(url + "/moderation");
  await button(m, "Review River monitor").click();
  await m.getByText(/Support needed: Equipment and mentorship/).waitFor();
  await scan(m, "moderation-review");
  await button(m, "Approve listing").click();
  await button(m, "Confirm decision").click();
  await m.getByText(/Listing decision recorded.*PUBLISHED/).waitFor();
  await c.reload();
  const article = c.getByRole("article", { name: "River monitor" });
  await article.getByText("Verified student project").waitFor();
  await article.getByRole("button", { name: "View details" }).click();
  await article.getByText(/Equipment and mentorship/).waitFor();
  assert.doesNotMatch(await article.innerText(), /@|Analyst/);
  assert.equal(await article.getByRole("button", { name: "Apply" }).count(), 0);
  // #52: extend only in the paired session, with independently authorized synthetic contacts.
  const projectId = sql("select id from listings where title='River monitor'");
  const organizationId = sql(
    "select id from organizations where name='Fixture company'",
  );
  const support = "Monthly equipment loans and mentoring";
  const path = url + "/api/company/interests";
  const received = url + "/api/student/interests";
  const history = path + "?organizationId=" + organizationId;
  const send = async (page, status) => {
    const response = await page.request.post(path, {
      data: { projectId, organizationId, support },
      headers: await headers(page),
    });
    assert.equal(response.status(), status);
  };
  await send(p, 403);
  await c.setViewportSize({ width: 390, height: 844 });
  await button(c, "Express Interest").click();
  await c.getByLabel("Proposed support").fill(support);
  assert.equal(
    await c.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    true,
  );
  await button(c, "Send interest").click();
  await link(c, "View sent interest");
  await c.getByText(support, { exact: true }).waitFor();
  await c.getByText("Pending", { exact: true }).waitFor();
  await scan(c, "sent-receipt");
  await send(c, 409);
  await capture(url, browser, p, office, c, m, companyLogin);
  const receipt = async (page, endpoint) => {
    const response = await page.request.get(endpoint);
    assert.equal(response.status(), 200);
    const rows = await response.json();
    assert.equal(rows.length, 1);
    assert.deepEqual(Object.keys(rows[0]).sort(), [
      "company",
      "id",
      "project",
      "status",
      "submittedAt",
      "support",
    ]);
    assert.doesNotMatch(
      JSON.stringify(rows),
      /@|Analyst|studentpeer|student48/i,
    );
    assert.equal(rows[0].status, "PENDING");
  };
  await receipt(c, history);
  for (const member of [p, q]) {
    await link(member, "Sponsorship requests");
    await member.getByText(support, { exact: true }).waitFor();
    await member.getByText("Fixture company", { exact: true }).waitFor();
    await receipt(member, received);
    await button(member, "Refresh requests").click();
    await member.getByText("No contact details have been released.").waitFor();
    assert.equal(
      await member.getByRole("button", { name: /Accept|Decline/ }).count(),
      0,
    );
    if (member === p) await scan(member, "student-receipt");
  }
  const mails = await (
    await fetch(process.env.LOCAL_MAIL_API + "/api/v1/messages")
  ).json();
  const delivered = mails.messages.filter((msg) =>
    msg.Subject.includes("Express Interest received"),
  );
  assert.equal(delivered.length, 2);
  assert.deepEqual(delivered.map((msg) => msg.To[0].Address).sort(), [
    "student48@upr.edu",
    "studentpeer@upr.edu",
  ]);
  for (const msg of delivered) {
    assert.equal(msg.To.length, 1);
    const content = await (
      await fetch(process.env.LOCAL_MAIL_API + "/api/v1/message/" + msg.ID)
    ).json();
    assert.doesNotMatch(
      content.Text,
      /@|Analyst|River monitor|Monthly equipment/,
    );
  }
  console.log(
    "PASS send, submitted and incoming history, duplicate, serialized allowlists, 2 individual Mailpit notices",
  );

  assert.equal((await (await learner.request.get(received)).json()).length, 0);
  assert.equal((await c.request.get(received)).status(), 403);
  sql(
    "update users set status='SUSPENDED' where email='business@example.test'",
  );
  await send(c, 403);
  assert.equal((await c.request.get(history)).status(), 403);
  sql("update users set status='ACTIVE' where email='business@example.test'");
  sql("update listings set status='HIDDEN' where title='River monitor'");
  await send(c, 404);
  assert.doesNotMatch(
    await (await c.request.get(history)).text(),
    /River monitor/,
  );
  sql("update listings set status='PUBLISHED' where title='River monitor'");
  sql(
    "delete from role_assignments where user_id=(select id from users where email='studentpeer@upr.edu') and role='STUDENT'",
  );
  assert.equal((await q.request.get(received)).status(), 403);
  sql(
    "insert into role_assignments(user_id,role) select id,'STUDENT' from users where email='studentpeer@upr.edu'",
  );
  console.log(
    "PASS unrelated student, suspended company, hidden project and revoked teammate",
  );
  await link(p, "Capstone teams");
  await link(q, "Capstone teams");
  await button(p, "Refresh teams").click();
  await button(p, "Remove Analyst").click();
  await button(p, "Confirm removal").click();
  await p.getByText("Member removed.").waitFor();
  await button(q, "Refresh teams").click();
  await q.getByText(/No teams or invitations/).waitFor();
  await button(p, "Close project").click();
  await button(p, "Confirm closure").click();
  await p.getByText("CLOSED", { exact: true }).waitFor();
  assert.equal(
    (
      await (
        await c.request.get(
          url + "/api/listings/feed?sourceLabel=VERIFIED_STUDENT_PROJECT",
        )
      ).json()
    ).length,
    0,
  );
  await send(c, 404);
  assert.equal((await (await q.request.get(received)).json()).length, 0);
  await c.reload();
  await c.getByText("Project unavailable").waitFor();
  await learner.setViewportSize({ width: 390, height: 844 });
  await checks.categories(learner, office, officeId, organizationId, scan);
  await checks.companyCall(learner, c, m);
  sql(
    "delete from role_assignments where user_id=(select id from users where email='business@example.test') and role='COMPANY'",
  );
  await send(c, 403);
  assert.equal((await c.request.get(history)).status(), 403);
  console.log(
    "PASS removal, closure, hidden history title and revoked company",
  );
  await checks.accounts(m, learner, officeId, scan);
  await checks.approvals(m, signIn);
}
try {
  if (process.env.REHEARSAL_MODE === "publishing") {
    const { publisherDemo } = await import("./publisher-demo.mjs");
    sql(`insert into organizations(name,org_type,approval_status)
      values ('Fixture department','UPRM_DEPARTMENT','APPROVED');
      insert into role_assignments(user_id,role,organization_id)
      select u.id,'INSTITUTIONAL',o.id from users u,organizations o
      where email='publisher@upr.edu' and o.org_type='UPRM_DEPARTMENT';`);
    await publisherDemo(url, login, headers, load.resolve("axe-core/axe.min.js"));
  } else {
    await sponsorship();
  }
  assert.equal(failures, 0, "uncaught browser errors, CSP violations or 5xx");
} finally {
  await browser.close();
}
