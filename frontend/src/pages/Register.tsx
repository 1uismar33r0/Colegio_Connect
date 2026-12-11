import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { register } from '../api/auth'
import type { AuthFlowState } from '../auth/flowState'
import { ValidationFailure, useFormSubmit } from '../auth/useFormSubmit'
import { collectErrors, emailError, newPasswordError, normalizeEmail } from '../auth/validation'
import { ErrorMessage } from '../components/ErrorMessage'
import { FormField } from '../components/FormField'

export function Register() {
  const [company, setCompany] = useState(false)
  const navigate = useNavigate()
  const { busy, failure, formRef, run } = useFormSubmit()
  const errors = failure?.fieldErrors ?? {}
  const unavailable = failure?.status === 503

  function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    if (busy) return
    const form = new FormData(e.currentTarget)
    const email = normalizeEmail(String(form.get('email') ?? ''))
    const password = String(form.get('password') ?? '')
    const confirm = String(form.get('confirmPassword') ?? '')

    void run(async () => {
      const name = String(form.get('organizationName') ?? '').trim()
      const description = String(form.get('description') ?? '').trim()
      const invalid = collectErrors({
        email: emailError(email, { requireUprm: !company }),
        organizationName: company && !name ? 'Enter your organization name.' : undefined,
        description: company && !description ? 'Describe your organization.' : undefined,
        password: newPasswordError(password),
        confirmPassword: confirm === password ? undefined : 'The passwords do not match.',
      })
      if (Object.keys(invalid).length) throw new ValidationFailure(invalid)

      if (company) await register(email, password, { name, description })
      else await register(email, password)
      const state: AuthFlowState = {
        email,
        notice: `We requested a 6-digit code for ${email}. It should arrive within a few minutes and expires after 10 minutes. If you can't find it, check your spam folder or request a new code.`,
      }
      navigate('/verify', { state })
    })
  }

  return (
    <form ref={formRef} onSubmit={onSubmit} noValidate className="auth-form">
      <h1>Create your account</h1>
      <label>
        Account type
        <select
          value={company ? 'company' : 'uprm'}
          onChange={(e) => setCompany(e.target.value === 'company')}
        >
          <option value="uprm">UPRM student or staff</option>
          <option value="company">Company representative</option>
        </select>
      </label>
      {company && (
        <>
          <FormField
            label="Organization name"
            name="organizationName"
            required
            maxLength={255}
            error={errors.organizationName}
          />
          <FormField
            label="Organization description"
            name="description"
            required
            maxLength={1000}
            error={errors.description}
          />
        </>
      )}

      {failure && (
        <ErrorMessage
          title={
            unavailable ? 'Account creation is unavailable' : "We couldn't create your account"
          }
          message={
            unavailable
              ? 'Account creation is unavailable right now. Existing verified users can sign in. Contact the project team if you need access.'
              : failure.message
          }
        />
      )}
      {failure?.status === 409 && (
        <p>
          Already registered? <Link to="/login">Sign in</Link> or{' '}
          <Link to="/verify">enter your verification code</Link>.
        </p>
      )}

      <FormField
        label={company ? 'Business email' : 'Email'}
        name="email"
        type="email"
        autoComplete="email"
        hint={company ? 'Use your business email for verification.' : 'Use your @upr.edu address.'}
        required
        error={errors.email}
      />
      <FormField
        label="Password"
        name="password"
        type="password"
        autoComplete="new-password"
        hint="8 to 64 characters."
        required
        error={errors.password}
      />
      <FormField
        label="Confirm password"
        name="confirmPassword"
        type="password"
        autoComplete="new-password"
        required
        error={errors.confirmPassword}
      />

      {/* aria-disabled (not disabled) keeps keyboard focus on the button while busy. */}
      <button type="submit" aria-disabled={busy}>
        {busy ? 'Creating account…' : 'Create account'}
      </button>
      <p>
        Already have an account? <Link to="/login">Sign in</Link>
      </p>
    </form>
  )
}
