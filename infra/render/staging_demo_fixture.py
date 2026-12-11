"""One-time account preparation for the Colegio Connect Render staging demo."""

import getpass
import sys

import bcrypt
import psycopg

# Reserved, undeliverable addresses. These accounts are controlled by the team.
REPRESENTATIVE = "demo-representative@example.invalid"
STUDENT = "demo-student@example.invalid"
COMPANY = "Colegio Connect Demo Company"
STAGING_HOST = "dpg-dbpsokajnfac73ebrtlg-a"
STAGING_DATABASE = "colegio_connect_db"


def encode(password):
    raw = password.encode()
    if len(password) < 16 or len(raw) > 72:
        raise ValueError("Use at least 16 characters and at most 72 UTF-8 bytes per password.")
    return "{bcrypt}" + bcrypt.hashpw(raw, bcrypt.gensalt(rounds=12)).decode()


def prepare(conn, representative_password, student_password):
    if representative_password == student_password:
        raise ValueError("Use different passwords for the two accounts.")
    company_hash = encode(representative_password)
    student_hash = encode(student_password)
    with conn.transaction():
        conn.execute("SELECT pg_advisory_xact_lock(hashtext('colegio-issue-4-demo-accounts'))")
        exists = conn.execute("""
            SELECT EXISTS (SELECT 1 FROM users WHERE lower(email) IN (%s, %s))
                OR EXISTS (SELECT 1 FROM organizations WHERE lower(name) = lower(%s))
        """, (REPRESENTATIVE, STUDENT, COMPANY)).fetchone()[0]
        if exists:
            raise ValueError("A fixture identity or company name already exists. No changes made.")

        representative = conn.execute("""
            INSERT INTO users (email, password_hash, account_type, email_verified)
            VALUES (%s, %s, 'EXTERNAL_ORGANIZATION', true) RETURNING id
        """, (REPRESENTATIVE, company_hash)).fetchone()[0]
        student = conn.execute("""
            INSERT INTO users (email, password_hash, account_type, email_verified)
            VALUES (%s, %s, 'UPRM_MEMBER', true) RETURNING id
        """, (STUDENT, student_hash)).fetchone()[0]
        conn.execute("INSERT INTO role_assignments (user_id, role) VALUES (%s, 'STUDENT')", (student,))
        company = conn.execute("""
            INSERT INTO organizations (name, org_type, approval_status)
            VALUES (%s, 'EXTERNAL_COMPANY', 'PENDING') RETURNING id
        """, (COMPANY,)).fetchone()[0]
        conn.execute("""
            INSERT INTO company_registration_details (user_id, organization_id, name, description)
            VALUES (%s, %s, %s, 'Synthetic company for the hosted internship demonstration.')
        """, (representative, company, COMPANY))
        conn.execute("""
            INSERT INTO company_application_owners (organization_id, user_id) VALUES (%s, %s)
        """, (company, representative))


def main():
    if not sys.stdin.isatty():
        sys.exit("Run interactively so passwords can be entered privately.")
    passwords = []
    for role in ("representative", "student"):
        password = getpass.getpass(f"{role.capitalize()} password from the team password manager: ")
        if password != getpass.getpass(f"Confirm {role} password: "):
            sys.exit("Passwords did not match. No changes made.")
        passwords.append(password)
    try:
        with psycopg.connect(host=STAGING_HOST, port=5432, dbname=STAGING_DATABASE,
                             sslmode="require", connect_timeout=10) as conn:
            prepare(conn, *passwords)
    except ValueError as exc:
        sys.exit(str(exc))
    except psycopg.Error as exc:
        # Driver diagnostics may include row data. Only disclose the error class/code.
        sys.exit(f"Fixture did not complete ({type(exc).__name__}, SQLSTATE {exc.sqlstate}).")
    print("Created two synthetic accounts and a pending company. Company approval remains due.")


if __name__ == "__main__":
    main()
