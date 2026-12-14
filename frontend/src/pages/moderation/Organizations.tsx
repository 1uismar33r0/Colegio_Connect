import { PageHeading } from '../../components/PagePieces'
import { CompanyOversight } from '../company/CompanyArea'
import { OfficeDirectory } from './OfficeDirectory'

/** Moderation → Organizations: UPRM office records and external company oversight. */
export function Organizations() {
  return (
    <>
      <PageHeading
        title="Organizations"
        description="Create UPRM offices and departments, and oversee external companies."
      />
      <OfficeDirectory />
      <CompanyOversight nested />
    </>
  )
}
