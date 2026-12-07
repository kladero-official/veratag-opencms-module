export type VeratagAdminPage = 'general' | 'disclosures' | 'synchronization' | 'settings'

export type VeratagAdminConfig = {
  channelDashboardUrl: string
  currentUserDisplayName: string
  currentPage: VeratagAdminPage
  formIcons: { selectChevron: string; server: string; userRound: string }
  iconsBaseUrl: string
  restApiBaseUrl: string
  authentication: { headerName: string; token: string }
  settingsPageUrl: string
  statusIcons: { failure: string; success: string }
  wordmarkUrl: string
  cmsDisplayName: string
  artifactKind: string
  assetBaseUrl: string
  userLanguage: string
  endpointParameter: 'route' | null
}

declare global {
  interface Window {
    veratagAdminConfig?: unknown
  }
}

export class AdminConfigError extends Error {}

function object(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}
function isPage(value: unknown): value is VeratagAdminPage {
  return (
    value === 'general' ||
    value === 'disclosures' ||
    value === 'synchronization' ||
    value === 'settings'
  )
}
function decode(value: unknown): VeratagAdminConfig {
  if (
    !object(value) ||
    typeof value.channelDashboardUrl !== 'string' ||
    typeof value.currentUserDisplayName !== 'string' ||
    !isPage(value.currentPage) ||
    !object(value.formIcons) ||
    typeof value.formIcons.selectChevron !== 'string' ||
    typeof value.formIcons.server !== 'string' ||
    typeof value.formIcons.userRound !== 'string' ||
    typeof value.iconsBaseUrl !== 'string' ||
    typeof value.restApiBaseUrl !== 'string' ||
    !object(value.authentication) ||
    typeof value.authentication.headerName !== 'string' ||
    typeof value.authentication.token !== 'string' ||
    value.authentication.token.length === 0 ||
    typeof value.settingsPageUrl !== 'string' ||
    !object(value.statusIcons) ||
    typeof value.statusIcons.failure !== 'string' ||
    typeof value.statusIcons.success !== 'string' ||
    typeof value.wordmarkUrl !== 'string' ||
    typeof value.cmsDisplayName !== 'string' ||
    typeof value.artifactKind !== 'string' ||
    typeof value.assetBaseUrl !== 'string' ||
    typeof value.userLanguage !== 'string' ||
    (value.endpointParameter !== 'route' && value.endpointParameter !== null)
  ) {
    throw new AdminConfigError('Invalid or missing administration configuration.')
  }
  const base = new URL(value.restApiBaseUrl, location.origin)
  if (base.origin !== location.origin)
    throw new AdminConfigError('Administration API must be same-origin.')
  return {
    channelDashboardUrl: value.channelDashboardUrl,
    currentUserDisplayName: value.currentUserDisplayName,
    currentPage: value.currentPage,
    formIcons: {
      selectChevron: value.formIcons.selectChevron,
      server: value.formIcons.server,
      userRound: value.formIcons.userRound,
    },
    iconsBaseUrl: value.iconsBaseUrl,
    restApiBaseUrl: value.restApiBaseUrl,
    authentication: {
      headerName: value.authentication.headerName,
      token: value.authentication.token,
    },
    settingsPageUrl: value.settingsPageUrl,
    statusIcons: { failure: value.statusIcons.failure, success: value.statusIcons.success },
    wordmarkUrl: value.wordmarkUrl,
    cmsDisplayName: value.cmsDisplayName,
    artifactKind: value.artifactKind,
    assetBaseUrl: value.assetBaseUrl,
    userLanguage: value.userLanguage,
    endpointParameter: value.endpointParameter,
  }
}
let validatedConfig: VeratagAdminConfig | undefined
export function loadVeratagAdminConfig(): VeratagAdminConfig {
  if (validatedConfig !== undefined) return validatedConfig
  const element = document.getElementById('veratag-admin-config')
  if (element === null || element.textContent === null)
    throw new AdminConfigError('Missing administration configuration.')
  const raw: unknown = JSON.parse(element.textContent)
  validatedConfig = decode(raw)
  window.veratagAdminConfig = validatedConfig
  return validatedConfig
}
