"""Run against an empty, migrated disposable PostgreSQL database on loopback."""

import os
import secrets
import unittest

import bcrypt
import psycopg

from staging_demo_fixture import COMPANY, REPRESENTATIVE, STUDENT, prepare


class FixtureTest(unittest.TestCase):
    def setUp(self):
        conn = psycopg.connect(host="127.0.0.1", port=int(os.environ["FIXTURE_TEST_PORT"]),
                               user="postgres", dbname="colegio_connect_db")
        self.addCleanup(conn.close)  # Discard this test's outer transaction.
        self.conn = conn
        self.assertEqual(conn.execute("SELECT count(*) FROM users").fetchone()[0], 0)
        self.passwords = [secrets.token_urlsafe(24) for _ in range(2)]

    def test_pending_company_and_separate_logins(self):
        self.conn.execute("""INSERT INTO users(email, password_hash, account_type, email_verified)
                             VALUES ('moderator@example.invalid', 'sentinel', 'UPRM_MEMBER', true)""")
        prepare(self.conn, *self.passwords)
        for address, kind, password in zip((REPRESENTATIVE, STUDENT),
                                           ("EXTERNAL_ORGANIZATION", "UPRM_MEMBER"), self.passwords):
            stored, verified, account_type = self.conn.execute(
                "SELECT password_hash, email_verified, account_type FROM users WHERE email=%s",
                (address,)).fetchone()
            self.assertEqual((verified, account_type), (True, kind))
            self.assertTrue(stored.startswith("{bcrypt}"))
            self.assertTrue(bcrypt.checkpw(password.encode(), stored[8:].encode()))
        company = self.conn.execute("""
            SELECT o.name, o.approval_status, u.email
            FROM company_registration_details d
            JOIN organizations o ON o.id=d.organization_id
            JOIN company_application_owners a USING (organization_id, user_id)
            JOIN users u ON u.id=a.user_id
        """).fetchall()
        self.assertEqual(company, [(COMPANY, "PENDING", REPRESENTATIVE)])
        self.assertEqual(self.conn.execute("""SELECT u.email, r.role, r.organization_id FROM role_assignments r
                                             JOIN users u ON u.id=r.user_id""").fetchall(),
                         [(STUDENT, "STUDENT", None)])
        self.assertEqual(self.conn.execute("SELECT count(*) FROM listings").fetchone(), (0,))
        self.assertEqual(self.conn.execute(
            "SELECT password_hash FROM users WHERE email='moderator@example.invalid'").fetchone(),
            ("sentinel",))
        with self.assertRaises(ValueError):
            prepare(self.conn, *self.passwords)
        self.assertEqual(self.conn.execute("SELECT count(*) FROM users").fetchone(), (3,))

    def test_existing_student_aborts_without_creating_representative(self):
        self.conn.execute("INSERT INTO users(email, password_hash, account_type) VALUES (%s,'old','UPRM_MEMBER')",
                          (STUDENT,))
        with self.assertRaises(ValueError):
            prepare(self.conn, *self.passwords)
        self.assertEqual(self.conn.execute("SELECT count(*) FROM users").fetchone(), (1,))
        self.assertEqual(self.conn.execute("SELECT count(*) FROM organizations").fetchone(), (0,))

    def test_late_failure_rolls_back_both_accounts_and_the_company(self):
        self.conn.execute("""ALTER TABLE company_application_owners
                             ADD CONSTRAINT fixture_test_failure CHECK (false)""")
        with self.assertRaises(psycopg.errors.CheckViolation):
            prepare(self.conn, *self.passwords)
        for query in ("SELECT count(*) FROM users", "SELECT count(*) FROM organizations",
                      "SELECT count(*) FROM role_assignments", "SELECT count(*) FROM company_registration_details"):
            self.assertEqual(self.conn.execute(query).fetchone(), (0,))

    def test_rejects_shared_password(self):
        with self.assertRaises(ValueError):
            prepare(self.conn, self.passwords[0], self.passwords[0])
        self.assertEqual(self.conn.execute("SELECT count(*) FROM users").fetchone(), (0,))


if __name__ == "__main__":
    unittest.main()
