import type { ReactNode } from 'react'
import { createBrowserRouter, type RouteObject } from 'react-router'
import { AREAS } from './auth/areas'
import { RequireAuth, RequireRole } from './auth/guards'
import type { Role } from './auth/roles'
import { AppLayout, type RouteHandle } from './components/AppLayout'
import { RoleShell } from './components/RoleShell'
import { RouteError } from './components/RouteError'
import { CompanyArea } from './pages/company/CompanyArea'
import { Dashboard } from './pages/Dashboard'
import { Forbidden } from './pages/Forbidden'
import { Home } from './pages/Home'
import { OfficeOverview } from './pages/institution/OfficeOverview'
import { OfficePublishing } from './pages/institution/OfficePublishing'
import { Login } from './pages/Login'
import { AuditLog } from './pages/moderation/AuditLog'
import { Organizations } from './pages/moderation/Organizations'
import { ReviewQueue } from './pages/moderation/ReviewQueue'
import { RoleManagement } from './pages/moderation/RoleManagement'
import { NotFound } from './pages/NotFound'
import { SectionPlaceholder } from './pages/SectionPlaceholder'
import { IncomingInterests, SentInterests } from './pages/Interests'
import { PublisherProfiles } from './pages/PublisherProfiles'
import { Teams } from './pages/student/Teams'
import { ApplicationProfile, StudentApplications } from './pages/student/Applications'
import { SavedListings } from './pages/student/SavedListings'
import { StudentDiscover, StudentAreaShell } from './pages/student/StudentDiscover'
import { PublisherResponses } from './pages/PublisherResponses'
import { Register } from './pages/Register'
import { Verify } from './pages/Verify'

const title = (t: string) => ({ title: t }) satisfies RouteHandle

/** A sidebar section: its own page, or a placeholder naming the issue that builds it. */
type Section = { path: string; label: string; issue?: number; element?: ReactNode }

/**
 * One role area from the core wireframes: a guarded sidebar shell whose first section is the
 * home page and whose other sections are placeholders until their issues build them.
 */
function roleArea(
  role: Role,
  path: string,
  navLabel: string,
  home: { label: string; element: ReactNode },
  sections: Section[],
): RouteObject {
  const Shell = role === 'STUDENT' ? StudentAreaShell : RoleShell
  const links = [
    { to: `/${path}`, label: home.label },
    ...sections.map((s) => ({ to: `/${path}/${s.path}`, label: s.label })),
  ]
  return {
    element: (
      <RequireRole roles={[role]} accountType={AREAS.find((a) => a.role === role)?.accountType} />
    ),
    children: [
      {
        path,
        element: <Shell label={navLabel} sections={links} />,
        children: [
          { index: true, element: home.element, handle: title(home.label) },
          ...sections.map((s) => ({
            path: s.path,
            element: s.element ?? <SectionPlaceholder title={s.label} issue={s.issue} />,
            handle: title(s.label),
          })),
        ],
      },
    ],
  }
}

export const roleRoutes: RouteObject[] = [
  roleArea(
    'STUDENT',
    'student',
    'Student sections',
    { label: 'Discover', element: <StudentDiscover /> },
    [
      { path: 'interests', label: 'Sponsorship requests', element: <IncomingInterests /> },
      { path: 'teams', label: 'Capstone teams', element: <Teams /> },
      { path: 'responses', label: 'My responses', element: <StudentApplications /> },
      { path: 'saved', label: 'Saved opportunities', element: <SavedListings /> },
      { path: 'profile', label: 'Profile', element: <ApplicationProfile /> },
    ],
  ),
  roleArea(
    'INSTITUTIONAL',
    'institution',
    'Office sections',
    { label: 'Overview', element: <OfficeOverview /> },
    [
      { path: 'opportunities', label: 'My opportunities', element: <OfficePublishing /> },
      { path: 'responses', label: 'Responses', element: <PublisherResponses area="institution" /> },
      {
        path: 'profile',
        label: 'Office profile',
        element: <PublisherProfiles area="institution" />,
      },
    ],
  ),
  roleArea(
    'COMPANY',
    'company',
    'Organization sections',
    { label: 'Dashboard', element: <CompanyArea /> },
    [
      { path: 'interests', label: 'Sent interest', element: <SentInterests /> },
      { path: 'opportunities', label: 'Opportunities', element: <CompanyArea /> },
      { path: 'responses', label: 'Student responses', element: <CompanyArea responses /> },
      {
        path: 'profile',
        label: 'Organization profile',
        element: <PublisherProfiles area="company" />,
      },
    ],
  ),
  roleArea(
    'MODERATOR',
    'moderation',
    'Administration sections',
    { label: 'Review queue', element: <ReviewQueue /> },
    [
      { path: 'organizations', label: 'Organizations', element: <Organizations /> },
      { path: 'accounts', label: 'Accounts', element: <RoleManagement /> },
      { path: 'reports', label: 'Reports', element: <ReviewQueue key="reports" reportedOnly /> },
      { path: 'audit', label: 'Audit log', element: <AuditLog /> },
    ],
  ),
]

export const routes: RouteObject[] = [
  {
    path: '/',
    element: <AppLayout />,
    errorElement: <RouteError />,
    children: [
      { index: true, element: <Home />, handle: title('Home') },
      { path: 'login', element: <Login />, handle: title('Sign in') },
      { path: 'register', element: <Register />, handle: title('Create account') },
      { path: 'verify', element: <Verify />, handle: title('Verify your email') },
      { path: 'forbidden', element: <Forbidden />, handle: title('Access denied') },
      {
        element: <RequireAuth />,
        children: [
          {
            path: 'listings',
            element: <StudentDiscover studentArea={false} />,
            handle: title('Browse listings'),
          },
          { path: 'dashboard', element: <Dashboard />, handle: title('Dashboard') },
          ...roleRoutes,
        ],
      },
      { path: '*', element: <NotFound />, handle: title('Page not found') },
    ],
  },
]

export const router = createBrowserRouter(routes)
