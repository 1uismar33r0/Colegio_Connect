import assert from "node:assert/strict";

// Playwright uses real session cookies and CSRF. Never accept an external target.
export function workflow(url, headers) {
  assert.match(url, /^http:\/\/127\.0\.0\.1:\d+$/);
  async function call(page, method, path, data, status = 200) {
    const res = await page.request.fetch(url + path, {
      method,
      headers: await headers(page),
      data,
      maxRedirects: 0,
    });
    assert.equal(res.status(), status, method + " " + path);
    if (status === 200 || status === 201) return res.json();
  }
  const get = (p, path) => call(p, "GET", path);
  const post = (p, path, data, status) => call(p, "POST", path, data, status);
  const button = (page, name) =>
    page.getByRole("button", { name, exact: true });
  const draft = (category, title) => ({
    title,
    summary: "Practical training",
    category,
    categoryDetail: "Weekly sessions",
    version: 0,
    deadline: new Date(Date.now() + 864000000).toISOString(),
  });
  async function moderate(m, id, action) {
    const path = "/api/admin/listings/" + id + "/moderation";
    const { revision } = await get(m, path);
    return (await post(m, path, { action, revision })).status;
  }
  async function reports(sql, reporters, m) {
    assert.equal(
      sql("select count(*) from organizations where org_type like 'UPRM_%'"),
      "0",
    );
    const id = sql("select id from listings where title='Industry vacancy'");
    for (const user of reporters)
      await post(
        user,
        "/api/listings/" + id + "/reports",
        { reason: "Synthetic review case" },
        204,
      );
    assert.equal(
      sql("select status from listings where title='Industry vacancy'"),
      "HIDDEN",
    );
    await call(
      reporters[0],
      "GET",
      "/api/listings/" + id + "/details",
      undefined,
      404,
    );
    assert.equal(await moderate(m, id, "CLEAR"), "PUBLISHED");
    assert.equal(
      (await get(reporters[0], "/api/listings/" + id + "/details")).title,
      "Industry vacancy",
    );
    assert.equal(
      sql(
        "select count(*) from audit_log where action in ('LISTING_AUTO_HIDDEN','LISTING_CLEARED') and target_id='" +
          id +
          "'",
      ),
      "2",
    );
    console.log("PASS reports, hold, clearance and audit with no office");
  }
  async function categories(student, office, org, companyId, scan) {
    const types = [
      "JOB",
      "INTERNSHIP",
      "COOP",
      "RESEARCH_POSITION",
      "RESEARCH_PARTICIPATION",
      "CAPSTONE",
    ];
    const fixtures = [];
    for (const [index, category] of types.entries()) {
      const title = "Fieldwork " + index;
      const id = await post(
        office,
        "/api/institution/listings",
        draft(category, title),
        201,
      );
      assert.equal(
        await post(office, "/api/institution/listings/" + id + "/SUBMIT"),
        "PUBLISHED",
      );
      fixtures.push({ title, category, id });
    }
    for (const { title, category, id } of fixtures) {
      // All six titles share a search term. Each negative control changes one filter.
      const filters = {
        keyword: "Fieldwork",
        category,
        organizationId: org,
        sourceLabel: "VERIFIED_UPRM_INSTITUTION",
      };
      for (const [query, expected] of [
        [{ keyword: title }, [id]],
        [{ keyword: "Fieldwork", category }, [id]],
        [filters, [id]],
        [{ ...filters, sourceLabel: "APPROVED_EXTERNAL_COMPANY" }, []],
        [{ ...filters, organizationId: companyId }, []],
      ]) {
        const rows = await get(
          student,
          "/api/listings/feed?" + new URLSearchParams(query),
        );
        assert.deepEqual(
          rows.map((row) => row.id),
          expected,
        );
      }
      await student.goto(
        url +
          "/student?category=" +
          category +
          "&keyword=" +
          encodeURIComponent(title),
      );
      const card = student.getByRole("article", { name: title });
      await button(card, "View details").click();
      await card.getByText(/Weekly sessions/).waitFor();
      if (category === "JOB") await scan(student, "student-discovery");
      await button(card, "Save")
        .and(student.locator(":enabled"))
        .press("Enter");
      await card.getByText(/Saved. Find it/).waitFor();
      await student
        .getByRole("link", { name: "Saved opportunities", exact: true })
        .click();
      await button(card, "View details").click();
      await card.getByText(/Weekly sessions/).waitFor();
      if (category === "JOB") await scan(student, "saved-details");
      await button(card, "Remove from saved").press("Enter");
      await student.getByText("Removed from saved.", { exact: true }).waitFor();
      assert.deepEqual(await get(student, "/api/me/saved-listings"), []);
      console.log(
        "PASS publish, 3 queries + 2 exclusions, open, save, revisit and remove",
        category,
      );
    }
  }
  async function companyCall(student, company, mod) {
    const title = "Sponsor call";
    const id = await post(
      company,
      "/api/company/listings",
      draft("CAPSTONE", title),
      201,
    );
    assert.equal(
      await post(company, "/api/company/listings/" + id + "/SUBMIT"),
      "IN_REVIEW",
    );
    assert.equal(await moderate(mod, id, "APPROVE"), "PUBLISHED");
    await call(
      student,
      "PUT",
      "/api/student/application-profile",
      { studyArea: "SCIENCE", studyLevel: "GRADUATE" },
      204,
    );
    await student.goto(url + "/student?keyword=Sponsor");
    const card = student.getByRole("article", { name: title });
    await button(card, "View details").click();
    await button(card, "Apply").click();
    await card.getByLabel("Study area", { exact: true }).check();
    await button(card, "Submit application").click();
    await card.getByRole("link", { name: "View receipt" }).waitFor();
    const applicants = "/api/company/listings/" + id + "/applicants";
    const rows = await get(company, applicants);
    assert.equal(rows.length, 1);
    assert.equal(rows[0].studyArea, "SCIENCE");
    assert.doesNotMatch(JSON.stringify(rows), /@|GRADUATE/);
    await company.goto(url + "/company/responses");
    await button(company, "View responses for " + title).click();
    await company.getByRole("button", { name: /Review application/ }).click();
    await button(company, "Request contact").click();
    await company.getByText(/Contact: REQUESTED/).waitFor();
    assert.doesNotMatch(JSON.stringify(await get(company, applicants)), /@/);
    await student.goto(url + "/student/responses");
    await button(student, "Accept contact").click();
    await student.getByText("business@example.test", { exact: true }).waitFor();
    const receipt = (await get(company, applicants))[0];
    assert.equal(receipt.studentEmail, "learner@upr.edu");
    assert.equal(receipt.companyEmail, "business@example.test");
    await post(
      student,
      "/api/student/applications/" + receipt.id + "/withdraw",
      {},
      204,
    );
    assert.deepEqual(await get(company, applicants), []);
    console.log(
      "PASS company-originated call, selected field, mutual introduction and withdrawal",
    );
  }
  return { reports, categories, companyCall };
}
